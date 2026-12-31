package com.agenda.personal

import android.content.Context
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.AlmacenProyectos
import com.agenda.personal.datos.AlmacenUniversidad
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Evaluacion
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Frecuencia
import com.agenda.personal.datos.Materia
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.Presupuesto
import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.Tarea
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Las versiones 0.10.0 a 0.14.0 se publicaron por separado, cada una con sus tablas y sin las de las
 * demás. Venga de la que venga, la app conserva lo guardado y tiene lo de todas.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActualizarDesdePruebasTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val dia = LocalDate.of(2026, 6, 1)

    private val deProyectos = listOf("tareas", "proyectos")
    private val dePresupuestos = listOf("cobros", "pagos_fijos", "presupuestos")
    private val deUniversidad = listOf("evaluaciones", "materias", "escala_notas")

    private class Datos(contexto: Context, base: BaseDatos) {
        val eventos = AlmacenEventos(base)
        val finanzas = AlmacenFinanzas(base, contexto.getSharedPreferences("prueba", Context.MODE_PRIVATE))
        val proyectos = AlmacenProyectos(base)
        val universidad = AlmacenUniversidad(base, eventos)

        fun cuantos() = listOf(
            proyectos.proyectos().size,
            proyectos.tareas().size,
            finanzas.presupuestos().size,
            finanzas.pagosFijos().size,
            universidad.materias().size,
            universidad.evaluaciones().size,
        )
    }

    private fun Datos.llenar() {
        val proyecto = proyectos.guardar(Proyecto(nombre = "Tesis"))
        proyectos.guardarTarea(Tarea(proyectoId = proyecto, nombre = "Escribir"))
        val categoria = finanzas.categorias().first { it.nombre == "Servicios" }
        finanzas.guardarPresupuesto(Presupuesto(categoria, 5_000_000))
        finanzas.guardarPagoFijo(PagoFijo(0, "Internet", 8_000_000, categoria, Frecuencia.MENSUAL, dia))
        universidad.guardarMateria(Materia(nombre = "Cálculo", creditos = 4, periodo = 20261))
        universidad.guardarEvaluacion(Evaluacion(0, universidad.materias().last().id, "Parcial"))
    }

    /** Deja la base como la de una versión de prueba, con [faltan] sin crear, y abre la app nueva. */
    private fun actualizar(version: Int, faltan: List<String>, quedan: List<Int>) {
        BaseDatos(contexto).use { base ->
            Datos(contexto, base).run {
                eventos.guardar(Evento(titulo = "Yoga", fecha = dia, inicio = 0, fin = 60))
                llenar()
            }
            base.writableDatabase.volverALaVersion(9)
            faltan.forEach { base.writableDatabase.execSQL("DROP TABLE $it") }
            base.writableDatabase.version = version
        }
        BaseDatos(contexto).use { base ->
            Datos(contexto, base).run {
                assertEquals("Yoga", eventos.entre(dia, dia).single().titulo)
                assertEquals(quedan, cuantos())
                llenar() // Lo que faltaba también se puede usar.
            }
        }
    }

    @Test
    fun desdeWidgetsOHuella() =
        actualizar(6, deProyectos + dePresupuestos + deUniversidad, listOf(0, 0, 0, 0, 0, 0))

    @Test
    fun desdeProyectos() = actualizar(7, dePresupuestos + deUniversidad, listOf(1, 1, 0, 0, 0, 0))

    @Test
    fun desdePresupuestos() = actualizar(8, deProyectos + deUniversidad, listOf(0, 0, 1, 1, 0, 0))

    @Test
    fun desdeUniversidad() = actualizar(9, deProyectos + dePresupuestos, listOf(0, 0, 0, 0, 1, 1))
}
