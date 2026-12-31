package com.agenda.personal

import org.junit.Assert.assertEquals
import org.junit.Test

class DineroTest {
    @Test
    fun escribeCadaMonedaASuManera() {
        assertEquals("$1.250.000", Moneda.COP.formato(125_000_000))
        assertEquals("−$500", Moneda.COP.formato(-50_000))
        assertEquals("$10,05", Moneda.COP.formato(1_005)) // Los centavos guardados no se esconden.
        assertEquals("US$1,250.50", Moneda.USD.formato(125_050))
        assertEquals("€0,07", Moneda.EUR.formato(7))
    }

    @Test
    fun abreviaParaLosEjes() {
        assertEquals("$0", Moneda.COP.formatoCorto(0))
        assertEquals("$5.000", Moneda.COP.formatoCorto(500_000))
        assertEquals("$500 mil", Moneda.COP.formatoCorto(50_000_000))
        assertEquals("−$1,5 M", Moneda.COP.formatoCorto(-150_000_000))
        assertEquals("US$20", Moneda.USD.formatoCorto(2_000))
    }

    @Test
    fun entiendeLoQueSeEscribe() {
        assertEquals("50000", limpiarCantidad("50.000", conDecimales = false))
        assertEquals("12.50", limpiarCantidad("12,509", conDecimales = true))
        assertEquals("0.5", limpiarCantidad(".5", conDecimales = true))
        assertEquals("7", limpiarCantidad("007", conDecimales = true))
        assertEquals("0", limpiarCantidad("0", conDecimales = true))
        assertEquals("", limpiarCantidad("-", conDecimales = true))
        assertEquals(1_250L, aCentavos("12.5"))
        assertEquals(0L, aCentavos(""))
        assertEquals(1_200L, aCentavos("12."))
        listOf(1L, 100L, 1_005L, 5_000_000L).forEach { assertEquals(it, aCentavos(aCantidad(it))) }
    }
}
