package com.agenda.personal

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenEnfoque
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Marca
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ControlTemporizadorTest {
    private class AvisoFalso : AvisoFinal {
        var programado: Instant? = null
        val mostrados = mutableListOf<String>()
        override fun programar(cuando: Instant, enfoque: Boolean) { programado = cuando }
        override fun cancelar() { programado = null }
        override fun mostrar(actividad: String, sesion: TimerSession) { mostrados += actividad }
        override fun empezoDescanso(actividad: String, enfoque: Enfoque, sesion: TimerSession) = Unit
        override fun terminoDescanso(actividad: String, enfoque: Enfoque) = Unit
        override fun quitar(actividadId: Long) = Unit
    }

    private val contexto = RuntimeEnvironment.getApplication()
    private val base by lazy { BaseDatos(contexto) }
    private val almacen by lazy { AlmacenActividades(base) }
    private val aviso = AvisoFalso()
    private val dia = LocalDate.of(2026, 6, 1)
    private var ahora = Instant.parse("2026-06-01T15:00:00Z")
    private var zona = ZoneId.of("America/Bogota")

    /** Un control nuevo solo sabe lo que hay en la base de datos, como al volver a abrir la app. */
    private fun abrir() = ControlTemporizador(almacen, AlmacenEnfoque(contexto), aviso, { ahora }, { zona })
    private fun pasan(minutos: Long) { ahora += Duration.ofMinutes(minutos) }

    private fun crear(nombre: String, duracion: Int? = null): Actividad {
        val regla = Regla(dia, DayOfWeek.entries.toSet(), 300, 7)
        val id = almacen.guardar(Actividad(0, nombre, ColorEvento.AZUL, duracion, dia, listOf(regla)))
        return almacen.todas().first { it.id == id }
    }

    private fun registroDe(actividad: Actividad) = almacen.registros()[actividad.id].orEmpty()

    @After
    fun cerrar() = base.close()

    @Test
    fun elTiempoSigueAunqueLaAppSeCierre() {
        val correr = crear("Correr")
        abrir().iniciar(correr, cuentaRegresiva = false)
        pasan(10)
        abrir().pausar()
        pasan(30)
        abrir().reanudar()
        pasan(5)
        assertEquals(15 * 60L, abrir().finalizar()?.actualDurationSeconds)
        assertNull(abrir().activo)
        assertTrue(registroDe(correr).single().completado(correr.reglaActual))
    }

    @Test
    fun variasSesionesDelMismoDiaSeSuman() {
        val estudiar = crear("Estudiar")
        for (minutos in listOf(25L, 40L)) {
            abrir().iniciar(estudiar, cuentaRegresiva = false)
            pasan(minutos)
            abrir().finalizar()
        }
        val registro = registroDe(estudiar).single()
        assertEquals(dia, registro.dia)
        assertEquals(listOf(1500L, 2400L), registro.sesiones.map { it.actualDurationSeconds })
        assertEquals(65 * 60L, registro.totalSegundos)
    }

    @Test
    fun laCuentaRegresivaVencidaConLaAppCerradaSeGuardaUnaSolaVez() {
        val estudiar = crear("Estudiar", duracion = 30)
        val fin = ahora + Duration.ofMinutes(30)
        abrir().iniciar(estudiar, cuentaRegresiva = true)
        assertEquals(fin, aviso.programado)
        pasan(10)
        abrir().recuperar() // Tras reiniciar el celular: aún corre y se vuelve a programar.
        assertEquals(fin, aviso.programado)
        assertTrue(aviso.mostrados.isEmpty())

        pasan(500)
        val control = abrir()
        control.recuperar()
        control.recuperar()
        val sesion = registroDe(estudiar).single().sesiones.single()
        assertEquals(fin, sesion.endTime)
        assertEquals(30 * 60L, sesion.actualDurationSeconds)
        assertEquals(listOf("Estudiar"), aviso.mostrados)
        assertNull(control.activo)
    }

    @Test
    fun pausarQuitaLaAlarma() {
        abrir().iniciar(crear("Estudiar", duracion = 30), cuentaRegresiva = true)
        abrir().pausar()
        assertNull(aviso.programado)
        abrir().reanudar()
        assertNotNull(aviso.programado)
    }

    @Test
    fun iniciarOtraGuardaLaQueEstabaEnMarcha() {
        val correr = crear("Correr")
        val estudiar = crear("Estudiar")
        val control = abrir()
        control.iniciar(correr, cuentaRegresiva = false)
        pasan(20)
        control.iniciar(estudiar, cuentaRegresiva = false)
        assertEquals(20 * 60L, registroDe(correr).single().totalSegundos)
        assertEquals(estudiar.id, almacen.temporizador()?.actividadId)
    }

    @Test
    fun cambiarDeZonaHorariaNoCambiaElDiaNiLaDuracion() {
        val correr = crear("Correr")
        ahora = Instant.parse("2026-06-02T03:00:00Z") // 10 p. m. del día 1 en Bogotá.
        abrir().iniciar(correr, cuentaRegresiva = false)
        zona = ZoneId.of("Europe/Madrid") // Allí ya es día 2.
        pasan(30)
        abrir().finalizar()
        val registro = registroDe(correr).single()
        assertEquals(dia, registro.dia)
        assertEquals(30 * 60L, registro.totalSegundos)
        assertEquals("America/Bogota", registro.sesiones.single().zona.id)
    }

    @Test
    fun unToquePorErrorNoDejaSesion() {
        val correr = crear("Correr")
        abrir().iniciar(correr, cuentaRegresiva = false)
        abrir().finalizar()
        assertTrue(registroDe(correr).isEmpty())
    }

    @Test
    fun editarLaActividadConservaElHistorialYBorrarlaLoQuita() {
        val correr = crear("Correr")
        almacen.marcar(correr.id, dia, Marca.HECHO)
        almacen.marcar(correr.id, dia, Marca.DESCANSO)
        val nueva = correr.reglaActual.copy(desde = dia.plusDays(3), dias = setOf(DayOfWeek.MONDAY))
        almacen.guardar(correr.copy(nombre = "Trotar", reglas = correr.reglas + nueva))
        val editada = almacen.todas().single()
        assertEquals("Trotar", editada.nombre)
        assertEquals(correr.reglas + nueva, editada.reglas)
        assertEquals(Marca.DESCANSO, registroDe(editada).single().marca)

        val control = abrir()
        control.iniciar(editada, cuentaRegresiva = false)
        control.borrarActividad(editada.id)
        assertNull(control.activo)
        assertNull(almacen.temporizador())
        assertTrue(almacen.registros().isEmpty())
    }

    @Test
    fun laAlarmaRealDespiertaGuardaYNotifica() {
        val app = contexto as AgendaApp
        val alarmas = shadowOf(app.getSystemService(AlarmManager::class.java))
        val avisos = shadowOf(app.getSystemService(NotificationManager::class.java))
        val estudiar = crear("Estudiar", duracion = 30)
        val hace40 = Instant.now().minus(Duration.ofMinutes(40))
        almacen.guardarTemporizador(Temporizador.iniciar(estudiar.id, Duration.ofMinutes(30), hace40, zona))
        ReceptorTemporizador().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(30 * 60L, registroDe(estudiar).single().totalSegundos)
        assertEquals("Terminaste: Estudiar", avisos.allNotifications.single().extras.getString("android.title"))

        app.temporizador.iniciar(estudiar, cuentaRegresiva = true)
        val vence = app.temporizador.activo?.vence?.toEpochMilli()
        assertEquals(vence, alarmas.scheduledAlarms.single().triggerAtMs)
        app.temporizador.pausar()
        assertTrue(alarmas.scheduledAlarms.isEmpty())
    }

    @Test
    fun actualizarDesdeLaVersionAnteriorConservaLosEventos() {
        // Las tablas de la versión 0.2.0.
        SQLiteDatabase.openOrCreateDatabase(
            contexto.getDatabasePath("agenda.db").apply { parentFile?.mkdirs() },
            null,
        ).use {
            it.execSQL(
                "CREATE TABLE eventos (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "titulo TEXT NOT NULL, fecha INTEGER NOT NULL, inicio INTEGER NOT NULL, " +
                    "fin INTEGER NOT NULL, todo_el_dia INTEGER NOT NULL, color TEXT NOT NULL, " +
                    "notas TEXT NOT NULL)",
            )
            it.execSQL("CREATE INDEX eventos_fecha ON eventos (fecha)")
            it.execSQL("INSERT INTO eventos VALUES (1, 'Yoga', ${dia.toEpochDay()}, 420, 480, 0, 'ROJO', '')")
            it.version = 1
        }
        assertEquals("Yoga", AlmacenEventos(base).entre(dia, dia).single().titulo)
        assertEquals("Correr", crear("Correr").nombre)
    }
}
