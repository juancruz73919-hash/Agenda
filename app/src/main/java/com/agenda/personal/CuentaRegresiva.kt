package com.agenda.personal

import android.content.res.Resources
import com.agenda.personal.datos.Cuenta
import com.agenda.personal.datos.MINUTOS_DEL_DIA
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** El día al que llega la cuenta: con las anuales, el próximo. Un 29 de febrero cae el 28 en los demás años. */
fun Cuenta.proximoDia(hoy: LocalDate): LocalDate {
    if (!anual || fecha >= hoy) return fecha
    // Siempre desde la fecha original, para volver al 29 cuando el año lo tiene.
    val esteAno = fecha.plusYears((hoy.year - fecha.year).toLong())
    return if (esteAno >= hoy) esteAno else fecha.plusYears(hoy.year - fecha.year + 1L)
}

/** Una cuenta vista un día concreto. [faltan] son días del calendario: 0 es hoy, y si ya pasó es negativo. */
data class EstadoCuenta(val cuenta: Cuenta, val dia: LocalDate, val hoy: LocalDate) {
    val faltan: Int get() = ChronoUnit.DAYS.between(hoy, dia).toInt()

    /** Cuánto va del tiempo de espera, de 0 a 1. En las anuales empieza de nuevo cada año. */
    val fraccion: Float
        get() {
            val anterior = if (cuenta.anual && dia > cuenta.fecha) dia.minusYears(1) else cuenta.desde
            val inicio = maxOf(anterior, cuenta.desde)
            val total = ChronoUnit.DAYS.between(inicio, dia)
            return if (total <= 0) 1f else (ChronoUnit.DAYS.between(inicio, hoy).toFloat() / total).coerceIn(0f, 1f)
        }
}

/**
 * Las cuentas que se muestran un día. [proximas] van por fecha, y [principal] es la destacada o, si no
 * hay o ya pasó, la más cercana.
 */
data class Cuentas(val proximas: List<EstadoCuenta>, val pasadas: List<EstadoCuenta>) {
    val principal: EstadoCuenta? = proximas.find { it.cuenta.destacada } ?: proximas.firstOrNull()

    /** La principal y después las demás, por fecha. */
    val enOrden: List<EstadoCuenta> = listOfNotNull(principal) + proximas.filter { it != principal }
}

fun List<Cuenta>.estados(hoy: LocalDate): Cuentas {
    val (proximas, pasadas) = map { EstadoCuenta(it, it.proximoDia(hoy), hoy) }.partition { it.faltan >= 0 }
    return Cuentas(
        proximas.sortedWith(compareBy({ it.dia }, { it.cuenta.minuto ?: -1 }, { it.cuenta.id })),
        pasadas.sortedByDescending { it.dia },
    )
}

/** Cuándo empieza, o null si es de todo el día. */
fun Cuenta.empieza(dia: LocalDate): LocalDateTime? = minuto?.let { dia.atStartOfDay().plusMinutes(it.toLong()) }

/**
 * Los momentos en que avisa, en orden, junto con el día al que llega la cuenta. En las anuales incluye
 * los del año siguiente. Un aviso que sonaría cuando ya empezó no cuenta.
 */
fun Cuenta.momentosDeAviso(hoy: LocalDate): List<Pair<LocalDate, LocalDateTime>> {
    if (!avisar) return emptyList()
    val primero = proximoDia(hoy)
    if (primero < hoy) return emptyList()
    val dias = if (anual) listOf(primero, proximoDia(primero.plusDays(1))) else listOf(primero)
    return dias.flatMap { dia ->
        diasDeAviso.sortedDescending()
            .map { dia.minusDays(it.toLong()).atStartOfDay().plusMinutes(minutoDeAviso.toLong()) }
            .filter { momento -> empieza(dia).let { it == null || momento < it } }
            .map { dia to it }
    }
}

/** Por ejemplo "Hoy", "Mañana", "12 días", "Ayer" o "Hace 3 días". */
fun Resources.cuantoFalta(faltan: Int): String = when {
    faltan == 0 -> getString(R.string.hoy)
    faltan == 1 -> getString(R.string.manana)
    faltan > 1 -> getQuantityString(R.plurals.dias_racha, faltan, faltan)
    faltan == -1 -> getString(R.string.ayer)
    else -> getString(R.string.hace, getQuantityString(R.plurals.dias_racha, -faltan, -faltan))
}

/** Lo mismo en semanas, por ejemplo "6 semanas y 3 días", o null si faltan menos de dos. */
fun Resources.enSemanas(faltan: Int): String? {
    if (faltan < 14) return null
    val semanas = getQuantityString(R.plurals.semanas, faltan / 7, faltan / 7)
    val dias = faltan % 7
    return if (dias == 0) semanas else getString(R.string.y_ademas, semanas, getQuantityString(R.plurals.dias_racha, dias, dias))
}

/** La fecha y, si tiene, la hora. Por ejemplo "Vie 15 Ene 2027, 7am". */
fun EstadoCuenta.cuando(): String =
    dia.fechaCorta() + cuenta.minuto?.let { ", ${horaCorta(it % MINUTOS_DEL_DIA)}" }.orEmpty()
