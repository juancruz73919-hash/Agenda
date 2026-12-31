package com.agenda.personal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.agenda.personal.datos.TimerSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaActividadesTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp

    private fun crear(nombre: String) {
        pantalla.onNodeWithContentDescription("Nueva actividad").performClick()
        pantalla.onNodeWithText("Nombre").performTextInput(nombre)
        pantalla.onNodeWithText("Guardar").performClick()
    }

    @Test
    fun creaUnaActividadYLaMarcaAMano() {
        pantalla.onNodeWithText("Actividades").performClick()
        crear("Correr")
        val casilla = pantalla.onNodeWithContentDescription("Marcar Correr como hecha")
        casilla.assertIsOff().performClick().assertIsOn()
        pantalla.onNodeWithText("Mes: 1 de 1 día · 100 %").assertIsDisplayed()
        casilla.performClick().assertIsOff()
        pantalla.onNodeWithText("Mes: sin datos aún").assertIsDisplayed()
    }

    @Test
    fun elTemporizadorSigueAlNavegarYAlVolverAAbrir() {
        pantalla.onNodeWithText("Actividades").performClick()
        crear("Correr")
        crear("Leer")
        pantalla.onNodeWithContentDescription("Iniciar Correr").performClick()
        pantalla.onNodeWithText("Calendario").performClick()
        pantalla.onNodeWithContentDescription("Pausar").performClick()
        pantalla.activityRule.scenario.recreate()
        pantalla.onNodeWithText("En pausa").assertIsDisplayed()
        pantalla.onNodeWithContentDescription("Reanudar").performClick()

        // Con uno abierto, empezar otro pide confirmación.
        pantalla.onNodeWithText("Actividades").performClick()
        pantalla.onNodeWithContentDescription("Iniciar Leer").performClick()
        pantalla.onNodeWithText("Cancelar").performClick()
        assertEquals("Correr", enMarcha())
        pantalla.onNodeWithContentDescription("Iniciar Leer").performClick()
        pantalla.onNodeWithText("Guardar y empezar").performClick()
        assertEquals("Leer", enMarcha())
        pantalla.onNodeWithContentDescription("Terminar y guardar").performClick()
        assertNull(app.temporizador.activo)
    }

    private fun enMarcha() =
        app.actividades.todas().single { it.id == app.temporizador.activo?.actividadId }.nombre

    @Test
    fun corrigeElDiaDesdeElDetalle() {
        pantalla.onNodeWithText("Actividades").performClick()
        crear("Correr")
        val hoy = LocalDate.now()
        val id = app.actividades.todas().single().id
        pantalla.runOnUiThread {
            val ahora = Instant.now()
            app.actividades.cerrarTemporizador(
                TimerSession(0, id, hoy, ZoneId.systemDefault(), ahora, ahora, 1500),
            )
        }
        pantalla.onNodeWithText("Hoy 25 min").assertIsDisplayed()
        pantalla.onNodeWithText("Correr").performClick()
        pantalla.onNodeWithContentDescription(hoy.enEspanol()).performClick()
        pantalla.onNodeWithContentDescription("Borrar sesión de 25 min").performClick()
        pantalla.onNodeWithText("Aceptar").assertIsDisplayed()
        pantalla.onNodeWithText("Sin marcar").assertIsDisplayed()
        assertNull(app.actividades.registros()[id])
    }
}
