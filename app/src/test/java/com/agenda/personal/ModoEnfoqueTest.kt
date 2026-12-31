package com.agenda.personal

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenEnfoque
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TimerSession
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.After
import org.junit.Assert.assertEquals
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
class ModoEnfoqueTest {
    private class AvisoFalso : AvisoFinal {
        var programado: Instant? = null
        val mostrados = mutableListOf<String>()
        override fun programar(cuando: Instant, enfoque: Boolean) {
            assertTrue(enfoque)
            programado = cuando
        }
        override fun cancelar() { programado = null }
        override fun mostrar(actividad: String, sesion: TimerSession) { mostrados += "fin" }
        override fun empezoDescanso(actividad: String, enfoque: Enfoque, sesion: TimerSession) {
            mostrados += "descanso ${enfoque.minutosDescanso}"
        }
        override fun terminoDescanso(actividad: String, enfoque: Enfoque) { mostrados += "sigue" }
        override fun quitar(actividadId: Long) = Unit
    }

    private val contexto = RuntimeEnvironment.getApplication()
    private val base by lazy { BaseDatos(contexto) }
    private val almacen by lazy { AlmacenActividades(base) }
    private val aviso = AvisoFalso()
    private val dia = LocalDate.of(2026, 6, 1)
    private val inicio = Instant.parse("2026-06-01T15:00:00Z")
    private var ahora = inicio
    private val ritmo = Ritmo(trabajo = 25, descanso = 5, descansoLargo = 15, bloques = 2)

    /** Un control nuevo solo sabe lo que está guardado, como al reiniciar el celular. */
    private fun abrir() = ControlTemporizador(
        almacen, AlmacenEnfoque(contexto), aviso, { ahora }, { ZoneId.of("America/Bogota") },
    )
    private fun alMinuto(minuto: Long) { ahora = min(minuto) }
    private fun min(minuto: Long): Instant = inicio + Duration.ofMinutes(minuto)

    private fun crear(): Actividad {
        val regla = Regla(dia, DayOfWeek.entries.toSet(), 300, 7)
        almacen.guardar(Actividad(0, "Estudiar", ColorEvento.AZUL, null, dia, listOf(regla)))
        return almacen.todas().last()
    }

    private fun sesiones() = almacen.registros().values.flatten().flatMap { it.sesiones }

    @After
    fun cerrar() = base.close()

    @Test
    fun unaVueltaCompletaSoloRegistraElTrabajo() {
        abrir().iniciarEnfoque(crear(), ritmo)
        assertEquals(min(25), aviso.programado)
        alMinuto(25)
        abrir().recuperar()
        assertNull(abrir().activo)
        assertEquals(min(30), aviso.programado)
        alMinuto(30)
        abrir().recuperar()
        abrir().recuperar() // No repite el aviso.
        alMinuto(40) // La espera hasta tocar "Empezar" tampoco cuenta.
        assertNull(abrir().activo)
        abrir().empezarBloque()
        assertEquals(2, abrir().enfoque?.posicion)
        assertEquals(min(65), aviso.programado)
        alMinuto(65)
        abrir().recuperar()
        assertEquals(listOf("descanso 5", "sigue", "descanso 15"), aviso.mostrados)
        abrir().empezarBloque()
        assertEquals(1, abrir().enfoque?.posicion)

        assertEquals(listOf(1500L, 1500L), sesiones().map { it.actualDurationSeconds })
        assertEquals(listOf(min(25), min(65)), sesiones().map { it.endTime })
    }

    @Test
    fun pausarSoloDetieneElTrabajo() {
        abrir().iniciarEnfoque(crear(), ritmo)
        alMinuto(10)
        abrir().pausar()
        assertNull(aviso.programado)
        alMinuto(50)
        abrir().reanudar()
        assertEquals(min(65), aviso.programado)
        alMinuto(65)
        abrir().recuperar()
        assertEquals(1500L, sesiones().single().actualDurationSeconds)
        assertEquals(min(70), abrir().enfoque?.termina)
    }

    @Test
    fun apagadoDuranteElDescansoAvisaUnaVezQueYaTermino() {
        abrir().iniciarEnfoque(crear(), ritmo)
        alMinuto(60)
        abrir().recuperar()
        assertEquals(listOf("sigue"), aviso.mostrados)
        assertEquals(min(25), sesiones().single().endTime)
    }

    @Test
    fun olvidadoSeCierraSoloYConservaElBloque() {
        abrir().iniciarEnfoque(crear(), ritmo)
        alMinuto(25)
        abrir().recuperar()
        alMinuto(150)
        abrir().recuperar()
        assertNull(abrir().enfoque)

        // Igual si estuvo apagado desde antes de terminar el bloque.
        abrir().iniciarEnfoque(almacen.todas().single(), ritmo)
        alMinuto(1000)
        abrir().recuperar()
        assertNull(abrir().enfoque)
        assertEquals("fin", aviso.mostrados.last())
        assertEquals(2, sesiones().size)
    }

    @Test
    fun terminarCierraElModoEnfoque() {
        val control = abrir()
        control.iniciarEnfoque(crear(), ritmo)
        alMinuto(10)
        assertEquals(600L, control.finalizar()?.actualDurationSeconds)
        assertNull(abrir().enfoque)

        control.iniciarEnfoque(almacen.todas().single(), ritmo)
        alMinuto(35)
        control.recuperar()
        assertNull(control.finalizar()) // En el descanso no hay sesión que guardar.
        assertNull(aviso.programado)
        assertNull(abrir().enfoque)
        assertEquals(2, sesiones().size)
        control.empezarBloque() // Un botón viejo de la notificación no hace nada.
        assertNull(control.activo)
        assertEquals(ritmo, abrir().ritmo)
    }

    @Test
    fun saltarElDescansoEmpiezaYa() {
        abrir().iniciarEnfoque(crear(), ritmo)
        abrir().empezarBloque() // Trabajando no salta nada.
        assertEquals(1, abrir().enfoque?.bloque)
        alMinuto(26)
        val control = abrir()
        control.recuperar()
        control.empezarBloque()
        assertEquals(min(26), control.activo?.startedAt)
        assertEquals(min(51), aviso.programado)
    }

    @Test
    fun borrarLaActividadEnDescansoCierraElModoEnfoque() {
        val actividad = crear()
        abrir().iniciarEnfoque(actividad, ritmo)
        alMinuto(25)
        val control = abrir()
        control.recuperar()
        control.borrarActividad(actividad.id)
        assertNull(control.actividadId)
        assertNull(abrir().enfoque)
        assertNull(aviso.programado)
    }

    @Test
    fun siNoCuadraConElTemporizadorMandaElTemporizador() {
        val control = abrir()
        control.iniciarEnfoque(crear(), ritmo)
        // Como si la app se hubiera cerrado justo después de guardar la sesión.
        almacen.cerrarTemporizador(control.activo!!.finalizar(min(25)))
        assertNull(abrir().enfoque)
        assertEquals(1, sesiones().size)
    }

    @Test
    fun lasAlarmasRealesSonDeRelojYLaNotificacionEmpiezaElBloque() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true) // Lo da el permiso USE_EXACT_ALARM.
        val app = contexto as AgendaApp
        val alarmas = shadowOf(app.getSystemService(AlarmManager::class.java))
        val avisos = shadowOf(app.getSystemService(NotificationManager::class.java))
        val actividad = crear()
        app.temporizador.iniciarEnfoque(actividad, ritmo)
        val alarma = alarmas.scheduledAlarms.single()
        assertNotNull(alarma.alarmClockInfo)
        assertEquals(app.temporizador.activo?.vence?.toEpochMilli(), alarma.triggerAtMs)
        app.temporizador.finalizar()
        assertTrue(alarmas.scheduledAlarms.isEmpty())

        // El celular se encendió cuando el bloque y su descanso ya habían terminado.
        val hace40 = Instant.now().minus(Duration.ofMinutes(40)).toEpochMilli().let(Instant::ofEpochMilli)
        AlmacenEnfoque(app).guardar(Enfoque(actividad.id, ritmo))
        almacen.guardarTemporizador(
            Temporizador.iniciar(actividad.id, Duration.ofMinutes(25), hace40, ZoneId.systemDefault()),
        )
        val control = ControlTemporizador(
            app.actividades,
            AlmacenEnfoque(app),
            AvisoTemporizador(app, app.historial, app.ajustesAvisos, app.notificador),
        )
        control.recuperar()
        val notificacion = avisos.allNotifications.single()
        assertEquals("Terminó el descanso", notificacion.extras.getString("android.title"))
        assertEquals("Sigue Estudiar, bloque 2 de 2.", notificacion.extras.getString("android.text"))
        val boton = notificacion.actions.single()
        assertEquals("Empezar bloque", boton.title)
        val intent: Intent = shadowOf(boton.actionIntent).savedIntent
        assertEquals(ReceptorTemporizador::class.java.name, intent.component?.className)
        control.empezarBloque()
        assertTrue(avisos.allNotifications.isEmpty())
        assertEquals(2, control.enfoque?.bloque)
    }
}
