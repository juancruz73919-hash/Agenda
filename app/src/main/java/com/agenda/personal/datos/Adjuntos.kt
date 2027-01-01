package com.agenda.personal.datos

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.agenda.personal.CopiasAutomaticas
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/**
 * Los archivos de las notas o, en otra [carpeta], las fotos de las comidas. Son copias: borrar el
 * original de la galería no las daña. Una carpeta nueva va también en `xml/adjuntos.xml`, para poder
 * abrir sus archivos, en `xml/copia_de_seguridad*.xml` y en `Copias.kt`.
 */
class Adjuntos(private val contexto: Context, carpeta: String = "adjuntos") {
    private val carpeta = File(contexto.filesDir, carpeta)
    internal val automaticas = CopiasAutomaticas(contexto)

    fun archivo(adjunto: Adjunto) = File(carpeta, adjunto.archivo)

    /** Copia lo que se eligió en el celular. Puede tardar: no llamarlo desde la pantalla. */
    fun copiar(origen: Uri): Adjunto {
        val lector = contexto.contentResolver
        val tipo = lector.getType(origen) ?: "application/octet-stream"
        val columnas = arrayOf(OpenableColumns.DISPLAY_NAME)
        val nombre = lector.query(origen, columnas, null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: origen.lastPathSegment.orEmpty()
        val entrada = lector.openInputStream(origen) ?: throw IOException("No se pudo abrir $origen")
        return entrada.use { guardar(it, nombre, tipo) }
    }

    fun guardar(entrada: InputStream, nombre: String, tipo: String): Adjunto {
        carpeta.mkdirs()
        // La extensión sirve para que otra app sepa abrirlo; el resto del nombre no se usa en el disco.
        val extension = nombre.substringAfterLast('.', "").takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) }
            ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(tipo)
        val archivo = UUID.randomUUID().toString().take(13) + extension?.let { ".${it.lowercase()}" }.orEmpty()
        val destino = File(carpeta, archivo)
        try {
            var bytes = 0L
            destino.outputStream().use { salida ->
                val trozo = ByteArray(64 * 1024)
                while (true) {
                    val leidos = entrada.read(trozo)
                    if (leidos == -1) break
                    bytes += leidos
                    if (bytes > MAXIMO) throw ArchivoMuyGrande()
                    salida.write(trozo, 0, leidos)
                }
            }
            return Adjunto(archivo, nombre.trim().ifEmpty { archivo }, tipo, bytes)
        } catch (e: IOException) {
            destino.delete()
            throw e
        }
    }

    fun borrar(adjuntos: Collection<Adjunto>) = adjuntos.forEach { automaticas.retirar(archivo(it)) }

    /**
     * Borra lo que nada usa, por si la app se cerró a mitad de una. Los recientes se dejan:
     * pueden ser de algo que se está escribiendo.
     */
    fun limpiar(enUso: Set<String>) {
        val ayer = System.currentTimeMillis() - 24 * 60 * 60 * 1000
        carpeta.listFiles()?.filter { it.name !in enUso && it.lastModified() < ayer }
            ?.forEach { automaticas.retirar(it) }
    }

    /** Sin dejarlos tampoco para las copias automáticas. */
    fun borrarTodo() {
        carpeta.deleteRecursively()
    }

    private companion object {
        const val MAXIMO = 50L * 1024 * 1024
    }
}

class ArchivoMuyGrande : IOException("El archivo pasa de 50 MB")
