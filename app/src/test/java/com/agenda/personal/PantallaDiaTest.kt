package com.agenda.personal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Regla
import java.time.DayOfWeek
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
class PantallaDiaTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp

    // Una semana atrás: siempre es pasado y se llega con un toque.
    private val dia = LocalDate.now().minusDays(7)

    private fun abrir() {
        pantalla.onNodeWithText("Mi día").performClick()
        pantalla.onNodeWithContentDescription("Semana anterior").performClick()
    }

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performScrollTo().performClick()

    private fun registros() = app.registros.entre(dia, dia)

    @Test
    fun unEventoPasadoSeRegistraSeCorrigeYSeBorra() {
        pantalla.runOnUiThread { app.eventos.guardar(Evento(titulo = "Reunión", fecha = dia, inicio = 540, fin = 600)) }
        abrir()
        tocar("Reunión")
        pantalla.onNodeWithText("Sin registrar").assertIsDisplayed()
        pantalla.onNodeWithText("Se hizo a esa hora").performClick()
        pantalla.onNodeWithText("Hecho").assertIsDisplayed()
        assertEquals(3600L, registros().single().actualDurationSeconds)
        pantalla.onNodeWithContentDescription("Editar 9 – 10am").performScrollTo().performClick()
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo abierto.
        pantalla.onNodeWithText("Guardar").performClick()
        assertEquals(1, registros().size)
        pantalla.onNodeWithContentDescription("Borrar 9 – 10am").performScrollTo().performClick()
        pantalla.onNodeWithText("Borrar").performClick()
        assertTrue(registros().isEmpty())
        pantalla.onNodeWithText("No lo hice").performClick()
        pantalla.onNodeWithText("No se hizo").assertIsDisplayed()
        assertTrue(app.eventos.entre(dia, dia).single().omitido)
        pantalla.onNodeWithText("Abrir evento").performClick()
        pantalla.onNodeWithText("Editar evento").assertIsDisplayed()
    }

    @Test
    fun agregaAlgoQueNoEstabaPlaneadoYLoCompara() {
        abrir()
        pantalla.onNodeWithContentDescription("Agregar algo que hiciste").performClick()
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        pantalla.onNodeWithText("Nombre").performTextInput("Llamar a mamá")
        pantalla.onNodeWithText("Personal").performClick()
        pantalla.onNodeWithText("Guardar").performClick()
        assertEquals("Llamar a mamá", registros().single().nombre)
        pantalla.onNodeWithText("Comparar").performClick()
        pantalla.onNodeWithText("9 – 10am · 1 h").assertIsDisplayed()
        tocar("Llamar a mamá")
        pantalla.onNodeWithText("Personal").assertIsDisplayed()
    }

    @Test
    fun unaActividadFlexibleRecibeHorasSinTenerlasObligatorias() {
        pantalla.runOnUiThread {
            val regla = Regla(dia, DayOfWeek.entries.toSet(), 300, 0)
            app.actividades.guardar(Actividad(0, "Leer", ColorEvento.LAVANDA, 25, dia, listOf(regla)))
        }
        abrir()
        pantalla.onNodeWithText("Sin hora fija").assertIsDisplayed()
        tocar("Leer")
        pantalla.onNodeWithText("Registrar horas").performClick()
        pantalla.onNodeWithText("Guardar").performClick()
        pantalla.onNodeWithText("Ninguna").assertIsDisplayed() // Los 25 minutos estimados.
        assertTrue(registros().isEmpty())
        val id = app.actividades.todas().single().id
        assertEquals(25 * 60L, app.actividades.registros().getValue(id).single().totalSegundos)
        pantalla.onNodeWithText("Abrir actividad").performClick()
        pantalla.onNodeWithText("Racha actual").assertIsDisplayed()
    }

    @Test
    fun unHuecoFuturoPlaneaUnEvento() {
        pantalla.onNodeWithText("Mi día").performClick()
        pantalla.onNodeWithContentDescription("Semana siguiente").performClick()
        pantalla.onAllNodesWithText("Libre", substring = true).onFirst().performScrollTo().performClick()
        pantalla.onNodeWithText("Nuevo evento").assertIsDisplayed()
    }
}
