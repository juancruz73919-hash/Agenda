package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.Regla
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ResumenDeHoyTest {
    private val dia = LocalDate.of(2026, 6, 1) // Lunes.
    private val eventos = listOf(
        Evento(1, "Clase", dia, 480, 540),
        Evento(2, "Reunión", dia, 600, 660),
        Evento(3, "Cita", dia, 900, 960),
        Evento(4, "Cumpleaños", dia, 0, 1440, todoElDia = true),
    )
    private val actividades = listOf(
        actividad(1, "Leer", DayOfWeek.TUESDAY),
        actividad(2, "Correr", DayOfWeek.MONDAY),
        actividad(3, "Estudiar", DayOfWeek.MONDAY),
    )

    private fun actividad(id: Long, nombre: String, toca: DayOfWeek) =
        Actividad(id, nombre, ColorEvento.AZUL, 25, dia, listOf(Regla(dia, setOf(toca), 0, 0)))

    private fun a(hora: Int, minuto: Int = 0): ResumenDeHoy {
        val ahora: LocalDateTime = dia.atTime(hora, minuto)
        val hechas = mapOf(2L to listOf(ActivityLog(dia, Marca.HECHO)))
        return ResumenDeHoy(Jornadas(eventos, actividades, hechas, emptyList(), null, ahora).elementos(dia), ahora)
    }

    @Test
    fun loQueFaltaVaAntesQueLoQuePaso() {
        val nombres = a(10, 30).enOrden.map { it.nombre }
        assertEquals(listOf("Reunión", "Cita", "Cumpleaños", "Estudiar", "Clase", "Correr"), nombres)
    }

    @Test
    fun distingueLoDeEsteMomento() {
        fun ahora(resumen: ResumenDeHoy) = resumen.enOrden.filter(resumen::esAhora).map { it.nombre }
        assertEquals(emptyList<String>(), ahora(a(9, 59)))
        assertEquals(listOf("Reunión"), ahora(a(10)))
        assertEquals(emptyList<String>(), ahora(a(11)))
    }

    @Test
    fun seActualizaAlEmpezarYTerminarCadaEventoYAMedianoche() {
        assertEquals(dia.atTime(10, 0), a(9).proximoCambio)
        assertEquals(dia.atTime(11, 0), a(10).proximoCambio)
        assertEquals(dia.plusDays(1).atStartOfDay(), a(16).proximoCambio)
    }

    @Test
    fun paraIniciarEstanTodasYPrimeroLasQueFaltan() {
        assertEquals(listOf("Estudiar", "Leer", "Correr"), a(9).paraIniciar(actividades).map { it.nombre })
    }
}
