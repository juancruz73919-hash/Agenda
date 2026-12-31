package com.agenda.personal

import android.database.sqlite.SQLiteConstraintException
import com.agenda.personal.datos.AlmacenProyectos
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.Tarea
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
class AlmacenProyectosTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base by lazy { BaseDatos(contexto) }
    private val almacen by lazy { AlmacenProyectos(base) }
    private val hoy = LocalDate.of(2026, 6, 10)

    @After
    fun cerrar() = base.close()

    @Test
    fun editarElProyectoConservaSusTareasYBorrarloLasBorra() {
        val otro = almacen.guardar(Proyecto(nombre = "Otro"))
        almacen.guardarTarea(Tarea(proyectoId = otro, nombre = "Suya"))
        val id = almacen.guardar(Proyecto(nombre = "Tesis"))
        val tarea = almacen.guardarTarea(Tarea(proyectoId = id, nombre = "Escribir"))
        almacen.guardarTarea(Tarea(proyectoId = id, padreId = tarea, nombre = "Introducción", limite = hoy))
        val nuevo = Proyecto(id, "Tesis final", ColorEvento.ROJO, "Con normas APA", hoy)
        assertEquals(id, almacen.guardar(nuevo))
        assertEquals(nuevo, almacen.proyectos().last())
        assertEquals(3, almacen.tareas().size)
        almacen.borrar(id)
        assertEquals("Suya", almacen.tareas().single().nombre)
    }

    @Test
    fun marcarConservaElDiaDeLoYaHecho() {
        val id = almacen.guardar(Proyecto(nombre = "Tesis"))
        val tareas = List(2) { almacen.guardarTarea(Tarea(proyectoId = id, nombre = "$it")) }
        almacen.marcar(tareas.take(1), hoy.minusDays(1))
        almacen.marcar(tareas, hoy)
        assertEquals(listOf(hoy.minusDays(1), hoy), almacen.tareas().map { it.hecha })
        almacen.marcar(tareas, null)
        assertTrue(almacen.tareas().all { it.hecha == null })
    }

    @Test
    fun borrarUnaTareaBorraSusSubtareasYNoCruzanDeProyecto() {
        val uno = almacen.guardar(Proyecto(nombre = "Uno"))
        val dos = almacen.guardar(Proyecto(nombre = "Dos"))
        val tarea = almacen.guardarTarea(Tarea(proyectoId = uno, nombre = "Grande"))
        almacen.guardarTarea(Tarea(proyectoId = uno, padreId = tarea, nombre = "Parte"))
        assertThrows(SQLiteConstraintException::class.java) {
            almacen.guardarTarea(Tarea(proyectoId = dos, padreId = tarea, nombre = "Perdida"))
        }
        almacen.borrarTarea(tarea)
        assertTrue(almacen.tareas().isEmpty())
    }

    @Test
    fun apareceEnUnaBaseDeOtraVersionSinPerderNada() {
        for (version in listOf(6, 7)) { // Con el 7 ya puesto, como tras probar otra rama.
            base.writableDatabase.volverALaVersion(6)
            base.writableDatabase.version = version
            base.close()
            assertTrue(almacen.proyectos().isEmpty())
            val id = almacen.guardar(Proyecto(nombre = "Tesis"))
            almacen.guardarTarea(Tarea(proyectoId = id, nombre = "Escribir"))
            base.close()
            assertEquals("Escribir", almacen.tareas().single().nombre) // Abrir otra vez no la vacía.
        }
    }
}
