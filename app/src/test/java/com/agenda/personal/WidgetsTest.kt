package com.agenda.personal

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenEnfoque
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.MINUTOS_DEL_DIA
import com.agenda.personal.datos.Paleta
import com.agenda.personal.datos.Regla
import com.agenda.personal.ui.Pestana
import com.agenda.personal.ui.colores
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35], qualifiers = "w411dp-h891dp-xhdpi")
class WidgetsTest {
    private val app = RuntimeEnvironment.getApplication() as AgendaApp
    private val manager = AppWidgetManager.getInstance(app)
    private val hoy = LocalDate.now()

    private fun poner(clase: Class<out ProveedorWidget>, layout: Int, alto: Int = 300): Int {
        val id = shadowOf(manager).createWidget(clase, layout)
        assertTrue(manager.getAppWidgetIds(ComponentName(app, clase)).contains(id))
        manager.updateAppWidgetOptions(
            id,
            Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, alto)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, alto)
            },
        )
        app.widgets.actualizar()
        return id
    }

    private fun ponerDia(alto: Int = 300) = poner(WidgetDia::class.java, R.layout.widget_dia, alto)
    private fun ponerTemporizador() = poner(WidgetTemporizador::class.java, R.layout.widget_temporizador)

    private fun <T : View> Int.ver(vista: Int): T? = shadowOf(manager).getViewFor(this).findViewById(vista)
    private fun Int.texto(vista: Int) = ver<TextView>(vista)!!.text.toString()

    private fun Int.filas(): List<View> =
        ver<ViewGroup>(R.id.filas)!!.let { filas -> List(filas.childCount) { filas.getChildAt(it) } }

    private fun List<View>.nombres() = map { it.findViewById<TextView>(R.id.nombre).text.toString() }

    private fun View.tocar() {
        assertTrue(performClick())
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun crear(nombre: String, minutos: Int?): Long = app.actividades.guardar(
        Actividad(0, nombre, ColorEvento.VERDE, minutos, hoy, listOf(Regla(hoy, DayOfWeek.entries.toSet(), 0, 0))),
    )

    @Test
    fun muestraElDiaYPoneElBotonSoloEnLasActividades() {
        app.eventos.guardar(Evento(titulo = "Feria", fecha = hoy, inicio = 0, fin = MINUTOS_DEL_DIA))
        app.eventos.guardar(Evento(titulo = "Otro día", fecha = hoy.plusDays(1), inicio = 0, fin = 60))
        crear("Correr", 25)
        val filas = ponerDia().filas()
        assertEquals(listOf("Feria", "Correr"), filas.nombres())
        assertEquals("Ahora · 12 – 12am", filas[0].findViewById<TextView>(R.id.detalle).text.toString())
        assertEquals("25 min", filas[1].findViewById<TextView>(R.id.detalle).text.toString())
        assertEquals(View.GONE, filas[0].findViewById<View>(R.id.iniciar).visibility)
        assertEquals("Iniciar Correr", filas[1].findViewById<View>(R.id.iniciar).contentDescription)
    }

    @Test
    fun iniciaPausaYTerminaSinAbrirLaApp() {
        val id = crear("Correr", 25)
        val widget = ponerDia()
        widget.filas().single().findViewById<View>(R.id.iniciar).tocar()
        assertEquals(id, app.temporizador.activo?.actividadId)
        assertNotNull(app.temporizador.activo?.objetivo)
        assertTrue(widget.filas().isEmpty())
        assertEquals("Correr", widget.texto(R.id.nombre))
        assertTrue(widget.ver<Chronometer>(R.id.reloj)!!.isCountDown)

        widget.ver<View>(R.id.principal)!!.tocar()
        assertFalse(app.temporizador.activo!!.corriendo)
        assertEquals("En pausa", widget.texto(R.id.detalle))
        assertEquals(View.GONE, widget.ver<View>(R.id.reloj)!!.visibility)
        widget.ver<View>(R.id.principal)!!.tocar()
        assertTrue(app.temporizador.activo!!.corriendo)

        widget.ver<View>(R.id.terminar)!!.tocar()
        assertNull(app.temporizador.activo)
        assertEquals(listOf("Correr"), widget.filas().nombres())
    }

    @Test
    fun unToqueAtrasadoNoCierraLoQueEstaEnMarcha() {
        crear("Correr", null)
        crear("Leer", null)
        val widget = ponerTemporizador()
        val (correr, leer) = widget.filas().map { it.findViewById<View>(R.id.iniciar) }
        correr.tocar()
        val abierto = app.temporizador.activo
        leer.tocar()
        assertEquals(abierto, app.temporizador.activo)
        assertFalse(widget.ver<Chronometer>(R.id.reloj)!!.isCountDown)
    }

    @Test
    fun elDescansoSeVeYEmpiezaElSiguienteBloque() {
        // Guardado antes de abrir el control, como si el proceso empezara en pleno descanso.
        val haceUnMinuto = Instant.now().minusSeconds(60)
        AlmacenEnfoque(app).guardar(Enfoque(crear("Leer", null), Ritmo(), descansoDesde = haceUnMinuto))
        val widget = ponerTemporizador()
        assertEquals("Descanso. Sigue el bloque 2 de 4", widget.texto(R.id.detalle))
        assertTrue(widget.ver<Chronometer>(R.id.reloj)!!.isCountDown)
        widget.ver<View>(R.id.principal)!!.tocar()
        assertEquals("Bloque 2 de 4", widget.texto(R.id.detalle))
        widget.ver<View>(R.id.terminar)!!.tocar()
        assertNull(app.temporizador.enfoque)
        assertEquals(listOf("Leer"), widget.filas().nombres())
    }

    @Test
    fun diceCuantasNoCaben() {
        repeat(6) { crear("Actividad $it", null) }
        val chico = ponerDia(alto = 170)
        assertEquals(2, chico.filas().size)
        assertEquals("y 4 más", chico.texto(R.id.mas))
        val grande = ponerDia(alto = 400)
        assertEquals(6, grande.filas().size)
        assertEquals(View.GONE, grande.ver<View>(R.id.mas)!!.visibility)
    }

    @Test
    fun sinNadaLoDiceYAlTocarloAbreMiDia() {
        val widget = ponerDia()
        assertEquals("No tienes nada para hoy.", widget.texto(R.id.vacio))
        widget.ver<View>(android.R.id.background)!!.tocar()
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Pestana.MI_DIA.name, intent.getStringExtra(EXTRA_PESTANA))
    }

    @Test
    fun loCambiadoEnLaAppSeVeAlSalir() {
        val widget = ponerDia()
        val pantalla = Robolectric.buildActivity(MainActivity::class.java).setup()
        app.eventos.guardar(Evento(titulo = "Cena", fecha = hoy, inicio = 0, fin = MINUTOS_DEL_DIA))
        assertTrue(widget.filas().isEmpty())
        pantalla.pause().stop()
        assertEquals(listOf("Cena"), widget.filas().nombres())
    }

    @Test
    fun usanLaPaletaElegida() {
        crear("Correr", null)
        app.apariencia.elegir(Paleta.BOSQUE)
        val widget = ponerDia()
        fun View.filtro() = (this as ImageView).colorFilter
        fun filtro(color: Color) = PorterDuffColorFilter(color.toArgb(), PorterDuff.Mode.SRC_ATOP)
        val colores = Paleta.BOSQUE.colores
        assertEquals(filtro(colores.background), widget.ver<View>(R.id.fondo)!!.filtro())
        val iniciar = widget.filas().single().findViewById<View>(R.id.iniciar)
        assertEquals(filtro(colores.primary), iniciar.filtro())
        iniciar.tocar()
        assertEquals(filtro(colores.surfaceContainerHighest), widget.ver<View>(R.id.tarjeta)!!.filtro())
    }

    @Test
    fun sinWidgetsNoProgramaNada() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val alarmas = shadowOf(app.getSystemService(AlarmManager::class.java))
        app.widgets.actualizar()
        assertTrue(alarmas.scheduledAlarms.isEmpty())
        ponerDia()
        // RTC y no RTC_WAKEUP: no despierta el celular.
        assertEquals(AlarmManager.RTC, alarmas.scheduledAlarms.single().type)
    }
}
