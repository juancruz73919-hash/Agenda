package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Lee y guarda las materias, sus evaluaciones y la escala de notas. Lo que tiene fecha está en
 * [eventos]: quien cambie algo aquí debe hacerlo dentro de `avisos.cambiar`, por las alarmas.
 */
class AlmacenUniversidad(private val base: BaseDatos, private val eventos: AlmacenEventos) {
    private var cambios by mutableIntStateOf(0)

    /** Sube con cada cambio, también al mover o borrar un evento en el calendario. */
    val version: Int get() = cambios + eventos.version

    fun materias(): List<Materia> =
        leer(
            """
            SELECT id, nombre, color, creditos, periodo, cantidad
            FROM materias LEFT JOIN faltas_permitidas ON materia_id = id ORDER BY nombre COLLATE NOCASE, id
            """.trimIndent(),
        ) {
            Materia(
                id = it.getLong(0),
                nombre = it.getString(1),
                color = ColorEvento.valueOf(it.getString(2)),
                creditos = it.getInt(3),
                periodo = it.getInt(4),
                faltasPermitidas = if (it.isNull(5)) null else it.getInt(5),
            )
        }

    /** Las de todas las materias, en el orden en que se crearon. */
    fun evaluaciones(): List<Evaluacion> {
        val fechas = eventos.deEvaluaciones().associateBy { it.id }
        return leer(
            "SELECT id, materia_id, nombre, tipo, porcentaje, nota, evento_id FROM evaluaciones ORDER BY id",
        ) {
            Evaluacion(
                id = it.getLong(0),
                materiaId = it.getLong(1),
                nombre = it.getString(2),
                tipo = TipoEvaluacion.valueOf(it.getString(3)),
                porcentaje = it.getInt(4),
                nota = if (it.isNull(5)) null else it.getInt(5),
                evento = if (it.isNull(6)) null else fechas[it.getLong(6)],
            )
        }
    }

    fun escala(): Escala =
        leer("SELECT maxima, aprueba FROM escala_notas") { Escala(it.getInt(0), it.getInt(1)) }.single()

    /** Cambia la escala y pasa a la nueva las notas que ya había: 4 sobre 5 queda en 80 sobre 100. */
    fun cambiarEscala(escala: Escala) = escribir { db ->
        val anterior = escala().maxima
        db.execSQL("UPDATE evaluaciones SET nota = CAST(ROUND(nota * ${escala.maxima}.0 / $anterior) AS INTEGER)")
        db.execSQL("UPDATE escala_notas SET maxima = ${escala.maxima}, aprueba = ${escala.aprueba}")
    }

    /** Crea la materia o cambia una que ya existía, y con ella los eventos de sus evaluaciones. */
    fun guardarMateria(materia: Materia) = escribir { db ->
        val fila = ContentValues().apply {
            put("nombre", materia.nombre)
            put("color", materia.color.name)
            put("creditos", materia.creditos)
            put("periodo", materia.periodo)
        }
        // Sin REPLACE: borraría la fila anterior y, en cascada, sus evaluaciones.
        val id = if (materia.id == 0L) db.insertOrThrow("materias", null, fila) else materia.id
        db.delete("faltas_permitidas", "materia_id = $id", null)
        materia.faltasPermitidas?.let { db.execSQL("INSERT INTO faltas_permitidas VALUES ($id, $it)") }
        if (materia.id != 0L) {
            db.update("materias", fila, "id = ${materia.id}", null)
            deMateria(materia.id).forEach { evaluacion ->
                evaluacion.evento?.let { eventos.guardar(it.comoEvaluacion(evaluacion.nombre, materia)) }
            }
        }
    }

    /** Borra también sus evaluaciones y las fechas de estas en el calendario. */
    fun borrarMateria(id: Long) = escribir { db ->
        deMateria(id).forEach { evaluacion -> evaluacion.evento?.let { eventos.borrar(it.id) } }
        db.delete("materias", "id = $id", null)
    }

    /** Guarda la evaluación y crea, cambia o borra su evento, según tenga fecha o no. */
    fun guardarEvaluacion(evaluacion: Evaluacion) = escribir { db ->
        val materia = materias().first { it.id == evaluacion.materiaId }
        val anterior = eventoDe(evaluacion.id)
        val evento = evaluacion.evento
        if (evento == null && anterior != null) eventos.borrar(anterior.id)
        val eventoId = evento?.let {
            eventos.guardar(it.copy(id = anterior?.id ?: 0).comoEvaluacion(evaluacion.nombre, materia))
        }
        val fila = ContentValues().apply {
            put("materia_id", evaluacion.materiaId)
            put("nombre", evaluacion.nombre)
            put("tipo", evaluacion.tipo.name)
            put("porcentaje", evaluacion.porcentaje)
            put("nota", evaluacion.nota)
            put("evento_id", eventoId)
        }
        if (evaluacion.id == 0L) {
            db.insertOrThrow("evaluaciones", null, fila)
        } else {
            db.update("evaluaciones", fila, "id = ${evaluacion.id}", null)
        }
    }

    fun borrarEvaluacion(id: Long) = escribir { db ->
        eventoDe(id)?.let { eventos.borrar(it.id) }
        db.delete("evaluaciones", "id = $id", null)
    }

    private fun deMateria(id: Long) = evaluaciones().filter { it.materiaId == id }

    private fun eventoDe(evaluacionId: Long) = evaluaciones().find { it.id == evaluacionId }?.evento

    private fun <T> leer(sql: String, fila: (Cursor) -> T): List<T> =
        base.readableDatabase.rawQuery(sql, null).use { c ->
            buildList { while (c.moveToNext()) add(fila(c)) }
        }

    private fun escribir(cambio: (SQLiteDatabase) -> Unit) {
        val db = base.writableDatabase
        db.beginTransaction()
        try {
            cambio(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        cambios++
    }
}

/** El evento con el nombre y el color de su materia, por ejemplo "Parcial 1 · Cálculo". */
private fun Evento.comoEvaluacion(nombre: String, materia: Materia) =
    copy(titulo = "$nombre · ${materia.nombre}", color = materia.color)
