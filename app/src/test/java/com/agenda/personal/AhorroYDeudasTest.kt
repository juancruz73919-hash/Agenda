package com.agenda.personal

import android.content.Context
import android.database.SQLException
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.Aporte
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Deuda
import com.agenda.personal.datos.MetaAhorro
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.Presupuesto
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.datos.TipoMovimiento
import java.time.LocalDate
import java.time.YearMonth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AhorroYDeudasTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val ajustes = contexto.getSharedPreferences("prueba", Context.MODE_PRIVATE)
    private val base by lazy { BaseDatos(contexto) }
    private val almacen by lazy { AlmacenFinanzas(base, ajustes) }
    private val dia = LocalDate.of(2026, 6, 1)

    private fun metas() = almacen.metas().conAportes(almacen.aportes())
    private fun deudas() = almacen.deudas().conAbonos(almacen.movimientos())
    private fun saldo() = almacen.movimientos().saldo()
    private fun ganar(centavos: Long) = almacen.guardar(
        Movimiento(0, "sueldo", centavos, "Sueldo", almacen.categorias().first(), dia, 600),
    )
    private fun meta(centavos: Long = 100_000, fecha: LocalDate? = null): Long {
        almacen.guardarMeta(MetaAhorro(nombre = "Viaje", centavos = centavos, fecha = fecha))
        return almacen.metas().last().id
    }
    private fun prestar(deuda: Deuda = Deuda(0, SentidoDeuda.ME_DEBEN, "Laura", "", 50_000, dia)): Deuda {
        almacen.guardarDeuda(deuda)
        return almacen.deudas().last()
    }

    @After
    fun cerrar() = base.close()

    @Test
    fun apartarNoCambiaElSaldoNiLosGastos() {
        ganar(80_000)
        val id = meta()
        almacen.guardarAporte(Aporte(0, "a", id, 30_000, dia))
        almacen.guardarAporte(Aporte(0, "a", id, 30_000, dia)) // Dos toques seguidos.
        almacen.guardarAporte(Aporte(0, "b", id, -10_000, dia.plusDays(1)))
        val estado = metas().single()
        assertEquals(20_000L, estado.apartado)
        assertEquals(80_000L, estado.falta)
        assertEquals(listOf("b", "a"), estado.aportes.map { it.operacion })
        assertEquals(80_000L, saldo())
        assertEquals(Totales(80_000, 0), almacen.movimientos().totales())
        almacen.borrarMeta(id)
        assertEquals(0L, metas().apartado())
        assertTrue(almacen.aportes().isEmpty())
    }

    @Test
    fun comprarLaMetaLiberaLoApartadoYBorrarElGastoLaReabre() {
        ganar(200_000)
        val id = meta()
        almacen.guardarAporte(Aporte(0, "a", id, 100_000, dia))
        assertTrue(metas().single().alcanzada)
        val gasto = metas().single().gasto(almacen.categorias(), dia.atTime(9, 0))
        assertEquals(100_000L, gasto.centavos)
        almacen.comprarMeta(id, gasto.copy(centavos = 90_000))
        assertTrue(metas().single().comprada)
        assertEquals(0L, metas().apartado())
        assertEquals(110_000L, saldo())
        // Cambiarle el nombre no la vuelve a abrir.
        almacen.guardarMeta(almacen.metas().single().copy(nombre = "Playa"))
        assertTrue(metas().single().comprada)

        almacen.borrar(almacen.movimientos().single { it.operacion == gasto.operacion }.id)
        assertFalse(metas().single().comprada)
        assertEquals(100_000L, metas().apartado())
    }

    @Test
    fun calculaCuantoApartarAlMes() {
        fun porMes(centavos: Long, fecha: LocalDate?) =
            EstadoMeta(MetaAhorro(1, "Viaje", centavos, fecha), emptyList()).porMes(dia)
        assertEquals(20_000L, porMes(120_000, dia.plusMonths(6)))
        assertEquals(33_400L, porMes(100_000, dia.plusMonths(3))) // Tres veces eso alcanza.
        assertEquals(100_000L, porMes(100_000, dia.plusDays(5)))
        assertEquals(100_000L, porMes(100_000, dia))
        assertNull(porMes(100_000, dia.minusDays(1)))
        assertNull(porMes(100_000, null))
        val finDeAno = LocalDate.of(2026, 12, 31)
        val meta = MetaAhorro(1, "Viaje", 120_000, LocalDate.of(2027, 6, 30))
        assertEquals(20_000L, EstadoMeta(meta, emptyList()).porMes(finDeAno))
    }

    @Test
    fun prestarMueveElSaldoPeroNoEsUnGasto() {
        ganar(200_000)
        val deuda = prestar()
        assertEquals(150_000L, saldo())
        assertEquals(Totales(200_000, 0), almacen.movimientos().totales())
        assertEquals(-50_000L, almacen.movimientos().deDeudas())
        val prestamo = almacen.movimientos().single { it.deudaId == deuda.id }
        assertEquals("Préstamo a Laura", prestamo.concepto)
        // Tampoco cuenta en los límites, aunque su categoría tenga uno.
        val limite = Presupuesto(prestamo.categoria, 10_000)
        assertEquals(0L, listOf(limite).estados(almacen.movimientos(), YearMonth.from(dia)).single().gastado)

        almacen.abonar(deuda, "x", 20_000, dia.plusDays(3))
        almacen.abonar(deuda, "x", 20_000, dia.plusDays(3)) // Dos toques seguidos.
        assertEquals(170_000L, saldo())
        assertEquals(30_000L, deudas().single().resta)
        assertEquals(30_000L, deudas().porPagar(SentidoDeuda.ME_DEBEN))
        assertEquals(0L, deudas().porPagar(SentidoDeuda.DEBO))
        almacen.abonar(deuda, "y", 30_000, dia.plusDays(4))
        assertFalse(deudas().single().pendiente)
        assertEquals(200_000L, saldo())
        assertEquals(Totales(200_000, 0), almacen.movimientos().totales())
    }

    @Test
    fun loQueDeboEntraAlSaldoYSalePagandolo() {
        val deuda = prestar(Deuda(0, SentidoDeuda.DEBO, "Banco", "Moto", 90_000, dia))
        assertEquals(90_000L, saldo())
        almacen.abonar(deuda, "x", 40_000, dia)
        assertEquals(50_000L, saldo())
        assertEquals(50_000L, deudas().porPagar(SentidoDeuda.DEBO))
        assertEquals(
            setOf("Préstamo de Banco" to TipoMovimiento.INGRESO, "Abono a Banco" to TipoMovimiento.GASTO),
            almacen.movimientos().map { it.concepto to it.tipo }.toSet(),
        )
        assertEquals(2, almacen.categorias().count { it.nombre == "Préstamos" })
    }

    @Test
    fun editarLaDeudaPoneAlDiaSusMovimientos() {
        val deuda = prestar()
        almacen.abonar(deuda, "x", 10_000, dia)
        almacen.guardarDeuda(deuda.copy(persona = "Ana", centavos = 70_000, vence = dia.plusDays(9)))
        assertEquals(-60_000L, saldo())
        assertEquals(setOf("Préstamo a Ana", "Abono de Ana"), almacen.movimientos().map { it.concepto }.toSet())

        // Una deuda de antes de usar la app no movió el saldo, pero lo que se paga sí.
        almacen.guardarDeuda(almacen.deudas().single().copy(enSaldo = false))
        assertFalse(almacen.deudas().single().enSaldo)
        assertEquals(10_000L, saldo())
        assertEquals(60_000L, deudas().single().resta)
    }

    @Test
    fun terminarNoCambiaElSaldoYBorrarQuitaTodo() {
        ganar(200_000)
        val deuda = prestar()
        almacen.abonar(deuda, "x", 10_000, dia)
        almacen.guardarDeuda(deuda.copy(cerrada = true))
        assertEquals(0L, deudas().porPagar(SentidoDeuda.ME_DEBEN))
        assertEquals(40_000L, deudas().single().resta)
        assertEquals(160_000L, saldo())

        almacen.borrarDeuda(deuda.id)
        assertEquals("Sueldo", almacen.movimientos().single().concepto)
        assertTrue(almacen.deudas().isEmpty())
    }

    @Test
    fun borrarLaCategoriaDePrestamosNoLosConvierteEnGastos() {
        val deuda = prestar()
        almacen.borrarCategoria(almacen.categorias().single { it.nombre == "Préstamos" })
        assertEquals(Totales(0, 0), almacen.movimientos().totales())
        assertEquals(deuda.id, almacen.movimientos().single().deudaId)
        almacen.abonar(deuda, "x", 10_000, dia)
        assertEquals(40_000L, deudas().single().resta)
    }

    @Test
    fun rechazaCantidadesInvalidas() {
        assertThrows(SQLException::class.java) { prestar(Deuda(0, SentidoDeuda.DEBO, "Ana", "", 0, dia)) }
        assertThrows(SQLException::class.java) { meta(0) }
        assertTrue(almacen.deudas().isEmpty() && almacen.movimientos().isEmpty())
    }

    @Test
    fun ordenaPorFechaDePago() {
        fun deuda(persona: String, vence: LocalDate?) =
            EstadoDeuda(Deuda(0, SentidoDeuda.DEBO, persona, "", 1, dia, vence = vence), emptyList())
        val lista = listOf(deuda("Sin fecha", null), deuda("Después", dia.plusDays(2)), deuda("Antes", dia))
        assertEquals(listOf("Antes", "Después", "Sin fecha"), lista.porFecha().map { it.deuda.persona })
    }

    /**
     * Cuenta regresiva, rutinas y listas rápidas se hicieron a la vez con las bases 11, 12 y 14. Venga de
     * la que venga, la base conserva los movimientos y tiene estas tablas.
     */
    @Test
    fun actualizaDesdeLaBase10YDesdeLasOtrasPruebas() {
        ganar(200_000)
        for (version in listOf(10, 11, 12, 13)) {
            base.writableDatabase.volverALaVersion(10)
            base.writableDatabase.version = version
            base.close()
            assertEquals(200_000L, saldo())
            assertTrue(almacen.metas().isEmpty() && almacen.deudas().isEmpty())
            meta()
            prestar()
            assertEquals(150_000L, saldo())
            almacen.borrarDeuda(almacen.deudas().single().id)
        }
    }
}
