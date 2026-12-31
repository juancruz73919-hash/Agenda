package com.agenda.personal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.agenda.personal.datos.Idioma
import com.agenda.personal.datos.Tarjeta
import com.agenda.personal.datos.Tema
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
class PantallaIdiomasTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private fun tarjetas() = app.idiomas.tarjetas(Idioma.INGLES)

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()
    private fun seVe(texto: String) = pantalla.onNodeWithText(texto).assertIsDisplayed()
    private fun campo(nombre: String) = pantalla.onNode(hasText(nombre) and hasSetTextAction())

    @Test
    fun volteaUnaTarjetaLaCorrigeYAgregaOtra() {
        pantalla.irA("Inicio")
        pantalla.onNodeWithText("Inglés: 1000 palabras, aprendidas 0").assertExists()
        pantalla.abrirDeInicio("Idiomas")
        campo("Buscar en inglés o español").performTextInput("year")
        pantalla.onNode(hasText("year") and !hasSetTextAction()).performClick()
        seVe("año")
        tocarIcono("Editar year")
        campo("Significado en español").performTextReplacement("año, curso")
        tocar("Guardar")
        seVe("año, curso")

        tocarIcono("Nueva tarjeta")
        campo("Palabra en inglés").performTextInput("Year")
        campo("Significado en español").performTextInput("algo")
        seVe("Ya tienes una tarjeta con esta palabra.")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        campo("Palabra en inglés").performTextReplacement("sloth")
        campo("Significado en español").performTextReplacement("perezoso")
        tocar("Guardar")
        assertEquals(1001, tarjetas().size)

        tocarIcono("Editar year")
        tocarIcono("Borrar")
        tocar("Borrar")
        assertTrue(tarjetas().none { it.palabra == "year" })
        seVe("Ninguna tarjeta tiene eso.")
    }

    @Test
    fun agregaUnTemaConReglasYEjemplos() {
        pantalla.abrirDeInicio("Idiomas")
        tocar("Temas")
        tocarIcono("Agregar tema")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        campo("Tema").performTextInput("Pasado progresivo")
        campo("Descripción").performTextInput("Algo que estaba pasando")
        campo("Reglas gramaticales").performTextInput("was/were + verbo con -ing")
        campo("Ejemplo 1").performTextInput("I was reading.")
        campo("Ejemplo 2").performTextInput("They were eating.")
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo escrito.
        tocar("Guardar")
        listOf("Descripción", "was/were + verbo con -ing", "I was reading.", "They were eating.").forEach(::seVe)
        val tema = app.idiomas.temas(Idioma.INGLES).single()
        assertEquals(
            Tema(tema.id, "Pasado progresivo", "Algo que estaba pasando", "was/were + verbo con -ing", "I was reading.", "They were eating."),
            tema,
        )
        tocarIcono("Cerrar")
        tocar("Pasado progresivo")
        tocarIcono("Editar")
        tocarIcono("Borrar")
        tocar("Borrar")
        assertTrue(app.idiomas.temas(Idioma.INGLES).isEmpty())
    }

    /** Deja solo dos tarjetas, para saber qué puede salir. */
    private fun conDos() = pantalla.runOnUiThread {
        tarjetas().forEach { app.idiomas.borrarTarjeta(it.id) }
        app.idiomas.guardar(Tarjeta(palabra = "house", significado = "casa, hogar"))
        app.idiomas.guardar(Tarjeta(palabra = "dog", significado = "perro"))
    }

    @Test
    fun practicaDelInglesAlEspanol() {
        conDos()
        pantalla.abrirDeInicio("Idiomas")
        tocar("Practicar")
        tocar("Empezar")
        pantalla.onNodeWithText("Comprobar").assertIsNotEnabled()
        val primeraEsHouse = pantalla.onNodeWithText("house").isDisplayed()
        campo("Escríbela en español").performTextInput(if (primeraEsHouse) "Hogar" else "Perro")
        campo("Escríbela en español").performImeAction()
        seVe("¡Correcto!")
        pantalla.activityRule.scenario.recreate() // Sigue la ronda y no suma otra vez.
        seVe("¡Correcto!")
        tocar("Siguiente")
        campo("Escríbela en español").performTextInput("gato")
        tocar("Comprobar")
        seVe("No es esa")
        seVe(if (primeraEsHouse) "perro" else "casa, hogar")
        tocar("Ver resultado")
        seVe("1 de 2 correctas")
        seVe(if (primeraEsHouse) "dog" else "house")
        assertEquals(1 to 1, tarjetas().sumOf { it.aciertos } to tarjetas().sumOf { it.fallos })
        tocar("Otra ronda")
        seVe("1 de 2")
    }

    @Test
    fun practicaDelEspanolAlIngles() {
        conDos()
        pantalla.abrirDeInicio("Idiomas")
        tocar("Practicar")
        tocar("Español a inglés")
        tocar("Empezar")
        repeat(2) {
            val esPerro = pantalla.onNodeWithText("perro").isDisplayed()
            campo("Escríbela en inglés").performTextInput(if (esPerro) "dog" else "the house")
            tocar("Comprobar")
            seVe("¡Correcto!")
            campo("Escríbela en inglés").performImeAction() // Con el teclado también se sigue.
        }
        seVe("2 de 2 correctas")
        seVe("No fallaste ninguna.")
        tocar("Terminar")
        seVe("Empezar")
        pantalla.onNodeWithText("Aprendidas").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun noLaSeCuentaComoFallo() {
        conDos()
        pantalla.abrirDeInicio("Idiomas")
        tocar("Practicar")
        tocar("Empezar")
        tocar("No la sé")
        seVe("No es esa")
        assertEquals(1, tarjetas().sumOf { it.fallos })
    }
}
