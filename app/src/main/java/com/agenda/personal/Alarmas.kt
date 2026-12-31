package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Marca
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Un evento de todo el día no tiene hora, así que su anticipación se cuenta desde las 9am. */
const val INICIO_TODO_EL_DIA = 9 * 60

/** Cuándo avisa el evento, o null si no tiene la alarma encendida. */
fun Evento.momentoDelAviso(): LocalDateTime? = alarma?.takeIf { it.activa }?.let {
    val empieza = if (todoElDia) INICIO_TODO_EL_DIA else inicio
    fecha.atStartOfDay().plusMinutes((empieza - it.minutos).toLong())
}

/** Cuándo termina el evento. Después ya no sirve avisar. */
fun Evento.termina(): LocalDateTime =
    if (todoElDia) fecha.plusDays(1).atStartOfDay() else fecha.atStartOfDay().plusMinutes(fin.toLong())

/** Cuándo avisa la actividad ese día, o null si ese día no toca o no tiene la alarma encendida. */
fun Actividad.momentoDelAviso(dia: LocalDate): LocalDateTime? =
    alarma?.takeIf { it.activa && toca(dia) }?.en(dia)

fun Actividad.toca(dia: LocalDate): Boolean = dia.dayOfWeek in reglaDe(dia).dias

/** Si toca ese día y todavía no se hizo ni se marcó como descanso. */
fun Actividad.pendiente(dia: LocalDate, registros: List<ActivityLog>): Boolean {
    val registro = registros.find { it.dia == dia } ?: return toca(dia)
    return toca(dia) && !registro.completado(reglaDe(dia)) && registro.marca != Marca.DESCANSO
}

/** La hora de una alarma que suena a una hora del día. */
fun Alarma.en(dia: LocalDate): LocalDateTime = dia.atStartOfDay().plusMinutes(minutos.toLong())

/**
 * El instante de una hora local. Si el cambio de horario repite esa hora y la primera ya pasó, es la
 * segunda; si se la salta, es la siguiente que existe.
 */
fun LocalDateTime.instante(zona: ZoneId, ahora: Instant): Instant {
    val primera = atZone(zona)
    return (if (primera.toInstant() > ahora) primera else primera.withLaterOffsetAtOverlap()).toInstant()
}
