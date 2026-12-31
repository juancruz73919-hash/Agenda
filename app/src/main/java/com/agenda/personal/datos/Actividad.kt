package com.agenda.personal.datos

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Una actividad recurrente flexible: toca ciertos días, pero sin hora fija.
 * [reglas] va de la más antigua a la más nueva y tiene al menos una.
 */
data class Actividad(
    val id: Long = 0,
    val nombre: String,
    val color: ColorEvento,
    val duracionMinutos: Int?,
    val creada: LocalDate,
    val reglas: List<Regla>,
    val alarma: Alarma? = null,
    val categoria: CategoriaTiempo? = null,
) {
    val reglaActual: Regla get() = reglas.last()

    /** La regla que valía ese día; antes de la primera se usa la primera. */
    fun reglaDe(dia: LocalDate): Regla = reglas.lastOrNull { it.desde <= dia } ?: reglas.first()
}

/**
 * Cuándo toca la actividad y qué hace falta para cumplir, a partir del día [desde].
 * [minimoSegundos] es lo que debe durar una sesión para contar (0: cualquiera cuenta).
 * [graciaDias] perdona un fallo cada tantos días (0: no perdona).
 */
data class Regla(
    val desde: LocalDate,
    val dias: Set<DayOfWeek>,
    val minimoSegundos: Int,
    val graciaDias: Int,
)

/** Lo que se puede marcar a mano. Los nombres se guardan en la base de datos: no renombrarlos. */
enum class Marca { HECHO, DESCANSO }

/**
 * Una sesión terminada. [dia] es la fecha local en la que empezó, y no cambia aunque la sesión
 * pase de medianoche o el celular cambie de zona horaria.
 * [actualDurationSeconds] no incluye las pausas, así que puede ser menor que el rango de horas.
 */
data class TimerSession(
    override val id: Long = 0,
    val actividadId: Long,
    override val dia: LocalDate,
    override val zona: ZoneId,
    override val startTime: Instant,
    override val endTime: Instant,
    override val actualDurationSeconds: Long,
) : TiempoReal

/** Todo lo registrado de una actividad en un día: la marca a mano y las sesiones. */
data class ActivityLog(
    val dia: LocalDate,
    val marca: Marca? = null,
    val sesiones: List<TimerSession> = emptyList(),
) {
    val totalSegundos: Long get() = sesiones.sumOf { it.actualDurationSeconds }

    fun cumplidoPorSesion(regla: Regla): Boolean =
        sesiones.any { it.actualDurationSeconds >= regla.minimoSegundos }

    /** Hecho a mano o con una sesión suficiente. Una sesión suficiente le gana a "descanso". */
    fun completado(regla: Regla): Boolean = marca == Marca.HECHO || cumplidoPorSesion(regla)
}
