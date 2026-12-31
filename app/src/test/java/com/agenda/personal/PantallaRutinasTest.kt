package com.agenda.personal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Rutina
import com.agenda.personal.datos.SIN_FECHA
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
class PantallaRutinasTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()
    private fun deHoy() = app.eventos.entre(hoy, hoy).map { it.titulo }

    private fun abrirRutinas() {
        pantalla.abrirDeInicio("Rutinas")
    }

    private fun agregarEvento(titulo: String) {
        tocar("Agregar evento")
        pantalla.onNodeWithText("Título").performTextInput(titulo)
        pantalla.onNodeWithText("Fecha").assertDoesNotExist()
        tocar("Guardar")
    }

    @Test
    fun creaUnaRutinaYLaInsertaVariasVeces() {
        abrirRutinas()
        tocarIcono("Nueva rutina")
        pantalla.onNodeWithText("Nombre").performTextInput("Mañana")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled() // Le falta algún evento.
        agregarEvento("Correr")
        agregarEvento("Desayunar")
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo escrito.
        pantalla.onNodeWithText("8 – 9am").assertIsDisplayed() // Empieza al terminar el anterior.
        tocar("Guardar")
        assertTrue(deHoy().isEmpty())

        tocar("Insertar en un día")
        tocar("Aceptar")
        assertEquals(listOf("Correr", "Desayunar"), deHoy())

        // La segunda vez en el mismo día avisa, y se puede deshacer sin quitar la primera.
        tocar("Insertar en un día")
        tocar("Aceptar")
        pantalla.onNodeWithText("¿Insertar Mañana de todas formas?").assertIsDisplayed()
        tocar("Cancelar")
        assertEquals(2, deHoy().size)
        tocar("Insertar en un día")
        tocar("Aceptar")
        tocar("Insertar")
        assertEquals(4, deHoy().size)
        tocar("Deshacer")
        pantalla.waitForIdle()
        assertEquals(listOf("Correr", "Desayunar"), deHoy())
    }

    @Test
    fun copiaUnDiaYPreguntaAntesDePerderlo() {
        pantalla.runOnUiThread {
            app.eventos.guardar(Evento(titulo = "Clase", fecha = hoy, inicio = 480, fin = 600))
        }
        abrirRutinas()
        tocarIcono("Nueva rutina")
        tocar("Copiar los eventos de un día")
        tocar("Aceptar")
        pantalla.onNodeWithText("Clase").assertIsDisplayed()
        tocarIcono("Cerrar")
        tocar("Seguir editando")
        pantalla.onNodeWithText("Nombre").performTextInput("Lunes")
        tocar("Guardar")
        assertEquals("Clase", app.rutinas.todas().single().eventos.single().titulo)
        assertEquals(1, deHoy().size)

        tocar("Lunes")
        tocarIcono("Borrar")
        tocar("Borrar")
        assertTrue(app.rutinas.todas().isEmpty())
        assertEquals(listOf("Clase"), deHoy())
    }

    @Test
    fun seInsertaDesdeElCalendario() {
        pantalla.runOnUiThread {
            app.rutinas.guardar(
                Rutina(nombre = "Noche").con(Evento(titulo = "Leer", fecha = SIN_FECHA, inicio = 1260, fin = 1320)),
            )
        }
        pantalla.irA("Calendario")
        tocarIcono("Nuevo evento")
        tocar("Insertar una rutina")
        tocar("Noche")
        assertEquals(listOf("Leer"), deHoy())
        pantalla.onNodeWithContentDescription("Nuevo evento").assertIsDisplayed()
    }
}
