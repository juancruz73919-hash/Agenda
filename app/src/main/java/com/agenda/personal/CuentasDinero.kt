package com.agenda.personal

import com.agenda.personal.datos.CuentaDinero
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.Traslado

/**
 * Cuánto hay en cada cuenta, por su id, y en null lo que no está en ninguna. Siempre suman el saldo
 * total: un traslado resta en una lo mismo que suma en la otra.
 */
fun saldosPorCuenta(movimientos: List<Movimiento>, traslados: List<Traslado>): Map<Long?, Long> = buildMap {
    fun sumar(cuenta: Long?, centavos: Long) = put(cuenta, (get(cuenta) ?: 0) + centavos)
    movimientos.forEach { sumar(it.cuentaId, it.efecto) }
    traslados.forEach {
        sumar(it.desde, -it.centavos)
        sumar(it.hacia, it.centavos)
    }
}

/** Si ya hay otra cuenta que se llama igual, sin contar tildes ni mayúsculas. */
fun List<CuentaDinero>.repite(cuenta: CuentaDinero): Boolean =
    any { it.id != cuenta.id && it.nombre.sinTildes() == cuenta.nombre.sinTildes() }
