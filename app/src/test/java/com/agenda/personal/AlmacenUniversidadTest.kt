package com.agenda.personal

import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenUniversidad
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Escala
import com.agenda.personal.datos.Evaluacion
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Materia
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlmacenUniversidadTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base by lazy { BaseDatos(contexto) }
    private val eventos by lazy { AlmacenEventos(base) }
    private val universidad by lazy { AlmacenUniversidad(base, eventos) }
    private val dia = LocalDate.of(2026, 9, 10)

    private fun enCalendario() = eventos.entre(dia.minusDays(30), dia.plusDays(30))

    /** Cálculo, con un parcial del 30 % que tiene fecha y alarma. */
    private fun crear(): Evaluacion {
        universidad.guardarMateria(Materia(0, "Cálculo", ColorEvento.ROJO, 4, 20262))
        val materia = universidad.materias().single()
        val fecha = Evento(
            fecha = dia, inicio = 480, fin = 600, alarma = Alarma(60), categoria = CategoriaTiempo.ESTUDIO,
        )
        universidad.guardarEvaluacion(Evaluacion(0, materia.id, "Parcial 1", porcentaje = 3000, evento = fecha))
        return universidad.evaluaciones().single()
    }

    @After
    fun cerrar() = base.close()

    @Test
    fun laFechaEsUnEventoDelCalendario() {
        val parcial = crear()
        val evento = enCalendario().single()
        assertEquals("Parcial 1 · Cálculo" to ColorEvento.ROJO, evento.titulo to evento.color)
        assertEquals(Alarma(60) to CategoriaTiempo.ESTUDIO, evento.alarma to evento.categoria)
        assertEquals(evento, parcial.evento)

        // Moverlo en el calendario lo mueve en la materia.
        val antes = universidad.version
        eventos.guardar(evento.copy(fecha = dia.plusDays(2), notas = "Salón 3"))
        assertTrue(universidad.version > antes)
        val movido = universidad.evaluaciones().single()
        assertEquals(dia.plusDays(2), movido.evento?.fecha)

        // Ponerle la nota no crea otro evento ni pierde lo que se escribió en él.
        universidad.guardarEvaluacion(movido.copy(nota = 450))
        assertEquals("Salón 3" to evento.id, enCalendario().single().let { it.notas to it.id })

        // Borrarlo en el calendario deja la evaluación, sin fecha.
        eventos.borrar(evento.id)
        val sinFecha = universidad.evaluaciones().single()
        assertEquals(450, sinFecha.nota)
        assertNull(sinFecha.evento)
    }

    @Test
    fun cambiarLaMateriaCambiaSusEventosYBorrarlaLosBorra() {
        crear()
        val materia = universidad.materias().single()
        universidad.guardarMateria(materia.copy(nombre = "Cálculo II", color = ColorEvento.VERDE))
        assertEquals("Parcial 1 · Cálculo II", enCalendario().single().titulo)
        assertEquals(ColorEvento.VERDE, enCalendario().single().color)
        assertEquals(1, universidad.evaluaciones().size)

        eventos.guardar(Evento(titulo = "Yoga", fecha = dia, inicio = 0, fin = 60))
        universidad.borrarMateria(materia.id)
        assertTrue(universidad.materias().isEmpty() && universidad.evaluaciones().isEmpty())
        assertEquals("Yoga", enCalendario().single().titulo)
    }

    @Test
    fun quitarLaFechaOLaEvaluacionBorraSuEvento() {
        val parcial = crear()
        universidad.guardarEvaluacion(parcial.copy(evento = null))
        assertTrue(enCalendario().isEmpty())
        universidad.guardarEvaluacion(parcial.copy(evento = parcial.evento))
        assertEquals(1, enCalendario().size)
        universidad.borrarEvaluacion(parcial.id)
        assertTrue(enCalendario().isEmpty() && universidad.evaluaciones().isEmpty())
    }

    @Test
    fun cambiarLaEscalaConvierteLasNotas() {
        val parcial = crear()
        assertEquals(Escala(500, 300), universidad.escala())
        universidad.guardarEvaluacion(parcial.copy(nota = 433))
        universidad.guardarEvaluacion(Evaluacion(0, parcial.materiaId, "Sin nota"))
        universidad.cambiarEscala(Escala(10_000, 6000))
        assertEquals(listOf(8660, null), universidad.evaluaciones().map { it.nota })
        universidad.cambiarEscala(Escala(500, 350))
        assertEquals(listOf(433, null), universidad.evaluaciones().map { it.nota })
        assertEquals(Escala(500, 350), universidad.escala())
    }

    @Test
    fun actualizaDesdeLaVersion6SinPerderNada() {
        eventos.guardar(Evento(titulo = "Yoga", fecha = dia, inicio = 0, fin = 60))
        base.writableDatabase.volverALaVersion(6)
        base.close()
        BaseDatos(contexto).use {
            val guardados = AlmacenEventos(it)
            val nuevo = AlmacenUniversidad(it, guardados)
            assertEquals("Yoga", guardados.entre(dia, dia).single().titulo)
            assertTrue(nuevo.materias().isEmpty())
            assertEquals(Escala(), nuevo.escala())
        }
    }

    @Test
    fun creaSusTablasAunqueLaBaseYaTengaEseNumeroYNoLasRepite() {
        crear()
        universidad.cambiarEscala(Escala(1000, 600))
        base.close()
        BaseDatos(contexto).use {
            val abierto = AlmacenUniversidad(it, AlmacenEventos(it))
            assertEquals(Escala(1000, 600) to 1, abierto.escala() to abierto.materias().size)
            it.writableDatabase.volverALaVersion(6)
            it.writableDatabase.version = 9
        }
        BaseDatos(contexto).use {
            assertTrue(AlmacenUniversidad(it, AlmacenEventos(it)).materias().isEmpty())
        }
    }
}
