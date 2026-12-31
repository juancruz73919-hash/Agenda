package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.agenda.personal.Temporizador
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Lee y guarda las actividades, sus registros y el temporizador abierto. */
class AlmacenActividades(private val base: BaseDatos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    fun todas(): List<Actividad> {
        val reglas = leer("SELECT actividad_id, desde, dias, minimo_seg, gracia_dias FROM reglas ORDER BY desde") {
            it.getLong(0) to Regla(it.fecha(1), diasDe(it.getInt(2)), it.getInt(3), it.getInt(4))
        }.groupBy({ it.first }, { it.second })
        return leer(
            "SELECT id, nombre, color, duracion_min, creada, alarma_min, alarma_activa, categoria " +
                "FROM actividades ORDER BY id",
        ) {
            Actividad(
                id = it.getLong(0),
                nombre = it.getString(1),
                color = ColorEvento.valueOf(it.getString(2)),
                duracionMinutos = if (it.isNull(3)) null else it.getInt(3),
                creada = it.fecha(4),
                reglas = reglas.getValue(it.getLong(0)),
                alarma = it.alarma(5),
                categoria = it.categoria(7),
            )
        }
    }

    /**
     * Crea la actividad o cambia la que ya existía. Si su regla es distinta de la guardada, la nueva
     * vale desde [Regla.desde] y los días anteriores conservan la suya.
     */
    fun guardar(actividad: Actividad): Long = escribir { db ->
        val valores = ContentValues().apply {
            put("nombre", actividad.nombre)
            put("color", actividad.color.name)
            put("duracion_min", actividad.duracionMinutos)
            put("creada", actividad.creada.toEpochDay())
            put(actividad.alarma)
            put("categoria", actividad.categoria?.name)
        }
        // Sin REPLACE: borraría la fila anterior y, en cascada, todo su historial.
        val id = if (actividad.id == 0L) {
            db.insertOrThrow("actividades", null, valores)
        } else {
            db.update("actividades", valores, "id = ${actividad.id}", null)
            actividad.id
        }
        actividad.reglas.forEach { regla ->
            val fila = ContentValues().apply {
                put("actividad_id", id)
                put("desde", regla.desde.toEpochDay())
                put("dias", regla.dias.sumOf { 1 shl (it.value - 1) })
                put("minimo_seg", regla.minimoSegundos)
                put("gracia_dias", regla.graciaDias)
            }
            db.replaceOrThrow("reglas", null, fila)
        }
        id
    }

    /** Borra la actividad con todo su historial y su temporizador, si estaba abierto. */
    fun borrar(id: Long) = escribir { it.delete("actividades", "id = $id", null) }

    /** Los registros de cada actividad, por su id. Los días sin nada no aparecen. */
    fun registros(): Map<Long, List<ActivityLog>> {
        val marcas = leer("SELECT actividad_id, dia, marca FROM activity_log") {
            (it.getLong(0) to it.fecha(1)) to Marca.valueOf(it.getString(2))
        }.toMap()
        val sesiones = leer(
            "SELECT id, actividad_id, dia, zona, start_time, end_time, actual_duration_seconds " +
                "FROM timer_session ORDER BY start_time",
        ) {
            TimerSession(
                id = it.getLong(0),
                actividadId = it.getLong(1),
                dia = it.fecha(2),
                zona = ZoneId.of(it.getString(3)),
                startTime = Instant.ofEpochMilli(it.getLong(4)),
                endTime = Instant.ofEpochMilli(it.getLong(5)),
                actualDurationSeconds = it.getLong(6),
            )
        }.groupBy { it.actividadId to it.dia }
        return (marcas.keys + sesiones.keys).groupBy({ it.first }) { clave ->
            ActivityLog(clave.second, marcas[clave], sesiones[clave].orEmpty())
        }
    }

    /** Pone o quita (con null) la marca a mano de un día cualquiera. */
    fun marcar(actividadId: Long, dia: LocalDate, marca: Marca?) = escribir { db ->
        if (marca == null) {
            db.delete("activity_log", "actividad_id = $actividadId AND dia = ${dia.toEpochDay()}", null)
        } else {
            val fila = ContentValues().apply {
                put("actividad_id", actividadId)
                put("dia", dia.toEpochDay())
                put("marca", marca.name)
            }
            db.replaceOrThrow("activity_log", null, fila)
        }
    }

    /** Añade una sesión hecha sin temporizador, o corrige una guardada. */
    fun guardarSesion(sesion: TimerSession) = escribir { db ->
        if (sesion.id == 0L) {
            db.insertOrThrow("timer_session", null, filaDe(sesion))
        } else {
            db.update("timer_session", filaDe(sesion), "id = ${sesion.id}", null).toLong()
        }
    }

    fun borrarSesion(id: Long) = escribir { it.delete("timer_session", "id = $id", null) }

    fun temporizador(): Temporizador? = leer(
        "SELECT actividad_id, dia, zona, started_at, acumulado_ms, corriendo, marca, objetivo_ms " +
            "FROM temporizador",
    ) {
        Temporizador(
            actividadId = it.getLong(0),
            dia = it.fecha(1),
            zona = ZoneId.of(it.getString(2)),
            startedAt = Instant.ofEpochMilli(it.getLong(3)),
            acumulado = Duration.ofMillis(it.getLong(4)),
            corriendo = it.getInt(5) != 0,
            marca = Instant.ofEpochMilli(it.getLong(6)),
            objetivo = if (it.isNull(7)) null else Duration.ofMillis(it.getLong(7)),
        )
    }.singleOrNull()

    fun guardarTemporizador(temporizador: Temporizador) = escribir { db ->
        val fila = ContentValues().apply {
            put("id", 1)
            put("actividad_id", temporizador.actividadId)
            put("dia", temporizador.dia.toEpochDay())
            put("zona", temporizador.zona.id)
            put("started_at", temporizador.startedAt.toEpochMilli())
            put("acumulado_ms", temporizador.acumulado.toMillis())
            put("corriendo", if (temporizador.corriendo) 1 else 0)
            put("marca", temporizador.marca.toEpochMilli())
            put("objetivo_ms", temporizador.objetivo?.toMillis())
        }
        db.replaceOrThrow("temporizador", null, fila)
    }

    /** Cierra el temporizador y guarda su [sesion] a la vez: o se hacen las dos cosas o ninguna. */
    fun cerrarTemporizador(sesion: TimerSession) = escribir { db ->
        db.delete("temporizador", null, null)
        // Menos de un segundo es un toque por error.
        if (sesion.actualDurationSeconds > 0) {
            db.insertOrThrow("timer_session", null, filaDe(sesion))
        }
    }

    private fun filaDe(sesion: TimerSession) = ContentValues().apply {
        put("actividad_id", sesion.actividadId)
        put("dia", sesion.dia.toEpochDay())
        put("zona", sesion.zona.id)
        put("start_time", sesion.startTime.toEpochMilli())
        put("end_time", sesion.endTime.toEpochMilli())
        put("actual_duration_seconds", sesion.actualDurationSeconds)
    }

    private fun <T> leer(sql: String, fila: (Cursor) -> T): List<T> =
        base.readableDatabase.rawQuery(sql, null).use { c ->
            buildList { while (c.moveToNext()) add(fila(c)) }
        }

    private fun <T> escribir(cambio: (SQLiteDatabase) -> T): T {
        val db = base.writableDatabase
        db.beginTransaction()
        val resultado = try {
            cambio(db).also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
        version++
        return resultado
    }
}

private fun Cursor.fecha(columna: Int): LocalDate = LocalDate.ofEpochDay(getLong(columna))

/** Los días se guardan como bits: lunes es 1, martes 2, miércoles 4... */
internal fun diasDe(bits: Int): Set<DayOfWeek> =
    DayOfWeek.entries.filterTo(LinkedHashSet()) { bits and (1 shl (it.value - 1)) != 0 }
