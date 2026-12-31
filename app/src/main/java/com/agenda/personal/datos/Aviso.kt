package com.agenda.personal.datos

import java.io.Serializable
import java.time.LocalDateTime

/**
 * La alarma de un evento o de una actividad. En un evento, [minutos] es la anticipación.
 * En una actividad, que no tiene hora fija, es la hora del recordatorio: minutos desde la medianoche.
 * Apagada (sin [activa]) conserva sus minutos para volver a encenderla.
 */
data class Alarma(val minutos: Int, val activa: Boolean = true) : Serializable

/** De dónde sale un aviso. Los nombres se guardan en la base de datos: no renombrarlos. */
enum class TipoAviso { EVENTO, ACTIVIDAD, PENDIENTES, TEMPORIZADOR }

/**
 * Una notificación del historial. [origen] es el id del evento o de la actividad (0 si no aplica) y
 * [momento] la hora local en la que tocaba. Los tres datos juntos la identifican: no se repite.
 */
data class Aviso(
    val tipo: TipoAviso,
    val origen: Long,
    val momento: LocalDateTime,
    val titulo: String,
    val texto: String,
    val leido: Boolean = false,
) {
    val clave: ClaveAviso get() = ClaveAviso(tipo, origen, momento)
}

data class ClaveAviso(val tipo: TipoAviso, val origen: Long, val momento: LocalDateTime)
