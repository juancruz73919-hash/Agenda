package com.agenda.personal

import android.app.KeyguardManager
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import com.agenda.personal.datos.Bloqueo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** La huella la comprueba Android: aquí se hace de cuenta que acertó llamando a `abrir`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaBloqueoTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()

    private fun celularConClave(tiene: Boolean) =
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(tiene)

    private fun encender() {
        celularConClave(true)
        pantalla.runOnUiThread { app.bloqueo.alternar() }
    }

    private fun salirYVolver() {
        pantalla.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        pantalla.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }

    private fun oculta(): Boolean {
        pantalla.waitForIdle()
        return pantalla.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
    }

    @Test
    fun apagadoNoPideNada() {
        celularConClave(true)
        pantalla.irA("Finanzas")
        salirYVolver()
        pantalla.onNodeWithContentDescription("Nuevo movimiento").assertIsDisplayed()
        assertFalse(oculta())
    }

    @Test
    fun seCierraAlSalirYConservaLoEscrito() {
        encender()
        pantalla.irA("Finanzas")
        pantalla.onNodeWithContentDescription("Nuevo movimiento").performClick()
        pantalla.onNodeWithText("Concepto").performTextInput("Mercado")
        pantalla.activityRule.scenario.recreate() // Girar el celular no lo cierra.
        pantalla.onNodeWithText("Mercado").assertIsDisplayed()

        salirYVolver()
        pantalla.onNodeWithText("Mercado").assertDoesNotExist()
        pantalla.onNodeWithText("Desbloquear").assertIsDisplayed()
        assertTrue(oculta())

        pantalla.runOnUiThread { app.bloqueo.abrir() }
        pantalla.onNodeWithText("Mercado").assertIsDisplayed()
        pantalla.onNodeWithContentDescription("Cerrar").performClick()
        pantalla.irA("Calendario")
        assertFalse(oculta())
    }

    @Test
    fun cambiarElAjusteEsperaLaConfirmacion() {
        encender()
        pantalla.irA("Inicio")
        pantalla.onNodeWithText("Encendido: protege Finanzas, tus notas y tarjetas, y Bienestar").performScrollTo().performClick()
        tocar("Pedir la huella en Finanzas, notas, tarjetas de estudio, Bienestar y la copia")
        pantalla.onNodeWithText("Pedir la huella en Finanzas, notas, tarjetas de estudio, Bienestar y la copia").assertIsOn()
        assertTrue(Bloqueo(app).activo)
    }

    @Test
    fun sinBloqueoDePantallaNoSeEnciendeNiDejaPorFuera() {
        celularConClave(false)
        pantalla.irA("Inicio")
        pantalla.onNodeWithText("Bloqueo con huella").performScrollTo().performClick()
        tocar("Pedir la huella en Finanzas, notas, tarjetas de estudio, Bienestar y la copia")
        pantalla.onNodeWithText("Pedir la huella en Finanzas, notas, tarjetas de estudio, Bienestar y la copia").assertIsOff()
        pantalla.onNodeWithText("Tu celular no tiene bloqueo", substring = true).assertIsDisplayed()

        // Lo encendió y después le quitó la clave al celular.
        encender()
        celularConClave(false)
        salirYVolver()
        pantalla.irA("Finanzas")
        pantalla.onNodeWithContentDescription("Nuevo movimiento").assertIsDisplayed()
        assertEquals(true, app.bloqueo.activo)
    }
}
