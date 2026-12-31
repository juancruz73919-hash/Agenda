package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate

/** Lee y guarda las misiones, los logros y sus avances anotados a mano. */
class AlmacenLogros(private val base: BaseDatos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    /** Todas, también las terminadas, porque sus semanas cumplidas siguen dando experiencia. */
    fun misiones(): List<Mision> =
        leer("SELECT id, actividad_id, medida, cantidad, desde, hasta FROM misiones ORDER BY id") {
            Mision(
                id = it.getLong(0),
                actividadId = it.getLong(1),
                medida = MedidaMision.valueOf(it.getString(2)),
                cantidad = it.getInt(3),
                desde = LocalDate.ofEpochDay(it.getLong(4)),
                hasta = it.fechaONull(5),
            )
        }

    /**
     * Crea la misión o cambia una que ya existía. El cambio vale desde [Mision.desde], el comienzo de
     * esta semana: las semanas anteriores conservan lo que pedían.
     */
    fun guardarMision(mision: Mision) = escribir { db ->
        if (mision.id != 0L) terminar(db, mision.id, mision.desde)
        val fila = ContentValues().apply {
            put("actividad_id", mision.actividadId)
            put("medida", mision.medida.name)
            put("cantidad", mision.cantidad)
            put("desde", mision.desde.toEpochDay())
        }
        db.insertOrThrow("misiones", null, fila)
    }

    /** Quita la misión desde la semana que empieza en [semana]. */
    fun terminarMision(id: Long, semana: LocalDate) = escribir { terminar(it, id, semana) }

    private fun terminar(db: SQLiteDatabase, id: Long, semana: LocalDate) {
        val dia = semana.toEpochDay()
        db.delete("misiones", "id = $id AND desde >= $dia", null)
        db.execSQL("UPDATE misiones SET hasta = $dia WHERE id = $id AND hasta IS NULL")
    }

    fun logros(): List<Logro> = leer(
        "SELECT id, nombre, color, medida, actividad_id, cantidad, unidad, desde, hasta FROM logros ORDER BY id",
    ) {
        Logro(
            id = it.getLong(0),
            nombre = it.getString(1),
            color = ColorEvento.valueOf(it.getString(2)),
            medida = MedidaLogro.valueOf(it.getString(3)),
            actividadId = if (it.isNull(4)) null else it.getLong(4),
            cantidad = it.getInt(5),
            unidad = it.getString(6),
            desde = it.fechaONull(7),
            hasta = it.fechaONull(8),
        )
    }

    fun guardarLogro(logro: Logro) = escribir { db ->
        val fila = ContentValues().apply {
            put("nombre", logro.nombre)
            put("color", logro.color.name)
            put("medida", logro.medida.name)
            put("actividad_id", logro.actividadId)
            put("cantidad", logro.cantidad)
            put("unidad", logro.unidad)
            put("desde", logro.desde?.toEpochDay())
            put("hasta", logro.hasta?.toEpochDay())
        }
        // Sin REPLACE: borraría la fila anterior y, en cascada, sus avances.
        if (logro.id == 0L) {
            db.insertOrThrow("logros", null, fila)
        } else {
            db.update("logros", fila, "id = ${logro.id}", null).toLong()
        }
    }

    fun borrarLogro(id: Long) = escribir { it.delete("logros", "id = $id", null) }

    /** Los avances de cada logro, por su id y del más antiguo al más nuevo. */
    fun avances(): Map<Long, List<Avance>> =
        leer("SELECT id, logro_id, dia, cantidad FROM avances ORDER BY dia, id") {
            Avance(it.getLong(0), it.getLong(1), LocalDate.ofEpochDay(it.getLong(2)), it.getInt(3))
        }.groupBy { it.logroId }

    fun anotar(avance: Avance) = escribir { db ->
        val fila = ContentValues().apply {
            put("logro_id", avance.logroId)
            put("dia", avance.dia.toEpochDay())
            put("cantidad", avance.cantidad)
        }
        db.insertOrThrow("avances", null, fila)
    }

    fun borrarAvance(id: Long) = escribir { it.delete("avances", "id = $id", null) }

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

internal fun Cursor.fechaONull(columna: Int): LocalDate? =
    if (isNull(columna)) null else LocalDate.ofEpochDay(getLong(columna))
