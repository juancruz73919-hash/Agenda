package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TimerSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RachasTest {
    /** Lunes 1 de junio de 2026. */
    private val lunes = LocalDate.of(2026, 6, 1)
    private val lmv = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
    private val diario = DayOfWeek.entries.toSet()

    /** El día número [n] de junio, para leer las pruebas como un calendario. */
    private fun junio(n: Int) = lunes.withDayOfMonth(n)
    private fun dias(vararg n: Int): Set<LocalDate> = n.map { junio(it) }.toSet()

    private fun calcular(
        hoy: Int,
        hechos: Set<LocalDate>,
        descansos: Set<LocalDate> = emptySet(),
        tocan: Set<DayOfWeek> = diario,
        gracia: Int = 0,
    ) = calcularRachas(lunes, junio(hoy), hechos, descansos) { Regla(lunes, tocan, 0, gracia) }

    @Test
    fun losDiasQueNoTocanNoRompenLaRacha() {
        val r = calcular(hoy = 9, hechos = dias(1, 3, 5, 8), tocan = lmv)
        assertEquals(4, r.currentStreak)
        assertEquals(CompletionRate(4, 4), r.monthlyCompletionRate)
        assertEquals(EstadoDia.LIBRE, r.dias[junio(2)])
    }

    @Test
    fun hacerlaUnDiaQueNoTocaNoSumaNiCuenta() {
        val r = calcular(hoy = 3, hechos = dias(1, 2, 3), tocan = lmv)
        assertEquals(2, r.currentStreak)
        assertEquals(CompletionRate(2, 2), r.monthlyCompletionRate)
        assertEquals(EstadoDia.HECHO, r.dias[junio(2)])
    }

    @Test
    fun hoyPendienteNoCuentaComoFallo() {
        val r = calcular(hoy = 4, hechos = dias(1, 2, 3))
        assertEquals(3, r.currentStreak)
        assertEquals(CompletionRate(3, 3), r.monthlyCompletionRate)
        assertEquals(EstadoDia.PENDIENTE, r.dias[junio(4)])
        assertEquals(4, calcular(hoy = 4, hechos = dias(1, 2, 3, 4)).currentStreak)
    }

    @Test
    fun sinGraciaUnFalloReiniciaYQuedaLaMejor() {
        val r = calcular(hoy = 6, hechos = dias(1, 2, 3, 5, 6))
        assertEquals(2, r.currentStreak)
        assertEquals(3, r.bestStreak)
        assertEquals(CompletionRate(5, 6), r.monthlyCompletionRate)
        assertEquals(83, r.monthlyCompletionRate.porcentaje)
    }

    @Test
    fun elDescansoNiSumaNiRompeNiBajaElPorcentaje() {
        val r = calcular(hoy = 4, hechos = dias(1, 2, 4), descansos = dias(3))
        assertEquals(3, r.currentStreak)
        assertEquals(CompletionRate(3, 3), r.monthlyCompletionRate)
    }

    @Test
    fun laGraciaPerdonaUnFalloCadaTantosDias() {
        // Falla el 3 (perdonado) y el 10, justo 7 días después (perdonado también).
        val r = calcular(hoy = 11, hechos = dias(1, 2, 4, 5, 6, 7, 8, 9, 11), gracia = 7)
        assertEquals(9, r.currentStreak)
        assertEquals(CompletionRate(9, 11), r.monthlyCompletionRate)
        assertEquals(EstadoDia.PERDONADO, r.dias[junio(3)])

        // Falla el 3 y el 9, a 6 días: el segundo sí rompe.
        val s = calcular(hoy = 11, hechos = dias(1, 2, 4, 5, 6, 7, 8, 10, 11), gracia = 7)
        assertEquals(2, s.currentStreak)
        assertEquals(7, s.bestStreak)
        assertEquals(EstadoDia.FALLO, s.dias[junio(9)])
    }

    @Test
    fun laGraciaNoSeGastaSinRacha() {
        val r = calcular(hoy = 5, hechos = dias(3, 5), gracia = 7)
        assertEquals(EstadoDia.FALLO, r.dias[junio(1)])
        assertEquals(EstadoDia.PERDONADO, r.dias[junio(4)])
        assertEquals(2, r.currentStreak)
    }

    @Test
    fun laSemanaEmpiezaElDomingoYElMesElUno() {
        val r = calcularRachas(junio(1).minusDays(3), junio(9), dias(7, 9), emptySet()) {
            Regla(lunes, diario, 0, 0)
        }
        assertEquals(CompletionRate(2, 3), r.weeklyCompletionRate) // 7, 8 y 9.
        assertEquals(CompletionRate(2, 9), r.monthlyCompletionRate)
    }

    @Test
    fun sinDiasNoHayPorcentaje() {
        val r = calcular(hoy = 1, hechos = emptySet())
        assertEquals(0, r.currentStreak)
        assertNull(r.monthlyCompletionRate.porcentaje)
    }

    private fun sesion(dia: LocalDate, minutos: Long) = TimerSession(
        actividadId = 1,
        dia = dia,
        zona = ZoneOffset.UTC,
        startTime = Instant.EPOCH,
        endTime = Instant.EPOCH,
        actualDurationSeconds = minutos * 60,
    )

    private fun actividad(vararg reglas: Regla) =
        Actividad(1, "Correr", ColorEvento.ROJO, null, lunes, reglas.toList())

    @Test
    fun cuentaLoMarcadoAManoYLasSesionesQueLleganAlMinimo() {
        val correr = actividad(Regla(lunes, diario, 5 * 60, 0))
        val registros = listOf(
            ActivityLog(junio(1), Marca.HECHO),
            ActivityLog(junio(2), sesiones = listOf(sesion(junio(2), 5))),
            ActivityLog(junio(3), sesiones = listOf(sesion(junio(3), 4))),
        )
        val r = correr.rachas(registros, junio(4))
        assertEquals(2, r.bestStreak)
        assertEquals(EstadoDia.FALLO, r.dias[junio(3)])
    }

    @Test
    fun editarAyerRecalculaLaRacha() {
        val correr = actividad(Regla(lunes, diario, 0, 0))
        val sinAyer = listOf(1, 2, 4).map { ActivityLog(junio(it), Marca.HECHO) }
        assertEquals(1, correr.rachas(sinAyer, junio(4)).currentStreak)
        assertEquals(4, correr.rachas(sinAyer + ActivityLog(junio(3), Marca.HECHO), junio(4)).currentStreak)
    }

    @Test
    fun marcarUnDiaAnteriorALaCreacionTambienCuenta() {
        val correr = actividad(Regla(lunes, diario, 0, 0))
        val hechos = listOf(lunes.minusDays(1), lunes).map { ActivityLog(it, Marca.HECHO) }
        assertEquals(2, correr.rachas(hechos, lunes).currentStreak)
    }

    @Test
    fun cambiarLaReglaNoReescribeElPasado() {
        // Lunes, miércoles y viernes la primera semana; a diario y con mínimo de 20 min desde el 8.
        val correr = actividad(Regla(lunes, lmv, 5 * 60, 0), Regla(junio(8), diario, 20 * 60, 0))
        val registros = listOf(1, 3, 5).map {
            ActivityLog(junio(it), sesiones = listOf(sesion(junio(it), 10)))
        } + ActivityLog(junio(8), sesiones = listOf(sesion(junio(8), 25)))
        assertEquals(4, correr.rachas(registros, junio(8)).currentStreak)
    }
}
