package com.agenda.personal

import android.content.Intent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.Deuda
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.datos.TipoAviso
import java.time.LocalDate
import org.junit.Assert.assertEquals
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
class PantallaAhorroYDeudasTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()
    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performScrollTo().performClick()
    private fun escribir(campo: String, texto: String) = pantalla.onNodeWithText(campo).performTextInput(texto)
    private fun guardar() = pantalla.onNodeWithText("Guardar").performClick()
    private fun volver() = pantalla.onNodeWithContentDescription("Cerrar").performClick()
    private fun saldo() = app.finanzas.movimientos().saldo()

    @Before
    fun conSueldo() {
        pantalla.runOnUiThread {
            app.finanzas.guardar(
                Movimiento(0, "s", 100_000_000, "Sueldo", app.finanzas.categorias().first(), hoy, 0),
            )
        }
        pantalla.onNodeWithText("Finanzas").performClick()
    }

    @Test
    fun ahorraParaUnaMetaYLaCompra() {
        tocar("Ahorro")
        pantalla.onNodeWithContentDescription("Nueva meta").performClick()
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        escribir("¿Para qué ahorras?", "Bicicleta")
        escribir("Cuánto cuesta", "600000")
        tocar("Tiene fecha")
        guardar()
        pantalla.onNodeWithText("Faltan $600.000").assertIsDisplayed()
        pantalla.onNodeWithText("Aparta $100.000 al mes", substring = true).assertExists()

        tocar("Apartar dinero")
        escribir("Cantidad", "2000000")
        pantalla.onNodeWithText("Es más de lo que tienes disponible ($1.000.000).").assertExists()
        pantalla.onNodeWithText("2.000.000").performTextReplacement("250000")
        pantalla.activityRule.scenario.recreate()
        guardar()
        pantalla.onNodeWithText("Faltan $350.000").assertExists()
        pantalla.onNodeWithText("$750.000").assertIsDisplayed() // Disponible.
        assertEquals(100_000_000L, saldo())

        // No se puede devolver más de lo apartado.
        tocar("Bicicleta")
        pantalla.onNodeWithText("Apartar dinero").performClick()
        pantalla.onNodeWithText("Devolver").performClick()
        escribir("Cantidad", "300000")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        pantalla.onNodeWithText("300.000").performTextReplacement("50000")
        guardar()
        assertEquals(listOf(-5_000_000L, 25_000_000L), app.finanzas.aportes().map { it.centavos })

        tocar("Ya lo compré")
        pantalla.onNodeWithText("200.000").performTextReplacement("550000")
        guardar()
        pantalla.onNodeWithText("Ya lo compraste").assertIsDisplayed()
        assertEquals(45_000_000L, saldo())

        tocar("Editar meta")
        pantalla.onNodeWithContentDescription("Borrar").performClick()
        pantalla.onNodeWithText("Borrar").performClick()
        assertTrue(app.finanzas.metas().isEmpty())
        pantalla.onNodeWithText("Aparta dinero para algo concreto", substring = true).assertIsDisplayed()
        assertEquals(45_000_000L, saldo())
    }

    @Test
    fun prestaDineroYRecibeUnAbono() {
        tocar("Deudas")
        pantalla.onNodeWithContentDescription("Nueva deuda").performClick()
        escribir("¿Quién te debe?", "Laura")
        escribir("Cantidad", "200000")
        guardar()
        val deuda = app.finanzas.deudas().single()
        assertEquals(hoy.plusMonths(1), deuda.vence)
        assertEquals(Alarma(9 * 60), deuda.alarma)
        assertEquals(80_000_000L, saldo())

        tocar("Registrar abono") // Propone todo lo que falta.
        pantalla.onNodeWithText("200.000").performTextReplacement("250000")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        pantalla.onNodeWithText("250.000").performTextReplacement("50000")
        guardar()
        pantalla.onNodeWithText("Pagado: $50.000 de $200.000").assertExists()
        assertEquals(85_000_000L, saldo())

        // Desde el historial, un abono abre su deuda.
        tocar("Historial")
        pantalla.onNodeWithText("Abono de Laura").performClick()
        pantalla.onNodeWithText("Faltan $150.000").assertIsDisplayed()
        tocar("Dar por terminada")
        pantalla.onAllNodesWithText("Dar por terminada")[1].performClick()
        pantalla.onNodeWithText("Terminada sin pagar $150.000").assertIsDisplayed()
        tocar("Reabrir")
        assertTrue(!app.finanzas.deudas().single().cerrada)

        tocar("Editar deuda")
        pantalla.onNodeWithText("200.000").performTextReplacement("40000")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled() // Ya se abonaron 50.000.
        pantalla.onNodeWithText("40.000").performTextReplacement("50000")
        guardar()
        pantalla.onNodeWithText("Pagada por completo").assertIsDisplayed()
        volver()
        pantalla.onNodeWithText("Préstamo a Laura").assertExists()
        tocar("Deudas")
        pantalla.onNodeWithText("Terminadas").assertExists()
    }

    @Test
    fun elResumenSeparaLosPrestamosYElAvisoAbreLasDeudas() {
        pantalla.runOnUiThread {
            app.finanzas.guardarDeuda(
                Deuda(0, SentidoDeuda.DEBO, "Banco", "", 30_000_000, hoy),
            )
        }
        pantalla.onNodeWithText("$1.300.000").assertIsDisplayed()
        pantalla.onNodeWithText("Préstamos y abonos").assertIsDisplayed()
        pantalla.onAllNodesWithText("+$300.000").assertCountEquals(2) // El total y el movimiento.
        pantalla.activityRule.scenario.onActivity { actividad ->
            val intent = Intent(actividad, MainActivity::class.java).putExtra(EXTRA_TIPO, TipoAviso.DEUDA.name)
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(actividad, intent)
        }
        pantalla.onNodeWithText("Banco").assertIsDisplayed()
    }
}
