package com.agenda.personal.datos

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

internal const val BASE_AGENDA = "agenda.db"
internal const val VERSION_AGENDA = 21

/** La base de datos de la app, guardada solo en el celular. En [archivo] puede ir la ruta de una copia. */
class BaseDatos(contexto: Context, archivo: String = BASE_AGENDA) :
    SQLiteOpenHelper(contexto.applicationContext, archivo, null, VERSION_AGENDA) {

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        crearEventos(db)
        crearActividades(db)
        crearAvisos(db)
        crearFinanzas(db)
        crearLineaDeTiempo(db)
        crearLogros(db)
        crearConocimiento(db)
        crearIdiomas(db)
        agregarPalabras(db, MAS_PALABRAS)
        crearRpg(db)
    }

    /** Cada versión solo añade lo suyo, para no perder lo que la persona ya guardó. */
    override fun onUpgrade(db: SQLiteDatabase, anterior: Int, nueva: Int) {
        if (anterior < 2) crearActividades(db)
        if (anterior < 3) crearAvisos(db)
        if (anterior < 4) crearFinanzas(db)
        if (anterior < 5) crearLineaDeTiempo(db)
        if (anterior < 6) crearLogros(db)
        if (anterior < 10) crearConocimiento(db)
        if (anterior < 15) crearIdiomas(db)
        if (anterior < 16) agregarPalabras(db, MAS_PALABRAS)
        if (anterior < 17) crearRpg(db)
    }

    /**
     * Lo que se añadió a la vez en ramas distintas se crea al abrir, si falta. Así aparece aunque el
     * celular ya tenga una versión de prueba con un número más alto pero sin estas tablas.
     */
    override fun onOpen(db: SQLiteDatabase) {
        if (db.isReadOnly) return
        crearProyectos(db)
        crearPresupuestos(db)
        crearUniversidad(db)
        crearCuentas(db)
        crearRutinas(db)
        crearAhorroYDeudas(db)
        crearListas(db)
        crearEntrenamientos(db)
        crearEstudio(db)
        crearCuentasDinero(db)
        crearHorario(db)
    }

    /**
     * Los ejercicios y los entrenamientos, con sus series. Los récords se calculan. Los ejercicios iniciales
     * entran una sola vez, así que se pueden borrar.
     */
    private fun crearEntrenamientos(db: SQLiteDatabase) {
        val existe = "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'ejercicios'"
        if (db.rawQuery(existe, null).use { it.moveToFirst() }) return
        // Todo o nada: si se corta a la mitad, se vuelve a intentar al abrir.
        db.beginTransaction()
        try {
            db.execSQL(
                """
                CREATE TABLE ejercicios (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    nombre TEXT NOT NULL,
                    musculo TEXT NOT NULL,
                    tipo TEXT NOT NULL,
                    unidad TEXT NOT NULL
                )
                """.trimIndent(),
            )
            // Borrar la actividad o la sesión no borra lo que se entrenó.
            db.execSQL(
                """
                CREATE TABLE entrenamientos (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    nombre TEXT NOT NULL,
                    actividad_id INTEGER REFERENCES actividades(id) ON DELETE SET NULL,
                    dia INTEGER NOT NULL,
                    zona TEXT NOT NULL,
                    inicio INTEGER NOT NULL,
                    segundos INTEGER CHECK (segundos > 0),
                    notas TEXT NOT NULL,
                    sesion_id INTEGER UNIQUE REFERENCES timer_session(id) ON DELETE SET NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE entrenamiento_ejercicio (
                    entrenamiento_id INTEGER NOT NULL REFERENCES entrenamientos(id) ON DELETE CASCADE,
                    ejercicio_id INTEGER NOT NULL REFERENCES ejercicios(id) ON DELETE CASCADE,
                    orden INTEGER NOT NULL,
                    PRIMARY KEY (entrenamiento_id, ejercicio_id)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX entrenamiento_ejercicio_otra ON entrenamiento_ejercicio (ejercicio_id)")
            db.execSQL(
                """
                CREATE TABLE series (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    entrenamiento_id INTEGER NOT NULL,
                    ejercicio_id INTEGER NOT NULL,
                    gramos INTEGER NOT NULL CHECK (gramos >= 0),
                    cantidad INTEGER NOT NULL CHECK (cantidad > 0),
                    FOREIGN KEY (entrenamiento_id, ejercicio_id)
                        REFERENCES entrenamiento_ejercicio(entrenamiento_id, ejercicio_id) ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX series_ejercicio ON series (entrenamiento_id, ejercicio_id)")
            EJERCICIOS_INICIALES.forEach { db.insertOrThrow("ejercicios", null, filaDe(it)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * El personaje, sus habilidades y la tienda. Los niveles, las monedas ganadas y la vida se calculan.
     * Los atributos iniciales entran una sola vez, así que se pueden borrar.
     */
    private fun crearRpg(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE personaje (
                id INTEGER PRIMARY KEY NOT NULL CHECK (id = 1),
                nombre TEXT NOT NULL,
                avatar TEXT NOT NULL,
                sonido INTEGER NOT NULL,
                vida_desde INTEGER,
                dano INTEGER NOT NULL CHECK (dano > 0)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE habilidades (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL,
                icono TEXT NOT NULL,
                color TEXT NOT NULL,
                costo INTEGER NOT NULL CHECK (costo > 0),
                aumento INTEGER NOT NULL CHECK (aumento >= 0)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE rangos (
                habilidad_id INTEGER NOT NULL REFERENCES habilidades(id) ON DELETE CASCADE,
                nivel INTEGER NOT NULL CHECK (nivel > 0),
                nombre TEXT NOT NULL,
                PRIMARY KEY (habilidad_id, nivel)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE TABLE atributos (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, nombre TEXT NOT NULL, icono TEXT NOT NULL)",
        )
        // Borrar un lado borra solo la relación.
        for ((tabla, columna, otra) in listOf(
            Triple("habilidad_actividad", "actividad_id", "actividades"),
            Triple("habilidad_atributo", "atributo_id", "atributos"),
        )) {
            db.execSQL(
                """
                CREATE TABLE $tabla (
                    habilidad_id INTEGER NOT NULL REFERENCES habilidades(id) ON DELETE CASCADE,
                    $columna INTEGER NOT NULL REFERENCES $otra(id) ON DELETE CASCADE,
                    PRIMARY KEY (habilidad_id, $columna)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX ${tabla}_otra ON $tabla ($columna)")
        }
        db.execSQL(
            """
            CREATE TABLE premios (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL,
                icono TEXT NOT NULL,
                precio INTEGER NOT NULL CHECK (precio > 0)
            )
            """.trimIndent(),
        )
        // Copia el nombre y el precio del premio: cambiarlo o borrarlo no reescribe lo ya canjeado.
        db.execSQL(
            """
            CREATE TABLE compras (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL,
                icono TEXT NOT NULL,
                precio INTEGER NOT NULL CHECK (precio > 0),
                dia INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        listOf("Fuerza" to "💪", "Inteligencia" to "🧠", "Disciplina" to "🛡️").forEach { (nombre, icono) ->
            db.execSQL("INSERT INTO atributos (nombre, icono) VALUES (?, ?)", arrayOf(nombre, icono))
        }
    }

    /** Las tarjetas y los temas de cada idioma. Las palabras iniciales entran una sola vez, así que se pueden borrar. */
    private fun crearIdiomas(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE tarjetas (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                idioma TEXT NOT NULL,
                palabra TEXT NOT NULL COLLATE NOCASE,
                significado TEXT NOT NULL,
                aciertos INTEGER NOT NULL DEFAULT 0,
                fallos INTEGER NOT NULL DEFAULT 0,
                UNIQUE (idioma, palabra)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE temas (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                idioma TEXT NOT NULL,
                titulo TEXT NOT NULL,
                descripcion TEXT NOT NULL,
                reglas TEXT NOT NULL,
                ejemplo1 TEXT NOT NULL,
                ejemplo2 TEXT NOT NULL
            )
            """.trimIndent(),
        )
        agregarPalabras(db, PALABRAS_INICIALES)
    }

    /** Si la persona ya tenía una tarjeta con esa palabra, se queda la suya. */
    private fun agregarPalabras(db: SQLiteDatabase, palabras: List<Pair<String, String>>) {
        palabras.forEach { (palabra, significado) ->
            db.execSQL(
                "INSERT OR IGNORE INTO tarjetas (idioma, palabra, significado) VALUES (?, ?, ?)",
                arrayOf(Idioma.INGLES.name, palabra, significado),
            )
        }
    }

    /** Las rutinas y sus eventos, que no tienen fecha: al insertarlas se copian a la tabla eventos. */
    private fun crearRutinas(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS rutinas (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS rutina_eventos (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                rutina_id INTEGER NOT NULL REFERENCES rutinas(id) ON DELETE CASCADE,
                titulo TEXT NOT NULL,
                inicio INTEGER NOT NULL,
                fin INTEGER NOT NULL,
                todo_el_dia INTEGER NOT NULL,
                color TEXT NOT NULL,
                notas TEXT NOT NULL,
                alarma_min INTEGER,
                alarma_activa INTEGER NOT NULL,
                categoria TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS rutina_eventos_rutina ON rutina_eventos (rutina_id)")
    }

    /** Las cuentas regresivas. Lo que falta se calcula, no se guarda. */
    private fun crearCuentas(db: SQLiteDatabase) {
        // La de un evento no repite sus datos: se leen de él, y al borrarlo se va con él.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS cuentas (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                evento_id INTEGER UNIQUE REFERENCES eventos(id) ON DELETE CASCADE,
                titulo TEXT,
                fecha INTEGER,
                minuto INTEGER,
                color TEXT,
                tipo TEXT NOT NULL,
                anual INTEGER NOT NULL DEFAULT 0,
                destacada INTEGER NOT NULL DEFAULT 0,
                desde INTEGER NOT NULL,
                avisar INTEGER NOT NULL,
                dias_aviso TEXT NOT NULL,
                minuto_aviso INTEGER NOT NULL,
                CHECK (evento_id IS NOT NULL OR (titulo IS NOT NULL AND fecha IS NOT NULL AND color IS NOT NULL))
            )
            """.trimIndent(),
        )
    }

    /**
     * Las metas de ahorro y las deudas. Lo apartado y lo que falta por pagar se calculan: lo primero, de
     * los aportes, y lo segundo, de los movimientos de la deuda.
     */
    private fun crearAhorroYDeudas(db: SQLiteDatabase) {
        // Borrar del historial la compra de una meta la deja otra vez sin comprar.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS metas_ahorro (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL,
                centavos INTEGER NOT NULL CHECK (centavos > 0),
                fecha INTEGER,
                movimiento_id INTEGER UNIQUE REFERENCES movimientos(id) ON DELETE SET NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS aportes (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                operacion TEXT NOT NULL UNIQUE,
                meta_id INTEGER NOT NULL REFERENCES metas_ahorro(id) ON DELETE CASCADE,
                centavos INTEGER NOT NULL CHECK (centavos <> 0),
                fecha INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS aportes_meta ON aportes (meta_id)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS deudas (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                sentido TEXT NOT NULL,
                persona TEXT NOT NULL,
                concepto TEXT NOT NULL,
                centavos INTEGER NOT NULL CHECK (centavos > 0),
                fecha INTEGER NOT NULL,
                vence INTEGER,
                dias_antes INTEGER NOT NULL,
                alarma_min INTEGER,
                alarma_activa INTEGER NOT NULL,
                cerrada INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        // El préstamo y sus abonos son movimientos, para que el saldo siga saliendo solo del historial.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS movimientos_deuda (
                movimiento_id INTEGER PRIMARY KEY NOT NULL REFERENCES movimientos(id) ON DELETE CASCADE,
                deuda_id INTEGER NOT NULL REFERENCES deudas(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS movimientos_deuda_deuda ON movimientos_deuda (deuda_id)")
    }

    /**
     * Las cuentas donde está el dinero, si la persona lo separa. Van aparte de los movimientos: borrar una
     * cuenta los deja sin cuenta y el saldo total no cambia.
     */
    private fun crearCuentasDinero(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS cuentas_dinero (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS movimientos_cuenta (
                movimiento_id INTEGER PRIMARY KEY NOT NULL REFERENCES movimientos(id) ON DELETE CASCADE,
                cuenta_id INTEGER NOT NULL REFERENCES cuentas_dinero(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS movimientos_cuenta_cuenta ON movimientos_cuenta (cuenta_id)")
        // Sin cuenta es null, que aquí también se compara.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS traslados (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                operacion TEXT NOT NULL UNIQUE,
                desde_id INTEGER REFERENCES cuentas_dinero(id) ON DELETE SET NULL,
                hacia_id INTEGER REFERENCES cuentas_dinero(id) ON DELETE SET NULL,
                centavos INTEGER NOT NULL CHECK (centavos > 0),
                fecha INTEGER NOT NULL,
                CHECK (desde_id IS NOT hacia_id)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS traslados_desde ON traslados (desde_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS traslados_hacia ON traslados (hacia_id)")
    }

    /** Los límites por categoría y los pagos fijos. Lo gastado se calcula del historial. */
    private fun crearPresupuestos(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS presupuestos (
                categoria_id INTEGER PRIMARY KEY NOT NULL REFERENCES categorias(id) ON DELETE CASCADE,
                centavos INTEGER NOT NULL CHECK (centavos > 0)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS pagos_fijos (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL,
                centavos INTEGER NOT NULL CHECK (centavos > 0),
                categoria_id INTEGER NOT NULL REFERENCES categorias(id),
                frecuencia TEXT NOT NULL,
                desde INTEGER NOT NULL,
                dias_antes INTEGER NOT NULL,
                alarma_min INTEGER,
                alarma_activa INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        // Los cobros resueltos: con movimiento, pagados; sin él, omitidos. Borrar el movimiento borra
        // su fila, así que el cobro vuelve a quedar pendiente.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS cobros (
                pago_id INTEGER NOT NULL REFERENCES pagos_fijos(id) ON DELETE CASCADE,
                fecha INTEGER NOT NULL,
                movimiento_id INTEGER UNIQUE REFERENCES movimientos(id) ON DELETE CASCADE,
                PRIMARY KEY (pago_id, fecha)
            )
            """.trimIndent(),
        )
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

    /** Las categorías del tiempo y lo que se hizo sin temporizador: los eventos y lo no planeado. */
    private fun crearLineaDeTiempo(db: SQLiteDatabase) {
        for (tabla in listOf("eventos", "actividades")) {
            db.execSQL("ALTER TABLE $tabla ADD COLUMN categoria TEXT")
        }
        db.execSQL("ALTER TABLE eventos ADD COLUMN omitido INTEGER NOT NULL DEFAULT 0")
        // Borrar un evento no borra lo que ya se hizo. El UNIQUE impide registrarlo dos veces.
        db.execSQL(
            """
            CREATE TABLE registros_tiempo (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                evento_id INTEGER UNIQUE REFERENCES eventos(id) ON DELETE SET NULL,
                nombre TEXT NOT NULL,
                categoria TEXT,
                color TEXT NOT NULL,
                notas TEXT NOT NULL,
                dia INTEGER NOT NULL,
                zona TEXT NOT NULL,
                start_time INTEGER NOT NULL,
                end_time INTEGER NOT NULL,
                CHECK (end_time > start_time)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX registros_tiempo_dia ON registros_tiempo (dia)")
    }

    /** Las metas de la persona. La experiencia, los niveles y lo conseguido se calculan, no se guardan. */
    private fun crearLogros(db: SQLiteDatabase) {
        // Cambiar una misión cierra su fila y abre otra: así un cambio no reescribe el pasado.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS misiones (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                actividad_id INTEGER NOT NULL REFERENCES actividades(id) ON DELETE CASCADE,
                medida TEXT NOT NULL,
                cantidad INTEGER NOT NULL CHECK (cantidad > 0),
                desde INTEGER NOT NULL,
                hasta INTEGER
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS logros (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL,
                color TEXT NOT NULL,
                medida TEXT NOT NULL,
                actividad_id INTEGER REFERENCES actividades(id) ON DELETE CASCADE,
                cantidad INTEGER NOT NULL CHECK (cantidad > 0),
                unidad TEXT NOT NULL,
                desde INTEGER,
                hasta INTEGER
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS avances (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                logro_id INTEGER NOT NULL REFERENCES logros(id) ON DELETE CASCADE,
                dia INTEGER NOT NULL,
                cantidad INTEGER NOT NULL CHECK (cantidad > 0)
            )
            """.trimIndent(),
        )
    }

    /** Los proyectos y sus pasos. El avance se calcula, no se guarda. */
    private fun crearProyectos(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS proyectos (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL,
                color TEXT NOT NULL,
                notas TEXT NOT NULL,
                limite INTEGER
            )
            """.trimIndent(),
        )
        // La clave doble impide que una subtarea quede en un proyecto distinto al de su tarea.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS tareas (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                proyecto_id INTEGER NOT NULL REFERENCES proyectos(id) ON DELETE CASCADE,
                padre_id INTEGER,
                nombre TEXT NOT NULL,
                limite INTEGER,
                hecha INTEGER,
                UNIQUE (id, proyecto_id),
                FOREIGN KEY (padre_id, proyecto_id) REFERENCES tareas(id, proyecto_id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS tareas_proyecto ON tareas (proyecto_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS tareas_padre ON tareas (padre_id)")
    }

    /** Las materias y lo que se califica en ellas. Los promedios se calculan, no se guardan. */
    private fun crearUniversidad(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS materias (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL,
                color TEXT NOT NULL,
                creditos INTEGER NOT NULL CHECK (creditos >= 0),
                periodo INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        // La fecha está solo en el evento. Borrarlo en el calendario deja la evaluación sin fecha.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS evaluaciones (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                materia_id INTEGER NOT NULL REFERENCES materias(id) ON DELETE CASCADE,
                nombre TEXT NOT NULL,
                tipo TEXT NOT NULL,
                porcentaje INTEGER NOT NULL CHECK (porcentaje BETWEEN 0 AND 10000),
                nota INTEGER CHECK (nota >= 0),
                evento_id INTEGER UNIQUE REFERENCES eventos(id) ON DELETE SET NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS evaluaciones_materia ON evaluaciones (materia_id)")
        // Una sola fila. Va aquí y no en los ajustes porque al cambiarla se convierten las notas.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS escala_notas (
                id INTEGER PRIMARY KEY NOT NULL CHECK (id = 1),
                maxima INTEGER NOT NULL,
                aprueba INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("INSERT OR IGNORE INTO escala_notas VALUES (1, 500, 300)")
    }

    /**
     * Las clases fijas de cada materia. No se guarda una fila por fecha: se calculan, y aquí solo queda lo que
     * se salió de lo normal, que es faltar o que no hubiera clase.
     */
    private fun crearHorario(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS clases (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                materia_id INTEGER NOT NULL REFERENCES materias(id) ON DELETE CASCADE,
                dia INTEGER NOT NULL CHECK (dia BETWEEN 1 AND 7),
                inicio INTEGER NOT NULL,
                fin INTEGER NOT NULL,
                salon TEXT NOT NULL,
                CHECK (fin > inicio)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS clases_materia ON clases (materia_id)")
        // Quitar una clase del horario no borra las faltas que ya se tenían en la materia.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS marcas_clase (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                materia_id INTEGER NOT NULL REFERENCES materias(id) ON DELETE CASCADE,
                clase_id INTEGER REFERENCES clases(id) ON DELETE SET NULL,
                fecha INTEGER NOT NULL,
                marca TEXT NOT NULL,
                UNIQUE (clase_id, fecha)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS marcas_clase_materia ON marcas_clase (materia_id)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS fechas_periodo (
                periodo INTEGER PRIMARY KEY NOT NULL,
                desde INTEGER NOT NULL,
                hasta INTEGER NOT NULL,
                CHECK (hasta >= desde)
            )
            """.trimIndent(),
        )
        // Sin fila, la materia no tiene límite.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS faltas_permitidas (
                materia_id INTEGER PRIMARY KEY NOT NULL REFERENCES materias(id) ON DELETE CASCADE,
                cantidad INTEGER NOT NULL CHECK (cantidad >= 0)
            )
            """.trimIndent(),
        )
    }

    /** Las listas rápidas, como la del mercado, y lo que tiene cada una. */
    private fun crearListas(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS listas (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL,
                color TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS articulos (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                lista_id INTEGER NOT NULL REFERENCES listas(id) ON DELETE CASCADE,
                nombre TEXT NOT NULL,
                marcado INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS articulos_lista ON articulos (lista_id)")
    }

    /** Los mazos y sus tarjetas de estudio. Cuáles tocan hoy se calcula, para que mover un parcial las cambie. */
    private fun crearEstudio(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS mazos (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL,
                color TEXT NOT NULL,
                materia_id INTEGER REFERENCES materias(id) ON DELETE SET NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS mazos_materia ON mazos (materia_id)")
        // Borrar la nota no borra lo que ya se estudia.
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS fichas (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                mazo_id INTEGER NOT NULL REFERENCES mazos(id) ON DELETE CASCADE,
                pregunta TEXT NOT NULL,
                respuesta TEXT NOT NULL,
                nota_id INTEGER REFERENCES notas(id) ON DELETE SET NULL,
                ultimo INTEGER,
                intervalo INTEGER NOT NULL DEFAULT 0 CHECK (intervalo >= 0)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS fichas_mazo ON fichas (mazo_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS fichas_nota ON fichas (nota_id)")
    }

    /** Las notas y todo lo que las organiza. Los archivos adjuntos están aparte, en su carpeta. */
    private fun crearConocimiento(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE colecciones (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                nombre TEXT NOT NULL,
                color TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE notas (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                titulo TEXT NOT NULL,
                cuerpo TEXT NOT NULL,
                coleccion_id INTEGER REFERENCES colecciones(id) ON DELETE SET NULL,
                favorita INTEGER NOT NULL DEFAULT 0,
                creada INTEGER NOT NULL,
                editada INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX notas_coleccion ON notas (coleccion_id)")
        db.execSQL("CREATE TABLE etiquetas (id INTEGER PRIMARY KEY NOT NULL, nombre TEXT NOT NULL UNIQUE)")
        // Con qué se relaciona una nota. Borrar un lado borra solo la relación.
        for ((tabla, columna, otra) in listOf(
            Triple("nota_etiqueta", "etiqueta_id", "etiquetas"),
            Triple("nota_actividad", "actividad_id", "actividades"),
            Triple("nota_proyecto", "proyecto_id", "proyectos"),
        )) {
            db.execSQL(
                """
                CREATE TABLE $tabla (
                    nota_id INTEGER NOT NULL REFERENCES notas(id) ON DELETE CASCADE,
                    $columna INTEGER NOT NULL REFERENCES $otra(id) ON DELETE CASCADE,
                    PRIMARY KEY (nota_id, $columna)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX ${tabla}_otra ON $tabla ($columna)")
        }
        // El CHECK garantiza que un par de notas se guarde una sola vez.
        db.execSQL(
            """
            CREATE TABLE nota_relacion (
                menor INTEGER NOT NULL REFERENCES notas(id) ON DELETE CASCADE,
                mayor INTEGER NOT NULL REFERENCES notas(id) ON DELETE CASCADE,
                PRIMARY KEY (menor, mayor),
                CHECK (menor < mayor)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX nota_relacion_mayor ON nota_relacion (mayor)")
        db.execSQL(
            """
            CREATE TABLE adjuntos (
                archivo TEXT PRIMARY KEY NOT NULL,
                nota_id INTEGER NOT NULL REFERENCES notas(id) ON DELETE CASCADE,
                nombre TEXT NOT NULL,
                tipo TEXT NOT NULL,
                bytes INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX adjuntos_nota ON adjuntos (nota_id)")
        // El índice de búsqueda no repite el texto: lo lee de la tabla notas. Los disparadores lo
        // mantienen al día, y tienen que quitar lo anterior antes de que la nota cambie.
        db.execSQL(
            "CREATE VIRTUAL TABLE notas_fts USING fts4(content=\"notas\", titulo, cuerpo, tokenize=unicode61)",
        )
        val quitar = "DELETE FROM notas_fts WHERE docid = old.id;"
        val poner = "INSERT INTO notas_fts (docid, titulo, cuerpo) VALUES (new.id, new.titulo, new.cuerpo);"
        db.execSQL("CREATE TRIGGER notas_antes_de_cambiar BEFORE UPDATE OF titulo, cuerpo ON notas BEGIN $quitar END")
        db.execSQL("CREATE TRIGGER notas_al_cambiar AFTER UPDATE OF titulo, cuerpo ON notas BEGIN $poner END")
        db.execSQL("CREATE TRIGGER notas_antes_de_borrar BEFORE DELETE ON notas BEGIN $quitar END")
        db.execSQL("CREATE TRIGGER notas_al_crear AFTER INSERT ON notas BEGIN $poner END")

        listOf("Programación", "Matemáticas", "Historia", "Universidad", "Proyectos", "Ideas personales")
            .forEachIndexed { posicion, nombre ->
                val color = ColorEvento.entries[posicion % ColorEvento.entries.size].name
                db.execSQL("INSERT INTO colecciones (nombre, color) VALUES (?, ?)", arrayOf<Any>(nombre, color))
            }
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
