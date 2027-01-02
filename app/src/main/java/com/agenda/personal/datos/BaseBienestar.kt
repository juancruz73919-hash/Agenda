package com.agenda.personal.datos

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

internal const val BASE_BIENESTAR = "bienestar.db"
internal const val VERSION_BIENESTAR = 3

/**
 * Los datos de bienestar, en su propio archivo. Está aparte de [BaseDatos] para que la copia de
 * Android en la nube no se los lleve (`xml/copia_de_seguridad*.xml`): solo salen del celular si la
 * persona los exporta. Si cambia el nombre, hay que cambiarlo también allá.
 */
class BaseBienestar(contexto: Context, archivo: String = BASE_BIENESTAR) :
    SQLiteOpenHelper(contexto.applicationContext, archivo, null, VERSION_BIENESTAR) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
        // Lo que se borra se sobrescribe, en vez de quedar en el archivo hasta que otra cosa lo tape.
        db.rawQuery("PRAGMA secure_delete = ON", null).use { it.moveToFirst() }
    }

    override fun onCreate(db: SQLiteDatabase) {
        // El día es el del despertar, para no calcularlo en cada consulta.
        db.execSQL(
            """
            CREATE TABLE sueno (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                dia INTEGER NOT NULL,
                zona TEXT NOT NULL,
                start_time INTEGER NOT NULL,
                end_time INTEGER NOT NULL,
                calidad INTEGER CHECK (calidad BETWEEN 1 AND $CALIDAD_MAXIMA),
                notas TEXT NOT NULL,
                CHECK (end_time > start_time)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX sueno_dia ON sueno (dia)")
        db.execSQL(
            """
            CREATE TABLE agua (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                dia INTEGER NOT NULL,
                minuto INTEGER NOT NULL,
                ml INTEGER NOT NULL CHECK (ml > 0)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX agua_dia ON agua (dia)")
        db.execSQL(
            """
            CREATE TABLE comidas (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                dia INTEGER NOT NULL,
                minuto INTEGER NOT NULL,
                tipo TEXT NOT NULL,
                nombre TEXT NOT NULL,
                descripcion TEXT NOT NULL,
                notas TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX comidas_dia ON comidas (dia)")
        db.execSQL(
            """
            CREATE TABLE fotos (
                archivo TEXT PRIMARY KEY NOT NULL,
                comida_id INTEGER NOT NULL REFERENCES comidas(id) ON DELETE CASCADE,
                nombre TEXT NOT NULL,
                tipo TEXT NOT NULL,
                bytes INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX fotos_comida ON fotos (comida_id)")
        db.execSQL(
            """
            CREATE TABLE animo (
                dia INTEGER PRIMARY KEY NOT NULL,
                valor INTEGER NOT NULL CHECK (valor BETWEEN 0 AND 100),
                notas TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE mediciones (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                dia INTEGER NOT NULL,
                notas TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX mediciones_dia ON mediciones (dia)")
        db.execSQL(
            """
            CREATE TABLE valores (
                medicion_id INTEGER NOT NULL REFERENCES mediciones(id) ON DELETE CASCADE,
                medida TEXT NOT NULL,
                valor INTEGER NOT NULL CHECK (valor > 0),
                PRIMARY KEY (medicion_id, medida)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE recordatorios (
                tipo TEXT PRIMARY KEY NOT NULL,
                activo INTEGER NOT NULL,
                desde INTEGER NOT NULL,
                hasta INTEGER NOT NULL,
                cada INTEGER NOT NULL CHECK (cada > 0),
                dias INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE TABLE ajustes (clave TEXT PRIMARY KEY NOT NULL, valor TEXT NOT NULL)")
        crearPasosYSuenoAutomatico(db)
        crearNutricion(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, anterior: Int, nueva: Int) {
        if (anterior < 2) crearPasosYSuenoAutomatico(db)
        if (anterior < 3) crearNutricion(db)
    }

    /** Los valores van en centésimas y por cada 100 gramos. */
    private fun crearNutricion(db: SQLiteDatabase) {
        val valores = "kcal INTEGER NOT NULL, proteina INTEGER NOT NULL, carbohidratos INTEGER NOT NULL, grasa INTEGER NOT NULL"
        // Solo los que agrega la persona: los que trae la app están en AlimentosIncluidos.kt.
        db.execSQL("CREATE TABLE alimentos (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, nombre TEXT NOT NULL, $valores)")
        db.execSQL(
            "CREATE TABLE frecuentes (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, nombre TEXT NOT NULL, tipo TEXT NOT NULL)",
        )
        // Cada uno es de una comida o de una frecuente, y repite los valores para que no cambien después.
        db.execSQL(
            """
            CREATE TABLE ingredientes (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                comida_id INTEGER REFERENCES comidas(id) ON DELETE CASCADE,
                frecuente_id INTEGER REFERENCES frecuentes(id) ON DELETE CASCADE,
                nombre TEXT NOT NULL,
                gramos INTEGER NOT NULL CHECK (gramos > 0),
                $valores,
                CHECK ((comida_id IS NULL) <> (frecuente_id IS NULL))
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX ingredientes_comida ON ingredientes (comida_id)")
        db.execSQL("CREATE INDEX ingredientes_frecuente ON ingredientes (frecuente_id)")
    }

    private fun crearPasosYSuenoAutomatico(db: SQLiteDatabase) {
        // El tramo es la hora, contada desde 1970, en los del celular, y el día en los de Health Connect.
        db.execSQL(
            """
            CREATE TABLE pasos (
                origen TEXT NOT NULL,
                tramo INTEGER NOT NULL,
                dia INTEGER NOT NULL,
                pasos INTEGER NOT NULL CHECK (pasos >= 0),
                PRIMARY KEY (origen, tramo)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX pasos_dia ON pasos (dia)")
        db.execSQL("ALTER TABLE sueno ADD COLUMN externo TEXT")
        db.execSQL("CREATE UNIQUE INDEX sueno_externo ON sueno (externo)")
        // Lo de Health Connect que la persona borró o corrigió: no se vuelve a traer.
        db.execSQL("CREATE TABLE sueno_descartado (externo TEXT PRIMARY KEY NOT NULL)")
    }
}
