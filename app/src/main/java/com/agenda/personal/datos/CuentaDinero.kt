package com.agenda.personal.datos

import java.time.LocalDate

/** Dónde está una parte del dinero, como el efectivo, Nequi o el banco. Su saldo se calcula. */
data class CuentaDinero(val id: Long = 0, val nombre: String)

/**
 * Dinero que pasa de una cuenta a otra. No es un ingreso ni un gasto, así que el saldo total no cambia.
 * [desde] y [hacia] son cuentas; null es lo que no está en ninguna.
 * [operacion] identifica el registro desde que se abre el formulario, para no guardarlo dos veces.
 */
data class Traslado(
    val id: Long = 0,
    val operacion: String,
    val desde: Long?,
    val hacia: Long?,
    val centavos: Long,
    val fecha: LocalDate,
)

/** Las que se proponen al separar el dinero por primera vez. Se pueden cambiar o borrar. */
internal val CUENTAS_INICIALES = listOf("Efectivo", "Nequi", "Banco")
