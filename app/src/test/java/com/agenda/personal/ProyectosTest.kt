package com.agenda.personal

import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.Tarea
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProyectosTest {
    private val hoy = LocalDate.of(2026, 6, 10)
    private val ayer = hoy.minusDays(1)
    private val proyecto = Proyecto(1, "Mudanza", limite = hoy)

    private fun estado(vararg tareas: Tarea, de: Proyecto = proyecto) = listOf(de).conTareas(tareas.toList()).single()

    @Test
    fun elAvanceCuentaSubtareasYNoSuTarea() {
        val estado = estado(
            Tarea(1, 1, null, "Empacar", hecha = ayer), // Su propia marca no vale: tiene subtareas.
            Tarea(2, 1, 1, "Libros", hecha = ayer),
            Tarea(3, 1, 1, "Ropa"),
            Tarea(4, 1, null, "Contratar camión", hecha = hoy),
            Tarea(5, 2, null, "De otro proyecto"),
        )
        assertEquals(2 to 3, estado.hechos to estado.pasos)
        assertEquals(listOf(false, true), estado.tareas.map { it.hecha })
        assertFalse(estado.terminado)
        assertNull(estado.terminadoEl)
    }

    @Test
    fun terminaConElUltimoPasoYVacioNoEstaTerminado() {
        val terminado = estado(Tarea(1, 1, null, "A", hecha = hoy), Tarea(2, 1, null, "B", hecha = ayer))
        assertEquals(hoy, terminado.terminadoEl)
        assertFalse(terminado.vencido(hoy.plusDays(5)))
        val vacio = estado()
        assertFalse(vacio.terminado)
        assertEquals(0f, vacio.fraccion)
        assertFalse(vacio.vencido(hoy)) // El mismo día todavía se está a tiempo.
        assertTrue(vacio.vencido(hoy.plusDays(1)))
    }

    @Test
    fun hoyTraeLoAtrasadoYLosDemasDiasSoloLoSuyo() {
        val proyectos = listOf(
            estado(
                Tarea(1, 1, null, "Atrasada", limite = ayer),
                Tarea(2, 1, null, "Entregada", limite = ayer, hecha = ayer),
                Tarea(3, 1, 1, "Subtarea de hoy", limite = hoy),
            ),
        )
        assertEquals(listOf("Atrasada", "Subtarea de hoy", "Mudanza"), proyectos.entregas(hoy, hoy).map { it.nombre })
        assertEquals(listOf("Atrasada" to false, "Entregada" to true), proyectos.entregas(ayer, hoy).map { it.nombre to it.hecha })
        assertTrue(proyectos.entregas(hoy.plusDays(1), hoy).isEmpty())
    }
}
