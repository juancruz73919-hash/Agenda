package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate

/** Lee y guarda los proyectos con sus tareas y subtareas. */
class AlmacenProyectos(private val base: BaseDatos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    fun proyectos(): List<Proyecto> =
        leer("SELECT id, nombre, color, notas, limite FROM proyectos ORDER BY id") {
            Proyecto(
                id = it.getLong(0),
                nombre = it.getString(1),
                color = ColorEvento.valueOf(it.getString(2)),
                notas = it.getString(3),
                limite = it.fechaONull(4),
            )
        }

    /** Crea el proyecto o cambia el que ya existía. Devuelve su id. */
    fun guardar(proyecto: Proyecto): Long = escribir { db ->
        val fila = ContentValues().apply {
            put("nombre", proyecto.nombre)
            put("color", proyecto.color.name)
            put("notas", proyecto.notas)
            put("limite", proyecto.limite?.toEpochDay())
        }
        db.guardarFila("proyectos", proyecto.id, fila)
    }

    /** Borra el proyecto con todas sus tareas. */
    fun borrar(id: Long) = escribir { it.delete("proyectos", "id = $id", null) }

    /** Las tareas y subtareas de todos los proyectos, en el orden en que se crearon. */
    fun tareas(): List<Tarea> =
        leer("SELECT id, proyecto_id, padre_id, nombre, limite, hecha FROM tareas ORDER BY id") {
            Tarea(
                id = it.getLong(0),
                proyectoId = it.getLong(1),
                padreId = if (it.isNull(2)) null else it.getLong(2),
                nombre = it.getString(3),
                limite = it.fechaONull(4),
                hecha = it.fechaONull(5),
            )
        }

    fun guardarTarea(tarea: Tarea): Long = escribir { db ->
        val fila = ContentValues().apply {
            put("proyecto_id", tarea.proyectoId)
            put("padre_id", tarea.padreId)
            put("nombre", tarea.nombre)
            put("limite", tarea.limite?.toEpochDay())
            put("hecha", tarea.hecha?.toEpochDay())
        }
        db.guardarFila("tareas", tarea.id, fila)
    }

    /** Marca [ids] como hechas ese día, o como pendientes con null. Las ya hechas conservan su día. */
    fun marcar(ids: List<Long>, dia: LocalDate?) = escribir { db ->
        val fila = ContentValues().apply { put("hecha", dia?.toEpochDay()) }
        val lista = ids.joinToString()
        db.update("tareas", fila, "id IN ($lista)" + if (dia == null) "" else " AND hecha IS NULL", null)
    }

    /** Borra la tarea y, si tiene, sus subtareas. */
    fun borrarTarea(id: Long) = escribir { it.delete("tareas", "id = $id", null) }

    // Sin REPLACE: borraría la fila anterior y, en cascada, sus tareas.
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
