package com.agenda.personal

import com.agenda.personal.ui.Modulo
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BusquedaTest {
    private val hoy = LocalDate.of(2027, 1, 1)
    private val pedido = Pedido(TipoHallazgo.EVENTO, 1)

    private fun hallazgo(titulo: String, detalle: String = "", fecha: LocalDate? = null, vararg textos: String) =
        Hallazgo(pedido, titulo, detalle, fecha, textos.toList(), listOf("25000"))

    private fun List<Hallazgo>.titulos(texto: String) =
        listOf(Grupo(Modulo.CALENDARIO, this)).buscar(palabrasDe(texto), hoy).flatMap { it.hallazgos }.map { it.titulo }

    @Test
    fun encuentraSinTildesEnCualquierOrdenYParte() {
        val todos = listOf(hallazgo("Parcial de Cálculo", "8 – 10am", null, "Salón 204"), hallazgo("Gym"))
        assertEquals(listOf("Parcial de Cálculo"), todos.titulos("calculo PARCIAL"))
        assertEquals(listOf("Parcial de Cálculo"), todos.titulos(" salon   parcial "))
        assertEquals(emptyList<String>(), todos.titulos("parcial gym"))
        assertEquals(2, todos.titulos("25000").size) // Una clave, que no se muestra.
    }

    @Test
    fun primeroLoQueMejorCoincideYDespuesLoMasCercano() {
        val todos = listOf(
            hallazgo("Cena", "", hoy, "después del gym"),
            hallazgo("Ir al gym", "", hoy),
            hallazgo("Gym viejo", "", hoy.minusDays(300)),
            hallazgo("Gym de mañana", "", hoy.plusDays(1)),
        )
        assertEquals(listOf("Gym de mañana", "Gym viejo", "Ir al gym", "Cena"), todos.titulos("gym"))
    }

    @Test
    fun losGruposQueSoloCoincidenEnLosDetallesVanAlFinal() {
        val grupos = listOf(
            Grupo(Modulo.CALENDARIO, listOf(hallazgo("Cena", "con Laura"))),
            Grupo(Modulo.CONOCIMIENTO, listOf(hallazgo("Ideas")), filtrado = true), // La encontró su almacén.
            Grupo(Modulo.DEUDAS, listOf(hallazgo("Laura"))),
            Grupo(Modulo.LISTAS, listOf(hallazgo("Mercado"))),
        )
        assertEquals(
            listOf(Modulo.DEUDAS, Modulo.CALENDARIO, Modulo.CONOCIMIENTO),
            grupos.buscar(palabrasDe("laura"), hoy).map { it.modulo },
        )
    }

    @Test
    fun elFragmentoMuestraDondeCoincidio() {
        val largo = "a ".repeat(40) + "llevar la calculadora\ny el carné " + "b ".repeat(40)
        val uno = hallazgo("Parcial", "8am", null, largo)
        val trozo = uno.fragmento(listOf("parcial", "carne"))!!
        assertEquals(true, trozo.startsWith("…") && trozo.endsWith("…") && "calculadora y el carné" in trozo)
        assertNull(uno.fragmento(listOf("parcial")))
        assertNull(uno.fragmento(listOf("25000")))
    }

    @Test
    fun resaltaLoQueCoincide() {
        assertEquals(listOf(11..17), coincidencias("Parcial de Cálculo", listOf("calculo", "gym")))
    }
}
