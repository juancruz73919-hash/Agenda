package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate

/** Lee y guarda los mazos y las tarjetas de estudio. */
class AlmacenEstudio(private val base: BaseDatos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    fun mazos(): List<Mazo> =
        leer("SELECT id, nombre, color, materia_id FROM mazos ORDER BY nombre COLLATE NOCASE, id") {
            Mazo(
                id = it.getLong(0),
                nombre = it.getString(1),
                color = ColorEvento.valueOf(it.getString(2)),
                materiaId = if (it.isNull(3)) null else it.getLong(3),
            )
        }

    /** Crea el mazo o cambia el que ya existía. Devuelve su id. */
    fun guardar(mazo: Mazo): Long = escribir { db ->
        val fila = ContentValues().apply {
            put("nombre", mazo.nombre)
            put("color", mazo.color.name)
            put("materia_id", mazo.materiaId)
        }
        db.guardarFila("mazos", mazo.id, fila)
    }

    /** Borra también sus tarjetas, pero no las notas de las que salieron. */
    fun borrarMazo(id: Long) = escribir { it.delete("mazos", "id = $id", null) }

    /** Las de todos los mazos, en el orden en que se crearon. */
    fun fichas(): List<Ficha> =
        leer("SELECT id, mazo_id, pregunta, respuesta, nota_id, ultimo, intervalo FROM fichas ORDER BY id") {
            Ficha(
                id = it.getLong(0),
                mazoId = it.getLong(1),
                pregunta = it.getString(2),
                respuesta = it.getString(3),
                notaId = if (it.isNull(4)) null else it.getLong(4),
                ultimo = if (it.isNull(5)) null else LocalDate.ofEpochDay(it.getLong(5)),
                intervalo = it.getInt(6),
            )
        }

    /** Crea las nuevas y cambia los textos de las que ya existían, sin tocar cómo van: eso es de [anotar]. */
    fun guardar(fichas: List<Ficha>) = escribir { db ->
        fichas.forEach {
            val fila = ContentValues().apply {
                put("mazo_id", it.mazoId)
                put("pregunta", it.pregunta)
                put("respuesta", it.respuesta)
                put("nota_id", it.notaId)
            }
            db.guardarFila("fichas", it.id, fila)
        }
    }

    /** Guarda cómo quedó una tarjeta después de repasarla. */
    fun anotar(ficha: Ficha) = escribir {
        val fila = ContentValues().apply {
            put("ultimo", ficha.ultimo?.toEpochDay())
            put("intervalo", ficha.intervalo)
        }
        it.update("fichas", fila, "id = ${ficha.id}", null)
    }

    fun borrarFicha(id: Long) = escribir { it.delete("fichas", "id = $id", null) }

    // Sin REPLACE: borraría la fila anterior y, en cascada, sus tarjetas.
    private fun SQLiteDatabase.guardarFila(tabla: String, id: Long, fila: ContentValues): Long {
        if (id == 0L) return insertOrThrow(tabla, null, fila)
        update(tabla, fila, "id = $id", null)
        return id
    }

    private fun <T> leer(sql: String, fila: (Cursor) -> T): List<T> =
        base.readableDatabase.rawQuery(sql, null).use { c ->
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
}
