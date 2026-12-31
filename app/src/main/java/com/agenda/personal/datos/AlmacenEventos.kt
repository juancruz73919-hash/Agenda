package com.agenda.personal.datos

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

/** Guarda los eventos en una base de datos SQLite dentro del celular. */
class AlmacenEventos(contexto: Context) :
    SQLiteOpenHelper(contexto.applicationContext, "agenda.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE eventos (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                titulo TEXT NOT NULL,
                fecha INTEGER NOT NULL,
                inicio INTEGER NOT NULL,
                fin INTEGER NOT NULL,
                todo_el_dia INTEGER NOT NULL,
                color TEXT NOT NULL,
                notas TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX eventos_fecha ON eventos (fecha)")
    }

    override fun onUpgrade(db: SQLiteDatabase, anterior: Int, nueva: Int) = Unit

    /** Eventos entre [desde] y [hasta], ambos incluidos. */
    fun entre(desde: LocalDate, hasta: LocalDate): List<Evento> =
        readableDatabase.query(
            "eventos",
            arrayOf("id", "titulo", "fecha", "inicio", "fin", "todo_el_dia", "color", "notas"),
            "fecha BETWEEN ${desde.toEpochDay()} AND ${hasta.toEpochDay()}",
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
        }
        writableDatabase.replaceOrThrow("eventos", null, valores)
    }

    fun borrar(id: Long) {
        writableDatabase.delete("eventos", "id = $id", null)
    }
}
