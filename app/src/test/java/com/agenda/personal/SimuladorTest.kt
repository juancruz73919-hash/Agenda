package com.agenda.personal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimuladorTest {
    private fun termina(centavos: Long, mensual: Double, cuota: Long) =
        simularCuota(centavos, mensual, cuota) as Simulacion.Termina

    @Test
    fun sinInteresSoloDivide() {
        val s = termina(100_000, 0.0, 30_000)
        assertEquals(listOf(30_000L, 30_000L, 30_000L, 10_000L), s.cuotas.map { it.cuota })
        assertEquals(0L, s.intereses)
        assertEquals(100_000L, s.total)
        assertEquals(25_000L, cuotaPara(100_000, 0.0, 4))
    }

    @Test
    fun conInteresCuadraCadaMes() {
        // 1.000.000 al 2 % mensual en 12 meses: la cuota de la fórmula es 94.559,60.
        assertEquals(9_456_000L, cuotaPara(100_000_000, 0.02, 12))
        val s = termina(100_000_000, 0.02, 9_456_000)
        assertEquals(12, s.cuotas.size)
        assertEquals(2_000_000L, s.cuotas.first().interes)
        assertEquals(7_456_000L, s.cuotas.first().abono)
        assertEquals(0L, s.cuotas.last().resta)
        assertEquals(100_000_000L, s.cuotas.sumOf { it.abono })
        assertEquals(s.total, 100_000_000L + s.intereses)
    }

    @Test
    fun elEfectivoAnualSeConvierteAMensual() {
        assertEquals(0.02, interesMensual(26.824179, anual = true), 1e-8)
        assertEquals(0.02, interesMensual(2.0, anual = false), 1e-12)
    }

    @Test
    fun avisaSiLaCuotaNoAlcanza() {
        assertEquals(Simulacion.NuncaTermina(2_000_000), simularCuota(100_000_000, 0.02, 2_000_000))
        assertEquals(Simulacion.TardaDemasiado, simularCuota(100_000_000, 0.02, 2_000_001))
    }

    @Test
    fun laCuotaSiempreTerminaATiempo() {
        for (centavos in listOf(1L, 99L, 123_457L, 9_999_999_999_900L)) {
            for (mensual in listOf(0.0, 0.0001, 0.0217, 0.3, 10.0)) {
                for (meses in listOf(1, 2, 13, MAX_CUOTAS)) {
                    for (unidad in listOf(1L, 100L)) {
                        val cuota = cuotaPara(centavos, mensual, meses, unidad)
                        val s = simularCuota(centavos, mensual, cuota, unidad) as Simulacion.Termina
                        assertTrue("$centavos $mensual $meses", s.cuotas.size <= meses)
                    }
                }
            }
        }
    }
}
