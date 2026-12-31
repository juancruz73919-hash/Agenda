package com.agenda.personal.datos

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate

/**
 * Lee y guarda las rutinas, y las copia al calendario. Insertar o quitar cambia los [eventos], así
 * que debe hacerse dentro de `avisos.cambiar`, por las alarmas.
 */
class AlmacenRutinas(private val base: BaseDatos, private val eventos: AlmacenEventos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    fun todas(): List<Rutina> {
        val db = base.readableDatabase
        val porRutina = db.rawQuery(
            """
            SELECT rutina_id, id, titulo, inicio, fin, todo_el_dia, color, notas, alarma_min, alarma_activa, categoria
            FROM rutina_eventos ORDER BY todo_el_dia DESC, inicio, fin, id
            """.trimIndent(),
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val evento = Evento(
                        id = c.getLong(1),
                        titulo = c.getString(2),
                        fecha = SIN_FECHA,
                        inicio = c.getInt(3),
                        fin = c.getInt(4),
                        todoElDia = c.getInt(5) != 0,
                        color = ColorEvento.valueOf(c.getString(6)),
                        notas = c.getString(7),
                        alarma = c.alarma(8),
                        categoria = c.categoria(10),
                    )
                    add(c.getLong(0) to evento)
                }
            }
        }.groupBy({ it.first }, { it.second })
        return db.rawQuery("SELECT id, nombre FROM rutinas ORDER BY nombre COLLATE NOCASE, id", null).use { c ->
            buildList {
                while (c.moveToNext()) add(Rutina(c.getLong(0), c.getString(1), porRutina[c.getLong(0)].orEmpty()))
            }
        }
    }

    /** Crea la rutina o cambia la que ya existía. Los días donde ya se insertó quedan igual. */
    fun guardar(rutina: Rutina) {
        enTransaccion { db ->
            val fila = ContentValues().apply { put("nombre", rutina.nombre) }
            val id = if (rutina.id == 0L) {
                db.insertOrThrow("rutinas", null, fila)
            } else {
                db.update("rutinas", fila, "id = ${rutina.id}", null)
                rutina.id
            }
            // Nada apunta a estas filas, así que es más simple volver a escribirlas todas.
            db.delete("rutina_eventos", "rutina_id = $id", null)
            rutina.eventos.forEach {
                val valores = ContentValues().apply {
                    put("rutina_id", id)
                    put("titulo", it.titulo)
                    put("inicio", it.inicio)
                    put("fin", it.fin)
                    put("todo_el_dia", if (it.todoElDia) 1 else 0)
                    put("color", it.color.name)
                    put("notas", it.notas)
                    put(it.alarma)
                    put("categoria", it.categoria?.name)
                }
                db.insertOrThrow("rutina_eventos", null, valores)
            }
        }
        version++
    }

    fun borrar(id: Long) {
        base.writableDatabase.delete("rutinas", "id = $id", null)
        version++
    }

    /** Copia la rutina a ese día, entera o nada. Devuelve los ids de los eventos creados. */
    fun insertar(rutina: Rutina, dia: LocalDate): List<Long> =
        enTransaccion { rutina.eventos.map { eventos.guardar(it.copy(id = 0, fecha = dia)) } }

    /** Deshace una inserción. */
    fun quitar(ids: List<Long>) = enTransaccion { ids.forEach(eventos::borrar) }

    private fun <T> enTransaccion(cambio: (SQLiteDatabase) -> T): T {
        val db = base.writableDatabase
        db.beginTransaction()
        return try {
            cambio(db).also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
    }
}
