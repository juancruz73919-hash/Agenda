package com.agenda.personal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Habilidad
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.Rango
import com.agenda.personal.datos.Regla
import java.time.DayOfWeek
import java.time.LocalDate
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
class PantallaPersonajeTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()

    private fun crearActividad(): Long {
        var id = 0L
        pantalla.runOnUiThread {
            val regla = Regla(hoy, DayOfWeek.entries.toSet(), 0, 0)
            id = app.actividades.guardar(Actividad(0, "Pesas", ColorEvento.ROJO, null, hoy, listOf(regla)))
        }
        return id
    }

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()
    private fun tocarAbajo(texto: String) = pantalla.onNodeWithText(texto).performScrollTo().performClick()
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()

    @Test
    fun creaUnaHabilidadPropiaYLaSubeDeNivel() {
        val id = crearActividad()
        pantalla.abrirDeInicio("Personaje")
        tocar("Habilidades")
        tocarIcono("Nueva habilidad")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        pantalla.onNodeWithText("Nombre").performTextInput("Gym")
        tocarIcono("💪")
        tocarAbajo("Pesas")
        tocarAbajo("💪 Fuerza")
        pantalla.onNodeWithText("XP para llegar al nivel 2").performScrollTo().performTextReplacement("20")
        // Dos rangos en el mismo nivel no se pueden guardar.
        pantalla.onNode(hasText("Nivel") and hasText("5")).performScrollTo().performTextReplacement("1")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        pantalla.onAllNodesWithText("1").onLast().performTextReplacement("2")
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo escrito.
        tocar("Guardar")
        pantalla.onNodeWithText("Nivel 1 · Novato").assertIsDisplayed()

        pantalla.runOnUiThread { app.actividades.marcar(id, hoy, Marca.HECHO) }
        pantalla.onNodeWithText("¡Subiste de nivel!").assertIsDisplayed()
        pantalla.onNodeWithText("Gym, nivel 2").assertIsDisplayed()
        pantalla.onNodeWithText("Nuevo rango: Guerrero").assertIsDisplayed()
        tocar("Continuar")
        pantalla.onNodeWithText("¡Subiste de nivel!").assertDoesNotExist()
        pantalla.onNodeWithText("Nivel 2 · Guerrero").assertIsDisplayed()

        tocar("Ficha")
        pantalla.onNodeWithText("2").assertIsDisplayed() // La fuerza.
        pantalla.onNodeWithText("10 monedas").assertIsDisplayed()
        tocarIcono("Cerrar")
        pantalla.onNodeWithText("Nivel 2 · Guerrero").assertExists()
    }

    @Test
    fun canjeaUnPremioYLoDeshace() {
        val id = crearActividad()
        pantalla.runOnUiThread { app.actividades.marcar(id, hoy, Marca.HECHO) }
        pantalla.abrirDeInicio("Personaje")
        tocar("Tienda")
        tocarIcono("Nuevo premio")
        pantalla.onNodeWithText("Nombre").performTextInput("Ver una película")
        tocar("Guardar")
        pantalla.onNodeWithText("Te faltan 90").assertIsDisplayed()
        pantalla.onNodeWithText("Canjear").assertIsNotEnabled()

        tocar("Ver una película")
        pantalla.onNodeWithText("Precio en monedas").performScrollTo().performTextReplacement("8")
        tocar("Guardar")
        tocar("Canjear")
        pantalla.onNodeWithText("Cuesta 8 monedas. Te quedan 2 monedas.").assertIsDisplayed()
        pantalla.onAllNodesWithText("Canjear").onLast().performClick()
        pantalla.onNodeWithText("2 monedas").assertIsDisplayed()
        assertEquals(8, app.rpg.compras().single().precio)

        tocar("Deshacer")
        pantalla.onAllNodesWithText("Deshacer").onLast().performClick()
        pantalla.onNodeWithText("10 monedas").assertIsDisplayed()
        assertTrue(app.rpg.compras().isEmpty())
    }

    @Test
    fun laVidaEstaApagadaHastaQueSeEnciende() {
        pantalla.abrirDeInicio("Personaje")
        pantalla.onNodeWithText("Vida: 100 de 100").assertDoesNotExist()
        tocarIcono("Editar personaje")
        pantalla.onNodeWithText("Nombre").performTextInput("Luna")
        tocarIcono("🦊")
        pantalla.onNodeWithText("Usar vida").assertIsOff()
        tocarAbajo("Usar vida")
        tocarAbajo("Difícil: 20")
        tocar("Guardar")
        pantalla.onNodeWithText("Luna").assertIsDisplayed()
        pantalla.onNodeWithText("Vida: 100 de 100").assertIsDisplayed()
        app.rpg.personaje().run { assertEquals(listOf("🦊", hoy, 20), listOf(avatar, vidaDesde, dano)) }

        tocarIcono("Editar personaje")
        tocarAbajo("Usar vida")
        tocar("Guardar")
        assertNull(app.rpg.personaje().vidaDesde)
    }

    @Test
    fun borraUnaHabilidadSinTocarLaActividad() {
        val id = crearActividad()
        pantalla.runOnUiThread {
            app.rpg.guardar(
                Habilidad(0, "Gym", "💪", ColorEvento.ROJO, setOf(id), emptySet(), 100, 50, listOf(Rango(1, "Novato"))),
            )
        }
        pantalla.abrirDeInicio("Personaje")
        tocar("Habilidades")
        tocar("Gym")
        tocarIcono("Borrar")
        tocar("Borrar")
        assertTrue(app.rpg.habilidades().isEmpty())
        assertEquals(1, app.actividades.todas().size)
    }
}
