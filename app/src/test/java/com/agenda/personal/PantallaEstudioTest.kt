package com.agenda.personal

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.agenda.personal.datos.AlmacenEstudio
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Evaluacion
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Ficha
import com.agenda.personal.datos.Materia
import com.agenda.personal.datos.Mazo
import com.agenda.personal.datos.Nota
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
class PantallaEstudioTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performScrollTo().performClick()
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()
    private fun seVe(texto: String) = pantalla.onNodeWithText(texto).performScrollTo().assertIsDisplayed()
    private fun campo(nombre: String) = pantalla.onNode(hasText(nombre) and hasSetTextAction())

    private fun conNota() = pantalla.runOnUiThread {
        app.conocimiento.guardar(Nota(titulo = "Célula", cuerpo = "Núcleo: guarda el ADN\n\nRibosoma: hace proteínas"))
    }

    @Test
    fun creaTarjetasDeUnaNotaYLasRepasa() {
        conNota()
        pantalla.abrirDeInicio("Tarjetas de estudio")
        tocarIcono("Nuevo mazo")
        campo("Nombre").performTextInput("Biología")
        pantalla.onNodeWithText("Guardar").performClick()
        tocar("Crear tarjetas desde una nota")
        tocar("Célula")
        pantalla.onNodeWithText("Guardar").performClick()
        assertEquals(listOf("Núcleo", "Ribosoma"), app.estudio.fichas().map { it.pregunta })

        tocar("Repasar (2)")
        seVe("Núcleo")
        pantalla.onNodeWithText("guarda el ADN").assertDoesNotExist()
        tocar("Ver respuesta")
        pantalla.activityRule.scenario.recreate() // Girar el celular no la vuelve a tapar.
        seVe("guarda el ADN")
        tocar("Ver la nota")
        tocarIcono("Cerrar") // Y al cerrarla sigue el repaso.
        seVe("guarda el ADN")
        tocar("No la sabía")
        tocar("Ver respuesta")
        tocar("La sabía")
        seVe("Núcleo")
        pantalla.onNodeWithText("guarda el ADN").assertDoesNotExist()
        tocar("Ver respuesta")
        tocar("Me costó")
        seVe("Repasaste 2 tarjetas")
        seVe("No supiste 1 a la primera. Vuelve mañana.")
        tocar("Terminar")
        seVe("Te sabes 2 de 2")
        seVe("Repasar todas de todos modos")
    }

    @Test
    fun laMismaTarjetaVuelveTapada() {
        pantalla.runOnUiThread { app.estudio.guardar(listOf(Ficha(0, app.estudio.guardar(Mazo(nombre = "A")), "Uno", "Dos"))) }
        pantalla.abrirDeInicio("Tarjetas de estudio")
        tocar("A")
        tocar("Repasar (1)")
        tocar("Ver respuesta")
        tocar("No la sabía")
        pantalla.onNodeWithText("Dos").assertDoesNotExist()
        tocar("Ver respuesta")
        tocar("Editar")
        tocarIcono("Borrar")
        pantalla.onNodeWithText("Borrar").performClick()
        assertTrue(app.estudio.fichas().isEmpty())
        tocar("Terminar")
        seVe("Aún no tiene tarjetas")
    }

    @Test
    fun desdeLaNotaCreaUnMazoYNoRepite() {
        conNota()
        pantalla.abrirDeInicio("Conocimiento")
        pantalla.onNodeWithText("Célula").performClick()
        pantalla.onNodeWithText("Crear tarjetas").performClick()
        tocar("Ribosoma") // La quita.
        pantalla.onNodeWithText("Guardar").performClick()
        assertEquals("Célula", app.estudio.mazos().single().nombre)
        assertEquals("Núcleo", app.estudio.fichas().single().pregunta)
        seVeSinBajar("1 tarjeta")
        pantalla.onNodeWithText("Crear tarjetas").performClick()
        pantalla.onNodeWithText("Núcleo").assertDoesNotExist()
        tocar("Ribosoma")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
    }

    private fun seVeSinBajar(texto: String) = pantalla.onNodeWithText(texto).assertIsDisplayed()

    @Test
    fun desdeLaMateriaPreparaElParcial() {
        pantalla.runOnUiThread {
            app.universidad.guardarMateria(Materia(nombre = "Cálculo", creditos = 4, periodo = hoy.periodo()))
            val materia = app.universidad.materias().single().id
            app.universidad.guardarEvaluacion(
                Evaluacion(0, materia, "Parcial 1", evento = Evento(titulo = "", fecha = hoy.plusDays(3), inicio = 480, fin = 600)),
            )
            val mazo = app.estudio.guardar(Mazo(nombre = "Derivadas", materiaId = materia))
            app.estudio.guardar(listOf(Ficha(0, mazo, "x²", "2x")))
            app.estudio.anotar(app.estudio.fichas().single().copy(ultimo = hoy.minusDays(1), intervalo = 50))
        }
        pantalla.irA("Inicio")
        // En la tarjeta de Universidad y en la de estudio.
        pantalla.onAllNodesWithText("Parcial 1 · Cálculo: en 3 días", useUnmergedTree = true).assertCountEquals(2)
        pantalla.abrirDeInicio("Universidad")
        tocar("Cálculo")
        seVe("1 por repasar")
        tocar("Tarjetas de estudio")
        seVe("Parcial 1 · Cálculo: en 3 días")
        tocar("Derivadas")
        seVe("Repasar (1)")
    }

    @Test
    fun alActualizarConservaLasNotasYAlBorrarLaNotaSigueLaTarjeta() {
        val contexto = RuntimeEnvironment.getApplication()
        conNota()
        BaseDatos(contexto).use { it.writableDatabase.volverALaVersion(17) }
        BaseDatos(contexto).use { base ->
            val estudio = AlmacenEstudio(base)
            val nota = app.conocimiento.notas().single().id
            val mazo = estudio.guardar(Mazo(nombre = "A"))
            estudio.guardar(listOf(Ficha(0, mazo, "p", "r", nota)))
            estudio.guardar(Mazo(mazo, "B"))
            base.writableDatabase.delete("notas", null, null)
            assertNull(estudio.fichas().single().notaId)
            estudio.borrarMazo(mazo)
            assertTrue(estudio.fichas().isEmpty())
        }
    }
}
