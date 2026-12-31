package com.agenda.personal

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.agenda.personal.datos.Cuenta
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.TipoCuenta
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
class PantallaCuentasTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()
    private fun texto(texto: String) = pantalla.onNodeWithText(texto)
    private fun tocar(texto: String) = texto(texto).performClick()
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()

    @Test
    fun creaUnCumpleanosYSeVeArribaDelCalendario() {
        pantalla.abrirDeInicio("Cuenta regresiva")
        tocarIcono("Nueva cuenta regresiva")
        texto("¿Qué esperas?").performTextInput("Mi cumple")
        texto("Guardar").assertIsNotEnabled() // Falta la fecha.
        tocar("Cumpleaños")
        texto("Se repite cada año").performScrollTo().assertIsOn()
        texto("Fecha").performScrollTo().performClick()
        tocar("Aceptar")
        texto("Guardar").assertIsEnabled().performClick()
        texto("Hoy").assertIsDisplayed()
        val cuenta = app.cuentas.todas().single()
        assertEquals("Mi cumple", cuenta.titulo)
        assertEquals(TipoCuenta.CUMPLEANOS, cuenta.tipo)
        assertTrue(cuenta.anual)

        tocarIcono("Cerrar")
        pantalla.irA("Calendario")
        tocar("Mi cumple") // La ficha abre las cuentas.
        texto("¡Es hoy!").assertDoesNotExist()
        texto("Mi cumple").performClick()
        tocarIcono("Borrar")
        tocar("Borrar")
        assertTrue(app.cuentas.todas().isEmpty())
    }

    @Test
    fun unEventoSeCuentaDesdeSuFormulario() {
        pantalla.irA("Calendario")
        tocarIcono("Nuevo evento")
        texto("Título").performTextInput("Grado")
        texto("Cuenta regresiva").performScrollTo().performClick()
        tocar("Guardar")
        assertEquals("Grado", app.cuentas.todas().single().titulo)
        assertTrue(app.eventos.desde(hoy).single().cuentaRegresiva)
    }

    @Test
    fun partirDeUnEventoYEditarloSinPerderLoEscrito() {
        pantalla.runOnUiThread {
            app.eventos.guardar(Evento(titulo = "Parcial", fecha = hoy.plusDays(30), inicio = 480, fin = 600))
        }
        pantalla.abrirDeInicio("Cuenta regresiva")
        tocar("Elegir un evento del calendario")
        tocar("Parcial")
        texto("30").assertIsDisplayed()
        texto("4 semanas y 2 días").assertIsDisplayed()
        tocar("Parcial")
        tocar("Examen")
        tocar("Editar evento")
        texto("Parcial").performTextReplacement("Parcial final")
        tocar("Guardar") // El evento.
        texto("Parcial final").assertIsDisplayed()
        tocar("Guardar") // La cuenta.
        assertEquals(TipoCuenta.EXAMEN, app.cuentas.todas().single().tipo)
        assertEquals("Parcial final", app.cuentas.todas().single().titulo)
    }

    @Test
    fun apareceEntreLasAlarmas() {
        pantalla.runOnUiThread {
            app.cuentas.guardar(Cuenta(titulo = "Viaje", fecha = hoy.plusDays(12), desde = hoy))
        }
        tocarIcono("Notificaciones")
        tocar("Alarmas")
        texto("7 días antes, 1 día antes, El mismo día, 9am").assertIsDisplayed()
        tocarIcono("Alarma de Viaje")
        assertEquals(false, app.cuentas.todas().single().avisar)
    }

    @Test
    fun elWidgetMuestraLaPrincipalYAbreLasCuentas() {
        val manager = AppWidgetManager.getInstance(app)
        val id = shadowOf(manager).createWidget(WidgetCuenta::class.java, R.layout.widget_cuenta)
        fun <T : View> ver(vista: Int): T = shadowOf(manager).getViewFor(id).findViewById(vista)
        fun texto(vista: Int) = ver<TextView>(vista).text.toString()
        fun medir(alto: Int) = manager.updateAppWidgetOptions(
            id,
            Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, alto)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, alto)
            },
        )
        app.widgets.actualizar()
        assertEquals(View.GONE, ver<View>(R.id.cabecera).visibility)
        assertEquals("Toca aquí para crear tu primera cuenta regresiva.", texto(R.id.vacio))

        pantalla.runOnUiThread {
            app.cuentas.guardar(Cuenta(titulo = "Viaje", fecha = hoy.plusDays(12), desde = hoy))
            app.cuentas.guardar(Cuenta(titulo = "Tesis", fecha = hoy.plusDays(40), desde = hoy, destacada = true))
        }
        medir(300)
        app.widgets.actualizar()
        assertEquals("40", texto(R.id.numero))
        assertEquals("días", texto(R.id.unidad))
        assertEquals(1, ver<ViewGroup>(R.id.filas).childCount)
        medir(100) // En pequeño solo cabe la principal.
        app.widgets.actualizar()
        assertEquals(0, ver<ViewGroup>(R.id.filas).childCount)
        assertEquals("Tesis", texto(R.id.nombre))

        ver<View>(android.R.id.background).performClick()
        assertEquals("CUENTA", shadowOf(app).nextStartedActivity.getStringExtra(EXTRA_TIPO))
    }
}
