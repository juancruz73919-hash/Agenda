package com.agenda.personal

import android.app.KeyguardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.Adjunto
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Nota
import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TipoVinculo
import com.agenda.personal.datos.Vinculo
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaConocimientoTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()

    private fun nodo(texto: String) = pantalla.onNodeWithText(texto)
    private fun tocar(texto: String) = nodo(texto).performClick()
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()
    private fun bajarHasta(texto: String) =
        pantalla.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(texto))

    private fun abrirBiblioteca() {
        pantalla.irA("Inicio")
        tocar("Conocimiento")
    }

    private fun conDatos(accion: () -> Unit) = pantalla.runOnUiThread(accion)

    private fun crearActividad(nombre: String): Long {
        app.actividades.guardar(
            Actividad(
                nombre = nombre,
                color = ColorEvento.AZUL,
                duracionMinutos = null,
                creada = hoy,
                reglas = listOf(Regla(hoy, DayOfWeek.entries.toSet(), 0, 0)),
            ),
        )
        return app.actividades.todas().last().id
    }

    @Test
    fun escribeBuscaYEditaUnaNota() {
        abrirBiblioteca()
        tocarIcono("Nueva nota")
        nodo("Guardar").assertIsNotEnabled()
        pantalla.onNode(hasText("Título") and hasSetTextAction()).performTextInput("Decoradores")
        nodo("Etiquetas, separadas por comas").performTextInput("python, #Funciones, PYTHON")
        nodo("Escribe aquí").performTextInput("Envuelven una función")
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo escrito.
        tocar("Guardar")
        nodo("#Funciones #python").assertIsDisplayed()
        nodo("Envuelven una función").assertIsDisplayed()
        tocarIcono("Marcar como favorita")
        tocarIcono("Cerrar")

        nodo("Buscar en tus notas").performTextInput("funcion")
        nodo("Decoradores").assertIsDisplayed()
        nodo("funcion").performTextInput("zzz")
        nodo("Ninguna nota coincide.").assertIsDisplayed()
        assertTrue(app.conocimiento.notas().single().favorita)
    }

    @Test
    fun salirSinGuardarPregunta() {
        conDatos { app.conocimiento.guardar(Nota(titulo = "Ideas", cuerpo = "Una")) }
        abrirBiblioteca()
        tocar("Ideas")
        tocarIcono("Editar")
        tocarIcono("Cerrar") // Sin cambios no pregunta.
        tocarIcono("Editar")
        pantalla.onNode(hasText("Una") and hasSetTextAction()).performTextInput("Dos ")
        tocarIcono("Cerrar")
        tocar("Seguir editando")
        tocarIcono("Cerrar")
        tocar("Salir sin guardar")
        nodo("Una").assertIsDisplayed()
        tocarIcono("Editar")
        tocarIcono("Borrar")
        tocar("Borrar")
        assertEquals(0, app.conocimiento.cuantas())
        pantalla.onNodeWithContentDescription("Nueva nota").assertIsDisplayed()
    }

    @Test
    fun pasaDeUnaNotaAOtraYVuelve() {
        conDatos {
            val algebra = app.conocimiento.guardar(Nota(titulo = "Álgebra lineal"))
            val vectores = app.conocimiento.guardar(Nota(titulo = "Vectores", cuerpo = "Magnitud y dirección"))
            app.conocimiento.vincular(algebra, Vinculo(TipoVinculo.NOTA, vectores), true)
        }
        abrirBiblioteca()
        tocar("Álgebra lineal")
        tocar("Vectores")
        nodo("Magnitud y dirección").assertIsDisplayed()
        tocar("Álgebra lineal") // Ya se pasó por ella: retrocede, no la apila.
        tocarIcono("Cerrar")
        pantalla.onNodeWithContentDescription("Nueva nota").assertIsDisplayed()
    }

    @Test
    fun laActividadTieneSusNotasALaMano() {
        conDatos {
            crearActividad("Estudiar Python")
            app.conocimiento.guardar(Nota(titulo = "Generadores", cuerpo = "yield"))
        }
        pantalla.irA("Actividades")
        tocar("Estudiar Python")
        nodo("Vincular notas").performScrollTo().performClick()
        tocar("Generadores")
        pantalla.onNode(isToggleable()).assertIsOn()
        tocarIcono("Nueva nota") // Una creada desde aquí queda vinculada.
        pantalla.onNode(hasText("Título") and hasSetTextAction()).performTextInput("Excepciones")
        tocar("Guardar")
        tocarIcono("Cerrar")
        nodo("Excepciones").performScrollTo().assertIsDisplayed()
        nodo("Generadores").performScrollTo().performClick()
        nodo("yield").assertIsDisplayed()

        // Ir a otra pestaña no la cierra, y cerrarla vuelve a la actividad.
        pantalla.irA("Calendario")
        pantalla.irA("Actividades")
        nodo("yield").assertIsDisplayed()
        tocarIcono("Cerrar")
        nodo("Racha actual").assertIsDisplayed()
    }

    @Test
    fun llegarAUnProyectoDesdeMiDiaQuitaLaNotaAbierta() {
        conDatos {
            app.proyectos.guardar(Proyecto(nombre = "Tesis", limite = hoy))
            app.conocimiento.guardar(Nota(titulo = "Ideas", cuerpo = "Contenido"))
        }
        abrirBiblioteca()
        tocar("Ideas")
        bajarHasta("Elegir actividades y proyectos")
        tocar("Elegir actividades y proyectos")
        tocar("Tesis")
        tocarIcono("Cerrar")
        pantalla.irA("Mi día")
        tocar("Tesis")
        nodo("Ideas").assertIsDisplayed() // En el proyecto, como nota vinculada.
        nodo("Contenido").assertDoesNotExist()
        nodo("Aún no tiene tareas").assertIsDisplayed()
    }

    @Test
    fun conElBloqueoNoSeVenLosTitulos() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        conDatos {
            val actividad = crearActividad("Leer")
            val nota = app.conocimiento.guardar(Nota(titulo = "Secreta"))
            app.conocimiento.vincular(nota, Vinculo(TipoVinculo.ACTIVIDAD, actividad), true)
            app.bloqueo.alternar()
            app.bloqueo.cerrar()
        }
        pantalla.irA("Actividades")
        tocar("Leer")
        nodo("Tus notas están protegidas con tu huella.").performScrollTo().assertIsDisplayed()
        nodo("Secreta").assertDoesNotExist()
        abrirBiblioteca()
        nodo("Secreta").assertDoesNotExist()
        conDatos { app.bloqueo.abrir() }
        nodo("Secreta").assertIsDisplayed()
    }

    @Test
    fun elegirUnArchivoNoVuelveAPedirLaHuella() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        conDatos { app.bloqueo.alternar() }
        fun irYVolver(minutos: Long) {
            pantalla.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            ShadowSystemClock.advanceBy(Duration.ofMinutes(minutos))
            pantalla.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        }
        conDatos { app.bloqueo.esperarRegreso() }
        irYVolver(1)
        assertFalse(app.bloqueo.cerrado)
        conDatos { app.bloqueo.esperarRegreso() }
        irYVolver(5) // Tardó demasiado.
        assertTrue(app.bloqueo.cerrado)
        conDatos { app.bloqueo.abrir() }
        irYVolver(0) // Salir sin elegir nada cierra, como siempre.
        assertTrue(app.bloqueo.cerrado)
    }

    @Test
    fun unArchivoElegidoSeCopiaYSeAbreConOtraApp() {
        val origen = Uri.parse("content://fotos/guia.pdf")
        shadowOf(app.contentResolver).registerInputStream(origen, "contenido".byteInputStream())
        val copia = app.conocimiento.adjuntos.copiar(origen)
        assertEquals("guia.pdf", copia.nombre)
        assertEquals("contenido", app.conocimiento.adjuntos.archivo(copia).readText())
        val pdf = copia.copy(tipo = "application/pdf")
        val perdido = Adjunto("no-existe.pdf", "Perdido.pdf", "application/pdf", 10)
        conDatos { app.conocimiento.guardar(Nota(titulo = "Clase", adjuntos = listOf(pdf, perdido))) }
        abrirBiblioteca()
        tocar("Clase")
        nodo("Perdido.pdf: el archivo no está en este celular.").assertIsDisplayed()
        tocar("guia.pdf · 1 KB")
        val pedido = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, pedido.action)
        assertEquals("application/pdf", pedido.type)
        assertEquals("com.agenda.personal.adjuntos", pedido.data!!.authority)
        assertTrue(pedido.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun creaYBorraUnaColeccion() {
        abrirBiblioteca()
        tocarIcono("Colecciones")
        tocarIcono("Nueva colección")
        nodo("Nombre").performTextInput("HISTORIA")
        nodo("Ya tienes una colección con ese nombre.").assertIsDisplayed()
        nodo("Guardar").assertIsNotEnabled()
        nodo("HISTORIA").performTextInput("s de familia ")
        tocar("Guardar")
        assertEquals(7, app.conocimiento.colecciones().size)
        tocar("Historia")
        tocarIcono("Borrar")
        tocar("Borrar")
        assertEquals(6, app.conocimiento.colecciones().size)
    }
}
