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
}
