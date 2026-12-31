package com.agenda.personal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.Aviso
import com.agenda.personal.datos.TipoAviso
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaAvisosTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()

    @Test
    fun ponCambiaYQuitaLaAlarmaDeUnEvento() {
        pantalla.irA("Calendario")
        tocarIcono("Nuevo evento")
        pantalla.onNodeWithText("Título").performTextInput("Reunión")
        pantalla.onNodeWithText("Alarma").performScrollTo().performClick()
        pantalla.onNodeWithText("10 min antes").performScrollTo().performClick()
        tocar("1 h antes")
        tocar("Guardar")
        fun alarma() = app.eventos.entre(LocalDate.now(), LocalDate.now().plusDays(1)).single().alarma
        assertEquals(Alarma(60), alarma())

        tocarIcono("Notificaciones")
        tocar("Alarmas")
        pantalla.onNodeWithText("1 h antes").assertIsDisplayed()
        pantalla.onNodeWithContentDescription("Alarma de Reunión").performClick().assertIsOff()
        assertEquals(Alarma(60, activa = false), alarma())
        tocar("1 h antes") // Elegir otra anticipación la vuelve a encender.
        tocar("15 min antes")
        assertEquals(Alarma(15), alarma())
        tocarIcono("Quitar la alarma de Reunión")
        assertNull(alarma())
        pantalla.onNodeWithText("No hay alarmas", substring = true).assertIsDisplayed()
    }

    @Test
    fun elRecordatorioDeUnaActividadEsVoluntario() {
        pantalla.irA("Actividades")
        tocarIcono("Nueva actividad")
        pantalla.onNodeWithText("Nombre").performTextInput("Estudiar")
        tocar("Guardar")
        assertNull(app.actividades.todas().single().alarma)

        tocar("Estudiar")
        tocarIcono("Editar")
        pantalla.onNodeWithText("Recordatorio").performScrollTo().performClick()
        tocar("Aceptar")
        tocar("Guardar")
        assertEquals(Alarma(8 * 60), app.actividades.todas().single().alarma)
        assertEquals(1, app.actividades.todas().single().reglas.size)
    }

    @Test
    fun laCampanaCuentaLasNoLeidasYElHistorialLasMuestra() {
        val aviso = Aviso(TipoAviso.EVENTO, 1, LocalDateTime.now(), "Reunión", "Hoy, 10 – 11am")
        pantalla.runOnUiThread { app.historial.agregar(aviso) }
        tocarIcono("Notificaciones, 1 sin leer")
        pantalla.onNodeWithText("Reunión").assertIsDisplayed()
        tocarIcono("Cerrar")
        pantalla.onNodeWithContentDescription("Notificaciones").assertIsDisplayed()

        tocarIcono("Notificaciones")
        tocarIcono("Borrar historial")
        tocar("Borrar")
        assertTrue(app.historial.todos().isEmpty())
        tocar("Ajustes")
        tocar("Recibir notificaciones")
        assertEquals(false, app.ajustesAvisos.actuales.activas)
        pantalla.onNodeWithText("Avisar si faltan actividades").assertDoesNotExist()
    }
}
