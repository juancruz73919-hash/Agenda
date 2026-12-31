package com.agenda.personal

import com.agenda.personal.datos.Deuda
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.SentidoDeuda
import java.time.LocalDateTime

/** Cómo va una deuda. [abonos] son sus pagos, del más reciente al más antiguo. Todo en centavos. */
data class EstadoDeuda(val deuda: Deuda, val abonos: List<Movimiento>) {
    val abonado: Long get() = abonos.sumOf { it.centavos }

    /** Lo que falta por pagar, también si se dio por terminada. */
    val resta: Long get() = (deuda.centavos - abonado).coerceAtLeast(0)
    val parte: Float get() = (abonado.toDouble() / deuda.centavos).toFloat().coerceIn(0f, 1f)
    val pendiente: Boolean get() = !deuda.cerrada && resta > 0
}

fun List<Deuda>.conAbonos(movimientos: List<Movimiento>): List<EstadoDeuda> {
    val suyos = movimientos.filter { it.deudaId != null }.groupBy { it.deudaId }
    return map { deuda ->
        EstadoDeuda(deuda, suyos[deuda.id].orEmpty().filter { it.tipo == deuda.sentido.abono })
    }
}

/** Lo que falta por pagar entre todas las que siguen pendientes en ese [sentido]. */
fun List<EstadoDeuda>.porPagar(sentido: SentidoDeuda): Long =
    filter { it.deuda.sentido == sentido && it.pendiente }.sumOf { it.resta }

/** Primero lo que se paga antes; lo que no tiene fecha, al final. */
fun List<EstadoDeuda>.porFecha(): List<EstadoDeuda> =
    sortedWith(compareBy(nullsLast()) { it.deuda.vence })

/** Cuándo se avisa de la deuda, o null si no tiene fecha o el aviso está apagado. */
fun Deuda.momentoDelAviso(): LocalDateTime? =
    vence?.let { dia -> alarma?.takeIf { it.activa }?.en(dia.minusDays(diasAntes.toLong())) }
