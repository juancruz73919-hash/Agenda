package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.agenda.personal.sinTildes
import com.agenda.personal.textoPlano

/** Lee y guarda las notas, sus colecciones, sus etiquetas y con qué se relacionan. */
class AlmacenConocimiento(private val base: BaseDatos, val adjuntos: Adjuntos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    fun colecciones(): List<Coleccion> =
        leer("SELECT id, nombre, color FROM colecciones") {
            Coleccion(it.getLong(0), it.getString(1), ColorEvento.valueOf(it.getString(2)))
        }.sortedBy { it.nombre.sinTildes() }

    /** Crea la colección o cambia la que ya existía. Devuelve su id. */
    fun guardarColeccion(coleccion: Coleccion): Long = escribir { db ->
        val fila = ContentValues().apply {
            put("nombre", coleccion.nombre)
            put("color", coleccion.color.name)
        }
        db.guardarFila("colecciones", coleccion.id, fila)
    }

    /** Sus notas no se borran: quedan sin colección. */
    fun borrarColeccion(id: Long) = escribir { it.delete("colecciones", "id = $id", null) }

    /** Las etiquetas en uso, primero las que tienen más notas. */
    fun etiquetas(): List<String> = leer(
        "SELECT nombre FROM etiquetas JOIN nota_etiqueta ON etiqueta_id = id " +
            "GROUP BY id ORDER BY COUNT(*) DESC, nombre COLLATE NOCASE",
    ) { it.getString(0) }

    fun cuantas(): Int = leer("SELECT COUNT(*) FROM notas") { it.getInt(0) }.single()

    fun existe(id: Long): Boolean = leer("SELECT 1 FROM notas WHERE id = $id") { }.isNotEmpty()

    fun nota(id: Long): Nota? =
        leer("SELECT titulo, cuerpo, coleccion_id, favorita, editada FROM notas WHERE id = $id") {
            Nota(
                id = id,
                titulo = it.getString(0),
                cuerpo = it.getString(1),
                coleccionId = if (it.isNull(2)) null else it.getLong(2),
                favorita = it.getInt(3) == 1,
                etiquetas = etiquetasDe("nota_id = $id")[id].orEmpty(),
                adjuntos = adjuntosDe(id),
                editada = it.getLong(4),
            )
        }.singleOrNull()

    /**
     * Las notas que cumplen el filtro, primero la última editada. Cada palabra buscada tiene que
     * empezar alguna del título o del texto, o estar en una etiqueta.
     */
    fun notas(filtro: FiltroNotas = FiltroNotas()): List<ResumenNota> {
        val condiciones = mutableListOf("1")
        val argumentos = mutableListOf<String>()
        if (filtro.soloFavoritas) condiciones += "favorita = 1"
        if (filtro.coleccionId != null) condiciones += "coleccion_id = ${filtro.coleccionId}"
        if (filtro.etiqueta != null) {
            condiciones += "id IN (SELECT nota_id FROM nota_etiqueta JOIN etiquetas e ON etiqueta_id = e.id " +
                "WHERE e.nombre = ?)"
            argumentos += filtro.etiqueta
        }
        val palabras = filtro.texto.sinTildes().split(separadores).filter { it.isNotEmpty() }
        // Solo signos, como "++": no hay palabra que buscar.
        if (palabras.isEmpty() && filtro.texto.isNotBlank()) return emptyList()
        val etiquetas = if (palabras.isEmpty()) emptyList() else {
            leer("SELECT id, nombre FROM etiquetas") { it.getLong(0) to it.getString(1).sinTildes() }
        }
        for (palabra in palabras) {
            val suyas = etiquetas.filter { palabra in it.second }.joinToString { "${it.first}" }
            condiciones += "id IN (SELECT docid FROM notas_fts WHERE notas_fts MATCH ? " +
                "UNION SELECT nota_id FROM nota_etiqueta WHERE etiqueta_id IN ($suyas))"
            argumentos += "$palabra*"
        }
        return resumenes(condiciones.joinToString(" AND "), argumentos)
    }

    /** Las notas relacionadas con una actividad, un proyecto u otra nota. */
    fun vinculadas(vinculo: Vinculo): List<ResumenNota> {
        val id = vinculo.id
        return resumenes(
            when (vinculo.tipo) {
                TipoVinculo.ACTIVIDAD -> "id IN (SELECT nota_id FROM nota_actividad WHERE actividad_id = $id)"
                TipoVinculo.PROYECTO -> "id IN (SELECT nota_id FROM nota_proyecto WHERE proyecto_id = $id)"
                TipoVinculo.NOTA -> "id IN (SELECT mayor FROM nota_relacion WHERE menor = $id " +
                    "UNION SELECT menor FROM nota_relacion WHERE mayor = $id)"
            },
        ).sortedBy { it.titulo.sinTildes() }
    }

    /** Las actividades y los proyectos de una nota. */
    fun destinosDe(notaId: Long): Set<Vinculo> =
        leer("SELECT actividad_id FROM nota_actividad WHERE nota_id = $notaId") {
            Vinculo(TipoVinculo.ACTIVIDAD, it.getLong(0))
        }.toSet() + leer("SELECT proyecto_id FROM nota_proyecto WHERE nota_id = $notaId") {
            Vinculo(TipoVinculo.PROYECTO, it.getLong(0))
        }

    /** Crea o quita la relación. Entre dos notas vale en los dos sentidos y se guarda una sola vez. */
    fun vincular(notaId: Long, vinculo: Vinculo, unir: Boolean) = escribir { db ->
        val (tabla, columnas, valores) = when (vinculo.tipo) {
            TipoVinculo.ACTIVIDAD -> Triple("nota_actividad", "nota_id" to "actividad_id", notaId to vinculo.id)
            TipoVinculo.PROYECTO -> Triple("nota_proyecto", "nota_id" to "proyecto_id", notaId to vinculo.id)
            TipoVinculo.NOTA ->
                Triple("nota_relacion", "menor" to "mayor", minOf(notaId, vinculo.id) to maxOf(notaId, vinculo.id))
        }
        val (una, otra) = columnas
        val (primera, segunda) = valores
        db.execSQL(
            if (unir) {
                "INSERT OR IGNORE INTO $tabla ($una, $otra) VALUES ($primera, $segunda)"
            } else {
                "DELETE FROM $tabla WHERE $una = $primera AND $otra = $segunda"
            },
        )
    }

    /** Crea la nota, o cambia la que ya existía sin tocar si es favorita ni sus relaciones. Devuelve su id. */
    fun guardar(nota: Nota): Long {
        // Pudo borrarse desde otra pestaña mientras se editaba: entonces se guarda como nueva.
        val anterior = nota.id.takeIf { existe(it) } ?: 0
        val sobran = adjuntosDe(anterior) - nota.adjuntos.toSet()
        val id = escribir { db ->
            val ahora = System.currentTimeMillis()
            val fila = ContentValues().apply {
                put("titulo", nota.titulo)
                put("cuerpo", nota.cuerpo)
                put("coleccion_id", nota.coleccionId.takeIf { id -> colecciones().any { it.id == id } })
                put("editada", ahora)
                if (anterior == 0L) put("creada", ahora)
            }
            val id = db.guardarFila("notas", anterior, fila)
            db.delete("nota_etiqueta", "nota_id = $id", null)
            nota.etiquetas.forEach {
                db.execSQL("INSERT OR IGNORE INTO nota_etiqueta VALUES ($id, ${db.idDeEtiqueta(it)})")
            }
            db.borrarEtiquetasSinNotas()
            db.delete("adjuntos", "nota_id = $id", null)
            nota.adjuntos.forEach {
                val suya = ContentValues().apply {
                    put("nota_id", id)
                    put("archivo", it.archivo)
                    put("nombre", it.nombre)
                    put("tipo", it.tipo)
                    put("bytes", it.bytes)
                }
                db.insertOrThrow("adjuntos", null, suya)
            }
            id
        }
        // Los archivos se borran solo cuando la base ya guardó el cambio.
        adjuntos.borrar(sobran)
        adjuntos.limpiar(leer("SELECT archivo FROM adjuntos") { it.getString(0) }.toSet())
        return id
    }

    fun marcarFavorita(id: Long, favorita: Boolean) = escribir {
        it.execSQL("UPDATE notas SET favorita = ${if (favorita) 1 else 0} WHERE id = $id")
    }

    /** Borra la nota con sus archivos y relaciones. Las actividades y los proyectos no cambian. */
    fun borrar(id: Long) {
        val suyos = adjuntosDe(id)
        escribir { db ->
            db.delete("notas", "id = $id", null)
            db.borrarEtiquetasSinNotas()
        }
        adjuntos.borrar(suyos)
    }

    private fun resumenes(condicion: String, argumentos: List<String> = emptyList()): List<ResumenNota> {
        val etiquetas = etiquetasDe("1")
        return leer(
            "SELECT id, titulo, substr(cuerpo, 1, $EXTRACTO), coleccion_id, favorita, editada FROM notas " +
                "WHERE $condicion ORDER BY editada DESC, id DESC",
            argumentos,
        ) {
            ResumenNota(
                id = it.getLong(0),
                titulo = it.getString(1),
                extracto = textoPlano(it.getString(2)),
                coleccionId = if (it.isNull(3)) null else it.getLong(3),
                favorita = it.getInt(4) == 1,
                etiquetas = etiquetas[it.getLong(0)].orEmpty(),
                editada = it.getLong(5),
            )
        }
    }

    private fun etiquetasDe(condicion: String): Map<Long, List<String>> = leer(
        "SELECT nota_id, nombre FROM nota_etiqueta JOIN etiquetas ON etiqueta_id = id " +
            "WHERE $condicion ORDER BY nombre COLLATE NOCASE",
    ) { it.getLong(0) to it.getString(1) }.groupBy({ it.first }, { it.second })

    private fun adjuntosDe(notaId: Long): List<Adjunto> =
        leer("SELECT archivo, nombre, tipo, bytes FROM adjuntos WHERE nota_id = $notaId ORDER BY rowid") {
            Adjunto(it.getString(0), it.getString(1), it.getString(2), it.getLong(3))
        }

    /** La misma etiqueta con otras mayúsculas o sin tildes no se repite: se usa la que ya había. */
    private fun SQLiteDatabase.idDeEtiqueta(nombre: String): Long {
        val buscada = nombre.sinTildes()
        return leer("SELECT id, nombre FROM etiquetas") { it.getLong(0) to it.getString(1) }
            .find { it.second.sinTildes() == buscada }?.first
            ?: insertOrThrow("etiquetas", null, ContentValues().apply { put("nombre", nombre) })
    }

    private fun SQLiteDatabase.borrarEtiquetasSinNotas() =
        delete("etiquetas", "id NOT IN (SELECT etiqueta_id FROM nota_etiqueta)", null)

    // Sin REPLACE: borraría la fila anterior y, en cascada, sus relaciones.
    private fun SQLiteDatabase.guardarFila(tabla: String, id: Long, fila: ContentValues): Long {
        if (id == 0L) return insertOrThrow(tabla, null, fila)
        update(tabla, fila, "id = $id", null)
        return id
    }

    private fun <T> leer(sql: String, argumentos: List<String> = emptyList(), fila: (Cursor) -> T): List<T> =
        base.readableDatabase.rawQuery(sql, argumentos.toTypedArray()).use { c ->
            buildList { while (c.moveToNext()) add(fila(c)) }
        }

    private fun <T> escribir(cambio: (SQLiteDatabase) -> T): T {
        val db = base.writableDatabase
        db.beginTransaction()
        val resultado = try {
            cambio(db).also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
        version++
        return resultado
    }

    private companion object {
        /** Lo que se lee de cada nota para su resumen. */
        const val EXTRACTO = 300
        val separadores = Regex("[^\\p{L}\\p{N}]+")
    }
}
