package com.agenda.personal

import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Evento
import com.agenda.personal.ui.Modulo
import com.agenda.personal.ui.proximo
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class InicioTest {
    private val inicial = OrdenInicio()

    @Test
    fun moverConservaTodosLosModulos() {
        val movido = inicial.mover(Modulo.LOGROS, 0)
        assertEquals(Modulo.LOGROS, movido.modulos.first())
        assertEquals(Modulo.entries.toSet(), movido.modulos.toSet())
        assertEquals(Modulo.CALENDARIO, inicial.mover(Modulo.CALENDARIO, 99).modulos.last())
    }

    @Test
    fun ocultarQuitaElDestacadoYDestacarMuestra() {
        val oculto = inicial.mostrar(Modulo.CUENTAS, false)
        assertNull(oculto.destacado)
        assertFalse(Modulo.CUENTAS in oculto.visibles)

        val destacado = oculto.alternarDestacado(Modulo.CUENTAS)
        assertEquals(Modulo.CUENTAS, destacado.destacado)
        assertEquals(emptySet<Modulo>(), destacado.ocultos)
        assertFalse(Modulo.CUENTAS in destacado.visibles) // Ya sale arriba.
        assertNull(destacado.alternarDestacado(Modulo.CUENTAS).destacado)
    }

    @Test
    fun unModuloNuevoSaleDetrasDelQueLoPrecede() {
        val guardado = listOf(Modulo.LOGROS, Modulo.FINANZAS, Modulo.CALENDARIO)
        val completo = guardado.conLosNuevos()
        assertEquals(Modulo.entries.toSet(), completo.toSet())
        assertEquals(Modulo.entries.size, completo.size)
        assertEquals(guardado, completo.filter { it in guardado })
        assertEquals(completo.indexOf(Modulo.LOGROS) + 1, completo.indexOf(Modulo.COLORES))
        assertEquals(Modulo.entries.toList(), emptyList<Modulo>().conLosNuevos())
    }

    @Test
    fun elProximoEventoSaltaLoQueYaPaso() {
        val hoy = LocalDate.of(2026, 12, 31)
        fun evento(titulo: String, dia: LocalDate, inicio: Int, todoElDia: Boolean = false, omitido: Boolean = false) =
            Evento(0, titulo, dia, inicio, inicio + 60, todoElDia, ColorEvento.AZUL, omitido = omitido)
        val eventos = listOf(
            evento("Pasado", hoy, 8 * 60),
            evento("Omitido", hoy, 11 * 60, omitido = true),
            evento("Ahora", hoy, 9 * 60 + 30),
            evento("Mañana", hoy.plusDays(1), 0),
        )
        assertEquals("Ahora", eventos.proximo(hoy.atTime(10, 0))?.titulo)
        assertEquals("Mañana", eventos.proximo(hoy.atTime(10, 30))?.titulo)
        assertEquals("Fiesta", listOf(evento("Fiesta", hoy, 0, todoElDia = true)).proximo(hoy.atTime(20, 0))?.titulo)
        assertNull(eventos.proximo(hoy.plusDays(3).atStartOfDay()))
    }
}
