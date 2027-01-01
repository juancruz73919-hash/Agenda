package com.agenda.personal

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.core.content.edit
import com.agenda.personal.datos.BASE_AGENDA
import com.agenda.personal.datos.BASE_BIENESTAR
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import org.json.JSONException
import org.json.JSONObject

internal const val INFORMACION = "copia.json"
private const val CUANTAS = 3
private val PARTES = listOf("", "-wal", "-journal")

/** Cómo estaba todo justo antes de que la app pasara a la versión [nueva]. */
data class CopiaAutomatica(val creada: Instant, val nueva: String, internal val carpeta: File)

/**
 * Una copia de las bases y los ajustes cada vez que se actualiza la app. Android no deja hacer nada antes
 * de instalar, así que se hace al arrancar la versión nueva por primera vez, antes de que abra las bases y
 * las cambie. Se quedan en el celular, en la carpeta privada de la app: desinstalarla las borra.
 *
 * Los adjuntos y las fotos nunca cambian después de guardados, así que no se duplican. Cuando la app borra
 * uno que alguna copia puede necesitar, [retirar] lo aparta hasta que esa copia ya no exista.
 */
class CopiasAutomaticas(private val contexto: Context) {
    private val datos = contexto.getSharedPreferences("copia", Context.MODE_PRIVATE)
    private val raiz = File(contexto.noBackupFilesDir, "antes-de-actualizar")
    private val apartados = File(raiz, "archivos")
    private val aMedias = File(raiz, "nueva")

    /** De la más reciente a la más antigua. */
    fun todas(): List<CopiaAutomatica> = carpetas().mapNotNull { carpeta ->
        try {
            val leida = JSONObject(File(carpeta, INFORMACION).readText())
            CopiaAutomatica(Instant.ofEpochMilli(carpeta.name.toLong()), leida.getString("nueva"), carpeta)
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
    }

    private fun carpetas(): List<File> =
        raiz.listFiles().orEmpty().filter { it.name.toLongOrNull() != null }.sortedByDescending { it.name.toLong() }

    /**
     * Guarda la copia si la versión instalada no es la última que se abrió. Si falla, la app abre igual y
     * se intenta otra vez la próxima. [informacion] recibe la versión anterior, o null si no se sabe.
     */
    fun guardarSiSeActualizo(informacion: (anterior: String?) -> JSONObject) {
        val instalada = contexto.packageManager.getPackageInfo(contexto.packageName, 0)
        @Suppress("DEPRECATION") // El que lo reemplaza no existe en Android 8.
        val codigo = instalada.versionCode
        if (datos.getInt("app_codigo", 0) == codigo) return
        try {
            // Sin datos es una instalación nueva: no hay nada que copiar.
            if (contexto.getDatabasePath(BASE_AGENDA).exists()) {
                guardar(informacion(datos.getString("app_version", null)).put("nueva", instalada.versionName))
            }
            datos.edit(commit = true) {
                putInt("app_codigo", codigo)
                putString("app_version", instalada.versionName)
            }
        } catch (e: IOException) {
            aMedias.deleteRecursively()
            Log.w("Agenda", "No se pudo guardar la copia automática", e)
        }
    }

    private fun guardar(informacion: JSONObject) {
        aMedias.deleteRecursively()
        if (!aMedias.mkdirs()) throw IOException("No se pudo crear $aMedias")
        for (base in listOf(BASE_AGENDA, BASE_BIENESTAR)) {
            // Nadie las ha abierto todavía. Lo que quedó a medio escribir está en los archivos de al lado.
            for (parte in PARTES) {
                val origen = File(contexto.getDatabasePath(base).path + parte)
                if (origen.exists()) origen.inputStream().use { entrada -> escribir(base + parte) { entrada.copyTo(it) } }
            }
        }
        escribir(INFORMACION) { it.write(informacion.toString().toByteArray()) }
        val destino = File(raiz, "${informacion.getLong("creada")}")
        if (!aMedias.renameTo(destino)) throw IOException("No se pudo crear $destino")
        carpetas().drop(CUANTAS).forEach { it.deleteRecursively() }
        limpiarApartados()
    }

    private fun escribir(nombre: String, contenido: (OutputStream) -> Unit) =
        File(aMedias, nombre).outputStream().use {
            contenido(it)
            it.fd.sync()
        }

    /** Quita [archivo] de la app. Si alguna copia pudo incluirlo, lo aparta en lugar de borrarlo. */
    fun retirar(archivo: File) {
        val ultima = carpetas().firstOrNull()?.name?.toLong()
        if (ultima != null && archivo.exists() && archivo.lastModified() <= ultima) {
            val destino = apartado("${archivo.parentFile!!.name}/${archivo.name}")
            destino.parentFile!!.mkdirs()
            if (archivo.renameTo(destino)) {
                // Desde ahora la fecha dice cuándo se apartó.
                destino.setLastModified(System.currentTimeMillis())
                return
            }
        }
        archivo.delete()
    }

    /** Dónde está un archivo que apartó [retirar], por ejemplo `adjuntos/x.jpg`. Puede no existir. */
    fun apartado(nombre: String) = File(apartados, nombre)

    /** Lo que se apartó antes de la copia más antigua ya no le sirve a ninguna. */
    private fun limpiarApartados() {
        // El segundo de más es porque algunos celulares guardan la fecha de un archivo sin milisegundos.
        val primera = carpetas().lastOrNull()?.name?.toLong()?.minus(1000) ?: Long.MAX_VALUE
        apartados.walkBottomUp().filter { it.isFile && it.lastModified() < primera }.forEach { it.delete() }
    }

    /** Borra también de las copias lo que la persona borró por completo de bienestar. */
    fun borrarDeBienestar(tablas: List<String>, fotos: Boolean) {
        carpetas().map { File(it, BASE_BIENESTAR) }.filter { it.exists() }.forEach { base ->
            try {
                SQLiteDatabase.openDatabase(base.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                    db.setForeignKeyConstraintsEnabled(true)
                    db.rawQuery("PRAGMA secure_delete = ON", null).use { it.moveToFirst() }
                    val suyas = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
                        buildSet { while (c.moveToNext()) add(c.getString(0)) }
                    }
                    // Una copia vieja no tiene las tablas que llegaron después.
                    tablas.filter { it in suyas }.forEach { db.delete(it, null, null) }
                }
                // Ahí puede quedar lo que se acaba de borrar.
                File("${base.path}-journal").delete()
            } catch (e: SQLiteException) {
                // Si no se puede limpiar, no se conserva: la persona pidió borrarlo.
                Log.w("Agenda", "Se quita bienestar de una copia", e)
                SQLiteDatabase.deleteDatabase(base)
            }
        }
        if (fotos) File(apartados, "comidas").deleteRecursively()
    }

    fun borrarTodas() {
        raiz.deleteRecursively()
    }

    /** Pone las bases de [copia] en [destino], sin cambiar la copia. Las que no estén se quedan como están en la app. */
    internal fun ponerEn(copia: CopiaAutomatica, destino: File) {
        copia.carpeta.listFiles().orEmpty().forEach { it.copyTo(File(destino, it.name)) }
    }
}
