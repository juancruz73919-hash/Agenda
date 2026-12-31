package com.agenda.personal

import android.database.SQLException
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenRegistros
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.RegistroTiempo
import com.agenda.personal.datos.Regla
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlmacenRegistrosTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base by lazy { BaseDatos(contexto) }
    private val eventos by lazy { AlmacenEventos(base) }
    private val actividades by lazy { AlmacenActividades(base) }
    private val registros by lazy { AlmacenRegistros(base) }
    private val zona = ZoneId.of("America/Bogota")
    private val dia = LocalDate.of(2026, 6, 1)

    private fun reunion(): Evento {
        eventos.guardar(Evento(titulo = "Reunión", fecha = dia, inicio = 540, fin = 600, categoria = CategoriaTiempo.TRABAJO))
        return eventos.entre(dia, dia).single()
    }

    private fun registro(evento: Long?) = RegistroTiempo(
        eventoId = evento,
        nombre = "Reunión",
        categoria = CategoriaTiempo.TRABAJO,
        dia = dia,
        zona = zona,
        startTime = dia.atTime(9, 5).atZone(zona).toInstant(),
        endTime = dia.atTime(10, 20).atZone(zona).toInstant(),
    )

    private fun correr(): Actividad {
        val regla = Regla(dia, DayOfWeek.entries.toSet(), 600, 0)
        val nueva = Actividad(0, "Correr", ColorEvento.ROJO, 30, dia, listOf(regla), categoria = CategoriaTiempo.EJERCICIO)
        actividades.guardar(nueva)
        return actividades.todas().single()
    }

    @After
    fun cerrar() = base.close()

    @Test
    fun editarElEventoConservaSuRegistro() {
        val evento = reunion()
        registros.guardar(registro(evento.id))
        eventos.guardar(evento.copy(titulo = "Otra", inicio = 480))
        assertEquals("Otra" to evento.id, eventos.entre(dia, dia).single().let { it.titulo to it.id })
        val guardado = registros.entre(dia, dia).single()
        assertEquals(evento.id, guardado.eventoId)
        assertEquals("Reunión", guardado.nombre) // Lo ya hecho no se reescribe.
        assertEquals(75 * 60L, guardado.actualDurationSeconds)
        assertEquals(CategoriaTiempo.TRABAJO, guardado.categoria)
    }

    @Test
    fun borrarElEventoNoBorraLoQueSeHizo() {
        val evento = reunion()
        registros.guardar(registro(evento.id))
        eventos.borrar(evento.id)
        assertNull(registros.entre(dia, dia).single().eventoId)
    }

    @Test
    fun moverElEventoLoDejaPendienteYElRegistroEnSuDia() {
        val evento = reunion()
        registros.guardar(registro(evento.id))
        eventos.marcarOmitido(evento.id, true)
        assertTrue(eventos.entre(dia, dia).single().omitido)
        eventos.guardar(evento.copy(notas = "Igual"))
        assertTrue(eventos.entre(dia, dia).single().omitido) // Sin mover, sigue marcado.
        eventos.guardar(evento.copy(fecha = dia.plusDays(7)))
        assertFalse(eventos.entre(dia.plusDays(7), dia.plusDays(7)).single().omitido)
        assertNull(registros.entre(dia, dia).single().eventoId)
    }

    @Test
    fun unEventoNoSeRegistraDosVecesNiSinDuracion() {
        val evento = reunion()
        registros.guardar(registro(evento.id))
        assertThrows(SQLException::class.java) { registros.guardar(registro(evento.id)) }
        assertThrows(SQLException::class.java) {
            registros.guardar(registro(null).let { it.copy(endTime = it.startTime) })
        }
        registros.guardar(registro(null)) // Los sueltos sí se pueden repetir.
        assertEquals(2, registros.entre(dia, dia).size)
    }

    @Test
    fun lasHorasDeUnaActividadVanASusSesionesYCuentanParaLaRacha() {
        val correr = correr()
        assertEquals(CategoriaTiempo.EJERCICIO, correr.categoria)
        val nuevo = BorradorRegistro(Clave(TipoElemento.ACTIVIDAD, correr.id), nombre = "Correr", dia = dia, inicio = 420, fin = 450)
        nuevo.guardar(nuevo.lapso(zona, null)!!, zona, actividades, registros)
        assertTrue(registros.entre(dia, dia).isEmpty()) // Nunca en los dos sitios.
        val sesion = actividades.registros().getValue(correr.id).single().sesiones.single()
        fun racha() = correr.rachas(actividades.registros()[correr.id].orEmpty(), dia).currentStreak
        assertEquals(1, racha())

        // Corregirla a 5 minutos la deja por debajo del mínimo, sin crear otra.
        val corto = nuevo.copy(tiempoId = sesion.id, fin = 425)
        corto.guardar(corto.lapso(zona, sesion)!!, zona, actividades, registros)
        assertEquals(300L, actividades.registros().getValue(correr.id).single().totalSegundos)
        assertEquals(0, racha())
    }

    @Test
    fun actualizaDesdeLaVersion4SinPerderNada() {
        base.writableDatabase.run {
            volverALaVersion(4)
            execSQL("INSERT INTO eventos (titulo, fecha, inicio, fin, todo_el_dia, color, notas) VALUES ('Yoga', ${dia.toEpochDay()}, 480, 540, 0, 'VERDE', 'Tapete')")
            execSQL("INSERT INTO actividades (id, nombre, color, creada) VALUES (1, 'Correr', 'ROJO', ${dia.toEpochDay()})")
            execSQL("INSERT INTO reglas VALUES (1, ${dia.toEpochDay()}, 127, 0, 0)")
            execSQL("INSERT INTO timer_session (actividad_id, dia, zona, start_time, end_time, actual_duration_seconds) VALUES (1, ${dia.toEpochDay()}, 'America/Bogota', 0, 60000, 60)")
        }
        base.close()
        BaseDatos(contexto).use {
            val yoga = AlmacenEventos(it).entre(dia, dia).single()
            assertEquals(Evento(yoga.id, "Yoga", dia, 480, 540, color = ColorEvento.VERDE, notas = "Tapete"), yoga)
            val correr = AlmacenActividades(it).todas().single()
            assertNull(correr.categoria)
            assertEquals(60L, AlmacenActividades(it).registros().getValue(1).single().totalSegundos)
            assertTrue(AlmacenRegistros(it).entre(dia, dia).isEmpty())
        }
    }
}
