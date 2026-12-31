package com.agenda.personal

import android.content.Context
import android.database.SQLException
import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.Frecuencia
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.Presupuesto
import com.agenda.personal.datos.TipoMovimiento
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlmacenFinanzasTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val ajustes = contexto.getSharedPreferences("prueba", Context.MODE_PRIVATE)
    private val base by lazy { BaseDatos(contexto) }
    private val almacen by lazy { AlmacenFinanzas(base, ajustes) }
    private val dia = LocalDate.of(2026, 6, 1)

    private fun categoria(nombre: String) = almacen.categorias().single { it.nombre == nombre }
    private fun saldo() = almacen.movimientos().totales().diferencia
    private fun mov(operacion: String, categoria: String, centavos: Long, fecha: LocalDate = dia) =
        Movimiento(0, operacion, centavos, operacion, categoria(categoria), fecha, 600)

    @After
    fun cerrar() = base.close()

    @Test
    fun elSaldoSaleDelHistorial() {
        almacen.guardar(mov("a", "Salario", 100_000))
        almacen.guardar(mov("b", "Transporte", 30_000, dia.minusYears(1)))
        assertEquals(70_000L, saldo())
        assertEquals(listOf("a", "b"), almacen.movimientos().map { it.concepto })

        // Cambiar o borrar uno antiguo recalcula, también si pasa de gasto a ingreso.
        val antiguo = almacen.movimientos().last()
        almacen.guardar(antiguo.copy(centavos = 10_000))
        assertEquals(90_000L, saldo())
        almacen.guardar(antiguo.copy(categoria = categoria("Otros ingresos")))
        assertEquals(130_000L, saldo())
        assertEquals(antiguo.id, almacen.movimientos().last().id)
        almacen.borrar(antiguo.id)
        assertEquals(100_000L, saldo())
    }

    @Test
    fun guardarDosVecesNoDuplica() {
        val gasto = mov("a", "Compras", 5_000)
        almacen.guardar(gasto)
        almacen.guardar(gasto)
        assertEquals(-5_000L, saldo())
    }

    @Test
    fun rechazaCantidadesYCategoriasInvalidas() {
        assertThrows(SQLException::class.java) { almacen.guardar(mov("a", "Compras", 0)) }
        val inventada = Categoria(999, TipoMovimiento.GASTO, "No existe")
        assertThrows(SQLException::class.java) {
            almacen.guardar(mov("b", "Compras", 100).copy(categoria = inventada))
        }
        assertEquals(emptyList<Movimiento>(), almacen.movimientos())
    }

    @Test
    fun lasCategoriasSePersonalizanSinPerderMovimientos() {
        val id = almacen.guardarCategoria(Categoria(tipo = TipoMovimiento.GASTO, nombre = "Mascota"))
        almacen.guardar(mov("a", "Mascota", 5_000))
        almacen.guardarCategoria(categoria("Mascota").copy(nombre = "Gato"))
        assertEquals("Gato", almacen.movimientos().single().categoria.nombre)
        assertEquals(id, categoria("Gato").id)

        almacen.borrarCategoria(categoria("Gato"))
        assertEquals("Otros gastos", almacen.movimientos().single().categoria.nombre)
        assertEquals(-5_000L, saldo())
        assertThrows(IllegalArgumentException::class.java) {
            almacen.borrarCategoria(categoria("Otros gastos"))
        }
    }

    @Test
    fun recuerdaLaMonedaElegida() {
        assertEquals(Moneda.COP, almacen.moneda)
        almacen.moneda = Moneda.EUR
        assertEquals(Moneda.EUR, AlmacenFinanzas(base, ajustes).moneda)
    }

    private fun arriendo() = PagoFijo(
        nombre = "Arriendo", centavos = 90_000_000, categoria = categoria("Servicios"),
        frecuencia = Frecuencia.MENSUAL, desde = dia, alarma = Alarma(540),
    )

    @Test
    fun cadaCategoriaTieneUnSoloLimiteYSeVaConElla() {
        almacen.guardarPresupuesto(Presupuesto(categoria("Compras"), 5_000))
        almacen.guardarPresupuesto(Presupuesto(categoria("Compras"), 8_000))
        assertEquals(listOf(Presupuesto(categoria("Compras"), 8_000)), almacen.presupuestos())
        assertThrows(IllegalArgumentException::class.java) {
            almacen.guardarPresupuesto(Presupuesto(categoria("Salario"), 100))
        }
        almacen.borrarCategoria(categoria("Compras"))
        assertEquals(emptyList<Presupuesto>(), almacen.presupuestos())
    }

    @Test
    fun pagarUnCobroLoRegistraUnaVezYBorrarElGastoLoReabre() {
        almacen.guardarPagoFijo(arriendo())
        val pago = almacen.pagosFijos().single()
        assertEquals(arriendo().copy(id = pago.id), pago)
        fun pendiente() = pago.pendiente(almacen.cobrosResueltos()[pago.id].orEmpty())

        val gasto = pago.movimiento(dia, dia.plusDays(2).atTime(10, 0))
        repeat(2) { almacen.pagar(pago.id, dia, gasto.copy(centavos = 95_000_000)) }
        assertEquals(-95_000_000L, saldo())
        assertEquals(dia, almacen.movimientos().single().fecha)
        assertEquals(dia.plusMonths(1), pendiente())

        almacen.omitir(pago.id, dia.plusMonths(1))
        assertEquals(dia.plusMonths(2), pendiente())
        assertEquals(1, almacen.movimientos().size)

        almacen.borrar(almacen.movimientos().single().id)
        assertEquals(dia, pendiente())
    }

    @Test
    fun borrarElPagoFijoOSuCategoriaNoPierdeLosGastos() {
        almacen.guardarPagoFijo(arriendo())
        val pago = almacen.pagosFijos().single()
        almacen.pagar(pago.id, dia, pago.movimiento(dia, dia.atTime(10, 0)))
        almacen.borrarCategoria(categoria("Servicios"))
        assertEquals("Otros gastos", almacen.pagosFijos().single().categoria.nombre)
        almacen.borrarPagoFijo(pago.id)
        assertEquals(emptyMap<Long, Set<LocalDate>>(), almacen.cobrosResueltos())
        assertEquals("Arriendo", almacen.movimientos().single().concepto)
    }

    /** Guarda una actividad y deja la base como en esa [version]. */
    private fun prepararVersion(version: Int) {
        base.writableDatabase.run {
            execSQL(
                "INSERT INTO actividades (id, nombre, color, creada) " +
                    "VALUES (1, 'Correr', 'ROJO', ${dia.toEpochDay()})",
            )
            execSQL("INSERT INTO reglas VALUES (1, ${dia.toEpochDay()}, 127, 0, 0)")
            volverALaVersion(version)
        }
        base.close()
    }

    private fun compruebaActualizacion() = BaseDatos(contexto).use { nueva ->
        assertEquals("Correr", AlmacenActividades(nueva).todas().single().nombre)
        val finanzas = AlmacenFinanzas(nueva, ajustes)
        assertEquals(11, finanzas.categorias().size)
        assertEquals(emptyList<Movimiento>(), finanzas.movimientos())
    }

    @Test
    fun actualizaDesdeLaVersion2SinPerderNada() {
        prepararVersion(2)
        compruebaActualizacion()
    }

    @Test
    fun actualizaDesdeLaVersion3SinPerderNada() {
        prepararVersion(3)
        compruebaActualizacion()
    }

    @Test
    fun creaLosPresupuestosAunqueLaBaseVengaDeOtraRama() {
        almacen.guardar(mov("a", "Compras", 5_000))
        // La base ya tiene este número de versión, pero sin las tablas: no hay nada que actualizar.
        base.writableDatabase.run {
            val actual = version
            volverALaVersion(6)
            version = actual
        }
        base.close()
        BaseDatos(contexto).use { nueva ->
            val finanzas = AlmacenFinanzas(nueva, ajustes)
            assertEquals("a", finanzas.movimientos().single().concepto)
            finanzas.guardarPresupuesto(Presupuesto(finanzas.movimientos().single().categoria, 100))
            assertEquals(1, finanzas.presupuestos().size)
            assertEquals(emptyList<PagoFijo>(), finanzas.pagosFijos())
        }
    }

    @Test
    fun actualizaDesdeLaVersion6SinPerderMovimientos() {
        almacen.guardar(mov("a", "Compras", 5_000))
        base.writableDatabase.volverALaVersion(6)
        base.close()
        BaseDatos(contexto).use { nueva ->
            val finanzas = AlmacenFinanzas(nueva, ajustes)
            assertEquals("a", finanzas.movimientos().single().concepto)
            assertEquals(emptyList<Presupuesto>(), finanzas.presupuestos())
        }
    }
}
