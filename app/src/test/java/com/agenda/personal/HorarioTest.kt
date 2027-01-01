package com.agenda.personal

import com.agenda.personal.datos.Clase
import com.agenda.personal.datos.FechasPeriodo
import com.agenda.personal.datos.MarcaClase
import com.agenda.personal.datos.MarcaDeClase
import com.agenda.personal.datos.Materia
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HorarioTest {
    private val lunes = LocalDate.of(2027, 2, 1)
    private val calculo = Materia(1, "Cálculo", creditos = 4, periodo = 20271, faltasPermitidas = 2)
    private val fisica = Materia(2, "Física", creditos = 3, periodo = 20271)
    private val vieja = Materia(3, "Química", creditos = 3, periodo = 20262)
    private val deLunes = Clase(10, 1, DayOfWeek.MONDAY, 480, 600, "204")
    private val deMiercoles = Clase(11, 1, DayOfWeek.WEDNESDAY, 480, 600)
    private val deFisica = Clase(12, 2, DayOfWeek.MONDAY, 420, 480)

    /** Cuatro semanas exactas: cuatro lunes y cuatro miércoles. */
    private val fechas = FechasPeriodo(lunes, lunes.plusDays(27))

    private fun horario(vararg marcas: MarcaDeClase, clases: List<Clase> = listOf(deLunes, deMiercoles, deFisica)) =
        Horario(clases, listOf(calculo, fisica, vieja), marcas.toList(), mapOf(20271 to fechas))

    private fun marca(clase: Long?, dia: LocalDate, marca: MarcaClase = MarcaClase.FALTE) = MarcaDeClase(0, 1, clase, dia, marca)

    @Test
    fun seRepiteCadaSemanaSoloEntreLasFechasDelPeriodo() {
        val horario = horario()
        assertEquals(listOf("Física", "Cálculo · 204"), horario.en(lunes).map { it.nombre })
        assertEquals(2, horario.en(lunes.plusDays(21)).size)
        assertTrue(horario.en(lunes.minusDays(7)).isEmpty())
        assertTrue(horario.en(lunes.plusDays(28)).isEmpty())
        assertTrue(horario.en(lunes.plusDays(1)).isEmpty())
    }

    @Test
    fun cadaPeriodoTieneSusFechas() {
        val horario = horario(clases = listOf(Clase(13, 3, DayOfWeek.MONDAY, 480, 600)))
        assertTrue(horario.en(lunes).isEmpty()) // Es de 2026-2.
        assertEquals(1, horario.en(LocalDate.of(2026, 12, 28)).size) // Sin fechas elegidas, el semestre entero.
        assertEquals(LocalDate.of(2027, 6, 30), fechasPropuestas(20271).hasta)
        assertEquals(LocalDate.of(2026, 7, 1), fechasPropuestas(20262).desde)
    }

    @Test
    fun laProximaSaltaLasQueTerminaronYLasQueNoHay() {
        val horario = horario(marca(11, lunes.plusDays(2), MarcaClase.NO_HUBO))
        assertEquals("Física", horario.proxima(lunes.minusDays(3).atTime(9, 0))?.nombre)
        assertEquals(deLunes, horario.proxima(lunes.atTime(9, 59))?.clase) // La que está pasando.
        assertEquals(lunes.plusDays(7), horario.proxima(lunes.atTime(10, 0))?.fecha) // El miércoles no hay.
        assertNull(horario.proxima(fechas.hasta.atTime(12, 0)))
    }

    @Test
    fun lasFaltasSeComparanConLasClasesQueSiHubo() {
        val nada = horario().asistencia(calculo)
        assertEquals(Asistencia(0, 8, 2), nada)
        assertEquals(2 to 0, nada.quedan to nada.porcentaje)

        val algo = horario(
            marca(10, lunes), marca(11, lunes.plusDays(2)), marca(10, lunes.plusDays(7)),
            marca(11, lunes.plusDays(9), MarcaClase.NO_HUBO),
        ).asistencia(calculo)
        assertEquals(Asistencia(3, 7, 2), algo)
        assertEquals(-1 to 42, algo.quedan to algo.porcentaje) // 42,8 %, sin redondear hacia arriba.
        assertNull(horario().asistencia(fisica).quedan)
    }

    @Test
    fun unaFaltaSigueContandoAunqueSuClaseYaNoEste() {
        val quitada = marca(null, lunes.plusDays(4))
        val movida = marca(10, lunes.plusDays(1))
        val horario = horario(quitada, movida, marca(10, lunes))
        assertEquals(listOf(quitada, movida), horario.faltasSueltas(calculo))
        assertEquals(Asistencia(3, 10, 2), horario.asistencia(calculo))
    }

    @Test
    fun avisaDeLosCrucesDelMismoPeriodo() {
        val horario = horario()
        fun cruces(clase: Clase, materia: Materia = calculo) = horario.choques(clase, materia).map { it.second.nombre }
        assertEquals(listOf("Física"), cruces(deLunes.copy(inicio = 470)))
        assertTrue(cruces(deLunes).isEmpty()) // Una empieza cuando la otra termina, y no choca consigo misma.
        assertTrue(cruces(Clase(0, 3, DayOfWeek.MONDAY, 420, 480), vieja).isEmpty())
    }
}
