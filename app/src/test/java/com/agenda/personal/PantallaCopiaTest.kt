package com.agenda.personal

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.agenda.personal.datos.Evento
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaCopiaTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val archivo = Uri.parse("content://archivos/agenda.copia")

    private fun nodo(texto: String) = pantalla.onNodeWithText(texto)
    private fun tocar(texto: String) = nodo(texto).performClick()

    /** Lo que se pidió al selector de Android y, enseguida, lo que la persona eligió en él. */
    private fun elegirArchivo(): Intent {
        pantalla.waitForIdle()
        val pedido = shadowOf(pantalla.activity).nextStartedActivityForResult
        pantalla.runOnUiThread {
            shadowOf(pantalla.activity).receiveResult(pedido.intent, Activity.RESULT_OK, Intent().setData(archivo))
        }
        return pedido.intent
    }

    private fun esperar() {
        repeat(1000) {
            shadowOf(Looper.getMainLooper()).idle()
            if (!app.copias.ocupada) return
            Thread.sleep(10)
        }
    }

    @Test
    fun guardaUnaCopiaYMuestraLoQueTraeAntesDeRestaurarla() {
        pantalla.runOnUiThread {
            app.eventos.guardar(Evento(titulo = "Yoga", fecha = LocalDate.now(), inicio = 60, fin = 120))
        }
        val salida = ByteArrayOutputStream()
        shadowOf(app.contentResolver).registerOutputStream(archivo, salida)
        pantalla.irA("Inicio")
        nodo("Aún no has guardado ninguna").performScrollTo().performClick()
        tocar("Crear copia")
        nodo("Siguiente").assertIsNotEnabled()
        nodo("Contraseña").performTextInput("mi clave larga")
        nodo("Repite la contraseña").performTextInput("mi clabe")
        nodo("Las contraseñas no son iguales.").assertIsDisplayed()
        nodo("Siguiente").assertIsNotEnabled()
        pantalla.onNodeWithContentDescription("Mostrar la contraseña").performClick()
        nodo("mi clabe").performTextInput("X") // Escribe al final.
        pantalla.onNodeWithContentDescription("Cerrar").performClick()

        tocar("Crear copia")
        nodo("Contraseña").performTextInput("mi clave larga")
        nodo("Repite la contraseña").performTextInput("mi clave larga")
        nodo("Siguiente").assertIsEnabled().performClick()
        val pedido = elegirArchivo()
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, pedido.action)
        assertEquals("agenda-${LocalDate.now()}.copia", pedido.getStringExtra(Intent.EXTRA_TITLE))
        esperar()
        assertEquals(EstadoCopia.Guardada, app.copias.estado)
        nodo("Listo. La copia quedó donde elegiste.").assertIsDisplayed()
        pantalla.onNodeWithText("Última copia: ", substring = true).assertIsDisplayed()

        pantalla.runOnUiThread {
            app.eventos.guardar(Evento(titulo = "Otro", fecha = LocalDate.now(), inicio = 60, fin = 120))
        }
        shadowOf(app.contentResolver).registerInputStream(archivo, ByteArrayInputStream(salida.toByteArray()))
        tocar("Elegir archivo")
        elegirArchivo()
        nodo("Contraseña").performTextInput("mi clave larga")
        tocar("Siguiente")
        esperar()
        assertTrue("${app.copias.estado}", app.copias.estado is EstadoCopia.PorConfirmar)
        pantalla.onNodeWithText("Eventos: 1", substring = true).assertIsDisplayed()
        pantalla.onNodeWithText("Eventos: 2", substring = true).assertIsDisplayed()
        tocar("Reemplazar todo")
        nodo("¿Reemplazar todo por la copia?").assertIsDisplayed()
        // Hay dos: el de la pregunta y el de la pantalla.
        pantalla.activityRule.scenario.recreate()
        tocar("Cancelar")
        nodo("Elegir archivo").assertIsDisplayed()
        assertEquals(EstadoCopia.Libre, app.copias.estado)
    }

    @Test
    fun muestraLasAutomaticasYSePuedenRestaurarOBorrar() {
        pantalla.runOnUiThread {
            app.eventos.guardar(Evento(titulo = "Yoga", fecha = LocalDate.now(), inicio = 60, fin = 120))
        }
        pantalla.irA("Inicio")
        nodo("Aún no has guardado ninguna").performScrollTo().performClick()
        nodo("La primera se guarda con la próxima actualización.").performScrollTo().assertIsDisplayed()
        shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).run {
            longVersionCode = 101
            versionName = "0.101.0"
        }
        pantalla.runOnUiThread {
            app.copias.guardarSiSeActualizo()
            app.eventos.guardar(Evento(titulo = "Otro", fecha = LocalDate.now(), inicio = 60, fin = 120))
        }
        nodo("Antes de la versión 0.101.0").performScrollTo().assertIsDisplayed()
        nodo("Restaurar").performScrollTo().performClick()
        esperar()
        pantalla.onNodeWithText("Eventos: 1", substring = true).assertIsDisplayed()
        pantalla.onNodeWithText("Eventos: 2", substring = true).assertIsDisplayed()
        tocar("Cancelar")
        nodo("Borrar las automáticas").performScrollTo().performClick()
        tocar("Borrar")
        nodo("La primera se guarda con la próxima actualización.").performScrollTo().assertIsDisplayed()
        assertEquals(2, app.eventos.entre(LocalDate.now(), LocalDate.now()).size)
    }

    @Test
    fun conElBloqueoPideLaHuella() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        pantalla.runOnUiThread {
            app.bloqueo.alternar()
            app.bloqueo.cerrar()
        }
        pantalla.irA("Inicio")
        nodo("Aún no has guardado ninguna").performScrollTo().performClick()
        nodo("Guardar una copia").assertDoesNotExist()
        nodo("Desbloquear").assertIsDisplayed()
        pantalla.runOnUiThread { app.bloqueo.abrir() }
        nodo("Guardar una copia").assertIsDisplayed()
        assertTrue(app.bloqueo.activo)
    }
}
