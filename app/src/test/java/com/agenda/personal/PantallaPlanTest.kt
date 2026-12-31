package com.agenda.personal

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.TipoAviso
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaPlanTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performScrollTo().performClick()
    private fun abrirPlan() {
        pantalla.onNodeWithText("Finanzas").performClick()
        pantalla.onNodeWithText("Plan").performClick()
    }
    private fun escribir(campo: String, texto: String) = pantalla.onNodeWithText(campo).performTextInput(texto)
    private fun guardar() = pantalla.onNodeWithText("Guardar").performClick()

    @Test
    fun elLimiteAvisaAlEscribirElGastoYSeActualiza() {
        abrirPlan()
        tocar("Nuevo límite")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        tocar("Transporte")
        escribir("Límite por mes", "100000")
        guardar()
        pantalla.onNodeWithText("Quedan $100.000").assertIsDisplayed()

        pantalla.onNodeWithContentDescription("Nuevo movimiento").performClick()
        escribir("Cantidad", "90000")
        escribir("Concepto", "Gasolina")
        tocar("Transporte")
        pantalla.onNodeWithText("Quedarían $10.000 del límite del mes.").performScrollTo().assertIsDisplayed()
        pantalla.onNodeWithText("90.000").performTextReplacement("120000")
        pantalla.onNodeWithText("Con este gasto te pasas del límite del mes por $20.000.").assertExists()
        guardar()
        pantalla.onNodeWithText("Te pasaste por $20.000").assertIsDisplayed()

        tocar("Transporte")
        pantalla.onNodeWithContentDescription("Borrar").performClick()
        assertTrue(app.finanzas.presupuestos().isEmpty())
        assertEquals(1, app.finanzas.movimientos().size)
    }

    @Test
    fun registraUnPagoFijoCorrigiendoSuValorYOmiteElSiguiente() {
        val hoy = LocalDate.now()
        abrirPlan()
        tocar("Nuevo pago fijo")
        escribir("Nombre", "Internet")
        escribir("Cantidad", "80000")
        tocar("Servicios")
        tocar("Semanal")
        guardar()
        val pago = app.finanzas.pagosFijos().single()
        assertEquals(Alarma(9 * 60), pago.alarma)
        assertEquals(hoy, pago.desde)
        pantalla.onNodeWithText("Se cobra hoy").performScrollTo().assertIsDisplayed()

        tocar("Registrar pago")
        pantalla.onNodeWithText("Nuevo movimiento").assertIsDisplayed()
        pantalla.onNodeWithText("80.000").performTextReplacement("85000")
        pantalla.activityRule.scenario.recreate()
        guardar()
        val gasto = app.finanzas.movimientos().single()
        assertEquals("Internet", gasto.concepto)
        assertEquals(8_500_000L, gasto.centavos)
        assertEquals(setOf(hoy), app.finanzas.cobrosResueltos().getValue(pago.id))

        tocar("Omitir")
        pantalla.onNodeWithText("Omitir cobro").performClick()
        assertEquals(setOf(hoy, hoy.plusWeeks(1)), app.finanzas.cobrosResueltos().getValue(pago.id))
        assertEquals(1, app.finanzas.movimientos().size)

        // Editarlo sin tocar la fecha conserva su calendario.
        tocar("Internet")
        guardar()
        assertEquals(hoy, app.finanzas.pagosFijos().single().desde)
        tocar("Internet")
        pantalla.onNodeWithContentDescription("Borrar").performClick()
        pantalla.onNodeWithText("Borrar").performClick()
        assertTrue(app.finanzas.pagosFijos().isEmpty())
        assertEquals(1, app.finanzas.movimientos().size)
    }

    @Test
    fun elAvisoDeUnCobroAbreElPlan() {
        pantalla.activityRule.scenario.onActivity { actividad ->
            val intent = Intent(actividad, MainActivity::class.java).putExtra(EXTRA_TIPO, TipoAviso.PAGO.name)
            InstrumentationRegistry.getInstrumentation()
                .callActivityOnNewIntent(actividad, intent)
        }
        pantalla.onNodeWithText("Límites del mes").assertIsDisplayed()
    }
}
