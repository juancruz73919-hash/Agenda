package com.agenda.personal

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.agenda.personal.datos.Movimiento
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaHerramientasFinanzasTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performScrollTo().performClick()
    private fun escribir(campo: String, texto: String) =
        pantalla.onNodeWithText(campo).performScrollTo().performTextInput(texto)
    private fun guardar() = pantalla.onNodeWithText("Guardar").performClick()
    private fun volver() = pantalla.onNodeWithContentDescription("Cerrar").performClick()
    private fun delMenu(opcion: String) {
        pantalla.onNodeWithContentDescription("Más opciones").performClick()
        pantalla.onNodeWithText(opcion).performClick()
    }

    @Before
    fun conSueldo() {
        pantalla.runOnUiThread {
            app.finanzas.guardar(
                Movimiento(0, "s", 100_000_000, "Sueldo", app.finanzas.categorias().first(), LocalDate.now(), 0),
            )
        }
        pantalla.irA("Finanzas")
    }

    @Test
    fun lasCuentasSonOpcionales() {
        pantalla.onNodeWithText("Pasar dinero").assertDoesNotExist()
        pantalla.onNodeWithContentDescription("Nuevo movimiento").performClick()
        pantalla.onNodeWithText("Nequi").assertDoesNotExist()
        volver()

        delMenu("Cuentas separadas")
        pantalla.onNodeWithText("Nequi").assertDoesNotExist()
        tocar("Separar mi dinero en cuentas")
        pantalla.onNodeWithText("Sin cuenta").assertIsDisplayed()

        // Reparte lo que ya tenía.
        tocar("Pasar dinero")
        pantalla.onAllNodesWithText("Nequi").onLast().performClick()
        escribir("Cantidad", "400000")
        pantalla.onNodeWithText("En Sin cuenta hay $1.000.000.").assertExists()
        pantalla.activityRule.scenario.recreate()
        guardar()
        pantalla.onNodeWithText("$400.000").assertIsDisplayed()
        pantalla.onNodeWithText("$600.000").assertIsDisplayed()

        tocar("Nequi")
        pantalla.onNodeWithText("De Sin cuenta", substring = true).assertIsDisplayed()
        tocar("Editar cuenta")
        pantalla.onNodeWithText("Nequi").performTextInput(" 2")
        guardar()
        volver()
        volver()

        pantalla.onNodeWithContentDescription("Nuevo movimiento").performClick()
        escribir("Cantidad", "50000")
        escribir("Concepto", "Mercado")
        tocar("Alimentación")
        tocar(app.finanzas.cuentasDinero()[1].nombre)
        guardar()
        pantalla.onNodeWithText("$350.000").assertIsDisplayed()
        pantalla.onAllNodesWithText("$950.000").onFirst().assertIsDisplayed()

        // Un movimiento abierto desde su cuenta vuelve a ella.
        tocar(app.finanzas.cuentasDinero()[1].nombre)
        tocar("Mercado")
        pantalla.onNodeWithText("Editar movimiento").assertIsDisplayed()
        volver()
        tocar("Editar cuenta")
        pantalla.onNodeWithContentDescription("Borrar").performClick()
        pantalla.onNodeWithText("Borrar").performClick()
        pantalla.onNodeWithText("Recientes").assertDoesNotExist()
        pantalla.onNodeWithText("Ver proyección del mes").assertExists()
        assertEquals(95_000_000L, app.finanzas.movimientos().saldo())

        delMenu("Cuentas separadas")
        tocar("Separar mi dinero en cuentas")
        volver()
        assertFalse(app.finanzas.cuentasSeparadas)
        pantalla.onNodeWithText("Efectivo").assertDoesNotExist()
        pantalla.onAllNodesWithText("$950.000").onFirst().assertIsDisplayed()
    }

    @Test
    fun laProyeccionSoloSaleAlPedirla() {
        pantalla.onNodeWithText("Cómo se calcula").assertDoesNotExist()
        tocar("Ver proyección del mes")
        pantalla.onNodeWithText("Cómo se calcula").assertIsDisplayed()
        pantalla.onAllNodesWithText("$1.000.000").assertCountEquals(2) // Sin gastos, termina con lo que hay.
        escribir("Ingresos que esperas este mes", "200000")
        pantalla.onNodeWithText("$1.200.000").assertExists()
        volver()
        assertEquals(1, app.finanzas.movimientos().size)
    }

    @Test
    fun simulaUnaDeudaSinGuardarNada() {
        tocar("Deudas")
        pantalla.onNodeWithText("Simular una deuda").performClick()
        escribir("Cuánto debes", "1000000")
        escribir("Interés", "2")
        escribir("Cuota al mes", "20000")
        pantalla.onNodeWithText("la deuda nunca baja", substring = true).assertExists()
        tocar("Sé el plazo")
        escribir("En cuántos meses", "12")
        pantalla.onNodeWithText("$94.560").assertExists()
        tocar("Ver cuotas mes a mes")
        pantalla.onNodeWithText("Interés $20.000 · Baja la deuda $74.560 · Quedan $925.440").assertExists()
        tocar("Ocultar cuotas")
        tocar("Anual (E.A.)")
        pantalla.onNodeWithText("$94.560").assertDoesNotExist()
        pantalla.activityRule.scenario.recreate()
        pantalla.onNodeWithText("Pagarías al mes").assertExists()
        volver()
        assertTrue(app.finanzas.deudas().isEmpty())
        assertEquals(1, app.finanzas.movimientos().size)
    }

    @Test
    fun elAbonoPideLaCuentaSoloSiEstanSeparadas() {
        delMenu("Simulador de deudas")
        pantalla.onNodeWithText("Guardar").assertDoesNotExist()
        volver()
        pantalla.runOnUiThread { app.finanzas.separarCuentas(true) }
        tocar("Deudas")
        pantalla.onNodeWithContentDescription("Nueva deuda").performClick()
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        escribir("¿Quién te debe?", "Laura")
        escribir("Cantidad", "200000")
        tocar("Banco")
        guardar()
        pantalla.onAllNodesWithText("Registrar abono").onFirst().performClick()
        tocar("Efectivo")
        guardar()
        val cuentas = app.finanzas.cuentasDinero().associate { it.nombre to it.id }
        val saldos = saldosPorCuenta(app.finanzas.movimientos(), app.finanzas.traslados())
        assertEquals(-20_000_000L, saldos[cuentas["Banco"]])
        assertEquals(20_000_000L, saldos[cuentas["Efectivo"]])
    }
}
