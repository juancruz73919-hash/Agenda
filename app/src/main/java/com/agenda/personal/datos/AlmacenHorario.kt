package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.agenda.personal.Horario
import java.time.DayOfWeek
import java.time.LocalDate

/** Lee y guarda las clases fijas de las materias de [universidad], sus fechas y las faltas. */
class AlmacenHorario(private val base: BaseDatos, private val universidad: AlmacenUniversidad) {
    private var cambios by mutableIntStateOf(0)

    /** Sube con cada cambio, también con los de las materias: borrar una borra sus clases. */
    val version: Int get() = cambios + universidad.version

    fun horario(): Horario = Horario(clases(), universidad.materias(), marcas(), fechas())

    private fun clases(): List<Clase> =
        leer("SELECT id, materia_id, dia, inicio, fin, salon FROM clases ORDER BY dia, inicio, id") {
            Clase(it.getLong(0), it.getLong(1), DayOfWeek.of(it.getInt(2)), it.getInt(3), it.getInt(4), it.getString(5))
        }

    private fun marcas(): List<MarcaDeClase> =
        leer("SELECT id, materia_id, clase_id, fecha, marca FROM marcas_clase ORDER BY fecha, id") {
            MarcaDeClase(
                id = it.getLong(0),
                materiaId = it.getLong(1),
                claseId = if (it.isNull(2)) null else it.getLong(2),
                fecha = LocalDate.ofEpochDay(it.getLong(3)),
                marca = MarcaClase.valueOf(it.getString(4)),
            )
        }

    private fun fechas(): Map<Int, FechasPeriodo> =
        leer("SELECT periodo, desde, hasta FROM fechas_periodo") {
            it.getInt(0) to FechasPeriodo(LocalDate.ofEpochDay(it.getLong(1)), LocalDate.ofEpochDay(it.getLong(2)))
        }.toMap()

    fun guardarFechas(periodo: Int, fechas: FechasPeriodo) {
        base.writableDatabase.execSQL(
            "INSERT OR REPLACE INTO fechas_periodo (periodo, desde, hasta) VALUES (?, ?, ?)",
            arrayOf<Any>(periodo, fechas.desde.toEpochDay(), fechas.hasta.toEpochDay()),
        )
        cambios++
    }

    /** Crea las nuevas y cambia las que ya existían: todas o ninguna. */
    fun guardar(clases: List<Clase>) {
        val db = base.writableDatabase
        db.beginTransaction()
        try {
            clases.forEach { clase ->
                val fila = ContentValues().apply {
                    put("materia_id", clase.materiaId)
                    put("dia", clase.dia.value)
                    put("inicio", clase.inicio)
                    put("fin", clase.fin)
                    put("salon", clase.salon)
                }
                // Sin REPLACE: borraría la fila anterior y soltaría sus faltas.
                if (clase.id == 0L) db.insertOrThrow("clases", null, fila) else db.update("clases", fila, "id = ${clase.id}", null)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        cambios++
    }

    /** Las faltas a esa clase se conservan en su materia. */
    fun borrar(claseId: Long) {
        val db = base.writableDatabase
        db.beginTransaction()
        try {
            db.delete("marcas_clase", "clase_id = $claseId AND marca = '${MarcaClase.NO_HUBO}'", null)
            db.delete("clases", "id = $claseId", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        cambios++
    }

    /** Anota qué pasó con la clase de ese día. Con null se quita la marca: sí se fue. */
    fun marcar(clase: Clase, fecha: LocalDate, marca: MarcaClase?) {
        val db = base.writableDatabase
        if (marca == null) {
            db.delete("marcas_clase", "clase_id = ${clase.id} AND fecha = ${fecha.toEpochDay()}", null)
        } else {
            db.execSQL(
                "INSERT OR REPLACE INTO marcas_clase (materia_id, clase_id, fecha, marca) VALUES (?, ?, ?, ?)",
                arrayOf<Any>(clase.materiaId, clase.id, fecha.toEpochDay(), marca.name),
            )
        }
        cambios++
    }

    /** Quita una falta a una clase que ya no está en el horario. */
    fun borrarMarca(id: Long) {
        base.writableDatabase.delete("marcas_clase", "id = $id", null)
        cambios++
    }

    private fun <T> leer(sql: String, fila: (Cursor) -> T): List<T> =
        base.readableDatabase.rawQuery(sql, null).use { c ->
            buildList { while (c.moveToNext()) add(fila(c)) }
        }
}
