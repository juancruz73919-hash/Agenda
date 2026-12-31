package com.agenda.personal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.Tarea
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
class PantallaProyectosTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()
    private fun casilla(nombre: String) = pantalla.onNodeWithContentDescription("$nombre, hecha")

    private fun agregar(campo: String, vararg nombres: String) = nombres.forEach {
        pantalla.onNodeWithText(campo).performTextInput(it)
        pantalla.onNodeWithText(campo).performImeAction()
    }

    @Test
    fun divideUnProyectoYVeSuAvance() {
        pantalla.irA("Inicio")
        tocar("Proyectos")
        tocarIcono("Nuevo proyecto")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        pantalla.onNodeWithText("Nombre").performTextInput("Mudanza")
        tocar("Guardar")
        pantalla.onNodeWithText("Aún no tiene tareas").assertIsDisplayed()

        agregar("Nueva tarea", "Empacar", "Contratar camión", " ")
        tocarIcono("Dividir Empacar en subtareas")
        agregar("Nueva subtarea", "Libros", "Ropa")
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo abierto.
        tocarIcono("Dejar de dividir Empacar")
        pantalla.onNodeWithText("0 de 3 pasos").assertIsDisplayed()

        casilla("Libros").performClick()
        casilla("Empacar").assertIsOff()
        pantalla.onNodeWithText("1 de 2").assertIsDisplayed()
        casilla("Empacar").performClick() // Marca lo que faltaba.
        casilla("Ropa").assertIsOn()
        casilla("Contratar camión").performClick()
        pantalla.onNodeWithText("Terminado el ${hoy.fechaCorta()}").assertIsDisplayed()

        tocarIcono("Cerrar")
        pantalla.onNodeWithText("Terminados").assertIsDisplayed()
        tocar("Mudanza")

        tocar("Ropa")
        pantalla.onNodeWithText("Nombre").performTextReplacement("Zapatos")
        tocar("Guardar")
        tocar("Empacar")
        tocarIcono("Borrar")
        pantalla.onNodeWithText("Se borra Empacar con sus 2 subtareas.").assertIsDisplayed()
        tocar("Borrar")
        pantalla.onNodeWithText("1 de 1 paso").assertIsDisplayed()
        assertEquals("Contratar camión", app.proyectos.tareas().single().nombre)
        tocarIcono("Editar")
        tocarIcono("Borrar")
        tocar("Borrar")
        assertTrue(app.proyectos.proyectos().isEmpty())
        pantalla.onNodeWithContentDescription("Nuevo proyecto").assertIsDisplayed()
    }

    @Test
    fun miDiaMuestraLaFechaLimiteYAbreElProyecto() {
        pantalla.runOnUiThread {
            val id = app.proyectos.guardar(Proyecto(nombre = "Tesis"))
            app.proyectos.guardarTarea(Tarea(proyectoId = id, nombre = "Entregar borrador", limite = hoy.minusDays(1)))
        }
        pantalla.irA("Mi día")
        pantalla.onNodeWithText("Venció el ${hoy.minusDays(1).fechaCorta()}").assertIsDisplayed()
        tocar("Entregar borrador")
        pantalla.onNodeWithText("0 de 1 paso").assertIsDisplayed()
        casilla("Entregar borrador").performClick()
        tocarIcono("Cerrar")
        pantalla.onNodeWithText("Terminados").assertIsDisplayed()
        pantalla.irA("Mi día")
        pantalla.onNodeWithText("Entregar borrador").assertDoesNotExist()
    }
}
