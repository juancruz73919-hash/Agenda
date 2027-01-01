package com.agenda.personal

import android.content.Context
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.CuentaDinero
import com.agenda.personal.datos.Deuda
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.datos.Traslado
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class CuentasDineroTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val ajustes = contexto.getSharedPreferences("prueba", Context.MODE_PRIVATE)
    private var base = BaseDatos(contexto)
    private var almacen = AlmacenFinanzas(base, ajustes)
    private val dia = LocalDate.of(2026, 6, 1)

    private fun mov(operacion: String, categoria: String, centavos: Long, cuenta: Long? = null) = Movimiento(
        0, operacion, centavos, operacion, almacen.categorias().single { it.nombre == categoria }, dia, 600, cuentaId = cuenta,
    )
    private fun cuenta(nombre: String) = almacen.cuentasDinero().single { it.nombre == nombre }.id
    private fun saldos() = saldosPorCuenta(almacen.movimientos(), almacen.traslados())

    @After
    fun cerrar() = base.close()

    @Test
    fun empiezanApagadasYAlEncenderlasNoCambiaElSaldo() {
        almacen.guardar(mov("sueldo", "Salario", 100_000))
        assertFalse(almacen.cuentasSeparadas)
        assertTrue(almacen.cuentasDinero().isEmpty())

        almacen.separarCuentas(true)
        assertEquals(listOf("Efectivo", "Nequi", "Banco"), almacen.cuentasDinero().map { it.nombre })
        assertEquals(mapOf<Long?, Long>(null to 100_000L), saldos())

        // Lo que tenía cuenta la conserva al apagarlas y volver a encenderlas.
        almacen.guardar(mov("bus", "Transporte", 3_000, cuenta("Nequi")))
        almacen.separarCuentas(false)
        assertEquals(97_000L, almacen.movimientos().saldo())
        almacen.separarCuentas(true)
        assertEquals(3, almacen.cuentasDinero().size)
        assertEquals(-3_000L, saldos()[cuenta("Nequi")])
        assertTrue(AlmacenFinanzas(base, ajustes).cuentasSeparadas)
    }

    @Test
    fun pasarDineroYBorrarCuentasNoCambiaElTotal() {
        almacen.separarCuentas(true)
        val nequi = cuenta("Nequi")
        val banco = cuenta("Banco")
        almacen.guardar(mov("sueldo", "Salario", 100_000, banco))
        val paso = Traslado(0, "t", banco, nequi, 40_000, dia)
        almacen.guardarTraslado(paso)
        almacen.guardarTraslado(paso)
        almacen.guardarTraslado(Traslado(0, "u", nequi, null, 10_000, dia))
        assertEquals(mapOf(banco to 60_000L, nequi to 30_000L, null to 10_000L), saldos())

        almacen.borrarCuenta(nequi)
        assertEquals(mapOf(banco to 60_000L, null to 40_000L), saldos())
        almacen.borrarCuenta(banco)
        assertEquals(mapOf<Long?, Long>(null to 100_000L), saldos())
        assertTrue(almacen.traslados().isEmpty())
        assertEquals(100_000L, almacen.movimientos().saldo())
    }

    @Test
    fun cambiarUnMovimientoCambiaSuCuenta() {
        almacen.separarCuentas(true)
        almacen.guardar(mov("sueldo", "Salario", 100_000, cuenta("Banco")))
        val guardado = almacen.movimientos().single()
        almacen.guardar(guardado.copy(centavos = 50_000))
        assertEquals(mapOf<Long?, Long>(cuenta("Banco") to 50_000L), saldos())
        almacen.guardar(guardado.copy(cuentaId = cuenta("Efectivo")))
        assertEquals(mapOf<Long?, Long>(cuenta("Efectivo") to 100_000L), saldos())
        almacen.guardar(guardado.copy(cuentaId = null))
        assertNull(almacen.movimientos().single().cuentaId)
        assertEquals(1, almacen.movimientos().filtrar(Filtro()).size)
        assertTrue(almacen.movimientos().filtrar(Filtro(cuentaId = cuenta("Banco"))).isEmpty())
        almacen.borrar(guardado.id)
        assertTrue(almacen.movimientos().isEmpty())
    }

    @Test
    fun lasDeudasTambienTienenCuenta() {
        almacen.separarCuentas(true)
        almacen.guardarDeuda(Deuda(0, SentidoDeuda.DEBO, "Ana", "", 50_000, dia, cuentaId = cuenta("Nequi")))
        val deuda = almacen.deudas().single()
        assertEquals(cuenta("Nequi"), deuda.cuentaId)
        almacen.abonar(deuda, "a", 20_000, dia, cuenta("Efectivo"))
        almacen.guardarDeuda(deuda.copy(persona = "Ana María"))
        assertEquals(mapOf<Long?, Long>(cuenta("Nequi") to 50_000L, cuenta("Efectivo") to -20_000L), saldos())
    }

    @Test
    fun laActualizacionDesdeLaBase19ConservaLosMovimientos() {
        almacen.guardar(mov("sueldo", "Salario", 100_000))
        base.writableDatabase.volverALaVersion(19)
        base.close()
        base = BaseDatos(contexto)
        almacen = AlmacenFinanzas(base, ajustes)
        assertEquals(100_000L, almacen.movimientos().saldo())
        assertFalse(almacen.cuentasSeparadas)
        almacen.separarCuentas(true)
        almacen.guardar(mov("bus", "Transporte", 1_000, cuenta("Efectivo")))
        assertEquals(99_000L, saldos().values.sum())
    }

    @Test
    fun noRepiteNombres() {
        val cuentas = listOf(CuentaDinero(1, "Débito"))
        assertTrue(cuentas.repite(CuentaDinero(nombre = "debito")))
        assertFalse(cuentas.repite(CuentaDinero(1, "debito")))
    }
}
