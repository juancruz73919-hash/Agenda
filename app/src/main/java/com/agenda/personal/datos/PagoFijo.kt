package com.agenda.personal.datos

import java.time.LocalDate

/** Cuánto se quiere gastar como máximo en una categoría cada mes. */
data class Presupuesto(val categoria: Categoria, val centavos: Long)

/** Cada cuánto se cobra un pago fijo. Los nombres se guardan en la base de datos: no renombrarlos. */
enum class Frecuencia(val semanas: Long = 0, val meses: Long = 0) {
    SEMANAL(semanas = 1),
    MENSUAL(meses = 1),
    BIMESTRAL(meses = 2),
    TRIMESTRAL(meses = 3),
    ANUAL(meses = 12),
}

/**
 * Un gasto que se repite, como el arriendo o una suscripción. [desde] es el primer cobro y fija el día
 * de los demás. [alarma] es la hora del aviso, que llega [diasAntes] días antes de cada cobro.
 *
 * No es un gasto hasta que la persona registra el cobro: así el saldo nunca descuenta lo que no pagó.
 */
data class PagoFijo(
    val id: Long = 0,
    val nombre: String,
    val centavos: Long,
    val categoria: Categoria,
    val frecuencia: Frecuencia,
    val desde: LocalDate,
    val diasAntes: Int = 1,
    val alarma: Alarma? = null,
)
