package com.agenda.personal

import android.database.sqlite.SQLiteDatabase
import com.agenda.personal.datos.MAS_PALABRAS

/** Quita lo que añadieron las versiones posteriores a [version], para probar la actualización. */
fun SQLiteDatabase.volverALaVersion(version: Int) {
    val tablas = listOf("eventos", "actividades")
    if (version < 21) {
        listOf("marcas_clase", "clases", "fechas_periodo", "faltas_permitidas").forEach { execSQL("DROP TABLE $it") }
    }
    if (version < 20) {
        listOf("traslados", "movimientos_cuenta", "cuentas_dinero").forEach { execSQL("DROP TABLE $it") }
    }
    if (version < 19) {
        execSQL("DROP TABLE fichas")
        execSQL("DROP TABLE mazos")
    }
    if (version < 18) {
        listOf("series", "entrenamiento_ejercicio", "entrenamientos", "ejercicios").forEach { execSQL("DROP TABLE $it") }
    }
    if (version < 17) {
        listOf(
            "compras", "premios", "habilidad_atributo", "habilidad_actividad", "atributos", "rangos", "habilidades",
            "personaje",
        ).forEach { execSQL("DROP TABLE $it") }
    }
    if (version < 15) {
        execSQL("DROP TABLE tarjetas")
        execSQL("DROP TABLE temas")
    }
    if (version == 15) {
        MAS_PALABRAS.forEach { (palabra, _) -> execSQL("DELETE FROM tarjetas WHERE palabra = ?", arrayOf(palabra)) }
    }
    if (version < 11) execSQL("DROP TABLE cuentas")
    if (version < 12) {
        execSQL("DROP TABLE rutina_eventos")
        execSQL("DROP TABLE rutinas")
    }
    if (version < 13) {
        listOf("movimientos_deuda", "deudas", "aportes", "metas_ahorro").forEach { execSQL("DROP TABLE $it") }
    }
    if (version < 14) {
        execSQL("DROP TABLE articulos")
        execSQL("DROP TABLE listas")
    }
    if (version < 10) {
        execSQL("DROP TABLE notas_fts")
        listOf(
            "adjuntos", "nota_relacion", "nota_proyecto", "nota_actividad", "nota_etiqueta", "etiquetas", "notas",
            "colecciones",
        ).forEach { execSQL("DROP TABLE $it") }
    }
    if (version < 7) {
        execSQL("DROP TABLE tareas")
        execSQL("DROP TABLE proyectos")
    }
    if (version < 8) {
        execSQL("DROP TABLE cobros")
        execSQL("DROP TABLE pagos_fijos")
        execSQL("DROP TABLE presupuestos")
    }
    if (version < 9) {
        execSQL("DROP TABLE evaluaciones")
        execSQL("DROP TABLE materias")
        execSQL("DROP TABLE escala_notas")
    }
    if (version < 6) {
        execSQL("DROP TABLE avances")
        execSQL("DROP TABLE logros")
        execSQL("DROP TABLE misiones")
    }
    if (version < 5) {
        execSQL("DROP TABLE registros_tiempo")
        execSQL("ALTER TABLE eventos DROP COLUMN omitido")
        tablas.forEach { execSQL("ALTER TABLE $it DROP COLUMN categoria") }
    }
    if (version < 4) {
        execSQL("DROP TABLE movimientos")
        execSQL("DROP TABLE categorias")
    }
    if (version < 3) {
        execSQL("DROP TABLE avisos")
        tablas.forEach {
            execSQL("ALTER TABLE $it DROP COLUMN alarma_min")
            execSQL("ALTER TABLE $it DROP COLUMN alarma_activa")
        }
    }
    this.version = version
}

/** Lo mismo con `bienestar.db`: la versión 2, la de la app 0.40.0. */
fun SQLiteDatabase.volverABienestar2() {
    listOf("ingredientes", "frecuentes", "alimentos").forEach { execSQL("DROP TABLE $it") }
    version = 2
}

/** Y la 1, la de la app 0.35.0. */
fun SQLiteDatabase.volverABienestar1() {
    volverABienestar2()
    execSQL("DROP TABLE pasos")
    execSQL("DROP TABLE sueno_descartado")
    // Con DROP COLUMN no se puede: el SQLite de Android 8 no lo tiene.
    execSQL("DROP INDEX sueno_externo")
    execSQL("ALTER TABLE sueno RENAME TO otra")
    execSQL(
        "CREATE TABLE sueno (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, dia INTEGER NOT NULL, zona TEXT NOT NULL, " +
            "start_time INTEGER NOT NULL, end_time INTEGER NOT NULL, calidad INTEGER, notas TEXT NOT NULL)",
    )
    execSQL("INSERT INTO sueno SELECT id, dia, zona, start_time, end_time, calidad, notas FROM otra")
    execSQL("DROP TABLE otra")
    version = 1
}
