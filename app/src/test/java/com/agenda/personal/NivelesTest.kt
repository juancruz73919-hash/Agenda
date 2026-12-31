package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.Avance
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Logro
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.MedidaLogro
import com.agenda.personal.datos.MedidaMision
import com.agenda.personal.datos.Mision
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TimerSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NivelesTest {
    /** El día [n] de junio de 2026. El 7, el 14 y el 21 son domingo, cuando empieza la semana. */
    private fun junio(n: Int) = LocalDate.of(2026, 6, n)

    private fun actividad(id: Long = 1, dias: Set<DayOfWeek> = DayOfWeek.entries.toSet()) =
        Actividad(id, "Correr", ColorEvento.ROJO, null, junio(7), listOf(Regla(junio(7), dias, 300, 0)))

    private fun hecho(n: Int) = ActivityLog(junio(n), Marca.HECHO)

    private fun sesion(n: Int, minutos: Int) = ActivityLog(
        junio(n),
        sesiones = listOf(TimerSession(0, 1, junio(n), ZoneOffset.UTC, Instant.EPOCH, Instant.EPOCH, minutos * 60L)),
    )

    private fun progreso(
        registros: List<ActivityLog>,
        hoy: Int,
        misiones: List<Mision> = emptyList(),
        logros: List<Logro> = emptyList(),
        avances: List<Avance> = emptyList(),
        actividad: Actividad = actividad(),
    ) = Progreso(listOf(actividad), mapOf(1L to registros), misiones, logros, mapOf(0L to avances), junio(hoy))

    private fun xp(vararg registros: ActivityLog, hoy: Int = 13) = progreso(registros.toList(), hoy).niveles.getValue(1).xp

    private fun logro(medida: MedidaLogro, cantidad: Int, desde: Int? = null, hasta: Int? = null) =
        Logro(0, "Meta", medida = medida, cantidad = cantidad, desde = desde?.let(::junio), hasta = hasta?.let(::junio))

    @Test
    fun cadaNivelCuestaMasQueElAnterior() {
        assertEquals(Nivel(1, 0, 0, 100), nivelDe(0))
        assertEquals(1, nivelDe(99).numero)
        assertEquals(Nivel(2, 100, 0, 150), nivelDe(100))
        assertEquals(Nivel(3, 260, 10, 200), nivelDe(260))
    }

    @Test
    fun laExperienciaSaleDelTiempoDeCumplirYDeLaRacha() {
        assertEquals(0L, xp())
        assertEquals(21L, xp(hecho(7)))
        assertEquals(30L + 21, xp(sesion(7, 30)))
        assertEquals(4L, xp(sesion(7, 4))) // Por debajo del mínimo solo cuenta el tiempo.
        assertEquals(21L + 22 + 23, xp(hecho(7), hecho(8), hecho(9)))
        assertEquals(21L + 21, xp(hecho(7), hecho(9))) // Un fallo reinicia el extra.
        assertEquals(0L, xp(ActivityLog(junio(7), Marca.DESCANSO)))
        assertEquals((21L..30L).sum() + 30, progreso((7..17).map(::hecho), 17).general.xp) // El extra tiene tope.
    }

    @Test
    fun hacerlaUnDiaQueNoTocaTambienDaExperiencia() {
        val lunes = actividad(dias = setOf(DayOfWeek.MONDAY))
        assertEquals(20L, progreso(listOf(hecho(7)), 7, actividad = lunes).general.xp)
    }

    @Test
    fun corregirElPasadoRecalculaElNivel() {
        val antes = progreso(listOf(sesion(7, 90)), 8)
        assertEquals(2, antes.general.numero)
        assertEquals(1, progreso(listOf(sesion(7, 10)), 8).general.numero)
    }

    @Test
    fun laMisionPremiaCadaSemanaCumplidaUnaSolaVez() {
        val mision = Mision(1, 1, MedidaMision.DIAS, 2, junio(7))
        val dias = listOf(hecho(7), hecho(9), hecho(11), hecho(15))
        val p = progreso(dias, 16, listOf(mision))
        val estado = p.misiones.single()
        assertEquals(1, estado.llevas) // Solo lo de esta semana.
        assertFalse(estado.cumplida)
        assertEquals(1, estado.semanasCumplidas)
        assertEquals(21L * 4 + 20, p.general.xp)
        // Terminada: ya no se ve, pero lo ganado queda.
        val terminada = progreso(dias, 16, listOf(mision.copy(hasta = junio(14))))
        assertTrue(terminada.misiones.isEmpty())
        assertEquals(p.general.xp, terminada.general.xp)
    }

    @Test
    fun laMisionPorMinutosEmpiezaCadaSemanaEnCero() {
        val mision = Mision(1, 1, MedidaMision.MINUTOS, 60, junio(7))
        val p = progreso(listOf(sesion(8, 40), sesion(10, 20)), 14, listOf(mision))
        assertEquals(0, p.misiones.single().llevas)
        assertEquals(1, p.misiones.single().semanasCumplidas)
    }

    @Test
    fun losLogrosGuardanElDiaEnQueSeConsiguieron() {
        val registros = listOf(sesion(7, 30), sesion(8, 30), hecho(9), hecho(12))
        fun estado(logro: Logro) = progreso(registros, 13, logros = listOf(logro)).logros.single()
        assertEquals(junio(9), estado(logro(MedidaLogro.DIAS, 3)).conseguido)
        assertEquals(junio(12), estado(logro(MedidaLogro.DIAS, 2, desde = 9)).conseguido)
        assertEquals(junio(8), estado(logro(MedidaLogro.HORAS, 1)).conseguido)
        // Conseguida la racha, romperla no quita el logro.
        assertEquals(junio(9), estado(logro(MedidaLogro.RACHA, 3)).conseguido)
        assertNull(estado(logro(MedidaLogro.RACHA, 3, desde = 8)).conseguido)
        assertEquals(junio(8), estado(logro(MedidaLogro.NIVEL, 2)).conseguido)
        assertEquals(1.0, estado(logro(MedidaLogro.NIVEL, 2, hasta = 7)).llevas, 0.0)
    }

    @Test
    fun despuesDeLaFechaLimiteNoCuenta() {
        val meta = logro(MedidaLogro.DIAS, 2, hasta = 8)
        fun estado(hoy: Int, vararg dias: Int) =
            progreso(dias.map(::hecho), hoy, logros = listOf(meta)).logros.single()
        assertFalse(estado(8, 7).vencido)
        assertTrue(estado(9, 7, 9).vencido)
        assertEquals(1.0, estado(9, 7, 9).llevas, 0.0)
        assertFalse(estado(9, 7, 8).vencido)
    }

    @Test
    fun loQueSeAnotaAManoSuma() {
        val avances = listOf(Avance(1, 0, junio(8), 5), Avance(2, 0, junio(8), 4), Avance(3, 0, junio(10), 3))
        val estado = progreso(emptyList(), 13, logros = listOf(logro(MedidaLogro.MANUAL, 12)), avances = avances)
        assertEquals(junio(10), estado.logros.single().conseguido)
        assertEquals(12.0, estado.logros.single().llevas, 0.0)
    }

    @Test
    fun celebraSoloLoQueSeAcabaDeAlcanzar() {
        val mision = Mision(1, 1, MedidaMision.MINUTOS, 90, junio(7))
        val meta = logro(MedidaLogro.DIAS, 1)
        val antes = progreso(emptyList(), 8, listOf(mision), listOf(meta))
        val despues = progreso(listOf(sesion(7, 90)), 8, listOf(mision), listOf(meta))
        assertEquals(
            listOf(
                Novedad.SubioActividad(1, 2),
                Novedad.SubioGeneral(2),
                Novedad.MisionCumplida(mision),
                Novedad.LogroConseguido(meta),
            ),
            despues.novedadesDesde(antes),
        )
        assertTrue(antes.novedadesDesde(despues).isEmpty()) // Bajar no se anuncia.
        val sinNada = progreso(listOf(sesion(7, 90)), 8)
        assertTrue(despues.novedadesDesde(sinNada).none { it is Novedad.LogroConseguido })
    }
}
