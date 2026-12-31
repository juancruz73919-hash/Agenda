package com.agenda.personal

import com.agenda.personal.datos.TimerSession
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * El temporizador en marcha. Es inmutable y no cuenta nada por su cuenta: el tiempo sale siempre
 * de restar horas reales, así que da igual si la app estuvo cerrada.
 *
 * [marca] es el momento del último inicio o reanudación si está [corriendo], o el de la pausa si no.
 * [acumulado] es lo que sumaron los tramos anteriores a [marca].
 * [objetivo] es la duración de la cuenta regresiva, o null si es un cronómetro.
 */
data class Temporizador(
    val actividadId: Long,
    val dia: LocalDate,
    val zona: ZoneId,
    val startedAt: Instant,
    val acumulado: Duration,
    val corriendo: Boolean,
    val marca: Instant,
    val objetivo: Duration?,
) {
    /** Cuándo termina la cuenta regresiva, si está corriendo. */
    val vence: Instant?
        get() = if (corriendo && objetivo != null) marca + (objetivo - acumulado) else null

    fun vencido(ahora: Instant): Boolean = vence?.let { ahora >= it } ?: false

    fun transcurrido(ahora: Instant): Duration {
        // Si alguien atrasa el reloj del celular, el tramo cuenta como cero y nunca resta.
        val tramo = if (corriendo) maxOf(Duration.between(marca, ahora), Duration.ZERO) else Duration.ZERO
        val total = acumulado + tramo
        return if (objetivo != null) minOf(total, objetivo) else total
    }

    /** Lo que se muestra: lo que falta en cuenta regresiva o lo que va en cronómetro. */
    fun visible(ahora: Instant): Duration =
        if (objetivo != null) objetivo - transcurrido(ahora) else transcurrido(ahora)

    fun pausar(ahora: Instant): Temporizador =
        if (!corriendo) this
        else copy(acumulado = transcurrido(ahora), corriendo = false, marca = ahora)

    fun reanudar(ahora: Instant): Temporizador =
        if (corriendo) this else copy(corriendo = true, marca = ahora)

    /** La sesión que queda al terminar. Acaba al vencer o al pausar, si eso pasó antes de [ahora]. */
    fun finalizar(ahora: Instant): TimerSession {
        val fin = when {
            vencido(ahora) -> vence!!
            corriendo -> ahora
            else -> marca
        }
        return TimerSession(
            actividadId = actividadId,
            dia = dia,
            zona = zona,
            startTime = startedAt,
            endTime = maxOf(fin, startedAt),
            actualDurationSeconds = transcurrido(ahora).seconds,
        )
    }

    companion object {
        fun iniciar(actividadId: Long, objetivo: Duration?, ahora: Instant, zona: ZoneId) = Temporizador(
            actividadId = actividadId,
            dia = ahora.atZone(zona).toLocalDate(),
            zona = zona,
            startedAt = ahora,
            acumulado = Duration.ZERO,
            corriendo = true,
            marca = ahora,
            objetivo = objetivo,
        )
    }
}
