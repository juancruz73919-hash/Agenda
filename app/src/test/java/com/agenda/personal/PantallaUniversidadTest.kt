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
import androidx.compose.ui.test.performTextReplacement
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
class PantallaUniversidadTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()
    private fun escribir(campo: String, texto: String) =
        pantalla.onNodeWithText(campo).performScrollTo().performTextReplacement(texto)

    @Test
    fun creaUnaMateriaConNotasYUnParcialEnElCalendario() {
        pantalla.irA("Inicio")
        tocar("Universidad")
        tocarIcono("Nueva materia")
        pantalla.onNodeWithText("Nombre").performTextInput("Cálculo")
        escribir("Créditos", "4")
        tocar("Guardar")
        tocar("Cálculo")

        tocarIcono("Nueva evaluación")
        escribir("Porcentaje de la materia", "30")
        escribir("Nota", "6")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled() // La escala llega a 5.
        escribir("Nota", "4,5")
        tocar("Guardar")
        pantalla.onNodeWithText("Para aprobar necesitas 2,36 en el 70 % que falta.").assertIsDisplayed()

        tocarIcono("Nueva evaluación")
        escribir("Nombre (opcional)", "Parcial 2")
        escribir("Porcentaje de la materia", "71")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled() // Solo queda el 70 %.
        escribir("Porcentaje de la materia", "35")
        pantalla.onNodeWithText("Poner fecha en el calendario").performScrollTo().performClick()
        pantalla.onNodeWithText("1 día antes").performScrollTo().assertIsDisplayed()
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo escrito.
        tocar("Guardar")
        pantalla.onNodeWithText("Falta repartir el 35 % de la materia.").assertIsDisplayed()

        val evento = app.eventos.entre(LocalDate.now(), LocalDate.now()).single()
        assertEquals("Parcial 2 · Cálculo", evento.titulo)
        tocarIcono("Cerrar")
        pantalla.onNodeWithText("Próximas fechas").assertIsDisplayed()
        pantalla.onNodeWithText("Parcial 2 · Cálculo").assertIsDisplayed()

        tocar("Parcial 2 · Cálculo")
        tocarIcono("Editar materia")
        tocarIcono("Borrar")
        tocar("Borrar")
        assertTrue(app.universidad.materias().isEmpty())
        assertTrue(app.eventos.entre(LocalDate.now(), LocalDate.now()).isEmpty())
    }

    @Test
    fun cambiaLaEscalaYElPeriodo() {
        pantalla.irA("Inicio")
        tocar("Universidad")
        tocar("Escala de notas")
        tocar("100")
        tocar("Guardar")
        pantalla.onNodeWithText("De 0 a 100, se aprueba con 60,0").assertIsDisplayed()

        listOf("Física" to "2025", "Química" to "2024").forEach { (nombre, anio) ->
            tocarIcono("Nueva materia")
            pantalla.onNodeWithText("Nombre").performTextInput(nombre)
            escribir("Año", anio)
            tocar("1")
            tocar("Guardar")
            pantalla.onNodeWithText("$anio-1").assertIsDisplayed()
        }
        tocarIcono("Siguiente")
        pantalla.onNodeWithText("Física").assertIsDisplayed()
        pantalla.onAllNodesWithText("sin notas").onFirst().assertIsDisplayed()
        pantalla.onNodeWithText("Química").assertDoesNotExist()
    }
}
