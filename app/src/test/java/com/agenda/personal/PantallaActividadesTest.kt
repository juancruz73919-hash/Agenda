package com.agenda.personal

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenEnfoque
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TimerSession
import com.agenda.personal.ui.AgendaTheme
import com.agenda.personal.ui.BarraDescanso
import java.time.DayOfWeek
import java.time.Duration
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

    @Test
    fun elModoEnfoqueTrabajaDescansaYSigue() {
        pantalla.onNodeWithText("Actividades").performClick()
        val hoy = LocalDate.now()
        val regla = Regla(hoy, DayOfWeek.entries.toSet(), minimoSegundos = 1800, graciaDias = 7)
        pantalla.runOnUiThread {
            app.actividades.guardar(Actividad(0, "Leer", ColorEvento.VERDE, 45, hoy, listOf(regla)))
        }
        pantalla.onNodeWithText("Leer").performClick()
        pantalla.onNodeWithText("Enfoque").performClick()
        // Un bloque más corto que el mínimo de la actividad no marcaría el día: se advierte.
        val advertencia = pantalla.onNodeWithText("pide sesiones de 30 min", substring = true)
        advertencia.assertIsDisplayed()
        pantalla.onNodeWithContentDescription("Aumentar: Trabajo (min)").performClick()
        advertencia.assertDoesNotExist()
        pantalla.onNodeWithText("Empezar").performClick()
        pantalla.onNodeWithText("Bloque 1 de 4").assertIsDisplayed()
        pantalla.onNodeWithContentDescription("Pausar").performClick()
        pantalla.onNodeWithText("Bloque 1 de 4, en pausa").assertIsDisplayed()
        pantalla.onNodeWithContentDescription("Terminar y guardar").performClick()
        assertNull(app.temporizador.enfoque)

        // Un bloque que acaba de terminar.
        val id = app.actividades.todas().single().id
        val hace25 = Instant.now().minusSeconds(25 * 60)
        AlmacenEnfoque(app).guardar(Enfoque(id, Ritmo()))
        app.actividades.guardarTemporizador(
            Temporizador.iniciar(id, Duration.ofMinutes(25), hace25, ZoneId.systemDefault()),
        )
        val control = ControlTemporizador(app.actividades, AlmacenEnfoque(app), SinAvisos)
        control.recuperar()
        pantalla.activityRule.scenario.onActivity {
            it.setContent { AgendaTheme { control.enfoque?.takeIf { it.descansoDesde != null }?.let { BarraDescanso(app.actividades.todas().single(), it, control) } } }
        }
        pantalla.onNodeWithText("Descanso. Sigue el bloque 2 de 4").assertIsDisplayed()
        pantalla.onNodeWithContentDescription("Empezar bloque").performClick()
        assertEquals(2, control.enfoque?.bloque)
        assertEquals(id, control.activo?.actividadId)
    }

    private object SinAvisos : AvisoFinal {
        override fun programar(cuando: Instant, enfoque: Boolean) = Unit
        override fun cancelar() = Unit
        override fun mostrar(actividad: String, sesion: TimerSession) = Unit
        override fun empezoDescanso(actividad: String, enfoque: Enfoque, sesion: TimerSession) = Unit
        override fun terminoDescanso(actividad: String, enfoque: Enfoque) = Unit
        override fun quitar(actividadId: Long) = Unit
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
