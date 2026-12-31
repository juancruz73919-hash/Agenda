package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenLogros
import com.agenda.personal.datos.Avance
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Logro
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.MedidaLogro
import com.agenda.personal.datos.MedidaMision
import com.agenda.personal.datos.Mision
import com.agenda.personal.datos.Regla
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlmacenLogrosTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base by lazy { BaseDatos(contexto) }
    private val actividades by lazy { AlmacenActividades(base) }
    private val logros by lazy { AlmacenLogros(base) }
    private val semana = LocalDate.of(2026, 6, 7)

    private fun crearActividad(): Long {
        val regla = Regla(semana, DayOfWeek.entries.toSet(), 0, 0)
        return actividades.guardar(Actividad(0, "Correr", ColorEvento.ROJO, null, semana, listOf(regla)))
    }

    @After
    fun cerrar() = base.close()

    @Test
    fun cambiarUnaMisionConservaLasSemanasAnteriores() {
        val id = crearActividad()
        logros.guardarMision(Mision(0, id, MedidaMision.DIAS, 3, semana))
        val primera = logros.misiones().single()
        logros.guardarMision(primera.copy(cantidad = 4)) // En la misma semana se reemplaza.
        val segunda = logros.misiones().single()
        assertEquals(4, segunda.cantidad)

        val siguiente = semana.plusDays(7)
        logros.guardarMision(segunda.copy(cantidad = 5, desde = siguiente))
        val (vieja, nueva) = logros.misiones()
        assertEquals(segunda.copy(hasta = siguiente), vieja)
        assertEquals(5 to null, nueva.cantidad to nueva.hasta)

        logros.terminarMision(nueva.id, siguiente.plusDays(7))
        assertEquals(listOf(siguiente, siguiente.plusDays(7)), logros.misiones().map { it.hasta })
    }

    @Test
    fun editarUnLogroConservaSusAvances() {
        logros.guardarLogro(Logro(0, "Leer", medida = MedidaLogro.MANUAL, cantidad = 12, unidad = "libros", hasta = semana))
        val leer = logros.logros().single()
        logros.anotar(Avance(0, leer.id, semana, 2))
        logros.guardarLogro(leer.copy(nombre = "Leer más", cantidad = 20))
        assertEquals(leer.copy(nombre = "Leer más", cantidad = 20), logros.logros().single())
        val avance = logros.avances().getValue(leer.id).single()
        assertEquals(2, avance.cantidad)
        logros.borrarAvance(avance.id)
        assertTrue(logros.avances().isEmpty())
    }

    @Test
    fun borrarLaActividadBorraSoloLoSuyo() {
        val id = crearActividad()
        logros.guardarMision(Mision(0, id, MedidaMision.DIAS, 3, semana))
        logros.guardarLogro(Logro(0, "Correr", medida = MedidaLogro.DIAS, actividadId = id, cantidad = 10))
        logros.guardarLogro(Logro(0, "Todo", medida = MedidaLogro.NIVEL, cantidad = 10))
        actividades.borrar(id)
        assertTrue(logros.misiones().isEmpty())
        assertEquals("Todo", logros.logros().single().nombre)
    }

    @Test
    fun actualizaDesdeLaVersion5YElHistorialYaDaExperiencia() {
        val id = crearActividad()
        actividades.marcar(id, semana, Marca.HECHO)
        base.writableDatabase.volverALaVersion(5)
        base.close()
        BaseDatos(contexto).use {
            val guardadas = AlmacenActividades(it)
            val nuevos = AlmacenLogros(it)
            assertTrue(nuevos.misiones().isEmpty() && nuevos.logros().isEmpty())
            val progreso = Progreso(guardadas.todas(), guardadas.registros(), emptyList(), emptyList(), emptyMap(), semana)
            assertEquals(21L, progreso.niveles.getValue(id).xp)
        }
    }
}
