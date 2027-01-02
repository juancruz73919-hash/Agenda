package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.agenda.personal.sinTildes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val LEER_SUENO = "SELECT id, zona, start_time, end_time, calidad, notas, externo FROM sueno"
private const val VALORES = "kcal, proteina, carbohidratos, grasa"

/**
 * Lee y guarda los registros de bienestar y sus ajustes. El ejercicio no está aquí: son las sesiones
 * de la categoría Ejercicio. Quien cambie un recordatorio debe hacerlo dentro de `avisos.cambiar`.
 */
class AlmacenBienestar(private val base: BaseBienestar, val fotos: Adjuntos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    /** Los que terminaron entre [desde] y [hasta], ambos incluidos, del más antiguo al más reciente. */
    fun suenos(desde: LocalDate, hasta: LocalDate): List<Sueno> = leer(
        "$LEER_SUENO WHERE ${entre(desde, hasta)} ORDER BY start_time",
        ::suenoDeFila,
    )

    private fun suenoDeFila(it: Cursor) = Sueno(
        id = it.getLong(0),
        zona = ZoneId.of(it.getString(1)),
        startTime = Instant.ofEpochMilli(it.getLong(2)),
        endTime = Instant.ofEpochMilli(it.getLong(3)),
        calidad = if (it.isNull(4)) null else it.getInt(4),
        notas = it.getString(5),
        externo = it.getString(6),
    )

    /** Si [sueno] se cruza con otro ya guardado: nadie duerme dos veces a la vez. */
    fun seCruza(sueno: Sueno): Boolean = leer(
        "SELECT 1 FROM sueno WHERE id <> ${sueno.id} AND start_time < ${sueno.endTime.toEpochMilli()} " +
            "AND end_time > ${sueno.startTime.toEpochMilli()} LIMIT 1",
    ) { }.isNotEmpty()

    /** Guarda lo que escribió la persona. Si corrigió las horas de uno de Health Connect, pasa a ser suyo. */
    fun guardar(sueno: Sueno) = escribir { db ->
        val antes = if (sueno.id == 0L) null else leer("$LEER_SUENO WHERE id = ${sueno.id}", ::suenoDeFila).singleOrNull()
        val mismasHoras = antes?.startTime == sueno.startTime && antes.endTime == sueno.endTime
        if (!mismasHoras) db.descartar(sueno.id)
        db.guardarFila("sueno", sueno.id, filaDe(sueno.copy(externo = antes?.externo?.takeIf { mismasHoras })))
    }

    private fun filaDe(sueno: Sueno) = ContentValues().apply {
        put("dia", sueno.despertar.toEpochDay())
        put("zona", sueno.zona.id)
        put("start_time", sueno.startTime.toEpochMilli())
        put("end_time", sueno.endTime.toEpochMilli())
        put("calidad", sueno.calidad)
        put("notas", sueno.notas)
        put("externo", sueno.externo)
    }

    fun borrarSueno(id: Long) = escribir {
        it.descartar(id)
        it.delete("sueno", "id = $id", null)
    }

    private fun SQLiteDatabase.descartar(id: Long) =
        execSQL("INSERT OR IGNORE INTO sueno_descartado SELECT externo FROM sueno WHERE id = $id AND externo IS NOT NULL")

    /**
     * Trae el sueño de Health Connect: [leidos] es todo el que tiene desde [desde]. Lo que escribió la
     * persona manda: lo que se cruce con eso no entra. La calidad y las notas que puso se conservan.
     */
    fun importar(leidos: List<Sueno>, desde: Instant) {
        val descartados = leer("SELECT externo FROM sueno_descartado") { it.getString(0) }.toSet()
        val borradoHasta = dato("sueno_desde")?.let(Instant::ofEpochMilli) ?: Instant.MIN
        val ids = leidos.mapNotNull { it.externo }.toSet()
        for (leido in leidos.sortedBy { it.startTime }) {
            if (leido.externo in descartados || leido.endTime <= borradoHasta) continue
            val mio = leer("$LEER_SUENO WHERE externo IS NOT NULL", ::suenoDeFila).find { it.externo == leido.externo }
            if (mio != null && mio.startTime == leido.startTime && mio.endTime == leido.endTime) continue
            val cruzados = leer(
                "$LEER_SUENO WHERE id <> ${mio?.id ?: 0} AND start_time < ${leido.endTime.toEpochMilli()} " +
                    "AND end_time > ${leido.startTime.toEpochMilli()}",
                ::suenoDeFila,
            )
            // Algunas apps corrigen una noche borrándola y creando otra: la que ya no está allá se reemplaza.
            val viejos = cruzados.filter { it.externo != null && it.externo !in ids && it.endTime >= desde }
            if (viejos.size < cruzados.size) continue
            val conservado = mio ?: viejos.firstOrNull()
            escribir { db ->
                viejos.forEach { db.delete("sueno", "id = ${it.id}", null) }
                val nuevo = leido.copy(
                    id = mio?.id ?: 0, calidad = conservado?.calidad, notas = conservado?.notas.orEmpty(),
                )
                db.guardarFila("sueno", nuevo.id, filaDe(nuevo))
            }
        }
    }

    /**
     * Los pasos de cada día con alguno registrado. Si hay de varios orígenes vale el mayor: son los mismos
     * pasos contados dos veces, no más pasos.
     */
    fun pasos(desde: LocalDate, hasta: LocalDate): Map<LocalDate, Int> = leer(
        "SELECT dia, MAX(suma) FROM (SELECT dia, SUM(pasos) AS suma FROM pasos WHERE ${entre(desde, hasta)} " +
            "GROUP BY dia, origen) GROUP BY dia ORDER BY dia",
    ) { LocalDate.ofEpochDay(it.getLong(0)) to it.getInt(1) }.toMap()

    /** Guarda lo que se leyó de [origen]. Volver a leer un tramo lo corrige, no lo suma. */
    fun guardarPasos(origen: OrigenPasos, leidos: List<TramoDePasos>) {
        val borradoHasta = dato("pasos_desde") ?: Long.MIN_VALUE
        val guardados = leer("SELECT tramo, pasos FROM pasos WHERE origen = '${origen.name}'") {
            it.getLong(0) to it.getInt(1)
        }.toMap()
        val nuevos = leidos.filter {
            val antes = guardados[it.tramo] ?: 0
            // Del celular, si se reinicia la cuenta, puede llegar solo una parte de una hora ya guardada.
            val cambio = if (origen == OrigenPasos.CELULAR) it.pasos > antes else it.pasos != antes
            cambio && it.dia.toEpochDay() >= borradoHasta
        }
        if (nuevos.isEmpty()) return
        escribir { db ->
            nuevos.forEach {
                db.execSQL(
                    "INSERT OR REPLACE INTO pasos (origen, tramo, dia, pasos) " +
                        "VALUES ('${origen.name}', ${it.tramo}, ${it.dia.toEpochDay()}, ${it.pasos})",
                )
            }
        }
    }

    private fun dato(clave: String): Long? =
        leer("SELECT valor FROM ajustes WHERE clave = '$clave'") { it.getString(0).toLong() }.singleOrNull()

    fun agua(desde: LocalDate, hasta: LocalDate): List<Agua> =
        leer("SELECT id, dia, minuto, ml FROM agua WHERE ${entre(desde, hasta)} ORDER BY dia, minuto, id") {
            Agua(it.getLong(0), LocalDate.ofEpochDay(it.getLong(1)), it.getInt(2), it.getInt(3))
        }

    fun guardar(agua: Agua) = escribir { db ->
        val fila = ContentValues().apply {
            put("dia", agua.dia.toEpochDay())
            put("minuto", agua.minuto)
            put("ml", agua.ml)
        }
        db.guardarFila("agua", agua.id, fila)
    }

    fun borrarAgua(id: Long) = escribir { it.delete("agua", "id = $id", null) }

    fun comidas(desde: LocalDate, hasta: LocalDate): List<Comida> {
        val suyas = leer(
            "SELECT comida_id, archivo, nombre, tipo, bytes FROM fotos WHERE comida_id IN " +
                "(SELECT id FROM comidas WHERE ${entre(desde, hasta)}) ORDER BY rowid",
        ) { it.getLong(0) to Adjunto(it.getString(1), it.getString(2), it.getString(3), it.getLong(4)) }
            .groupBy({ it.first }, { it.second })
        val ingredientes = ingredientes("comida_id", "comida_id IN (SELECT id FROM comidas WHERE ${entre(desde, hasta)})")
        return leer(
            "SELECT id, dia, minuto, tipo, nombre, descripcion, notas FROM comidas " +
                "WHERE ${entre(desde, hasta)} ORDER BY dia, minuto, id",
        ) {
            Comida(
                id = it.getLong(0),
                dia = LocalDate.ofEpochDay(it.getLong(1)),
                minuto = it.getInt(2),
                tipo = TipoComida.valueOf(it.getString(3)),
                nombre = it.getString(4),
                descripcion = it.getString(5),
                notas = it.getString(6),
                fotos = suyas[it.getLong(0)].orEmpty(),
                ingredientes = ingredientes[it.getLong(0)].orEmpty(),
            )
        }
    }

    /** Los que cumplen [filtro], agrupados por su comida o su frecuente, según el [dueno]. */
    private fun ingredientes(dueno: String, filtro: String): Map<Long, List<Ingrediente>> = leer(
        "SELECT $dueno, nombre, gramos, $VALORES FROM ingredientes WHERE $filtro ORDER BY id",
    ) { it.getLong(0) to Ingrediente(it.getString(1), it.getInt(2), it.nutrientes(3)) }
        .groupBy({ it.first }, { it.second })

    private fun Cursor.nutrientes(desde: Int) =
        Nutrientes(getInt(desde), getInt(desde + 1), getInt(desde + 2), getInt(desde + 3))

    private fun ContentValues.poner(valores: Nutrientes) {
        put("kcal", valores.kcal)
        put("proteina", valores.proteina)
        put("carbohidratos", valores.carbohidratos)
        put("grasa", valores.grasa)
    }

    private fun SQLiteDatabase.cambiarIngredientes(dueno: String, id: Long, nuevos: List<Ingrediente>) {
        delete("ingredientes", "$dueno = $id", null)
        nuevos.forEach {
            val fila = ContentValues().apply {
                put(dueno, id)
                put("nombre", it.nombre)
                put("gramos", it.gramos)
                poner(it.por100)
            }
            insertOrThrow("ingredientes", null, fila)
        }
    }

    /** Los últimos que se comieron, sin repetir, cada uno con la cantidad de esa vez. */
    fun recientes(): List<Ingrediente> = leer(
        "SELECT nombre, gramos, $VALORES FROM ingredientes WHERE id IN " +
            "(SELECT MAX(id) FROM ingredientes WHERE comida_id IS NOT NULL GROUP BY nombre) ORDER BY id DESC LIMIT 8",
    ) { Ingrediente(it.getString(0), it.getInt(1), it.nutrientes(2)) }

    /** Los que agregó la persona. Los que trae la app están en [ALIMENTOS_INCLUIDOS]. */
    fun alimentos(): List<Alimento> = leer("SELECT id, nombre, $VALORES FROM alimentos") {
        Alimento(it.getLong(0), it.getString(1), it.nutrientes(2))
    }.sortedBy { it.nombre.sinTildes() }

    /** Devuelve el alimento con su id. */
    fun guardar(alimento: Alimento): Alimento {
        var id = 0L
        escribir { db ->
            val fila = ContentValues().apply {
                put("nombre", alimento.nombre)
                poner(alimento.por100)
            }
            id = db.guardarFila("alimentos", alimento.id, fila)
        }
        return alimento.copy(id = id)
    }

    fun borrarAlimento(id: Long) = escribir { it.delete("alimentos", "id = $id", null) }

    fun frecuentes(): List<ComidaFrecuente> {
        val suyos = ingredientes("frecuente_id", "frecuente_id IS NOT NULL")
        return leer("SELECT id, nombre, tipo FROM frecuentes") {
            ComidaFrecuente(
                it.getLong(0), it.getString(1), TipoComida.valueOf(it.getString(2)), suyos[it.getLong(0)].orEmpty(),
            )
        }.sortedBy { it.nombre.sinTildes() }
    }

    /** Si es nueva y ya hay una con ese nombre, la reemplaza. */
    fun guardar(frecuente: ComidaFrecuente) {
        val anterior = frecuentes().find { frecuente.id == 0L && it.nombre.sinTildes() == frecuente.nombre.sinTildes() }
        escribir { db ->
            val fila = ContentValues().apply {
                put("nombre", frecuente.nombre)
                put("tipo", frecuente.tipo.name)
            }
            val id = db.guardarFila("frecuentes", anterior?.id ?: frecuente.id, fila)
            db.cambiarIngredientes("frecuente_id", id, frecuente.ingredientes)
        }
    }

    fun borrarFrecuente(id: Long) = escribir { it.delete("frecuentes", "id = $id", null) }

    /** Guarda la comida y borra las fotos que ya no tiene. */
    fun guardar(comida: Comida) {
        val sobran = if (comida.id == 0L) emptyList() else fotosDe(comida.id) - comida.fotos.toSet()
        escribir { db ->
            val fila = ContentValues().apply {
                put("dia", comida.dia.toEpochDay())
                put("minuto", comida.minuto)
                put("tipo", comida.tipo.name)
                put("nombre", comida.nombre)
                put("descripcion", comida.descripcion)
                put("notas", comida.notas)
            }
            val id = db.guardarFila("comidas", comida.id, fila)
            db.cambiarIngredientes("comida_id", id, comida.ingredientes)
            db.delete("fotos", "comida_id = $id", null)
            comida.fotos.forEach {
                val foto = ContentValues().apply {
                    put("archivo", it.archivo)
                    put("comida_id", id)
                    put("nombre", it.nombre)
                    put("tipo", it.tipo)
                    put("bytes", it.bytes)
                }
                db.insertOrThrow("fotos", null, foto)
            }
        }
        fotos.borrar(sobran)
        fotos.limpiar(leer("SELECT archivo FROM fotos") { it.getString(0) }.toSet())
    }

    fun borrarComida(id: Long) {
        val suyas = fotosDe(id)
        escribir { it.delete("comidas", "id = $id", null) }
        fotos.borrar(suyas)
    }

    private fun fotosDe(comidaId: Long) =
        leer("SELECT archivo, nombre, tipo, bytes FROM fotos WHERE comida_id = $comidaId") {
            Adjunto(it.getString(0), it.getString(1), it.getString(2), it.getLong(3))
        }

    fun animos(desde: LocalDate, hasta: LocalDate): List<Animo> =
        leer("SELECT dia, valor, notas FROM animo WHERE ${entre(desde, hasta)} ORDER BY dia") {
            Animo(LocalDate.ofEpochDay(it.getLong(0)), it.getInt(1), it.getString(2))
        }

    /** Hay uno por día: guardar otro cambia el que había. */
    fun guardar(animo: Animo) = escribir { db ->
        val fila = ContentValues().apply {
            put("dia", animo.dia.toEpochDay())
            put("valor", animo.valor)
            put("notas", animo.notas)
        }
        db.insertWithOnConflict("animo", null, fila, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun borrarAnimo(dia: LocalDate) = escribir { it.delete("animo", "dia = ${dia.toEpochDay()}", null) }

    fun mediciones(desde: LocalDate, hasta: LocalDate): List<Medicion> {
        val valores = leer("SELECT medicion_id, medida, valor FROM valores") {
            Triple(it.getLong(0), Medida.valueOf(it.getString(1)), it.getInt(2))
        }.groupBy { it.first }
        return leer("SELECT id, dia, notas FROM mediciones WHERE ${entre(desde, hasta)} ORDER BY dia, id") {
            Medicion(
                id = it.getLong(0),
                dia = LocalDate.ofEpochDay(it.getLong(1)),
                valores = valores[it.getLong(0)].orEmpty().associate { (_, medida, valor) -> medida to valor },
                notas = it.getString(2),
            )
        }
    }

    fun guardar(medicion: Medicion) = escribir { db ->
        val fila = ContentValues().apply {
            put("dia", medicion.dia.toEpochDay())
            put("notas", medicion.notas)
        }
        val id = db.guardarFila("mediciones", medicion.id, fila)
        db.delete("valores", "medicion_id = $id", null)
        medicion.valores.forEach { (medida, valor) ->
            db.execSQL("INSERT INTO valores VALUES ($id, '${medida.name}', $valor)")
        }
    }

    fun borrarMedicion(id: Long) = escribir { it.delete("mediciones", "id = $id", null) }

    /** El día del primer registro de ese [tipo], o null si no hay ninguno. */
    fun primerDia(tipo: TipoRegistro): LocalDate? = leer("SELECT MIN(dia) FROM ${tipo.tabla}") {
        if (it.isNull(0)) null else LocalDate.ofEpochDay(it.getLong(0))
    }.single()

    fun cuantos(tipo: TipoRegistro): Int = leer(
        "SELECT COUNT(${if (tipo == TipoRegistro.PASOS) "DISTINCT dia" else "*"}) FROM ${tipo.tabla}",
    ) { it.getInt(0) }.single()

    /** Borra todos los registros de esos [tipos], también las fotos y lo que haya en las copias automáticas. Los ajustes no cambian. */
    fun borrarTodo(tipos: Set<TipoRegistro>) {
        escribir { db ->
            tipos.forEach { db.delete(it.tabla, null, null) }
            // Sin esto, lo de los últimos días volvería a llegar solo.
            if (TipoRegistro.SUENO in tipos) {
                db.delete("sueno_descartado", null, null)
                db.ajuste("sueno_desde", System.currentTimeMillis())
            }
            if (TipoRegistro.PASOS in tipos) db.ajuste("pasos_desde", LocalDate.now().plusDays(1).toEpochDay())
        }
        if (TipoRegistro.COMIDAS in tipos) fotos.borrarTodo()
        fotos.automaticas.borrarDeBienestar(tipos.map { it.tabla }, fotos = TipoRegistro.COMIDAS in tipos)
    }

    /** Todos, también los que nunca se han encendido. */
    fun recordatorios(): List<Recordatorio> {
        val guardados = configurados().associateBy { it.tipo }
        return TipoRecordatorio.entries.map { guardados[it] ?: Recordatorio(it) }
    }

    /** Solo los que la persona encendió alguna vez. */
    fun configurados(): List<Recordatorio> =
        leer("SELECT tipo, activo, desde, hasta, cada, dias FROM recordatorios") {
            Recordatorio(
                tipo = TipoRecordatorio.valueOf(it.getString(0)),
                activo = it.getInt(1) == 1,
                desde = it.getInt(2),
                hasta = it.getInt(3),
                cada = it.getInt(4),
                dias = diasDe(it.getInt(5)),
            )
        }.sortedBy { it.tipo }

    fun guardar(recordatorio: Recordatorio) = escribir { db ->
        val fila = ContentValues().apply {
            put("tipo", recordatorio.tipo.name)
            put("activo", if (recordatorio.activo) 1 else 0)
            put("desde", recordatorio.desde)
            put("hasta", recordatorio.hasta)
            put("cada", recordatorio.cada)
            put("dias", recordatorio.dias.sumOf { 1 shl (it.value - 1) })
        }
        db.insertWithOnConflict("recordatorios", null, fila, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun ajustes(): AjustesBienestar {
        val datos = leer("SELECT clave, valor FROM ajustes") { it.getString(0) to it.getString(1) }.toMap()
        val inicial = AjustesBienestar()
        return AjustesBienestar(
            unidad = datos["unidad"]?.let(UnidadAgua::valueOf) ?: inicial.unidad,
            vasoMl = datos["vaso"]?.toInt() ?: inicial.vasoMl,
            objetivoMl = datos["objetivo"]?.toInt() ?: inicial.objetivoMl,
            escala = datos["escala"]?.split('\n') ?: inicial.escala,
            enMiDia = datos["en_mi_dia"]?.toBoolean() ?: inicial.enMiDia,
            suenoEnEstadisticas = datos["sueno_en_estadisticas"]?.toBoolean() ?: inicial.suenoEnEstadisticas,
            ejercicioEnEstadisticas =
                datos["ejercicio_en_estadisticas"]?.toBoolean() ?: inicial.ejercicioEnEstadisticas,
            objetivoPasos = datos["objetivo_pasos"]?.toInt() ?: inicial.objetivoPasos,
            contarPasos = datos["contar_pasos"]?.toBoolean() ?: inicial.contarPasos,
            healthConnect = datos["health_connect"]?.toBoolean() ?: inicial.healthConnect,
            objetivoKcal = datos["objetivo_kcal"]?.toIntOrNull(),
            perfil = PerfilCalorias(
                sexo = Sexo.entries.find { it.name == datos["kcal_sexo"] },
                nacimiento = datos["kcal_nacimiento"]?.toIntOrNull(),
                actividad = NivelActividad.entries.find { it.name == datos["kcal_actividad"] },
                fin = FinDeMeta.entries.find { it.name == datos["kcal_fin"] },
            ),
        )
    }

    fun guardar(ajustes: AjustesBienestar) = escribir { db ->
        mapOf(
            "unidad" to ajustes.unidad.name,
            "vaso" to ajustes.vasoMl,
            "objetivo" to ajustes.objetivoMl,
            "escala" to ajustes.escala.joinToString("\n"),
            "en_mi_dia" to ajustes.enMiDia,
            "sueno_en_estadisticas" to ajustes.suenoEnEstadisticas,
            "ejercicio_en_estadisticas" to ajustes.ejercicioEnEstadisticas,
            "objetivo_pasos" to ajustes.objetivoPasos,
            "contar_pasos" to ajustes.contarPasos,
            "health_connect" to ajustes.healthConnect,
            // Vacío es que no se ha elegido.
            "objetivo_kcal" to (ajustes.objetivoKcal ?: ""),
            "kcal_sexo" to (ajustes.perfil.sexo?.name ?: ""),
            "kcal_nacimiento" to (ajustes.perfil.nacimiento ?: ""),
            "kcal_actividad" to (ajustes.perfil.actividad?.name ?: ""),
            "kcal_fin" to (ajustes.perfil.fin?.name ?: ""),
        ).forEach { (clave, valor) -> db.ajuste(clave, valor) }
    }

    private fun SQLiteDatabase.ajuste(clave: String, valor: Any) =
        execSQL("INSERT OR REPLACE INTO ajustes VALUES (?, ?)", arrayOf<Any>(clave, "$valor"))

    private val TipoRegistro.tabla: String
        get() = when (this) {
            TipoRegistro.SUENO -> "sueno"
            TipoRegistro.AGUA -> "agua"
            TipoRegistro.COMIDAS -> "comidas"
            TipoRegistro.ANIMO -> "animo"
            TipoRegistro.MEDIDAS -> "mediciones"
            TipoRegistro.PASOS -> "pasos"
        }

    private fun entre(desde: LocalDate, hasta: LocalDate) =
        "dia BETWEEN ${desde.toEpochDay()} AND ${hasta.toEpochDay()}"

    // Sin REPLACE: borraría la fila anterior y, en cascada, lo que depende de ella.
    private fun SQLiteDatabase.guardarFila(tabla: String, id: Long, fila: ContentValues): Long {
        if (id == 0L) return insertOrThrow(tabla, null, fila)
        update(tabla, fila, "id = $id", null)
        return id
    }

    private fun <T> leer(sql: String, fila: (Cursor) -> T): List<T> =
        base.readableDatabase.rawQuery(sql, null).use { c ->
            buildList { while (c.moveToNext()) add(fila(c)) }
        }

    private fun escribir(cambio: (SQLiteDatabase) -> Unit) {
        val db = base.writableDatabase
        db.beginTransaction()
        try {
            cambio(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        version++
    }
}
