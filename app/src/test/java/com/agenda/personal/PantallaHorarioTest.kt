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
import androidx.compose.ui.test.performTextReplacement
import com.agenda.personal.datos.Clase
import com.agenda.personal.datos.MarcaClase
import com.agenda.personal.datos.Materia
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
class PantallaHorarioTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performScrollTo().performClick()
    private fun boton(texto: String) = pantalla.onNodeWithText(texto).performClick()
    private fun icono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()
    private fun seVe(texto: String) = pantalla.onNodeWithText(texto).assertIsDisplayed()

    private fun materia(faltas: Int? = null) = pantalla.runOnUiThread {
        app.universidad.guardarMateria(Materia(0, "Cálculo", creditos = 4, periodo = hoy.periodo(), faltasPermitidas = faltas))
    }

    /** Una clase hoy, a primera hora. */
    private fun clase(salon: String = "Salón 204") = pantalla.runOnUiThread {
        val id = app.universidad.materias().single().id
        app.horario.guardar(listOf(Clase(0, id, hoy.dayOfWeek, 360, 480, salon)))
    }

    @Test
    fun creaClasesDeVariosDiasYLasCambia() {
        materia()
        pantalla.abrirDeInicio("Universidad")
        tocar("Horario de clases")
        icono("Nueva clase")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled() // Falta el día.
        icono("lunes")
        icono("miércoles")
        pantalla.onNodeWithText("Salón (opcional)").performScrollTo().performTextReplacement("204")
        pantalla.onNodeWithText("Primer día de clases").performScrollTo().assertIsDisplayed() // Es la primera.
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo escrito.
        boton("Guardar")
        seVe("Lunes")
        seVe("Miércoles")
        assertEquals(2, app.horario.horario().clases.size)
        assertTrue(app.horario.horario().tieneFechas(hoy.periodo()))

        pantalla.onAllNodesWithText("8 – 10am · 204").onFirst().performClick()
        pantalla.onNodeWithText("Primer día de clases").assertDoesNotExist()
        icono("martes") // De un solo día: la mueve.
        boton("Guardar")
        seVe("Martes")
        pantalla.onNodeWithText("Lunes").assertDoesNotExist()

        icono("Nueva clase")
        icono("martes")
        seVe("Se cruza con Cálculo, martes 8 – 10am.")
        icono("Cerrar")
        pantalla.onAllNodesWithText("8 – 10am · 204").onFirst().performClick()
        icono("Borrar")
        boton("Borrar")
        assertEquals(1, app.horario.horario().clases.size)
    }

    @Test
    fun enElCalendarioSeMarcaUnaFaltaYSeAbreLaMateria() {
        materia(faltas = 1)
        clase()
        pantalla.irA("Calendario")
        seVe("Salón 204")
        boton("Cálculo")
        seVe("Faltas: 0 de 1 permitidas. Te queda 1.")
        boton("Falté")
        seVe("Faltas: 1 de 1 permitidas. Ya no puedes faltar más.")
        assertEquals(MarcaClase.FALTE, app.horario.horario().en(hoy).single().marca)
        boton("Abrir materia")
        seVe("Clases y faltas")
        seVe("Faltas: 1 de 1 permitidas. Ya no puedes faltar más.")

        boton("Clases y faltas")
        tocar("Falté")
        boton("No hubo clase")
        boton("Abrir materia") // También cierra lo que estaba abierto en ella.
        seVe("Faltas: 0 de 1 permitidas. Te queda 1.")
        assertEquals(MarcaClase.NO_HUBO, app.horario.horario().en(hoy).single().marca)
    }

    @Test
    fun saleEnMiDiaYEnInicio() {
        materia()
        clase("")
        pantalla.irA("Mi día")
        tocar("Cálculo")
        seVe("Fui")
        boton("Listo")
        pantalla.irA("Inicio")
        pantalla.onNodeWithText("1 clase hoy").performScrollTo().assertIsDisplayed()
    }
}
