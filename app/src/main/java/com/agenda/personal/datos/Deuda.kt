package com.agenda.personal.datos

import java.time.LocalDate

/**
 * Quién le debe a quién. [entrega] es el movimiento de prestar el dinero y [abono], el de devolverlo.
 * Los nombres se guardan en la base de datos: no renombrarlos.
 */
enum class SentidoDeuda(val entrega: TipoMovimiento, val abono: TipoMovimiento) {
    ME_DEBEN(TipoMovimiento.GASTO, TipoMovimiento.INGRESO),
    DEBO(TipoMovimiento.INGRESO, TipoMovimiento.GASTO),
}

/**
 * Dinero prestado o recibido en préstamo. [centavos] es la deuda completa: lo que falta sale de restarle
 * los abonos, que son movimientos. [enSaldo] dice si prestar el dinero también cambió el saldo.
 * [cuentaId] es la cuenta en la que lo cambió.
 * [vence] es el día acordado para pagar y [alarma], la hora del aviso, que llega [diasAntes] días antes.
 * [cerrada] es que ya no se espera cobrar o pagar lo que falta.
 */
data class Deuda(
    val id: Long = 0,
    val sentido: SentidoDeuda,
    val persona: String,
    val concepto: String = "",
    val centavos: Long,
    val fecha: LocalDate,
    val enSaldo: Boolean = true,
    val cuentaId: Long? = null,
    val vence: LocalDate? = null,
    val diasAntes: Int = 1,
    val alarma: Alarma? = null,
    val cerrada: Boolean = false,
)
