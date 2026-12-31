package com.agenda.personal

import com.agenda.personal.datos.Escala
import com.agenda.personal.datos.Evaluacion
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Materia
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UniversidadTest {
    private val hoy = LocalDate.of(2026, 9, 1)

    /** Una materia con sus evaluaciones: porcentaje y nota en centésimas. */
    private fun materia(vararg notas: Pair<Int, Int?>, creditos: Int = 3) = EstadoMateria(
        Materia(1, "Cálculo", creditos = creditos, periodo = 20262),
        notas.mapIndexed { i, (porcentaje, nota) ->
            Evaluacion(i + 1L, 1, "E$i", porcentaje = porcentaje, nota = nota)
        },
        Escala(),
    )

    @Test
    fun elPromedioUsaSoloLoCalificado() {
        val estado = materia(3000 to 400, 2000 to 250, 5000 to null)
        assertEquals(5000, estado.evaluado)
        assertEquals(340, estado.promedio)
        // Lleva 1,7 de los 3,0: le faltan 1,3 en la mitad que queda.
        assertEquals(Situacion.Necesita(260, 5000), estado.situacion)
        assertEquals(3000, estado.copy(evaluaciones = estado.evaluaciones.drop(1)).disponible(salvo = 0))
        assertEquals(5000, estado.disponible(salvo = 3))
    }

    @Test
    fun laNotaQueFaltaSiempreAlcanza() {
        // 3,0 exactos necesitarían 3,1428… en el 70 %: se pide 3,15.
        val estado = materia(3000 to 266)
        assertEquals(Situacion.Necesita(315, 7000), estado.situacion)
        assertEquals(Situacion.Aprobada, materia(3000 to 266, 7000 to 315).situacion)
        assertEquals(Situacion.Perdida, materia(3000 to 266, 7000 to 314).situacion)
    }

    @Test
    fun distingueLoSeguroLoImposibleYLoTerminado() {
        assertEquals(Situacion.SinNotas, materia().situacion)
        assertEquals(Situacion.SinNotas, materia(0 to 500).situacion) // Sin porcentaje no cuenta.
        assertEquals(Situacion.Asegurada, materia(6000 to 500).situacion)
        assertEquals(Situacion.NoAlcanza, materia(6000 to 100).situacion)
        assertEquals(Situacion.Necesita(500, 5000), materia(5000 to 100).situacion)
        val tercios = materia(3300 to 300, 3300 to 300, 3300 to 300)
        assertEquals(300 to Situacion.Aprobada, tercios.promedio to tercios.situacion)
        val casi = materia(9960 to 300, 40 to 200) // 2,996
        assertEquals(299 to Situacion.Perdida, casi.promedio to casi.situacion)
    }

    @Test
    fun elPromedioDelPeriodoPesaPorCreditos() {
        val materias = listOf(
            materia(10_000 to 400, creditos = 4),
            materia(5000 to 300, creditos = 1),
            materia(5000 to null, creditos = 10), // Aún no tiene notas.
            materia(10_000 to 100, creditos = 0),
        )
        assertEquals(380, materias.promedio())
        assertNull(materias.drop(2).promedio())
        assertNull(emptyList<EstadoMateria>().promedio())
    }

    @Test
    fun lasProximasVanEnOrdenYSinLasCalificadas() {
        fun el(dias: Long, inicio: Int = 480, nota: Int? = null, todoElDia: Boolean = false) = Evaluacion(
            id = dias * 10_000 + inicio, materiaId = 1, nombre = "", nota = nota,
            evento = Evento(fecha = hoy.plusDays(dias), inicio = inicio, fin = inicio + 60, todoElDia = todoElDia),
        )
        val esperadas = listOf(el(0), el(3, 700, todoElDia = true), el(3, 600), el(9))
        val otras = listOf(el(-1), el(4, nota = 300), Evaluacion(5, 1, "Sin fecha"))
        val estado = materia().copy(evaluaciones = esperadas.reversed() + otras)
        assertEquals(esperadas, listOf(estado).proximas(hoy).map { it.evaluacion })
    }

    @Test
    fun escribeNotasYPeriodos() {
        assertEquals(listOf("4,0", "3,5", "3,75", "3,05"), listOf(400, 350, 375, 305).map { centesimas(it) })
        assertEquals(listOf("30", "33,33"), listOf(3000, 3333).map { centesimas(it, conDecimal = false) })
        assertEquals("2026-1", nombreDelPeriodo(LocalDate.of(2026, 6, 30).periodo()))
        assertEquals("2026-2", nombreDelPeriodo(LocalDate.of(2026, 7, 1).periodo()))
    }
}
