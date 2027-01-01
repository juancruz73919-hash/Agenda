package com.agenda.personal

import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenHorario
import com.agenda.personal.datos.AlmacenUniversidad
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Clase
import com.agenda.personal.datos.FechasPeriodo
import com.agenda.personal.datos.MarcaClase
import com.agenda.personal.datos.Materia
import java.time.DayOfWeek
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
@Config(sdk = [26, 35])
class AlmacenHorarioTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base by lazy { BaseDatos(contexto) }
    private val universidad by lazy { AlmacenUniversidad(base, AlmacenEventos(base)) }
    private val almacen by lazy { AlmacenHorario(base, universidad) }
    private val lunes = LocalDate.of(2027, 2, 1)

    private val calculo get() = universidad.materias().single()

    private fun crear() {
        universidad.guardarMateria(Materia(0, "Cálculo", creditos = 4, periodo = 20271, faltasPermitidas = 5))
        almacen.guardarFechas(20271, FechasPeriodo(lunes, lunes.plusDays(27)))
        almacen.guardar(
            listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY).map { Clase(0, calculo.id, it, 480, 600, "204") },
        )
    }

    @After
    fun cerrar() = base.close()

    @Test
    fun guardaLasClasesSusFechasYLasFaltas() {
        crear()
        val clase = almacen.horario().en(lunes).single()
        assertEquals("Cálculo · 204", clase.nombre)
        val antes = almacen.version
        almacen.marcar(clase.clase, lunes, MarcaClase.NO_HUBO)
        almacen.marcar(clase.clase, lunes, MarcaClase.FALTE) // Reemplaza la anterior.
        assertTrue(almacen.version > antes)
        assertEquals(Asistencia(1, 8, 5), almacen.horario().asistencia(calculo))

        almacen.guardar(listOf(clase.clase.copy(salon = "301"))) // Cambiarla conserva la falta.
        assertEquals("301" to MarcaClase.FALTE, almacen.horario().en(lunes).single().let { it.clase.salon to it.marca })
        almacen.marcar(clase.clase, lunes, null)
        assertNull(almacen.horario().en(lunes).single().marca)
    }

    @Test
    fun quitarUnaClaseConservaSusFaltasYBorrarLaMateriaLoBorraTodo() {
        crear()
        val clase = almacen.horario().en(lunes).single().clase
        almacen.marcar(clase, lunes, MarcaClase.FALTE)
        almacen.marcar(clase, lunes.plusDays(7), MarcaClase.NO_HUBO)
        almacen.borrar(clase.id)
        val horario = almacen.horario()
        assertTrue(horario.en(lunes).isEmpty())
        assertEquals(Asistencia(1, 5, 5), horario.asistencia(calculo))
        almacen.borrarMarca(horario.faltasSueltas(calculo).single().id)
        assertEquals(0, almacen.horario().asistencia(calculo).faltas)

        universidad.borrarMateria(calculo.id)
        for (tabla in listOf("clases", "marcas_clase", "faltas_permitidas")) {
            base.readableDatabase.rawQuery("SELECT COUNT(*) FROM $tabla", null).use {
                it.moveToFirst()
                assertEquals(tabla, 0, it.getInt(0))
            }
        }
    }

    @Test
    fun elLimiteDeFaltasEsOpcional() {
        crear()
        assertEquals(5, calculo.faltasPermitidas)
        universidad.guardarMateria(calculo.copy(faltasPermitidas = 0))
        assertEquals(0, calculo.faltasPermitidas)
        universidad.guardarMateria(calculo.copy(faltasPermitidas = null))
        assertNull(calculo.faltasPermitidas)
        assertEquals(2, almacen.horario().clases.size) // Cambiar la materia no toca sus clases.
    }

    @Test
    fun alActualizarSeConservaLoQueHabia() {
        for (version in listOf(19, 20)) {
            universidad.guardarMateria(Materia(0, "Física $version", creditos = 3, periodo = 20271))
            base.writableDatabase.volverALaVersion(version)
            base.close()
            val abierta = BaseDatos(contexto)
            val suya = AlmacenUniversidad(abierta, AlmacenEventos(abierta))
            val materia = suya.materias().last()
            assertEquals("Física $version", materia.nombre)
            val nuevo = AlmacenHorario(abierta, suya)
            nuevo.guardar(listOf(Clase(0, materia.id, DayOfWeek.MONDAY, 480, 600)))
            assertEquals(1, nuevo.horario().en(lunes).count { it.materia == materia })
            abierta.close()
        }
    }
}
