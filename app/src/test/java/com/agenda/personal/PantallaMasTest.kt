package com.agenda.personal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TimerSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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
class PantallaMasTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()

    private fun crearActividad(): Long {
        var id = 0L
        pantalla.runOnUiThread {
            val regla = Regla(hoy, DayOfWeek.entries.toSet(), 0, 0)
            id = app.actividades.guardar(Actividad(0, "Programar", ColorEvento.AZUL, null, hoy, listOf(regla)))
        }
        return id
    }

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()

    @Test
    fun laMisionSeCumpleSeCambiaYSeQuita() {
        val id = crearActividad()
        tocar("Más")
        tocar("Misiones de la semana")
        pantalla.onNodeWithContentDescription("Nueva misión").performClick()
        pantalla.onNodeWithText("Al cumplirla cada semana: +30 XP.").assertIsDisplayed()
        pantalla.onNodeWithText("Cantidad").performTextReplacement("8")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        tocar("Minutos")
        tocar("Guardar")
        pantalla.onNodeWithText("0 de 8 minutos").assertIsDisplayed()

        pantalla.runOnUiThread {
            val ahora = Instant.now()
            app.actividades.guardarSesion(TimerSession(0, id, hoy, ZoneId.systemDefault(), ahora, ahora, 600))
        }
        pantalla.onNodeWithText("Cumplida").assertIsDisplayed()
        pantalla.onNodeWithText("Misión cumplida en Programar: +1 XP").assertIsDisplayed()

        tocar("Programar")
        pantalla.onNodeWithContentDescription("Borrar").performClick()
        assertTrue(app.logros.misiones().isEmpty())
        pantalla.onNodeWithContentDescription("Cerrar").performClick()
        tocar("Niveles")
        tocar("Programar, nivel 1")
        pantalla.onNodeWithText("Racha actual").assertIsDisplayed()
        // Quitarla esta semana quita también su premio: quedan 10 por el tiempo y 21 por cumplir.
        pantalla.onNodeWithText("31 de 100 XP para el nivel 2").assertIsDisplayed()
    }

    @Test
    fun creaUnLogroPropioYLoConsigue() {
        tocar("Más")
        pantalla.onNodeWithText("Logros y metas").performScrollTo().performClick()
        pantalla.onNodeWithContentDescription("Nuevo logro").performClick()
        pantalla.onNodeWithText("Nombre").performTextInput("Correr una maratón")
        tocar("Lo anoto yo")
        pantalla.onNodeWithText("Cantidad").performTextInput("1")
        pantalla.onNodeWithText("Qué cuentas (libros, km…)").performScrollTo().performTextInput("maratón")
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo escrito.
        tocar("Guardar")
        pantalla.onNodeWithText("1 maratón").assertIsDisplayed()
        pantalla.onNodeWithText("0 de 1").assertIsDisplayed()

        tocar("Anotar avance")
        tocar("Guardar")
        pantalla.onNodeWithText("Conseguidos").assertIsDisplayed()
        pantalla.onNodeWithText("¡Logro conseguido: Correr una maratón!").assertIsDisplayed()

        // Borrar el avance lo devuelve a "En camino".
        tocar("Correr una maratón")
        pantalla.onNodeWithContentDescription("Borrar el avance de ${hoy.fechaCorta()}").performScrollTo().performClick()
        pantalla.onNodeWithContentDescription("Cerrar").performClick()
        pantalla.onNodeWithText("En camino").assertIsDisplayed()
        assertEquals(1, app.logros.logros().size)
    }
}
