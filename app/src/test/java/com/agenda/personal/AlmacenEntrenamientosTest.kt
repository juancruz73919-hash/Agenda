package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenEntrenamientos
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.EJERCICIOS_INICIALES
import com.agenda.personal.datos.EjercicioHecho
import com.agenda.personal.datos.Entrenamiento
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.Serie
import com.agenda.personal.datos.TimerSession
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlmacenEntrenamientosTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base by lazy { BaseDatos(contexto) }
    private val actividades by lazy { AlmacenActividades(base) }
    private val almacen by lazy { AlmacenEntrenamientos(base, actividades) }
    private val dia = LocalDate.of(2026, 6, 7)
    private val inicio = dia.atTime(18, 0).toInstant(ZoneOffset.UTC)

    private fun crearActividad(nombre: String = "Gym") = actividades.guardar(
        Actividad(0, nombre, ColorEvento.ROJO, null, dia, listOf(Regla(dia, DayOfWeek.entries.toSet(), 0, 0))),
    )

    private fun nuevo(actividadId: Long?, segundos: Long? = 3600) =
        Entrenamiento(0, "Pecho", actividadId, dia, ZoneOffset.UTC, inicio, segundos)

    private fun sesiones(id: Long) = actividades.registros()[id].orEmpty().flatMap { it.sesiones }
    private fun unico() = almacen.entrenamientos().single()

    @After
    fun cerrar() = base.close()

    @Test
    fun guardaLasSeriesEnElOrdenEnQueSeHicieron() {
        val (banca, flexiones) = almacen.ejercicios().map { it.id }
        val id = almacen.guardar(nuevo(null, null).copy(ejercicios = listOf(EjercicioHecho(flexiones))))
        almacen.agregarEjercicio(id, banca)
        almacen.agregarEjercicio(id, flexiones) // Ya estaba.
        val serie = almacen.agregarSerie(id, banca, Serie(0, 60_000, 10))
        almacen.agregarSerie(id, banca, Serie(0, 62_500, 8))
        almacen.cambiarSerie(Serie(serie, 61_000, 9))
        val leido = unico()
        assertTrue(leido.enCurso)
        assertEquals(listOf(flexiones, banca), leido.ejercicios.map { it.ejercicioId })
        assertEquals(listOf(61_000 to 9, 62_500 to 8), leido.ejercicios[1].series.map { it.gramos to it.cantidad })

        almacen.borrarSerie(serie)
        almacen.quitarEjercicio(id, flexiones)
        assertEquals(1, unico().series)
        almacen.borrarEjercicio(banca)
        assertTrue(unico().ejercicios.isEmpty())
    }

    @Test
    fun alTerminarSumaUnaSolaSesionALaActividad() {
        val gym = crearActividad()
        val correr = crearActividad("Correr")
        almacen.guardar(nuevo(gym, null))
        assertTrue(sesiones(gym).isEmpty())
        almacen.guardar(unico().copy(segundos = 1800))
        assertEquals(1800L, sesiones(gym).single().actualDurationSeconds)
        assertEquals(sesiones(gym).single().id, unico().sesionId)

        // Guardar otra vez, cambiar el tiempo o la actividad mueve la misma sesión.
        almacen.guardar(unico().copy(segundos = 2400))
        assertEquals(2400L, sesiones(gym).single().actualDurationSeconds)
        almacen.guardar(unico().copy(actividadId = correr))
        assertTrue(sesiones(gym).isEmpty())
        assertEquals(1, sesiones(correr).size)

        // Corregir las horas en la actividad se ve en el entrenamiento, con sus pausas.
        val sesion = sesiones(correr).single()
        actividades.guardarSesion(sesion.copy(actualDurationSeconds = 1200))
        assertEquals(1200L, unico().segundos)
        almacen.guardar(unico().copy(notas = "Bien"))
        assertEquals(sesion.endTime, sesiones(correr).single().endTime)

        almacen.borrar(unico())
        assertTrue(sesiones(correr).isEmpty() && almacen.entrenamientos().isEmpty())
    }

    @Test
    fun noCuentaDosVecesElTiempoYaRegistrado() {
        val gym = crearActividad()
        actividades.guardarSesion(
            TimerSession(0, gym, dia, ZoneOffset.UTC, inicio.plusSeconds(60), inicio.plusSeconds(3000), 2940),
        )
        almacen.guardar(nuevo(gym))
        assertNull(unico().sesionId)
        assertEquals(1, sesiones(gym).size)
        almacen.borrar(unico())
        assertEquals(1, sesiones(gym).size) // No era suya.
    }

    @Test
    fun esperaAlTemporizadorDeLaMismaActividad() {
        val gym = crearActividad()
        val otra = crearActividad("Leer")
        actividades.guardarTemporizador(Temporizador.iniciar(gym, null, inicio.plusSeconds(10), ZoneOffset.UTC))
        almacen.guardar(nuevo(gym))
        assertNull(unico().sesionId)
        almacen.borrar(unico())
        actividades.guardarTemporizador(Temporizador.iniciar(otra, null, inicio.plusSeconds(10), ZoneOffset.UTC))
        almacen.guardar(nuevo(gym))
        assertNotNull(unico().sesionId)
    }

    @Test
    fun borrarLaActividadConservaElEntrenamiento() {
        val gym = crearActividad()
        almacen.guardar(nuevo(gym))
        actividades.borrar(gym)
        val leido = unico()
        assertEquals(listOf(null, null, 3600L), listOf(leido.actividadId, leido.sesionId, leido.segundos))
    }

    @Test
    fun actualizaDesdeLaVersion17YLosEjerciciosBorradosNoVuelven() {
        crearActividad()
        base.writableDatabase.volverALaVersion(17)
        base.close()
        BaseDatos(contexto).use {
            val nuevo = AlmacenEntrenamientos(it, AlmacenActividades(it))
            assertEquals("Gym", AlmacenActividades(it).todas().single().nombre)
            assertEquals(EJERCICIOS_INICIALES.map { uno -> uno.nombre }, nuevo.ejercicios().map { uno -> uno.nombre })
            nuevo.ejercicios().forEach { uno -> nuevo.borrarEjercicio(uno.id) }
        }
        BaseDatos(contexto).use {
            assertTrue(AlmacenEntrenamientos(it, AlmacenActividades(it)).ejercicios().isEmpty())
        }
    }
}
