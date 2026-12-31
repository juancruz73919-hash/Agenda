package com.agenda.personal

import android.content.Context
import android.database.SQLException
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.Movimiento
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

    /** Quita lo que añadieron las versiones posteriores a [version] y guarda una actividad. */
    private fun volverALaVersion(version: Int) {
        base.writableDatabase.run {
            execSQL("DROP TABLE movimientos")
            execSQL("DROP TABLE categorias")
            if (version < 3) {
                execSQL("DROP TABLE avisos")
                for (tabla in listOf("eventos", "actividades")) {
                    execSQL("ALTER TABLE $tabla DROP COLUMN alarma_min")
                    execSQL("ALTER TABLE $tabla DROP COLUMN alarma_activa")
                }
            }
            execSQL(
                "INSERT INTO actividades (id, nombre, color, creada) " +
                    "VALUES (1, 'Correr', 'ROJO', ${dia.toEpochDay()})",
            )
            execSQL("INSERT INTO reglas VALUES (1, ${dia.toEpochDay()}, 127, 0, 0)")
            this.version = version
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
        volverALaVersion(2)
        compruebaActualizacion()
    }

    @Test
    fun actualizaDesdeLaVersion3SinPerderNada() {
        volverALaVersion(3)
        compruebaActualizacion()
    }
}
