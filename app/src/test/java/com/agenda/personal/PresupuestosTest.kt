package com.agenda.personal

import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.Frecuencia
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.Presupuesto
import com.agenda.personal.datos.TipoMovimiento
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresupuestosTest {
    private val comida = Categoria(1, TipoMovimiento.GASTO, "Comida")
    private val bus = Categoria(2, TipoMovimiento.GASTO, "Bus")
    private val salario = Categoria(3, TipoMovimiento.INGRESO, "Salario")
    private val dia = LocalDate.of(2026, 6, 15)
    private val junio = YearMonth.of(2026, 6)

    private fun mov(operacion: String, categoria: Categoria, centavos: Long, fecha: LocalDate = dia) =
        Movimiento(0, operacion, centavos, operacion, categoria, fecha, 600)

    private fun pago(frecuencia: Frecuencia, desde: LocalDate) =
        PagoFijo(1, "Pago", 100, comida, frecuencia, desde)

    @Test
    fun soloCuentaLosGastosDeEsaCategoriaEnEseMes() {
        val limites = listOf(Presupuesto(bus, 1000), Presupuesto(comida, 1000))
        val movimientos = listOf(
            mov("a", comida, 700), mov("b", comida, 100), mov("c", comida, 900, dia.minusMonths(1)),
            mov("d", bus, 100), mov("e", salario, 5000),
        )
        val (primero, segundo) = limites.estados(movimientos, junio)
        assertEquals(EstadoPresupuesto(comida, 1000, 800), primero)
        assertTrue(primero.casi)
        assertEquals(EstadoPresupuesto(bus, 1000, 100), segundo)
        assertFalse(segundo.casi)
    }

    @Test
    fun llegarAlLimiteNoEsPasarse() {
        assertFalse(EstadoPresupuesto(comida, 1000, 1000).pasado)
        val pasado = EstadoPresupuesto(comida, 1000, 1001)
        assertTrue(pasado.pasado)
        assertFalse(pasado.casi)
        assertEquals(-1L, pasado.restante)
    }

    @Test
    fun loQueQuedaAlEscribirUnGastoNoLoCuentaDosVeces() {
        val limites = listOf(Presupuesto(comida, 1000))
        val movimientos = listOf(mov("a", comida, 700))
        assertEquals(-100L, limites.restanteCon(mov("nuevo", comida, 400), movimientos))
        assertEquals(600L, limites.restanteCon(mov("a", comida, 400), movimientos))
        assertEquals(600L, limites.restanteCon(mov("nuevo", comida, 400, dia.plusMonths(1)), movimientos))
        assertNull(limites.restanteCon(mov("nuevo", bus, 400), movimientos))
        assertNull(limites.restanteCon(mov("nuevo", salario, 400), movimientos))
    }

    @Test
    fun unPagoDelDia31VuelveAl31DespuesDeFebrero() {
        val pago = pago(Frecuencia.MENSUAL, LocalDate.of(2027, 1, 31))
        assertEquals(
            listOf(LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31), LocalDate.of(2027, 4, 30)),
            pago.cobrosDesde(LocalDate.of(2027, 2, 28)).take(3).toList(),
        )
    }

    @Test
    fun cadaFrecuenciaSaltaLoSuyo() {
        val esperados = mapOf(
            Frecuencia.SEMANAL to dia.plusWeeks(1),
            Frecuencia.MENSUAL to dia.plusMonths(1),
            Frecuencia.BIMESTRAL to dia.plusMonths(2),
            Frecuencia.TRIMESTRAL to dia.plusMonths(3),
            Frecuencia.ANUAL to dia.plusYears(1),
        )
        esperados.forEach { (frecuencia, segundo) ->
            val pago = pago(frecuencia, dia)
            assertEquals(dia, pago.cobrosDesde(dia.minusYears(1)).first())
            assertEquals(segundo, pago.cobrosDesde(dia.plusDays(1)).first())
            assertEquals(segundo, pago.cobrosDesde(segundo).first())
        }
    }

    @Test
    fun elPendienteEsElMasAntiguoSinRegistrar() {
        val pago = pago(Frecuencia.SEMANAL, dia)
        val resueltos = setOf(dia, dia.plusWeeks(2))
        assertEquals(dia.plusWeeks(1), pago.pendiente(resueltos))
        assertEquals(2, pago.sinRegistrar(resueltos, dia.plusWeeks(3)))
        assertEquals(0, pago.sinRegistrar(resueltos, dia))
    }

    @Test
    fun elGastoNuncaQuedaEnElFuturo() {
        val pago = pago(Frecuencia.MENSUAL, dia)
        assertEquals(dia.minusDays(3), pago.movimiento(dia, dia.minusDays(3).atTime(8, 30)).fecha)
        val tarde = pago.movimiento(dia, dia.plusDays(3).atTime(8, 30))
        assertEquals(dia, tarde.fecha)
        assertEquals(510, tarde.minuto)
    }
}
