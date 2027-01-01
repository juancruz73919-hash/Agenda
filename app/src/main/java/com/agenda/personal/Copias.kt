package com.agenda.personal

import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.agenda.personal.datos.AlmacenDescanso
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.BASE_AGENDA
import com.agenda.personal.datos.BASE_BIENESTAR
import com.agenda.personal.datos.BaseBienestar
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.VERSION_AGENDA
import com.agenda.personal.datos.VERSION_BIENESTAR
import java.io.EOFException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** Cuánto hay guardado, para reconocer una copia antes de restaurarla. */
data class Cantidades(val eventos: Int, val actividades: Int, val movimientos: Int, val notas: Int, val bienestar: Int)

/** Una copia ya abierta y revisada, que espera la confirmación. En [version] va null si no se sabe. */
data class CopiaLista(val creada: Instant, val version: String?, val contiene: Cantidades, val hayAhora: Cantidades)

sealed interface EstadoCopia {
    data object Libre : EstadoCopia
    data object Guardando : EstadoCopia
    data object Revisando : EstadoCopia
    data object Guardada : EstadoCopia
    data class PorConfirmar(val copia: CopiaLista) : EstadoCopia
    data class Fallo(val mensaje: Int) : EstadoCopia
}

private const val LISTA = "lista"
private val CARPETAS = listOf("adjuntos", "comidas")
private val ARCHIVO = Regex("(${CARPETAS.joinToString("|")})/[A-Za-z0-9-]+(\\.[a-z0-9]+)?")

/**
 * Los ajustes que van en la copia. Un archivo nuevo de preferencias se añade aquí. De los avisos no va
 * hasta cuándo se revisaron, ni del enfoque el bloque abierto, ni el descanso entre series: solo valen en el momento.
 */
private val AJUSTES: Map<String, (clave: String) -> Boolean> = mapOf(
    "finanzas" to { _ -> true },
    "apariencia" to { _ -> true },
    "inicio" to { _ -> true },
    "bloqueo" to { _ -> true },
    "avisos" to { it != "revisado" },
    "enfoque" to { it in setOf("trabajo", "descanso", "descanso_largo", "bloques") },
    "descanso" to AlmacenDescanso::seCopia,
)

/**
 * La copia de seguridad: un ZIP cifrado ([SalidaCifrada]) con las dos bases de datos, los archivos de
 * las notas, las fotos de las comidas y los ajustes.
 *
 * Restaurar tiene dos partes. Primero [preparar] descifra y revisa todo en una carpeta aparte, sin tocar
 * lo que hay. Al confirmar, la app se reinicia y [aplicarPendiente] pone los archivos en su lugar antes
 * de que nadie abra las bases. Si el celular se apaga a la mitad, sigue la próxima vez que se abra.
 */
class Copias(
    private val contexto: Context,
    private val agenda: () -> BaseDatos,
    private val bienestar: () -> BaseBienestar,
    private val reiniciar: () -> Unit,
    private val alcance: CoroutineScope = MainScope(),
) {
    private val datos = contexto.getSharedPreferences("copia", Context.MODE_PRIVATE)

    // Android no copia esta carpeta a la nube.
    private val porGuardar = File(contexto.noBackupFilesDir, "copia-nueva")
    private val porRestaurar = File(contexto.noBackupFilesDir, "copia-restaurar")

    private val guardadasSolas = CopiasAutomaticas(contexto)

    /** Las que se hicieron con cada actualización, de la más reciente a la más antigua. */
    var automaticas: List<CopiaAutomatica> by mutableStateOf(guardadasSolas.todas())
        private set

    /** Las pantallas lo observan. Está aquí para que girar el celular o salir de la pantalla no interrumpa nada. */
    var estado: EstadoCopia by mutableStateOf(EstadoCopia.Libre)
        private set

    /** Cuándo se guardó la última desde este celular, o null. */
    var ultima: Instant? by mutableStateOf(
        if (datos.contains("ultima")) Instant.ofEpochMilli(datos.getLong("ultima", 0)) else null,
    )
        private set

    /** Si la app acaba de abrirse con los datos de una copia. */
    var recienRestaurada = false
        private set

    /** La contraseña mientras se elige dónde guardar. No se escribe en ninguna parte. */
    private var clave: String? = null

    val ocupada get() = estado == EstadoCopia.Guardando || estado == EstadoCopia.Revisando

    fun recordarClave(nueva: String) {
        clave = nueva
    }

    /** Crea la copia en el [destino] que se eligió, con la contraseña de [recordarClave]. */
    fun guardarEn(destino: Uri) {
        if (ocupada) return
        val clave = clave
        this.clave = null
        // Android pudo cerrar la app mientras se elegía la carpeta.
        if (clave == null) {
            borrar(destino)
            estado = EstadoCopia.Fallo(R.string.copia_error_guardar)
            return
        }
        estado = EstadoCopia.Guardando
        alcance.launch {
            estado = try {
                withContext(Dispatchers.IO) {
                    val salida = contexto.contentResolver.openOutputStream(destino, "wt") ?: throw IOException()
                    salida.use { crear(it, clave) }
                }
                val ahora = Instant.now()
                datos.edit { putLong("ultima", ahora.toEpochMilli()) }
                ultima = ahora
                EstadoCopia.Guardada
            } catch (_: Exception) { // El destino es de otra app, que puede fallar de cualquier forma.
                borrar(destino)
                EstadoCopia.Fallo(R.string.copia_error_guardar)
            }
        }
    }

    /** Un archivo a medias no se puede restaurar, así que no se deja. */
    private fun borrar(destino: Uri) {
        runCatching { DocumentsContract.deleteDocument(contexto.contentResolver, destino) }
    }

    /** Descifra y revisa el archivo de [origen]. Al terminar queda por confirmar. */
    fun revisar(origen: Uri, clave: String) {
        if (ocupada) return
        estado = EstadoCopia.Revisando
        alcance.launch {
            estado = try {
                withContext(Dispatchers.IO) {
                    val entrada = contexto.contentResolver.openInputStream(origen) ?: throw FileNotFoundException()
                    EstadoCopia.PorConfirmar(entrada.use { preparar(it, clave) })
                }
            } catch (e: Exception) { // El origen también es de otra app.
                EstadoCopia.Fallo(
                    when (e) {
                        is NoEsUnaCopia -> R.string.copia_error_otro_archivo
                        is ClaveIncorrecta -> R.string.copia_error_clave
                        is CopiaMasNueva -> R.string.copia_error_version
                        is CopiaDanada -> R.string.copia_error_danada
                        else -> R.string.copia_error_leer
                    },
                )
            }
        }
    }

    /** Revisa una copia automática. Al terminar queda por confirmar, como las demás. */
    fun revisar(copia: CopiaAutomatica) {
        if (ocupada) return
        estado = EstadoCopia.Revisando
        alcance.launch {
            estado = try {
                EstadoCopia.PorConfirmar(withContext(Dispatchers.IO) { preparar(copia) })
            } catch (e: Exception) {
                Log.w("Agenda", "No se pudo abrir la copia automática", e)
                EstadoCopia.Fallo(R.string.copia_error_automatica)
            }
        }
    }

    /** Se llama al arrancar, después de [aplicarPendiente] y antes de abrir las bases. */
    fun guardarSiSeActualizo() {
        guardadasSolas.guardarSiSeActualizo(::informacion)
        automaticas = guardadasSolas.todas()
    }

    fun borrarAutomaticas() {
        if (ocupada) return
        guardadasSolas.borrarTodas()
        automaticas = emptyList()
    }

    /** Reemplaza todo por la copia que está por confirmar. La app se reinicia. */
    fun confirmar() {
        if (estado !is EstadoCopia.PorConfirmar) return
        File(porRestaurar, LISTA).createNewFile()
        reiniciar()
    }

    /** Olvida el último resultado y, si había una copia por confirmar, la borra. */
    fun descartar() {
        if (ocupada) return
        if (estado is EstadoCopia.PorConfirmar) porRestaurar.deleteRecursively()
        clave = null
        estado = EstadoCopia.Libre
    }

    /** Escribe la copia completa. Puede tardar: no llamarlo desde la pantalla. */
    internal fun crear(salida: OutputStream, clave: String) {
        try {
            porGuardar.deleteRecursively()
            porGuardar.mkdirs()
            val copiaAgenda = agenda().copiarEn(File(porGuardar, BASE_AGENDA))
            val copiaBienestar = bienestar().copiarEn(File(porGuardar, BASE_BIENESTAR))
            terminarTemporizador(copiaAgenda, Instant.now())
            val archivos = (archivosDe(copiaAgenda, "adjuntos", "adjuntos") + archivosDe(copiaBienestar, "fotos", "comidas"))
                .filter { File(contexto.filesDir, it).exists() }

            val cifrada = SalidaCifrada(salida, clave)
            val zip = ZipOutputStream(cifrada)
            zip.setLevel(Deflater.BEST_SPEED)
            zip.putNextEntry(ZipEntry(INFORMACION))
            zip.write(informacion(versionInstalada()).toString().toByteArray())
            zip.closeEntry()
            fun poner(nombre: String, archivo: File) {
                zip.putNextEntry(ZipEntry(nombre))
                archivo.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            poner(BASE_AGENDA, copiaAgenda)
            poner(BASE_BIENESTAR, copiaBienestar)
            archivos.forEach { poner(it, File(contexto.filesDir, it)) }
            zip.finish()
            cifrada.terminar()
        } finally {
            porGuardar.deleteRecursively()
        }
    }

    /** Copia el archivo de la base mientras nadie puede escribir en ella. */
    private fun SQLiteOpenHelper.copiarEn(destino: File): File {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val origen = File(db.path)
            origen.copyTo(destino)
            // Algunos celulares dejan aquí lo último que se guardó. Al abrir la copia se le suma.
            File("${origen.path}-wal").takeIf { it.exists() }?.copyTo(File("${destino.path}-wal"))
        } finally {
            db.endTransaction()
        }
        return destino
    }

    /**
     * En la copia, el temporizador en marcha queda como una sesión terminada en ese [momento]. Si siguiera
     * abierto, al restaurarla semanas después contaría todo ese tiempo.
     */
    private fun terminarTemporizador(copia: File, momento: Instant) = BaseDatos(contexto, copia.path).usar {
        val actividades = AlmacenActividades(it)
        actividades.temporizador()?.let { abierto ->
            actividades.cerrarTemporizador(abierto.finalizar(momento))
        }
    }

    /** Los archivos que usa una base. Alguno puede no existir ya en el celular. */
    private fun archivosDe(base: File, tabla: String, carpeta: String): List<String> =
        SQLiteDatabase.openDatabase(base.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.rawQuery("SELECT archivo FROM $tabla", null).use { c ->
                buildList { while (c.moveToNext()) add("$carpeta/${c.getString(0)}") }
            }
        }

    private fun versionInstalada() = contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName

    /** Con null en [version], la copia no dice con cuál se hizo. */
    private fun informacion(version: String?): JSONObject {
        val ajustes = JSONObject()
        AJUSTES.forEach { (archivo, seCopia) ->
            val valores = JSONObject()
            preferencias(archivo).all.filterKeys(seCopia).forEach { (nombre, valor) ->
                valores.put(nombre, JSONObject().put("tipo", valor!!::class.java.simpleName).put("valor", valor))
            }
            ajustes.put(archivo, valores)
        }
        return JSONObject()
            .put("creada", System.currentTimeMillis())
            .put("version", version)
            .put("ajustes", ajustes)
    }

    private fun preferencias(archivo: String) = contexto.getSharedPreferences(archivo, Context.MODE_PRIVATE)

    /** Deja la copia lista en una carpeta aparte, sin cambiar nada de la app. Puede tardar. */
    internal fun preparar(entrada: InputStream, clave: String): CopiaLista = preparar {
        val cifrada = EntradaCifrada(entrada, clave)
        try {
            extraer(cifrada)
        } catch (_: ZipException) {
            throw CopiaDanada()
        } catch (_: EOFException) {
            throw CopiaDanada()
        }
    }

    internal fun preparar(copia: CopiaAutomatica): CopiaLista = preparar {
        guardadasSolas.ponerEn(copia, porRestaurar)
        val agendaNueva = File(porRestaurar, BASE_AGENDA)
        val bienestarNueva = File(porRestaurar, BASE_BIENESTAR)
        // Abrir bienestar donde no está la crearía vacía, y restaurarla borraría lo que hay.
        if (!bienestarNueva.exists()) bienestar().copiarEn(bienestarNueva)
        comprobarVersion(agendaNueva, VERSION_AGENDA)
        comprobarVersion(bienestarNueva, VERSION_BIENESTAR)
        terminarTemporizador(agendaNueva, copia.creada)
        (archivosDe(agendaNueva, "adjuntos", "adjuntos") + archivosDe(bienestarNueva, "fotos", "comidas")).forEach { nombre ->
            listOf(File(contexto.filesDir, nombre), guardadasSolas.apartado(nombre)).find { it.exists() }
                ?.copyTo(File(porRestaurar, nombre))
        }
    }

    private fun preparar(traer: () -> Unit): CopiaLista {
        porRestaurar.deleteRecursively()
        CARPETAS.forEach { File(porRestaurar, it).mkdirs() }
        try {
            traer()
            val agendaNueva = File(porRestaurar, BASE_AGENDA)
            val bienestarNueva = File(porRestaurar, BASE_BIENESTAR)
            val informacion = File(porRestaurar, INFORMACION)
            if (!agendaNueva.exists() || !bienestarNueva.exists() || !informacion.exists()) throw CopiaDanada()
            comprobarVersion(agendaNueva, VERSION_AGENDA)
            comprobarVersion(bienestarNueva, VERSION_BIENESTAR)
            // Abrirlas aquí también pone al día una copia de una versión anterior de la app.
            val contiene = BaseDatos(contexto, agendaNueva.path).usar { agenda ->
                BaseBienestar(contexto, bienestarNueva.path).usar { contar(agenda, it) }
            }
            val leida = try {
                JSONObject(informacion.readText()).also { it.getJSONObject("ajustes") }
            } catch (_: JSONException) {
                throw CopiaDanada()
            }
            return CopiaLista(
                creada = Instant.ofEpochMilli(leida.optLong("creada")),
                version = leida.optString("version").ifEmpty { null },
                contiene = contiene,
                hayAhora = contar(agenda(), bienestar()),
            )
        } catch (e: Exception) {
            porRestaurar.deleteRecursively()
            throw e
        }
    }

    private fun extraer(cifrada: EntradaCifrada) {
        val zip = ZipInputStream(cifrada)
        while (true) {
            val nombre = zip.nextEntry?.name ?: break
            if (nombre !in setOf(INFORMACION, BASE_AGENDA, BASE_BIENESTAR) && !ARCHIVO.matches(nombre)) {
                throw CopiaMasNueva()
            }
            File(porRestaurar, nombre).outputStream().use {
                zip.copyTo(it)
                it.fd.sync()
            }
        }
        // El ZIP se deja de leer antes del final. Llegar hasta él comprueba que al archivo no le falta nada.
        val resto = ByteArray(8 * 1024)
        while (cifrada.read(resto) != -1) Unit
    }

    private fun comprobarVersion(base: File, maxima: Int) {
        val version = SQLiteDatabase.openDatabase(base.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.version }
        if (version > maxima) throw CopiaMasNueva()
        if (version == 0) throw CopiaDanada()
    }

    private fun contar(agenda: BaseDatos, bienestar: BaseBienestar): Cantidades {
        fun SQLiteOpenHelper.cuantos(tabla: String) =
            readableDatabase.rawQuery("SELECT COUNT(*) FROM $tabla", null).use {
                it.moveToFirst()
                it.getInt(0)
            }
        return Cantidades(
            eventos = agenda.cuantos("eventos"),
            actividades = agenda.cuantos("actividades"),
            movimientos = agenda.cuantos("movimientos"),
            notas = agenda.cuantos("notas"),
            bienestar = listOf("sueno", "agua", "comidas", "animo", "mediciones").sumOf { bienestar.cuantos(it) },
        )
    }

    /**
     * Pone en su lugar la copia que se confirmó antes de reiniciar. Se llama al arrancar, antes de abrir las
     * bases. Cada paso se puede repetir, por si el celular se apagó a la mitad.
     */
    fun aplicarPendiente() {
        porGuardar.deleteRecursively()
        val lista = File(porRestaurar, LISTA)
        if (lista.exists()) {
            for (nombre in listOf(BASE_AGENDA, BASE_BIENESTAR)) {
                val nueva = File(porRestaurar, nombre)
                if (!nueva.exists()) continue
                val actual = contexto.getDatabasePath(nombre)
                SQLiteDatabase.deleteDatabase(actual) // También lo que quedara a medio guardar.
                actual.parentFile?.mkdirs()
                nueva.moverA(actual)
            }
            for (nombre in CARPETAS) {
                val nueva = File(porRestaurar, nombre)
                if (!nueva.exists()) continue
                val actual = File(contexto.filesDir, nombre)
                // Las copias automáticas pueden necesitar los que había.
                actual.listFiles()?.forEach { guardadasSolas.retirar(it) }
                actual.deleteRecursively()
                nueva.moverA(actual)
            }
            restaurarAjustes(JSONObject(File(porRestaurar, INFORMACION).readText()).getJSONObject("ajustes"))
            recienRestaurada = true
            lista.delete()
        }
        porRestaurar.deleteRecursively()
    }

    private fun File.moverA(destino: File) {
        if (!renameTo(destino)) throw IOException("No se pudo mover $this a $destino")
    }

    private fun restaurarAjustes(ajustes: JSONObject) = AJUSTES.forEach { (archivo, seCopia) ->
        val valores = ajustes.optJSONObject(archivo) ?: return@forEach
        val actuales = preferencias(archivo)
        // Una copia vieja no apaga el bloqueo con huella de este celular.
        val bloqueado = archivo == "bloqueo" && actuales.getBoolean("activo", false)
        actuales.edit(commit = true) {
            clear()
            valores.keys().asSequence().filter(seCopia).forEach { poner(it, valores.getJSONObject(it)) }
            if (bloqueado) putBoolean("activo", true)
        }
    }

    private fun SharedPreferences.Editor.poner(nombre: String, dato: JSONObject) {
        when (dato.getString("tipo")) {
            "Boolean" -> putBoolean(nombre, dato.getBoolean("valor"))
            "Integer" -> putInt(nombre, dato.getInt("valor"))
            "Long" -> putLong(nombre, dato.getLong("valor"))
            "Float" -> putFloat(nombre, dato.getDouble("valor").toFloat())
            "String" -> putString(nombre, dato.getString("valor"))
        }
    }

    fun olvidarRestauracion() {
        recienRestaurada = false
    }
}

private fun <B : SQLiteOpenHelper, T> B.usar(accion: (B) -> T): T =
    try {
        accion(this)
    } finally {
        close()
    }
