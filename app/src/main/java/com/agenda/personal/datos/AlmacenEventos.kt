package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import java.time.LocalDate

/** Lee y guarda los eventos con hora fija. */
class AlmacenEventos(private val base: BaseDatos) {
    /** Eventos entre [desde] y [hasta], ambos incluidos. */
    fun entre(desde: LocalDate, hasta: LocalDate): List<Evento> =
        leer("fecha BETWEEN ${desde.toEpochDay()} AND ${hasta.toEpochDay()}")

    /** Eventos de [desde] en adelante que tienen alarma, encendida o no. */
    fun conAlarma(desde: LocalDate): List<Evento> =
        leer("fecha >= ${desde.toEpochDay()} AND alarma_min IS NOT NULL")

    private fun leer(condicion: String): List<Evento> =
        base.readableDatabase.query(
            "eventos",
            arrayOf(
                "id", "titulo", "fecha", "inicio", "fin", "todo_el_dia", "color", "notas",
                "alarma_min", "alarma_activa",
            ),
            condicion,
            null, null, null, "fecha, inicio, id",
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Evento(
                            id = c.getLong(0),
                            titulo = c.getString(1),
                            fecha = LocalDate.ofEpochDay(c.getLong(2)),
                            inicio = c.getInt(3),
                            fin = c.getInt(4),
                            todoElDia = c.getInt(5) != 0,
                            color = ColorEvento.valueOf(c.getString(6)),
                            notas = c.getString(7),
                            alarma = c.alarma(8),
                        ),
                    )
                }
            }
        }

    /** Crea el evento si es nuevo o reemplaza el que ya existía. */
    fun guardar(evento: Evento) {
        val valores = ContentValues().apply {
            if (evento.id != 0L) put("id", evento.id)
            put("titulo", evento.titulo)
            put("fecha", evento.fecha.toEpochDay())
            put("inicio", evento.inicio)
            put("fin", evento.fin)
            put("todo_el_dia", if (evento.todoElDia) 1 else 0)
            put("color", evento.color.name)
            put("notas", evento.notas)
            put(evento.alarma)
        }
        base.writableDatabase.replaceOrThrow("eventos", null, valores)
    }

    fun borrar(id: Long) {
        base.writableDatabase.delete("eventos", "id = $id", null)
    }
}

/** Lee la alarma de dos columnas seguidas: los minutos y si está activa. */
internal fun Cursor.alarma(columna: Int): Alarma? =
    if (isNull(columna)) null else Alarma(getInt(columna), getInt(columna + 1) != 0)

internal fun ContentValues.put(alarma: Alarma?) {
    put("alarma_min", alarma?.minutos)
    put("alarma_activa", if (alarma?.activa == true) 1 else 0)
}
