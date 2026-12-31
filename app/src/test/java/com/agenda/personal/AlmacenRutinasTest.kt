package com.agenda.personal

import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenRutinas
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Rutina
import com.agenda.personal.datos.SIN_FECHA
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlmacenRutinasTest {
    private val base = BaseDatos(RuntimeEnvironment.getApplication())
    private val eventos = AlmacenEventos(base)
    private val rutinas = AlmacenRutinas(base, eventos)
    private val dia = LocalDate.of(2026, 6, 1)

    private val correr = Evento(
        titulo = "Correr", fecha = SIN_FECHA, inicio = 360, fin = 420, color = ColorEvento.VERDE, notas = "Parque",
        alarma = Alarma(10, true), categoria = CategoriaTiempo.EJERCICIO,
    )
    private val desayunar = Evento(titulo = "Desayunar", fecha = SIN_FECHA, inicio = 420, fin = 450)
    private val manana = Rutina(nombre = "Mañana").con(desayunar).con(correr)

    @After
    fun cerrar() = base.close()

    private fun Evento.sinId() = copy(id = 0)
    private fun guardada(): Rutina {
        rutinas.guardar(manana)
        return rutinas.todas().single()
    }

    @Test
    fun guardaLaRutinaYLaInsertaEnVariosDias() {
        val guardada = guardada()
        assertEquals("Mañana", guardada.nombre)
        assertEquals(listOf(correr, desayunar), guardada.eventos.map { it.sinId() })
        assertTrue(eventos.entre(SIN_FECHA, dia.plusYears(1)).isEmpty()) // Guardarla no toca el calendario.

        val otro = dia.plusDays(3)
        rutinas.insertar(guardada, dia)
        rutinas.insertar(guardada, otro)
        for (fecha in listOf(dia, otro)) {
            assertEquals(
                listOf(correr, desayunar).map { it.copy(fecha = fecha) },
                eventos.entre(fecha, fecha).map { it.sinId() },
            )
        }
    }

    @Test
    fun cambiarlaOBorrarlaNoTocaLoInsertado() {
        val guardada = guardada()
        rutinas.insertar(guardada, dia)
        val insertados = eventos.entre(dia, dia)
        rutinas.guardar(guardada.sin(guardada.eventos.first().id).copy(nombre = "Domingo"))
        assertEquals(listOf("Desayunar"), rutinas.todas().single().eventos.map { it.titulo })
        rutinas.borrar(guardada.id)
        assertTrue(rutinas.todas().isEmpty())
        assertEquals(insertados, eventos.entre(dia, dia))
        base.readableDatabase.rawQuery("SELECT * FROM rutina_eventos", null).use { assertEquals(0, it.count) }
    }

    @Test
    fun deshacerQuitaSoloEsaInsercion() {
        val guardada = guardada()
        rutinas.insertar(guardada, dia)
        val antes = eventos.entre(dia, dia)
        rutinas.quitar(rutinas.insertar(guardada, dia))
        assertEquals(antes, eventos.entre(dia, dia))
    }

    @Test
    fun siAlgoFallaNoQuedaAMedias() {
        base.writableDatabase.execSQL(
            "CREATE TRIGGER falla BEFORE INSERT ON eventos WHEN new.titulo = 'Desayunar' " +
                "BEGIN SELECT RAISE(ABORT, 'falla'); END",
        )
        assertThrows(Exception::class.java) { rutinas.insertar(manana, dia) }
        assertTrue(eventos.entre(dia, dia).isEmpty())
    }

    @Test
    fun avisaSoloDeLoQueCoincide() {
        fun evento(inicio: Int, fin: Int, todoElDia: Boolean = false) =
            Evento(titulo = "Feria", fecha = dia, inicio = inicio, fin = fin, todoElDia = todoElDia)
        val clase = evento(440, 500)
        // Terminar justo cuando empieza la rutina, o durar todo el día, no choca.
        val libres = listOf(evento(300, 360), evento(450, 500), evento(0, 60, todoElDia = true))
        assertEquals(listOf(clase), manana.choques(libres + clase))
        val feria = Rutina(nombre = "Feria").con(evento(0, 60, todoElDia = true))
        assertEquals(1, feria.choques(libres + clase).size) // Ya estaba ese mismo día.
    }

    @Test
    fun actualizarConservaLosEventosYCreaLasRutinas() {
        eventos.guardar(correr.copy(fecha = dia))
        base.writableDatabase.volverALaVersion(10)
        base.close()
        BaseDatos(RuntimeEnvironment.getApplication()).use { nueva ->
            val susEventos = AlmacenEventos(nueva)
            assertEquals("Correr", susEventos.entre(dia, dia).single().titulo)
            AlmacenRutinas(nueva, susEventos).run {
                guardar(manana)
                assertEquals(2, todas().single().eventos.size)
            }
        }
    }

    /** Una versión de prueba hecha en paralelo puede traer un número más alto y no tener rutinas. */
    @Test
    fun tambienDesdeUnaVersionDePruebaSinRutinas() {
        base.writableDatabase.volverALaVersion(10)
        base.writableDatabase.version = 12
        base.close()
        BaseDatos(RuntimeEnvironment.getApplication()).use { nueva ->
            AlmacenRutinas(nueva, AlmacenEventos(nueva)).run {
                guardar(manana)
                assertEquals("Mañana", todas().single().nombre)
            }
        }
    }
}
