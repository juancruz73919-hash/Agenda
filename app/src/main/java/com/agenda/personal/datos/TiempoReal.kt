package com.agenda.personal.datos

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Algo que ya ocupó un rato: la sesión de una actividad o un [RegistroTiempo]. */
interface TiempoReal {
    val id: Long

    /** La fecha local en la que empezó. A ese día pertenece, aunque termine en el siguiente. */
    val dia: LocalDate
    val zona: ZoneId
    val startTime: Instant
    val endTime: Instant

    /** Sin las pausas, así que puede ser menor que el rango de horas. */
    val actualDurationSeconds: Long

    /** Las horas que marcaba el reloj donde se hizo. */
    val inicioLocal: LocalDateTime get() = startTime.atZone(zona).toLocalDateTime()

    /** Nunca antes del inicio, ni siquiera la noche en que se atrasa la hora. */
    val finLocal: LocalDateTime get() = maxOf(endTime.atZone(zona).toLocalDateTime(), inicioLocal)
}

/**
 * Cuándo se hizo de verdad un evento, o algo que no estaba en el plan (sin [eventoId]).
 * El tiempo de las actividades no va aquí sino en [TimerSession], para no contarlo dos veces.
 * Guarda su propio nombre: si el evento se borra, lo que ya se hizo sigue en el historial.
 */
data class RegistroTiempo(
    override val id: Long = 0,
    val eventoId: Long? = null,
    val nombre: String,
    val categoria: CategoriaTiempo? = null,
    val color: ColorEvento = ColorEvento.AZUL,
    val notas: String = "",
    override val dia: LocalDate,
    override val zona: ZoneId,
    override val startTime: Instant,
    override val endTime: Instant,
) : TiempoReal {
    override val actualDurationSeconds: Long get() = endTime.epochSecond - startTime.epochSecond
}
