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
        crearFinanzas(db)
    }

    /** Cada versión solo añade lo suyo, para no perder lo que la persona ya guardó. */
    override fun onUpgrade(db: SQLiteDatabase, anterior: Int, nueva: Int) {
        if (anterior < 2) crearActividades(db)
        if (anterior < 3) crearFinanzas(db)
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

    private fun crearFinanzas(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE categorias (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                tipo TEXT NOT NULL,
                nombre TEXT NOT NULL,
                fija INTEGER NOT NULL,
                UNIQUE (tipo, nombre),
                UNIQUE (id, tipo)
            )
            """.trimIndent(),
        )
        // El saldo sale siempre de sumar estas filas. La clave doble impide que un gasto quede en
        // una categoría de ingresos, y la operación única, que se guarde dos veces.
        db.execSQL(
            """
            CREATE TABLE movimientos (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                operacion TEXT NOT NULL UNIQUE,
                tipo TEXT NOT NULL,
                centavos INTEGER NOT NULL CHECK (centavos > 0),
                concepto TEXT NOT NULL,
                categoria_id INTEGER NOT NULL,
                fecha INTEGER NOT NULL,
                minuto INTEGER NOT NULL,
                notas TEXT NOT NULL,
                FOREIGN KEY (categoria_id, tipo) REFERENCES categorias(id, tipo)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX movimientos_categoria ON movimientos (categoria_id)")
        val iniciales = mapOf(
            TipoMovimiento.INGRESO to
                listOf("Salario", "Trabajos independientes", "Venta de productos", "Otros ingresos"),
            TipoMovimiento.GASTO to listOf(
                "Alimentación", "Transporte", "Entretenimiento", "Educación", "Servicios", "Compras",
                "Otros gastos",
            ),
        )
        iniciales.forEach { (tipo, nombres) ->
            nombres.forEach {
                val fija = if (it == nombres.last()) 1 else 0
                db.execSQL(
                    "INSERT INTO categorias (tipo, nombre, fija) VALUES (?, ?, ?)",
                    arrayOf<Any>(tipo.name, it, fija),
                )
            }
        }
    }
}
