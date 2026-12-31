package com.agenda.personal

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class FechasTest {
    @Test
    fun muestraLaFechaCompletaEnEspanol() {
        assertEquals("Jueves 31 de diciembre de 2026", LocalDate.of(2026, 12, 31).enEspanol())
    }

    @Test
    fun conservaLasTildes() {
        assertEquals("Miércoles 1 de julio de 2026", LocalDate.of(2026, 7, 1).enEspanol())
    }

    @Test
    fun laSemanaEmpiezaElDomingo() {
        assertEquals(LocalDate.of(2026, 1, 4), LocalDate.of(2026, 1, 10).inicioDeSemana())
        assertEquals(LocalDate.of(2026, 1, 4), LocalDate.of(2026, 1, 4).inicioDeSemana())
    }

    @Test
    fun muestraLasHorasEnFormatoDeDoce() {
        assertEquals("7 – 8am", rangoCorto(7 * 60, 8 * 60))
        assertEquals("11:15am – 1pm", rangoCorto(11 * 60 + 15, 13 * 60))
        assertEquals("11pm – 12am", rangoCorto(23 * 60, 24 * 60))
        assertEquals("12:05am", horaCorta(5))
    }
}
