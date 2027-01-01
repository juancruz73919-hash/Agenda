package com.agenda.personal

import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.Frecuencia
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.Presupuesto
import com.agenda.personal.datos.TipoMovimiento
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Cómo empieza la operación del gasto de un pago fijo. Está guardada en la base de datos: no cambiarla. */
internal const val OPERACION_COBRO = "cobro-"

/** Desde qué parte del límite se advierte que queda poco. */
private const val CASI = 0.8

/** Cómo va el límite de una categoría en un mes. Todo en centavos. */
data class EstadoPresupuesto(val categoria: Categoria, val limite: Long, val gastado: Long) {
    /** Lo que queda; negativo si se pasó. */
    val restante: Long get() = limite - gastado
    val parte: Float get() = (gastado.toDouble() / limite).toFloat()
    val pasado: Boolean get() = gastado > limite
    val casi: Boolean get() = !pasado && gastado >= limite * CASI
}

/** Cómo van los límites en ese [mes], del más usado al menos usado. */
fun List<Presupuesto>.estados(movimientos: List<Movimiento>, mes: YearMonth): List<EstadoPresupuesto> {
    val gastos = movimientos.delMes(mes).gastosPorCategoria().associate { it.first.id to it.second }
    return map { EstadoPresupuesto(it.categoria, it.centavos, gastos[it.categoria.id] ?: 0) }
        .sortedByDescending { it.parte }
}

/**
 * Lo que queda este mes en la categoría de [movimiento] después de contarlo, o null si es un ingreso
 * o su categoría no tiene límite. Si ya estaba guardado, no se cuenta dos veces.
 */
fun List<Presupuesto>.restanteCon(movimiento: Movimiento, movimientos: List<Movimiento>): Long? {
    if (movimiento.tipo != TipoMovimiento.GASTO) return null
    val limite = find { it.categoria.id == movimiento.categoria.id } ?: return null
    val otros = movimientos.filter { it.operacion != movimiento.operacion }
    return listOf(limite).estados(otros, YearMonth.from(movimiento.fecha)).single().restante - movimiento.centavos
}

/**
 * Los cobros desde [dia], en orden y sin fin. Se cuentan siempre desde el primero: un pago del día 31
 * se cobra el 28 de febrero, pero vuelve al 31 en marzo.
 */
fun PagoFijo.cobrosDesde(dia: LocalDate): Sequence<LocalDate> {
    val vueltas = if (frecuencia.semanas > 0) {
        ChronoUnit.WEEKS.between(desde, dia) / frecuencia.semanas
    } else {
        ChronoUnit.MONTHS.between(desde, dia) / frecuencia.meses
    }
    return generateSequence(vueltas.coerceAtLeast(0)) { it + 1 }
        .map { desde.plusWeeks(it * frecuencia.semanas).plusMonths(it * frecuencia.meses) }
        .dropWhile { it < dia }
}

/** El cobro más antiguo que falta por registrar. [resueltos] son los ya pagados u omitidos. */
fun PagoFijo.pendiente(resueltos: Set<LocalDate>): LocalDate = cobrosDesde(desde).first { it !in resueltos }

/** Cuántos cobros faltan por registrar hasta el día [hasta], incluido. */
fun PagoFijo.sinRegistrar(resueltos: Set<LocalDate>, hasta: LocalDate): Int =
    cobrosDesde(desde).takeWhile { it <= hasta }.count { it !in resueltos }

/** Cuándo se avisa del [cobro], o null si el aviso está apagado. */
fun PagoFijo.momentoDelAviso(cobro: LocalDate): LocalDateTime? =
    alarma?.takeIf { it.activa }?.en(cobro.minusDays(diasAntes.toLong()))

/**
 * El gasto que resulta de pagar ese [cobro], listo para revisar antes de guardarlo. La operación sale
 * del cobro, así que no se puede registrar dos veces.
 */
fun PagoFijo.movimiento(cobro: LocalDate, ahora: LocalDateTime) = Movimiento(
    operacion = "$OPERACION_COBRO$id-$cobro",
    centavos = centavos,
    concepto = nombre,
    categoria = categoria,
    fecha = minOf(cobro, ahora.toLocalDate()),
    minuto = ahora.hour * 60 + ahora.minute,
)
