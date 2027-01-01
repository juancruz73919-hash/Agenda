package com.agenda.personal

import android.app.KeyguardManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.Agua
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TimerSession
import com.agenda.personal.datos.TipoMovimiento
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaSemanaTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp

    /** El domingo de la semana pasada. */
    private val domingo = LocalDate.now().inicioDeSemana().minusWeeks(1)

    private fun seVe(texto: String) = pantalla.onAllNodesWithText(texto).onFirst().performScrollTo().assertIsDisplayed()
    private fun noEsta(texto: String) = pantalla.onNodeWithText(texto).assertDoesNotExist()

    private fun crear() = pantalla.runOnUiThread {
        val id = app.actividades.guardar(
            Actividad(
                0, "Programar", ColorEvento.AZUL, null, domingo,
                listOf(Regla(domingo, DayOfWeek.entries.toSet(), 0, 0)), categoria = CategoriaTiempo.ESTUDIO,
            ),
        )
        val inicio = Instant.now()
        repeat(7) {
            val dia = domingo.plusDays(it.toLong())
            app.actividades.guardarSesion(TimerSession(0, id, dia, ZoneId.systemDefault(), inicio, inicio, 3600))
        }
        val gasto = app.finanzas.categorias().first { it.tipo == TipoMovimiento.GASTO }
        app.finanzas.guardar(
            Movimiento(0, "prueba", 4_500_000, "Mercado", gasto, domingo, 600),
        )
        app.bienestar.guardar(Agua(0, domingo, 480, 1500))
    }

    private fun abrir() {
        pantalla.irA("Inicio")
        // El aviso de que subió de nivel puede tapar esa parte de la pantalla.
        pantalla.onNode(hasText("Resumen semanal") and !isSelectable()).performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test
    fun abreEnLaUltimaSemanaCompletaConTodo() {
        crear()
        pantalla.onNodeWithText("Continuar").performClick() // Subió de nivel.
        abrir()
        seVe("Lo que lograste")
        seVe("7 h")
        seVe("100 %")
        seVe("Estudio, 7 h")
        seVe("Programar, 7 días")
        seVe("\$45.000")
        seVe("6 vasos")
        pantalla.onNodeWithContentDescription("Anterior").assertIsNotEnabled()
        pantalla.onNodeWithContentDescription("Siguiente").performScrollTo().performClick()
        pantalla.onNodeWithText("Va hasta hoy", substring = true).assertIsDisplayed()
        pantalla.onNodeWithContentDescription("Siguiente").assertIsNotEnabled()
        pantalla.onNodeWithContentDescription("Cerrar").performClick()
        noEsta("Lo que lograste")
    }

    @Test
    fun conElBloqueoNoSeVenElDineroNiLaSalud() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        crear()
        pantalla.runOnUiThread {
            app.bloqueo.alternar()
            app.bloqueo.cerrar()
        }
        abrir()
        seVe("Lo que lograste")
        noEsta("\$45.000")
        noEsta("6 vasos")
        seVe("Desbloquear")
        pantalla.runOnUiThread { app.bloqueo.abrir() }
        seVe("\$45.000")
        seVe("6 vasos")
    }

    @Test
    fun sinDatosLoDiceYLaHoraSeCambiaEnLosAjustes() {
        abrir()
        seVe("No hay nada registrado en esta semana.")
        pantalla.onNodeWithText("cada domingo a las 9am", substring = true).assertExists()
        pantalla.onNodeWithContentDescription("Cerrar").performClick()
        pantalla.onNodeWithContentDescription("Notificaciones").performClick()
        pantalla.onNodeWithText("Ajustes").performClick()
        pantalla.onNodeWithText("Resumen semanal").performScrollTo().performClick()
        noEsta("Hora del resumen semanal")
        assertEquals(false, app.ajustesAvisos.actuales.semanal.activa)
    }
}
