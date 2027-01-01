package com.agenda.personal

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TimerSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaEstadisticasTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()

    private fun seVe(texto: String) = pantalla.onAllNodesWithText(texto).onFirst().performScrollTo().assertIsDisplayed()

    private fun crear(desde: LocalDate) = pantalla.runOnUiThread {
        val regla = Regla(desde, DayOfWeek.entries.toSet(), 0, 0)
        val id = app.actividades.guardar(
            Actividad(0, "Programar", ColorEvento.AZUL, 45, desde, listOf(regla), categoria = CategoriaTiempo.ESTUDIO),
        )
        val ahora = Instant.now()
        listOf(hoy, hoy.minusDays(7)).filter { it >= desde }.forEach {
            app.actividades.guardarSesion(TimerSession(0, id, it, ZoneId.systemDefault(), ahora, ahora, 3600))
        }
    }

    @Test
    fun sinDatosLoDiceEnVezDeMostrarCeros() {
        pantalla.irA("Inicio")
        // El aviso de que subió de nivel puede tapar esa parte de la pantalla.
        pantalla.onNodeWithText("Estadísticas").performSemanticsAction(SemanticsActions.OnClick)
        pantalla.onNodeWithText("Aún no hay nada que contar.", substring = true).assertIsDisplayed()
        tocar("Tendencias")
        pantalla.onNodeWithText("Aún no hay nada que contar.", substring = true).assertIsDisplayed()
    }

    @Test
    fun laSesionApareceEnTodasLasSecciones() {
        crear(hoy.minusDays(7))
        tocar("Continuar") // Subió de nivel.
        pantalla.irA("Inicio")
        pantalla.onNodeWithText("Esta semana: 1 h · Completadas: 1").assertExists()
        // El aviso de que subió de nivel puede tapar esa parte de la pantalla.
        pantalla.onNodeWithText("Estadísticas").performSemanticsAction(SemanticsActions.OnClick)
        pantalla.onNodeWithContentDescription("Siguiente").assertIsNotEnabled()
        seVe("Tiempo por día")
        tocar("Categorías")
        seVe("1 h · 100 %")
        pantalla.activityRule.scenario.recreate() // Girar el celular conserva la sección.
        tocar("Comparar")
        seVe("100 % · antes 100 %")
        seVe("15 min más") // Se estimaron 45.
        pantalla.onNodeWithContentDescription("Anterior").performScrollTo().performClick()
        seVe("Aún no hay un periodo anterior con el que comparar.")
        tocar("Tendencias")
        seVe("Faltan datos: hacen falta 5 días con tiempo registrado.")
    }

    @Test
    fun laActividadMuestraSuTrayectoria() {
        crear(hoy)
        pantalla.irA("Actividades")
        tocar("Programar")
        seVe("Tiempo total")
        seVe("Por sesión")
        seVe("Tiempo por semana")
        seVe("Cumplimiento por mes")
    }
}
