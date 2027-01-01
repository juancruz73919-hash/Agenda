package com.agenda.personal

import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.Deuda
import com.agenda.personal.datos.Frecuencia
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.datos.TipoMovimiento
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProyeccionTest {
    private val hoy = LocalDate.of(2026, 6, 20)
    private val salario = Categoria(1, TipoMovimiento.INGRESO, "Salario")
    private val comida = Categoria(2, TipoMovimiento.GASTO, "Comida")

    private fun mov(categoria: Categoria, pesos: Long, fecha: LocalDate, operacion: String = "x", deuda: Long? = null) =
        Movimiento(0, operacion, pesos * 100, "", categoria, fecha, 0, deudaId = deuda)

    private fun proyectar(
        movimientos: List<Movimiento>,
        apartado: Long = 0,
        pagos: List<PagoFijo> = emptyList(),
        resueltos: Map<Long, Set<LocalDate>> = emptyMap(),
        deudas: List<Deuda> = emptyList(),
        dia: LocalDate = hoy,
    ) = proyectar(dia, movimientos, apartado, pagos, resueltos, deudas.conAbonos(movimientos))

    @Test
    fun sumaElRitmoYLoQueFaltaPorPagar() {
        val movimientos = listOf(
            mov(salario, 2_000_000, hoy.minusDays(60)),
            mov(comida, 300_000, hoy.minusDays(29)),
            mov(comida, 900_000, hoy.minusDays(30)), // Ya no cuenta para el ritmo.
            mov(comida, 100_000, hoy, "cobro-1-2026-06-05"),
            mov(comida, 100_000, hoy, "meta-1"),
            mov(comida, 100_000, hoy, deuda = 9),
        )
        val pagos = listOf(
            PagoFijo(1, "Arriendo", 10_000_000, comida, Frecuencia.MENSUAL, LocalDate.of(2026, 6, 5)),
            PagoFijo(2, "Internet", 5_000_000, comida, Frecuencia.MENSUAL, LocalDate.of(2026, 6, 25)),
            PagoFijo(3, "Seguro", 5_000_000, comida, Frecuencia.ANUAL, LocalDate.of(2026, 7, 1)),
        )
        val deudas = listOf(
            Deuda(1, SentidoDeuda.DEBO, "Ana", "", 2_000_000, hoy, vence = LocalDate.of(2026, 6, 30)),
            Deuda(2, SentidoDeuda.DEBO, "Luis", "", 2_000_000, hoy, vence = LocalDate.of(2026, 7, 1)),
            Deuda(3, SentidoDeuda.DEBO, "Eva", "", 2_000_000, hoy),
            Deuda(4, SentidoDeuda.ME_DEBEN, "Leo", "", 2_000_000, hoy, vence = hoy),
        )
        val p = proyectar(movimientos, 10_000_000, pagos, mapOf(1L to setOf(LocalDate.of(2026, 6, 5))), deudas)
        assertEquals(40_000_000L, p.disponible) // 500.000 menos 100.000 apartados.
        assertEquals(5_000_000L, p.fijos)
        assertEquals(2_000_000L, p.deudas)
        assertEquals(1_000_000L, p.porDia)
        assertEquals(10, p.dias)
        assertEquals(23_000_000L, p.final())
        assertEquals(33_000_000L, p.final(10_000_000))
        assertEquals(3_000_000L, p.puedeGastar()) // 330.000 entre 11 días, contando hoy.
        assertFalse(p.pocosDatos)
    }

    @Test
    fun conPocosDiasNoSeDisparaElRitmo() {
        val p = proyectar(listOf(mov(salario, 100_000, hoy), mov(comida, 70_000, hoy)))
        assertTrue(p.pocosDatos)
        assertEquals(1_000_000L, p.porDia)
        assertEquals(-7_000_000L, p.final())
    }

    @Test
    fun elUltimoDiaYLoQueNoAlcanza() {
        val fin = LocalDate.of(2026, 6, 30)
        val p = proyectar(listOf(mov(salario, 100_000, fin)), dia = fin)
        assertEquals(0, p.dias)
        assertEquals(10_000_000L, p.final())
        assertEquals(10_000_000L, p.puedeGastar())
        val sin = proyectar(
            listOf(mov(salario, 100_000, fin)), dia = fin,
            pagos = listOf(PagoFijo(1, "Arriendo", 30_000_000, comida, Frecuencia.MENSUAL, fin)),
        )
        assertEquals(-20_000_000L, sin.libre())
        assertEquals(0L, sin.puedeGastar())
    }
}
