package com.agenda.personal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.agenda.personal.datos.Lista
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
class PantallaListasTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()
    private fun fila(nombre: String) = pantalla.onNode(hasText(nombre) and hasClickAction())

    private fun agregar(vararg nombres: String) = nombres.forEach {
        pantalla.onNodeWithText("Agregar a la lista").performTextInput(it)
        pantalla.onNodeWithText("Agregar a la lista").performImeAction()
    }

    @Test
    fun haceElMercadoYUsaLaListaOtraVez() {
        pantalla.irA("Inicio")
        pantalla.onNodeWithText("Mercado, compras o cosas por llevar").assertIsDisplayed()
        tocar("Listas rápidas")
        tocar("Mercado")
        agregar("Leche", "Pan", " ", "Huevos", "pan")
        pantalla.onNodeWithText("pan ya estaba en la lista").assertIsDisplayed()
        fila("Leche").performClick()
        fila("Pan").performClick()
        pantalla.activityRule.scenario.recreate() // Girar el celular no cierra la lista.
        fila("Leche").assertIsOn()
        fila("Huevos").assertIsOff()
        pantalla.onNodeWithText("Marcado (2)").assertIsDisplayed()

        tocar("Desmarcar")
        pantalla.onNodeWithText("Todo lo marcado vuelve a quedar pendiente.").assertIsDisplayed()
        pantalla.onAllNodesWithText("Desmarcar").onLast().performClick()
        fila("Leche").assertIsOff()
        fila("Pan").performClick()
        tocar("Quitar")
        pantalla.onAllNodesWithText("Quitar").onLast().performClick()
        assertEquals(listOf("Leche", "Huevos"), app.listas.articulos().map { it.nombre })

        tocarIcono("Editar Huevos")
        pantalla.onNodeWithText("Nombre").performTextReplacement("12 huevos")
        tocar("Guardar")
        tocarIcono("Editar Leche")
        tocarIcono("Borrar")
        fila("12 huevos").performClick()
        pantalla.onNodeWithText("Ya está todo").assertIsDisplayed()
        tocarIcono("Cerrar")
        pantalla.onNodeWithText("1 de 1").assertIsDisplayed()
        tocarIcono("Cerrar")
        pantalla.onNodeWithText("Nada pendiente").assertIsDisplayed()
    }

    @Test
    fun creaUnaListaConOtroNombreYLaBorra() {
        pantalla.irA("Inicio")
        tocar("Listas rápidas")
        tocarIcono("Nueva lista")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        pantalla.onNodeWithText("Nombre").performTextInput("Viaje a Cartagena")
        tocar("Guardar")
        agregar("Cargador")
        tocarIcono("Editar")
        tocarIcono("Borrar")
        pantalla.onNodeWithText("Se borra Viaje a Cartagena con todo lo que tiene.").assertIsDisplayed()
        tocar("Borrar")
        assertTrue(app.listas.listas().isEmpty() && app.listas.articulos().isEmpty())
        pantalla.onNodeWithText("Por llevar").assertIsDisplayed()
    }

    @Test
    fun loRecienAgregadoQuedaALaVistaEnUnaListaLarga() {
        pantalla.runOnUiThread {
            val id = app.listas.guardar(Lista(nombre = "Viaje"))
            repeat(40) { app.listas.agregar(id, "Cosa $it") }
        }
        pantalla.irA("Inicio")
        tocar("Listas rápidas")
        tocar("Viaje")
        agregar("Pasaporte")
        fila("Pasaporte").assertIsDisplayed()
    }
}
