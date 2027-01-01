package com.agenda.personal

import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.datos.TipoMovimiento
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Cuántos días se miran hacia atrás para saber el ritmo de gasto. */
private const val DIAS_DE_RITMO = 30L

/** Con menos días de historial el ritmo se reparte en estos, para que una sola compra no lo dispare. */
private const val DIAS_MINIMOS = 7L

/**
 * Con cuánto se terminaría el mes. [disponible] es el saldo de hoy sin lo apartado en metas; [fijos] y
 * [deudas], lo que falta por pagar hasta fin de mes, también lo atrasado. Todo en centavos.
 */
data class Proyeccion(
    val disponible: Long,
    val fijos: Long,
    val deudas: Long,
    /** Lo que se gasta en promedio al día, sin contar pagos fijos, metas ni deudas. */
    val porDia: Long,
    /** Los días que faltan después de hoy. */
    val dias: Int,
    /** Si hay tan poco historial que el ritmo aún dice poco. */
    val pocosDatos: Boolean,
) {
    val ritmo: Long get() = porDia * dias

    /** Con cuánto se termina si además entra lo [esperado]. */
    fun final(esperado: Long = 0): Long = libre(esperado) - ritmo

    /** Lo que queda para gastar después de pagar lo pendiente; negativo si no alcanza. */
    fun libre(esperado: Long = 0): Long = disponible + esperado - fijos - deudas

    /** Cuánto se puede gastar cada día, contando hoy, sin terminar por debajo de cero. */
    fun puedeGastar(esperado: Long = 0): Long = (libre(esperado).coerceAtLeast(0) / (dias + 1)).sinFraccion()
}

fun proyectar(
    hoy: LocalDate,
    movimientos: List<Movimiento>,
    apartado: Long,
    pagos: List<PagoFijo>,
    resueltos: Map<Long, Set<LocalDate>>,
    deudas: List<EstadoDeuda>,
): Proyeccion {
    val finDeMes = YearMonth.from(hoy).atEndOfMonth()
    val desde = hoy.minusDays(DIAS_DE_RITMO - 1)
    val gastado = movimientos
        .filter { it.tipo == TipoMovimiento.GASTO && it.fecha in desde..hoy && it.esDelDiaADia() }
        .sumOf { it.centavos }
    val conDatos = movimientos.minOfOrNull { it.fecha }?.let { ChronoUnit.DAYS.between(it, hoy) + 1 } ?: 0
    return Proyeccion(
        disponible = movimientos.saldo() - apartado,
        fijos = pagos.sumOf { it.centavos * it.sinRegistrar(resueltos[it.id].orEmpty(), finDeMes) },
        deudas = deudas.filter {
            it.pendiente && it.deuda.sentido == SentidoDeuda.DEBO && it.deuda.vence?.let { dia -> dia <= finDeMes } == true
        }.sumOf { it.resta },
        porDia = (gastado / conDatos.coerceIn(DIAS_MINIMOS, DIAS_DE_RITMO)).sinFraccion(),
        dias = ChronoUnit.DAYS.between(hoy, finDeMes).toInt(),
        pocosDatos = conDatos < DIAS_MINIMOS,
    )
}

/** Lo que no se paga aparte ni una sola vez: eso ya se cuenta por su lado o no se va a repetir. */
private fun Movimiento.esDelDiaADia() =
    deudaId == null && !operacion.startsWith(OPERACION_COBRO) && !operacion.startsWith(OPERACION_META)

/** Hacia abajo y sin centavos: es una estimación. */
private fun Long.sinFraccion() = this / 100 * 100
