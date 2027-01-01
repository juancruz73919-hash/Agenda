package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.Atributo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Compra
import com.agenda.personal.datos.Habilidad
import com.agenda.personal.datos.Logro
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.MedidaLogro
import com.agenda.personal.datos.MedidaMision
import com.agenda.personal.datos.Mision
import com.agenda.personal.datos.Personaje
import com.agenda.personal.datos.Rango
import com.agenda.personal.datos.Regla
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AventuraTest {
    /** El día [n] de junio de 2026. El 7 es domingo, cuando empieza la semana. */
    private fun junio(n: Int) = LocalDate.of(2026, 6, n)

    private fun actividad(id: Long) = Actividad(
        id, "Actividad $id", ColorEvento.ROJO, null, junio(7), listOf(Regla(junio(7), DayOfWeek.entries.toSet(), 0, 0)),
    )

    private fun hechos(vararg dias: Int) = dias.map { ActivityLog(junio(it), Marca.HECHO) }

    private fun progreso(
        hoy: Int,
        vararg registros: Pair<Long, List<ActivityLog>>,
        misiones: List<Mision> = emptyList(),
        logros: List<Logro> = emptyList(),
    ) = Progreso(registros.map { actividad(it.first) }, registros.toMap(), misiones, logros, emptyMap(), junio(hoy))

    private fun habilidad(id: Long, vararg actividades: Long, costo: Int = 20, aumento: Int = 0, atributos: Set<Long> = emptySet()) =
        Habilidad(
            id, "Gym", "💪", ColorEvento.ROJO, actividades.toSet(), atributos, costo, aumento,
            listOf(Rango(1, "Novato"), Rango(3, "Guerrero")),
        )

    @Test
    fun cadaHabilidadSubeConSusActividadesYSuPropioCosto() {
        val progreso = progreso(8, 1L to hechos(7, 8), 2L to hechos(8)) // 43 y 21 XP.
        val (gym, todo, cara, sola) = Aventura(
            progreso,
            habilidades = listOf(
                habilidad(1, 1), habilidad(2, 1, 2), habilidad(3, 1, costo = 30, aumento = 10), habilidad(4),
            ),
        ).habilidades
        assertEquals(Nivel(3, 43, 3, 20), gym.nivel)
        assertEquals("Guerrero" to null, gym.rango?.nombre to gym.siguiente)
        assertEquals(64L, todo.nivel.xp)
        assertEquals(Nivel(2, 43, 13, 40), cara.nivel)
        assertEquals("Novato" to 3, cara.rango?.nombre to cara.siguiente?.nivel)
        assertEquals(1, sola.nivel.numero)
        assertEquals(64L, progreso.general.xp) // La que va en dos habilidades cuenta una vez.
    }

    @Test
    fun elAtributoSumaLosNivelesDeSusHabilidades() {
        val aventura = Aventura(
            progreso(8, 1L to hechos(7, 8), 2L to hechos(8)),
            habilidades = listOf(habilidad(1, 1, atributos = setOf(5)), habilidad(2, 2, atributos = setOf(5, 6))),
            atributos = listOf(Atributo(5, "Fuerza", "💪"), Atributo(6, "Mente", "🧠"), Atributo(7, "Suerte", "⭐")),
        )
        assertEquals(listOf(5, 2, 0), aventura.atributos.map { it.valor })
    }

    @Test
    fun lasMonedasSalenDeCumplirDeLasMisionesYDeLosLogros() {
        // La misión terminada también conserva su premio.
        val mision = Mision(1, 1, MedidaMision.DIAS, 2, junio(7), hasta = junio(14))
        val logro = Logro(1, "Meta", medida = MedidaLogro.DIAS, cantidad = 3)
        val progreso = progreso(15, 1L to hechos(7, 8, 9), 2L to hechos(8), misiones = listOf(mision), logros = listOf(logro))
        val compra = Compra(1, "Película", "🎬", 100, junio(10))
        assertEquals(40L + 20 + 50, Aventura(progreso).monedas)
        assertEquals(10L, Aventura(progreso, compras = listOf(compra)).monedas)
        assertEquals(-90L, Aventura(progreso, compras = listOf(compra, compra)).monedas)
    }

    @Test
    fun laVidaBajaConLosFallosDesdeQueSeEnciende() {
        fun vida(desde: Int?, hoy: Int, dano: Int = 20, vararg dias: Int) =
            Aventura(progreso(hoy, 1L to hechos(*dias)), Personaje(vidaDesde = desde?.let(::junio), dano = dano)).vida
        assertNull(vida(null, 10))
        assertEquals(100, vida(10, 10)) // Lo de antes no cuenta, y hoy aún se puede cumplir.
        assertEquals(60, vida(8, 10))
        assertEquals(70, vida(8, 10, 20, 10))
        assertEquals(100, vida(7, 8, 20, 7, 8)) // No pasa del máximo.
        assertEquals(0, vida(7, 20))
        assertEquals(10, vida(7, 20, 20, 20))
        assertEquals(85, vida(7, 10, 5))
    }

    @Test
    fun celebraLaHabilidadQueSubeYNoLaQueSeCambia() {
        val antes = progreso(8, 1L to hechos(7))
        val despues = progreso(8, 1L to hechos(7, 8))
        fun aventura(progreso: Progreso, costo: Int = 20) = Aventura(progreso, habilidades = listOf(habilidad(1, 1, costo = costo)))
        assertEquals(listOf(3), aventura(despues).ascensosDesde(aventura(antes)).map { it.nivel.numero })
        assertTrue(aventura(antes).ascensosDesde(aventura(despues)).isEmpty())
        assertTrue(aventura(despues, 10).ascensosDesde(aventura(antes)).isEmpty())
        assertTrue(aventura(despues).ascensosDesde(Aventura(antes)).isEmpty())
    }
}
