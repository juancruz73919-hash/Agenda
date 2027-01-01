package com.agenda.personal.datos

import java.io.Serializable
import java.time.LocalDateTime

/**
 * La alarma de un evento, una actividad, un pago fijo o una deuda. En un evento, [minutos] es la anticipación.
 * En los otros, que no tienen hora fija, es la hora del aviso: minutos desde la medianoche.
 * Apagada (sin [activa]) conserva sus minutos para volver a encenderla.
 */
data class Alarma(val minutos: Int, val activa: Boolean = true) : Serializable

/** De dónde sale un aviso. Los nombres se guardan en la base de datos: no renombrarlos. */
enum class TipoAviso { EVENTO, ACTIVIDAD, PENDIENTES, TEMPORIZADOR, PAGO, BIENESTAR, CUENTA, DEUDA, SEMANA, DESCANSO }

/**
 * Una notificación del historial. [origen] es el id del evento, la actividad, el pago, la deuda o la cuenta regresiva, o el código del
 * recordatorio de bienestar (0 si no aplica), y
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

    /** Como se muestra con el bloqueo encendido. El texto de un pago o una deuda empieza por su valor. */
    fun sinMonto(): Aviso = when (tipo) {
        TipoAviso.PAGO, TipoAviso.DEUDA -> copy(texto = texto.substringAfter(SEPARADOR_MONTO))
        else -> this
    }
}

/** Entre el valor de un pago o una deuda y su día. */
const val SEPARADOR_MONTO = " · "

data class ClaveAviso(val tipo: TipoAviso, val origen: Long, val momento: LocalDateTime)
