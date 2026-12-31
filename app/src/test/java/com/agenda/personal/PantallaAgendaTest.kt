package com.agenda.personal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Evento
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaAgendaTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    /** Abre la base de datos aparte, como al volver a iniciar la app. */
    private fun guardados() = BaseDatos(RuntimeEnvironment.getApplication()).use {
        AlmacenEventos(it).entre(LocalDate.now().minusDays(7), LocalDate.now().plusDays(7))
    }

    @Test
    fun creaEditaYBorraUnEvento() {
        pantalla.irA("Calendario")
        pantalla.onNodeWithContentDescription("Nuevo evento").performClick()
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        pantalla.onNodeWithText("Título").performTextInput("Yoga")
        pantalla.onNodeWithContentDescription("Verde").performClick()
        pantalla.onNodeWithText("Todo el día").performClick()
        pantalla.onNodeWithText("Guardar").performClick()
        pantalla.onNodeWithText("Yoga").assertIsDisplayed()
        val creado = guardados().single()
        assertEquals("Yoga", creado.titulo)
        assertEquals(ColorEvento.VERDE, creado.color)

        pantalla.onNodeWithText("Yoga").performClick()
        pantalla.onNodeWithText("Yoga").performTextReplacement("Natación")
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo escrito.
        pantalla.onNodeWithText("Guardar").performClick()
        assertEquals(listOf(creado.copy(titulo = "Natación")), guardados())

        pantalla.onNodeWithText("Natación").performClick()
        pantalla.onNodeWithContentDescription("Borrar").performClick()
        pantalla.onNodeWithText("Borrar").performClick()
        pantalla.onNodeWithText("Natación").assertDoesNotExist()
        assertEquals(emptyList<Evento>(), guardados())
    }
}
