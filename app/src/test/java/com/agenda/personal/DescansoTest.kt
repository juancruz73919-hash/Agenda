package com.agenda.personal

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import com.agenda.personal.datos.AlmacenDescanso
import com.agenda.personal.datos.DESCANSO_INICIAL
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DescansoTest {
    private class AvisoFalso : AvisoDescanso {
        var programado: Instant? = null
        val mostrados = mutableListOf<String>()
        override fun programar(cuando: Instant) { programado = cuando }
        override fun cancelar() { programado = null }
        override fun mostrar(ejercicio: String, descanso: Descanso) { mostrados += ejercicio }
        override fun quitar() = Unit
    }

    private val contexto = RuntimeEnvironment.getApplication()
    private val aviso = AvisoFalso()
    private val inicio = Instant.parse("2027-01-01T15:00:00Z")
    private var ahora = inicio
    private val nombres = mutableMapOf(1L to "Sentadilla", 2L to "Plancha")

    /** Un control nuevo solo sabe lo que está guardado, como al cerrarse la app. */
    private fun abrir() = ControlDescanso(AlmacenDescanso(contexto), aviso, { nombres[it] }, { ahora })
    private fun alSegundo(segundo: Long) { ahora = inicio.plusSeconds(segundo) }

    @Test
    fun avisaUnaSolaVezAunqueLaAppSeCierre() {
        abrir().empezar(7, 1)
        assertEquals(inicio.plusSeconds(90), aviso.programado)
        alSegundo(89)
        abrir().recuperar()
        assertTrue(aviso.mostrados.isEmpty())
        alSegundo(90)
        abrir().recuperar()
        abrir().recuperar()
        assertEquals(listOf("Sentadilla"), aviso.mostrados)
        assertTrue(abrir().actual!!.avisado)
        alSegundo(90 + DESCANSO_OLVIDADO.seconds)
        abrir().recuperar()
        assertNull(abrir().actual)
    }

    @Test
    fun siSeDescubreMuyTardeYaNoAvisa() {
        abrir().empezar(7, 1)
        alSegundo(3_600)
        abrir().recuperar()
        assertNull(abrir().actual)
        assertTrue(aviso.mostrados.isEmpty())
    }

    @Test
    fun seAlargaSeSaltaYSeCierraConSuEntrenamiento() {
        val control = abrir()
        control.empezar(7, 1)
        control.alargar()
        assertEquals(inicio.plusSeconds(105), aviso.programado)
        control.cerrarDe(8) // Otro entrenamiento no lo toca.
        assertNotNull(control.actual)
        control.cerrarDe(7)
        assertNull(control.actual)
        assertNull(aviso.programado)

        control.empezar(7, 1)
        alSegundo(200)
        control.alargar() // Ya había terminado.
        assertTrue(control.actual!!.avisado)
        assertEquals(Duration.ofSeconds(90), control.actual!!.total)
    }

    @Test
    fun cadaEjercicioTieneSuTiempo() {
        val control = abrir()
        assertTrue(control.automatico)
        control.configurar(1, 180, paraTodos = false, automatico = false)
        assertFalse(abrir().automatico)
        assertEquals(180, abrir().segundos(1))
        assertEquals(DESCANSO_INICIAL, abrir().segundos(2))
        control.configurar(2, 60, paraTodos = true, automatico = true)
        assertEquals(listOf(60, 60), listOf(1L, 2L).map(abrir()::segundos))
        control.configurar(1, 180, paraTodos = false, automatico = true)
        control.empezar(7, 1)
        control.borrarEjercicio(1)
        assertNull(control.actual)
        assertEquals(60, control.segundos(1))
    }

    @Test
    fun siSeAtrasaLaHoraNoDuraMasDeLaCuenta() {
        val descanso = Descanso(7, 1, inicio, Duration.ofSeconds(90))
        assertEquals(Duration.ofSeconds(90), descanso.restante(inicio.minusSeconds(3_600)))
    }

    @Test
    fun laCopiaDeSeguridadLlevaLosTiemposPeroNoElAbierto() {
        val control = abrir()
        control.configurar(1, 180, paraTodos = false, automatico = false)
        control.empezar(7, 1)
        val claves = contexto.getSharedPreferences("descanso", Context.MODE_PRIVATE).all.keys
        assertEquals(setOf("automatico", "ejercicio_1"), claves.filter(AlmacenDescanso::seCopia).toSet())
        control.cerrar()
        assertEquals(180, abrir().segundos(1)) // Cerrarlo no borra lo elegido.
    }

    @Test
    fun laAlarmaMuestraUnaNotificacionFueraDelHistorial() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val app = contexto as AgendaApp
        val notificaciones = shadowOf(app.getSystemService(NotificationManager::class.java))
        val banca = app.entrenamientos.ejercicios().first().id
        // Uno que empezó hace rato, como si la alarma despertara la app.
        AlmacenDescanso(app).guardar(Descanso(7, banca, Instant.now().minusSeconds(91), Duration.ofSeconds(90)))
        ReceptorDescanso().onReceive(app, Intent())
        val notificacion = notificaciones.allNotifications.single()
        assertEquals("Terminó el descanso", shadowOf(notificacion).contentTitle)
        assertEquals("Sigue otra serie de Press de banca", shadowOf(notificacion).contentText)
        assertTrue(app.historial.todos().isEmpty())

        app.descanso.empezar(7, banca)
        assertTrue(notificaciones.allNotifications.isEmpty())
        assertNotNull(shadowOf(app.getSystemService(AlarmManager::class.java)).nextScheduledAlarm!!.alarmClockInfo)
    }
}
