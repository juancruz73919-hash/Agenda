package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenRpg
import com.agenda.personal.datos.Atributo
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Habilidad
import com.agenda.personal.datos.Personaje
import com.agenda.personal.datos.Premio
import com.agenda.personal.datos.Rango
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
class AlmacenRpgTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base by lazy { BaseDatos(contexto) }
    private val rpg by lazy { AlmacenRpg(base) }
    private val dia = LocalDate.of(2026, 6, 7)

    private fun crearActividad() = AlmacenActividades(base).guardar(
        Actividad(0, "Pesas", ColorEvento.ROJO, null, dia, listOf(Regla(dia, DayOfWeek.entries.toSet(), 0, 0))),
    )

    @After
    fun cerrar() = base.close()

    @Test
    fun guardaYCambiaUnaHabilidadConTodoLoSuyo() {
        val pesas = crearActividad()
        val (fuerza, mente) = rpg.atributos().map { it.id }
        val gym = Habilidad(
            0, "Gym", "💪", ColorEvento.ROJO, setOf(pesas), setOf(fuerza, mente), 80, 20,
            listOf(Rango(1, "Novato"), Rango(5, "Bestia")),
        )
        val id = rpg.guardar(gym)
        assertEquals(gym.copy(id = id), rpg.habilidades().single())

        val cambiada = gym.copy(id = id, nombre = "Pesas", atributos = setOf(fuerza), rangos = listOf(Rango(3, "Titán")))
        rpg.guardar(cambiada)
        assertEquals(cambiada, rpg.habilidades().single())

        rpg.borrarAtributo(fuerza)
        AlmacenActividades(base).borrar(pesas)
        assertEquals(cambiada.copy(actividades = emptySet(), atributos = emptySet()), rpg.habilidades().single())
    }

    @Test
    fun elAtributoEligeSusHabilidades() {
        val id = rpg.guardar(Habilidad(0, "Gym", "💪", ColorEvento.ROJO, costo = 100, aumento = 50))
        val suerte = rpg.guardar(Atributo(0, "Suerte", "⭐"), setOf(id))
        assertEquals(setOf(suerte), rpg.habilidades().single().atributos)
        rpg.guardar(Atributo(suerte, "Destino", "⭐"), emptySet())
        assertTrue(rpg.habilidades().single().atributos.isEmpty())
        assertEquals("Destino", rpg.atributos().last().nombre)
    }

    @Test
    fun cambiarOBorrarUnPremioNoTocaLoCanjeado() {
        val premio = Premio(0, "Película", "🎬", 100).let { it.copy(id = rpg.guardar(it)) }
        rpg.canjear(premio, dia)
        rpg.guardar(premio.copy(precio = 300))
        rpg.borrarPremio(premio.id)
        val compra = rpg.compras().single()
        assertEquals("Película" to 100, compra.nombre to compra.precio)
        rpg.borrarCompra(compra.id)
        assertTrue(rpg.compras().isEmpty() && rpg.premios().isEmpty())
    }

    @Test
    fun actualizaDesdeLaVersion16ConLaVidaApagada() {
        crearActividad()
        base.writableDatabase.volverALaVersion(16)
        base.close()
        BaseDatos(contexto).use {
            val nuevo = AlmacenRpg(it)
            assertEquals("Pesas", AlmacenActividades(it).todas().single().nombre)
            assertEquals(Personaje(), nuevo.personaje())
            assertEquals(listOf("Fuerza", "Inteligencia", "Disciplina"), nuevo.atributos().map { uno -> uno.nombre })
            val luna = Personaje("Luna", "🦊", false, dia, 20)
            nuevo.guardar(luna)
            assertEquals(luna, nuevo.personaje())
        }
    }
}
