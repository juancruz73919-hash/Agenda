package com.agenda.personal

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TemporizadorTest {
    private val bogota = ZoneId.of("America/Bogota")
    private val inicio = Instant.parse("2026-06-02T04:50:00Z") // 11:50 p. m. del día 1 en Bogotá.
    private fun min(n: Long): Duration = Duration.ofMinutes(n)
    private fun iniciar(objetivo: Duration? = null) = Temporizador.iniciar(1, objetivo, inicio, bogota)

    @Test
    fun pausarYReanudarNoPierdeNiSumaTiempo() {
        val t = iniciar().pausar(inicio + min(10)).reanudar(inicio + min(60))
        assertEquals(min(15), t.transcurrido(inicio + min(65)))
        val sesion = t.finalizar(inicio + min(65))
        assertEquals(15 * 60L, sesion.actualDurationSeconds)
        assertEquals(inicio, sesion.startTime)
        assertEquals(inicio + min(65), sesion.endTime)
    }

    @Test
    fun terminarEnPausaAcabaAlPausar() {
        val sesion = iniciar().pausar(inicio + min(10)).finalizar(inicio + min(600))
        assertEquals(inicio + min(10), sesion.endTime)
        assertEquals(10 * 60L, sesion.actualDurationSeconds)
    }

    @Test
    fun repetirPausaOReanudacionNoCambiaNada() {
        val pausado = iniciar().pausar(inicio + min(10))
        assertEquals(pausado, pausado.pausar(inicio + min(20)))
        assertEquals(iniciar(), iniciar().reanudar(inicio + min(20)))
    }

    @Test
    fun laCuentaRegresivaAcabaASuHoraAunqueSeVeaTarde() {
        val t = iniciar(min(30)).pausar(inicio + min(10)).reanudar(inicio + min(20))
        assertEquals(inicio + min(40), t.vence)
        assertFalse(t.vencido(inicio + min(39)))
        assertEquals(min(1), t.visible(inicio + min(39)))
        assertTrue(t.vencido(inicio + min(40)))
        val sesion = t.finalizar(inicio + min(500))
        assertEquals(inicio + min(40), sesion.endTime)
        assertEquals(30 * 60L, sesion.actualDurationSeconds)
    }

    @Test
    fun alPasarDeMedianocheLaSesionEsDelDiaEnQueEmpezo() {
        assertEquals(LocalDate.of(2026, 6, 1), iniciar().finalizar(inicio + min(40)).dia)
    }

    @Test
    fun atrasarElRelojNuncaResta() {
        val t = iniciar().pausar(inicio + min(10)).reanudar(inicio + min(12))
        assertEquals(min(10), t.transcurrido(inicio - min(60)))
        val sesion = iniciar().finalizar(inicio - min(60))
        assertEquals(0L, sesion.actualDurationSeconds)
        assertEquals(inicio, sesion.endTime)
    }

    @Test
    fun escribeLosTiempos() {
        assertEquals("0:05", formatoReloj(5))
        assertEquals("25:03", formatoReloj(25 * 60 + 3))
        assertEquals("1:05:03", formatoReloj(3903))
        assertEquals("40 s", duracionCorta(40))
        assertEquals("25 min", duracionCorta(1510))
        assertEquals("1 h", duracionCorta(3600))
        assertEquals("1 h 5 min", duracionCorta(3903))
    }
}
