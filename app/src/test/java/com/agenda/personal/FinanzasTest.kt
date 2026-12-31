package com.agenda.personal

import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.TipoMovimiento
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanzasTest {
    private val salario = Categoria(1, TipoMovimiento.INGRESO, "Salario")
    private val comida = Categoria(2, TipoMovimiento.GASTO, "Alimentación")
    private val bus = Categoria(3, TipoMovimiento.GASTO, "Transporte")

    private fun mov(categoria: Categoria, centavos: Long, fecha: String, concepto: String = "x", notas: String = "") =
        Movimiento(0, "$categoria$fecha$centavos", centavos, concepto, categoria, LocalDate.parse(fecha), 600, notas)

    private val lista = listOf(
        mov(salario, 1000, "2026-01-31", "Pago de enero"),
        mov(comida, 300, "2026-02-01", "Mercado", "en la plaza"),
        mov(bus, 50, "2026-02-03", "Bus"),
        mov(comida, 200, "2026-02-03", "Almuerzo"),
        mov(salario, 400, "2026-04-10", "Extra"),
    )

    @Test
    fun sumaTotalesYMeses() {
        assertEquals(Totales(1400, 550), lista.totales())
        assertEquals(850L, lista.totales().diferencia)
        assertEquals(Totales(0, 550), lista.delMes(YearMonth.of(2026, 2)).totales())
        // El mismo mes de otro año no se mezcla.
        assertTrue(lista.delMes(YearMonth.of(2025, 2)).isEmpty())
        assertEquals(
            listOf(
                YearMonth.of(2025, 12) to Totales(0, 0),
                YearMonth.of(2026, 1) to Totales(1000, 0),
                YearMonth.of(2026, 2) to Totales(0, 550),
            ),
            lista.porMes(YearMonth.of(2026, 2), 3),
        )
    }

    @Test
    fun repartePorCategoriaDeMasAMenos() {
        assertEquals(listOf(comida to 500L, bus to 50L), lista.gastosPorCategoria())
    }

    @Test
    fun elSaldoArrastraLoAnterior() {
        fun dia(texto: String) = LocalDate.parse(texto)
        assertEquals(
            listOf(dia("2026-02-02") to 700L, dia("2026-02-03") to 450L, dia("2026-02-04") to 450L),
            lista.saldoPorDia(dia("2026-02-02"), dia("2026-02-04")),
        )
        // No empieza antes del primer movimiento.
        assertEquals(dia("2026-01-31") to 1000L, lista.saldoPorDia(dia("2025-11-01"), dia("2026-02-04")).first())
        assertTrue(lista.saldoPorDia(dia("2025-01-01"), dia("2025-02-01")).isEmpty())
        assertTrue(emptyList<Movimiento>().saldoPorDia(dia("2025-01-01"), dia("2025-02-01")).isEmpty())
    }

    @Test
    fun filtraPorTextoTipoCategoriaYFechas() {
        fun conceptos(filtro: Filtro) = lista.filtrar(filtro).map { it.concepto }
        assertEquals(lista, lista.filtrar(Filtro()))
        assertEquals(listOf("Mercado", "Almuerzo"), conceptos(Filtro(texto = " ALIMENTACION ")))
        assertEquals(listOf("Mercado"), conceptos(Filtro(texto = "plaza")))
        assertEquals(listOf("Pago de enero", "Extra"), conceptos(Filtro(tipo = TipoMovimiento.INGRESO)))
        assertEquals(listOf("Bus"), conceptos(Filtro(categoriaId = bus.id)))
        val primero = LocalDate.parse("2026-02-01")
        assertEquals(listOf("Mercado"), conceptos(Filtro(desde = primero, hasta = primero)))
    }

    @Test
    fun reconoceCategoriasRepetidas() {
        val categorias = listOf(salario, comida, bus)
        assertTrue(categorias.repite(Categoria(0, TipoMovimiento.GASTO, "alimentacion")))
        assertFalse(categorias.repite(Categoria(0, TipoMovimiento.INGRESO, "Alimentación")))
        assertFalse(categorias.repite(comida)) // Dejarle el mismo nombre no es repetirla.
    }

    @Test
    fun elEjeIncluyeElCeroYCubreLosDatos() {
        assertEquals(listOf(0L, 50_000L, 100_000L, 150_000L), marcasDeEje(0, 130_000))
        assertEquals(listOf(0L, 100L), marcasDeEje(0, 0))
        listOf(-7_300L to 21_000L, -500L to -100L, 0L to 1L, 0L to 99_999_999_999_00L).forEach { (menor, mayor) ->
            val marcas = marcasDeEje(menor, mayor)
            assertTrue(0L in marcas)
            assertTrue(marcas.first() <= menor && marcas.last() >= mayor)
            assertTrue(marcas.size in 2..7)
        }
    }
}
