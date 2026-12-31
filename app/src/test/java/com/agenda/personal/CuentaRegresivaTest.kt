package com.agenda.personal

import com.agenda.personal.datos.Cuenta
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CuentaRegresivaTest {
    private val hoy = LocalDate.of(2026, 12, 31)

    private fun cuenta(fecha: LocalDate, anual: Boolean = false, desde: LocalDate = hoy, id: Long = 0) =
        Cuenta(id = id, titulo = "Viaje", fecha = fecha, anual = anual, desde = desde)

    @Test
    fun cuentaDiasDelCalendario() {
        fun faltan(fecha: LocalDate) = EstadoCuenta(cuenta(fecha), cuenta(fecha).proximoDia(hoy), hoy).faltan
        assertEquals(0, faltan(hoy))
        assertEquals(1, faltan(LocalDate.of(2027, 1, 1)))
        assertEquals(365, faltan(LocalDate.of(2027, 12, 31)))
        assertEquals(-3, faltan(LocalDate.of(2026, 12, 28)))
    }

    @Test
    fun lasAnualesPasanAlAnoSiguiente() {
        val cumple = cuenta(LocalDate.of(2000, 6, 15), anual = true)
        assertEquals(LocalDate.of(2027, 6, 15), cumple.proximoDia(hoy))
        assertEquals(LocalDate.of(2027, 6, 15), cumple.proximoDia(LocalDate.of(2027, 6, 15)))
        assertEquals(LocalDate.of(2028, 6, 15), cumple.proximoDia(LocalDate.of(2027, 6, 16)))
    }

    @Test
    fun el29DeFebreroVuelveEnLosBisiestos() {
        val bisiesto = cuenta(LocalDate.of(2024, 2, 29), anual = true)
        assertEquals(LocalDate.of(2027, 2, 28), bisiesto.proximoDia(hoy))
        assertEquals(LocalDate.of(2028, 2, 29), bisiesto.proximoDia(LocalDate.of(2027, 3, 1)))
        assertEquals(LocalDate.of(2028, 2, 29), bisiesto.proximoDia(LocalDate.of(2028, 2, 28)))
    }

    @Test
    fun laPrincipalEsLaDestacadaOLaMasCercana() {
        val cerca = cuenta(hoy.plusDays(2), id = 1)
        val lejos = cuenta(hoy.plusDays(40), id = 2)
        val ayer = cuenta(hoy.minusDays(1), id = 3)
        val normal = listOf(lejos, ayer, cerca).estados(hoy)
        assertEquals(cerca, normal.principal?.cuenta)
        assertEquals(listOf(ayer), normal.pasadas.map { it.cuenta })

        val destacada = lejos.copy(destacada = true)
        assertEquals(listOf(destacada, cerca), listOf(cerca, destacada).estados(hoy).enOrden.map { it.cuenta })
        // Una destacada que ya pasó deja su lugar.
        assertEquals(cerca, listOf(cerca, ayer.copy(destacada = true)).estados(hoy).principal?.cuenta)
        assertNull(emptyList<Cuenta>().estados(hoy).principal)
    }

    @Test
    fun laBarraVaDesdeQueSeEmpezoAContar() {
        fun fraccion(cuenta: Cuenta, dia: LocalDate) = EstadoCuenta(cuenta, cuenta.proximoDia(dia), dia).fraccion
        val viaje = cuenta(hoy.plusDays(10))
        assertEquals(0f, fraccion(viaje, hoy))
        assertEquals(0.5f, fraccion(viaje, hoy.plusDays(5)))
        assertEquals(1f, fraccion(viaje, hoy.plusDays(10)))
        assertEquals(1f, fraccion(cuenta(hoy), hoy)) // Se creó el mismo día.
        // Un cumpleaños empieza de cero al día siguiente.
        val cumple = cuenta(hoy, anual = true, desde = hoy.minusDays(30))
        assertEquals(1f / 365, fraccion(cumple, hoy.plusDays(1)), 0.0001f)
    }

    @Test
    fun noAvisaCuandoYaEmpezo() {
        val dia = hoy.plusDays(1)
        val temprano = cuenta(dia).copy(minuto = 7 * 60, diasDeAviso = setOf(0, 1))
        assertEquals(listOf(hoy.atTime(9, 0)), temprano.momentosDeAviso(hoy).map { it.second })
        val tarde = temprano.copy(minuto = 10 * 60)
        assertEquals(listOf(hoy.atTime(9, 0), dia.atTime(9, 0)), tarde.momentosDeAviso(hoy).map { it.second })
        assertEquals(emptyList<Any>(), tarde.copy(avisar = false).momentosDeAviso(hoy))
        assertEquals(emptyList<Any>(), tarde.momentosDeAviso(dia.plusDays(1)))
    }
}
