package com.agenda.personal

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaFinanzasTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp

    private fun registrar(cantidad: String, concepto: String, categoria: String, ingreso: Boolean = false) {
        pantalla.onNodeWithContentDescription("Nuevo movimiento").performClick()
        if (ingreso) pantalla.onNodeWithText("Ingreso").performClick()
        pantalla.onNodeWithText("Cantidad").performTextInput(cantidad)
        pantalla.onNodeWithText("Concepto").performTextInput(concepto)
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        pantalla.onNodeWithText(categoria).performClick()
        pantalla.onNodeWithText("Guardar").assertIsEnabled().performClick()
    }

    @Before
    fun abrirFinanzas() {
        pantalla.onNodeWithText("Finanzas").performClick()
    }

    @Test
    fun elSaldoSigueACadaCambio() {
        registrar("2000000", "Pago", "Salario", ingreso = true)
        registrar("50000", "Mercado", "Alimentación")
        pantalla.onNodeWithText("Saldo disponible").assertIsDisplayed()
        pantalla.onAllNodesWithText("$1.950.000").assertCountEquals(2) // Saldo y diferencia del mes.

        // Girar el celular no pierde lo escrito.
        pantalla.onNodeWithText("Mercado").performScrollTo().performClick()
        pantalla.onNodeWithText("50.000").performTextReplacement("80000")
        pantalla.activityRule.scenario.recreate()
        pantalla.onNodeWithText("Guardar").performClick()
        pantalla.onAllNodesWithText("$1.920.000").assertCountEquals(2)
        assertEquals(2, app.finanzas.movimientos().size)

        // Borrar pide confirmación.
        pantalla.onNodeWithText("Mercado").performScrollTo().performClick()
        pantalla.onNodeWithContentDescription("Borrar").performClick()
        pantalla.onNodeWithText("Cancelar").performClick()
        assertEquals(2, app.finanzas.movimientos().size)
        pantalla.onNodeWithContentDescription("Borrar").performClick()
        pantalla.onNodeWithText("Borrar").performClick()
        pantalla.onNodeWithText("Mercado").assertDoesNotExist()
        assertEquals(200_000_000L, app.finanzas.movimientos().totales().diferencia)
    }

    @Test
    fun buscaYFiltraEnElHistorial() {
        registrar("100", "Pago", "Salario", ingreso = true)
        registrar("20", "Mercado", "Alimentación")
        pantalla.onNodeWithText("Historial").performClick()
        pantalla.onNodeWithText("2 movimientos").assertIsDisplayed()
        pantalla.onNodeWithText("Gastos").performClick()
        pantalla.onNodeWithText("Pago").assertDoesNotExist()
        pantalla.onNodeWithText("Buscar").performTextInput("pago")
        pantalla.onNodeWithText("Quitar filtros").performClick()
        pantalla.onNodeWithText("Pago").assertIsDisplayed()
        pantalla.onNodeWithText("Todas las fechas").performClick()
        pantalla.onNodeWithText("Mes pasado").performClick()
        pantalla.onNodeWithText("Pago").assertDoesNotExist()
    }

    @Test
    fun borrarUnaCategoriaConservaSusMovimientos() {
        registrar("100", "Bus", "Transporte")
        pantalla.onNodeWithContentDescription("Más opciones").performClick()
        pantalla.onNodeWithText("Categorías").performClick()
        pantalla.onNodeWithContentDescription("Borrar Otros gastos").assertDoesNotExist()
        pantalla.onNodeWithContentDescription("Borrar Transporte").performClick()
        pantalla.onNodeWithText("Borrar").performClick()
        pantalla.onNodeWithText("Transporte").assertDoesNotExist()
        assertEquals("Otros gastos", app.finanzas.movimientos().single().categoria.nombre)
    }

    @Test
    fun cambiaLaMonedaYMuestraLasGraficas() {
        registrar("1500", "Mercado", "Alimentación")
        pantalla.onNodeWithContentDescription("Más opciones").performClick()
        pantalla.onNodeWithText("Moneda").performClick()
        pantalla.onNodeWithText("Euro (€)").performClick()
        pantalla.onNodeWithText("Aceptar").performClick()
        pantalla.onNodeWithText("Gráficas").performScrollTo().performClick()
        pantalla.onNodeWithText("€1.500,00 · 100 %").assertIsDisplayed()
        pantalla.onNodeWithText("Evolución del saldo").performScrollTo().assertIsDisplayed()
    }
}
