package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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
        "SELECT id, zona, start_time, end_time, calidad, notas FROM sueno " +
            "WHERE ${entre(desde, hasta)} ORDER BY start_time",
    ) {
        Sueno(
            id = it.getLong(0),
            zona = ZoneId.of(it.getString(1)),
            startTime = Instant.ofEpochMilli(it.getLong(2)),
            endTime = Instant.ofEpochMilli(it.getLong(3)),
            calidad = if (it.isNull(4)) null else it.getInt(4),
            notas = it.getString(5),
        )
    }

    /** Si [sueno] se cruza con otro ya guardado: nadie duerme dos veces a la vez. */
    fun seCruza(sueno: Sueno): Boolean = leer(
        "SELECT 1 FROM sueno WHERE id <> ${sueno.id} AND start_time < ${sueno.endTime.toEpochMilli()} " +
            "AND end_time > ${sueno.startTime.toEpochMilli()} LIMIT 1",
    ) { }.isNotEmpty()

    fun guardar(sueno: Sueno) = escribir { db ->
        val fila = ContentValues().apply {
            put("dia", sueno.despertar.toEpochDay())
            put("zona", sueno.zona.id)
            put("start_time", sueno.startTime.toEpochMilli())
            put("end_time", sueno.endTime.toEpochMilli())
            put("calidad", sueno.calidad)
            put("notas", sueno.notas)
        }
        db.guardarFila("sueno", sueno.id, fila)
    }

    fun borrarSueno(id: Long) = escribir { it.delete("sueno", "id = $id", null) }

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
            )
        }
    }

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

    fun cuantos(tipo: TipoRegistro): Int = leer("SELECT COUNT(*) FROM ${tipo.tabla}") { it.getInt(0) }.single()

    /** Borra todos los registros de esos [tipos], también las fotos y lo que haya en las copias automáticas. Los ajustes no cambian. */
    fun borrarTodo(tipos: Set<TipoRegistro>) {
        escribir { db -> tipos.forEach { db.delete(it.tabla, null, null) } }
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
        ).forEach { (clave, valor) ->
            db.execSQL("INSERT OR REPLACE INTO ajustes VALUES (?, ?)", arrayOf<Any>(clave, "$valor"))
        }
    }

    private val TipoRegistro.tabla: String
        get() = when (this) {
            TipoRegistro.SUENO -> "sueno"
            TipoRegistro.AGUA -> "agua"
            TipoRegistro.COMIDAS -> "comidas"
            TipoRegistro.ANIMO -> "animo"
            TipoRegistro.MEDIDAS -> "mediciones"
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
