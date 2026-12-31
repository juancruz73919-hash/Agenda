package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Logro
import com.agenda.personal.datos.MedidaLogro
import com.agenda.personal.datos.MedidaMision
import com.agenda.personal.datos.Mision
import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.Tarea
import com.agenda.personal.datos.TimerSession
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumenSemanalTest {
    /** El 7 de junio de 2026 es domingo. */
    private fun junio(n: Int) = LocalDate.of(2026, 6, n)

    private val leer = Actividad(
        1, "Leer", ColorEvento.AZUL, null, junio(1),
        listOf(Regla(junio(1), DayOfWeek.entries.toSet(), 0, 0)), categoria = CategoriaTiempo.ESTUDIO,
    )

    private fun sesiones(dias: IntRange, minutos: Long = 60) = dias.map { n ->
        val inicio = junio(n).atTime(8, 0).toInstant(ZoneOffset.UTC)
        ActivityLog(
            junio(n),
            sesiones = listOf(
                TimerSession(n.toLong(), 1, junio(n), ZoneOffset.UTC, inicio, inicio.plusSeconds(minutos * 60), minutos * 60),
            ),
        )
    }

    private fun semanas(
        hoy: LocalDate,
        registros: List<ActivityLog>,
        misiones: List<Mision> = emptyList(),
        logros: List<Logro> = emptyList(),
        proyectos: List<EstadoProyecto> = emptyList(),
    ): ResumenesSemanales {
        val deActividades = mapOf(1L to registros)
        return ResumenesSemanales(
            estadisticasDe(emptyList(), listOf(leer), deActividades, emptyList(), hoy.atTime(9, 0)),
            listOf(leer), deActividades, misiones, logros, emptyMap(), proyectos,
        )
    }

    @Test
    fun cuentaDeDomingoASabadoYComparaConLaAnterior() {
        // Lo de hoy domingo es de la semana nueva.
        val resumen = semanas(junio(14), sesiones(5..14)).de(junio(7))
        assertEquals(Rango(junio(7), junio(13)), resumen.rango)
        assertEquals(7, resumen.generales.completadas)
        assertEquals(7 * 3600L, resumen.generales.segundos)
        assertEquals(CompletionRate(7, 7), resumen.generales.cumplimiento)
        assertEquals(2, resumen.anteriores?.completadas)
        assertEquals(CategoriaTiempo.ESTUDIO to 7 * 3600L, resumen.categoria)
        assertEquals(listOf(RachaDeSemana("Leer", 9)), resumen.rachas)
        assertTrue(resumen.hayAlgo)
    }

    @Test
    fun unFalloElSabadoTerminaLaRacha() {
        val resumen = semanas(junio(14), sesiones(7..12)).de(junio(7))
        assertEquals(emptyList<RachaDeSemana>(), resumen.rachas)
        assertEquals(CompletionRate(6, 7), resumen.generales.cumplimiento)
    }

    @Test
    fun laSemanaEnCursoLlegaHastaHoyYHoyNoEsUnFallo() {
        val semanas = semanas(junio(10), sesiones(1..9))
        val resumen = semanas.de(junio(7))
        assertEquals(Rango(junio(7), junio(10)), resumen.rango)
        assertEquals(CompletionRate(3, 3), resumen.generales.cumplimiento)
        assertEquals(listOf(RachaDeSemana("Leer", 9)), resumen.rachas)
        assertEquals(LocalDate.of(2026, 5, 31), semanas.semanaInicial)
        // Los mismos cuatro días de la anterior, aunque la app solo se usara desde el lunes.
        assertEquals(3, resumen.anteriores?.completadas)
    }

    @Test
    fun laPrimeraSemanaNoSeComparaYSeMuestraLaActual() {
        val semanas = semanas(junio(3), sesiones(1..2))
        assertEquals(LocalDate.of(2026, 5, 31), semanas.semanaInicial)
        assertNull(semanas.de(semanas.semanaInicial).anteriores)
        val vacia = semanas.de(LocalDate.of(2026, 5, 24))
        assertFalse(vacia.hayAlgo)
        assertNull(vacia.mejorDia)
    }

    @Test
    fun lasMisionesSonLasQueHabiaEsaSemana() {
        fun mision(id: Long, desde: Int, hasta: Int?, dias: Int) =
            Mision(id, 1, MedidaMision.DIAS, dias, junio(desde), hasta?.let(::junio))
        val misiones = listOf(
            mision(1, 7, 14, 5), // Se quitó después: esa semana valía.
            mision(2, 7, null, 7), // Le faltó un día.
            mision(3, 14, null, 1), // Aún no existía.
        )
        val semanas = semanas(junio(21), sesiones(7..12), misiones)
        val resumen = semanas.de(junio(7))
        assertEquals(1, resumen.misionesCumplidas)
        assertEquals(2, resumen.misiones)
        assertEquals(2, semanas.de(junio(14)).misiones)
    }

    @Test
    fun losNivelesLogrosYProyectosSonLosDeEsaSemana() {
        val logros = listOf(
            Logro(1, "Leer 3 días", medida = MedidaLogro.DIAS, cantidad = 3),
            Logro(2, "Leer 8 días", medida = MedidaLogro.DIAS, cantidad = 8),
            Logro(3, "Leer 50 días", medida = MedidaLogro.DIAS, cantidad = 50),
        )
        fun tarea(id: Long, dia: Int?) = Tarea(id, 1, null, "Tarea $id", hecha = dia?.let(::junio))
        val proyectos = listOf(Proyecto(1, "Tesis", ColorEvento.AZUL)).conTareas(listOf(tarea(1, 3), tarea(2, 8), tarea(3, 9)))
        val semanas = semanas(junio(14), sesiones(1..13), logros = logros, proyectos = proyectos)

        val resumen = semanas.de(junio(7))
        assertEquals(listOf("Leer 8 días"), resumen.logros)
        assertEquals(2, resumen.pasos)
        assertEquals(listOf("Tesis"), resumen.proyectosTerminados)
        val anterior = semanas.de(LocalDate.of(2026, 5, 31))
        assertEquals(listOf("Leer 3 días"), anterior.logros)
        assertEquals(resumen.nivel - anterior.nivel, resumen.nivelesSubidos)
        assertTrue(resumen.nivelesSubidos > 0)
    }
}
