package com.agenda.personal.datos

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** La base de datos de la app, guardada solo en el celular. */
class BaseDatos(contexto: Context) :
    SQLiteOpenHelper(contexto.applicationContext, "agenda.db", null, 3) {

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        crearEventos(db)
        crearActividades(db)
        crearAvisos(db)
    }

    /** Cada versión solo añade lo suyo, para no perder lo que la persona ya guardó. */
    override fun onUpgrade(db: SQLiteDatabase, anterior: Int, nueva: Int) {
        if (anterior < 2) crearActividades(db)
        if (anterior < 3) crearAvisos(db)
    }

    /** Las alarmas van en su evento o actividad (sin minutos: no tiene) y los avisos, aparte. */
    private fun crearAvisos(db: SQLiteDatabase) {
        for (tabla in listOf("eventos", "actividades")) {
            db.execSQL("ALTER TABLE $tabla ADD COLUMN alarma_min INTEGER")
            db.execSQL("ALTER TABLE $tabla ADD COLUMN alarma_activa INTEGER NOT NULL DEFAULT 0")
        }
        // El UNIQUE garantiza que nada avise dos veces por lo mismo.
        db.execSQL(
            """
            CREATE TABLE avisos (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                tipo TEXT NOT NULL,
                origen INTEGER NOT NULL,
                momento TEXT NOT NULL,
                titulo TEXT NOT NULL,
                texto TEXT NOT NULL,
                leido INTEGER NOT NULL,
                UNIQUE (tipo, origen, momento)
            )
            """.trimIndent(),
        )
    }

    private fun crearEventos(db: SQLiteDatabase) {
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

    private fun crearActividades(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE actividades (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL,
                color TEXT NOT NULL,
                duracion_min INTEGER,
                creada INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        // Una fila por cada vez que cambia la regla: así un cambio no reescribe el pasado.
        db.execSQL(
            """
            CREATE TABLE reglas (
                actividad_id INTEGER NOT NULL REFERENCES actividades(id) ON DELETE CASCADE,
                desde INTEGER NOT NULL,
                dias INTEGER NOT NULL,
                minimo_seg INTEGER NOT NULL,
                gracia_dias INTEGER NOT NULL,
                PRIMARY KEY (actividad_id, desde)
            )
            """.trimIndent(),
        )
        // Lo que la persona marca a mano en un día. Rachas y totales se calculan, no se guardan.
        db.execSQL(
            """
            CREATE TABLE activity_log (
                actividad_id INTEGER NOT NULL REFERENCES actividades(id) ON DELETE CASCADE,
                dia INTEGER NOT NULL,
                marca TEXT NOT NULL,
                PRIMARY KEY (actividad_id, dia)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE timer_session (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                actividad_id INTEGER NOT NULL REFERENCES actividades(id) ON DELETE CASCADE,
                dia INTEGER NOT NULL,
                zona TEXT NOT NULL,
                start_time INTEGER NOT NULL,
                end_time INTEGER NOT NULL,
                actual_duration_seconds INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX timer_session_dia ON timer_session (actividad_id, dia)")
        // El CHECK garantiza que nunca haya dos temporizadores abiertos.
        db.execSQL(
            """
            CREATE TABLE temporizador (
                id INTEGER PRIMARY KEY NOT NULL CHECK (id = 1),
                actividad_id INTEGER NOT NULL REFERENCES actividades(id) ON DELETE CASCADE,
                dia INTEGER NOT NULL,
                zona TEXT NOT NULL,
                started_at INTEGER NOT NULL,
                acumulado_ms INTEGER NOT NULL,
                corriendo INTEGER NOT NULL,
                marca INTEGER NOT NULL,
                objetivo_ms INTEGER
            )
            """.trimIndent(),
        )
    }
}
