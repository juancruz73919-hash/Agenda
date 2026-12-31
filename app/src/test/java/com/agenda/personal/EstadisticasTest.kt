package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.RegistroTiempo
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TimerSession
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EstadisticasTest {
    /** El día [n] de junio de 2026. El 7, el 14, el 21 y el 28 son domingo. */
    private fun junio(n: Int) = LocalDate.of(2026, 6, n)

    private val todos = DayOfWeek.entries.toSet()

    private fun actividad(id: Long = 1, creada: LocalDate = junio(7), dias: Set<DayOfWeek> = todos, duracion: Int? = 30) =
        Actividad(
            id, "Actividad $id", ColorEvento.VERDE, duracion, creada,
            listOf(Regla(creada, dias, 600, 0)), categoria = CategoriaTiempo.ESTUDIO,
        )

    private fun sesion(dia: LocalDate, minutos: Int, actividad: Long = 1): TimerSession {
        val inicio = dia.atTime(9, 0).toInstant(ZoneOffset.UTC)
        return TimerSession(1, actividad, dia, ZoneOffset.UTC, inicio, inicio.plusSeconds(minutos * 60L), minutos * 60L)
    }

    private fun con(dia: LocalDate, vararg minutos: Int) = ActivityLog(dia, sesiones = minutos.map { sesion(dia, it) })

    private fun evento(id: Long, dia: LocalDate, omitido: Boolean = false, titulo: String = "Evento $id") =
        Evento(id, titulo, dia, 480, 540, categoria = CategoriaTiempo.TRABAJO, omitido = omitido)

    private fun registro(id: Long, dia: LocalDate, minutos: Int, evento: Long? = null): RegistroTiempo {
        val inicio = dia.atTime(8, 0).toInstant(ZoneOffset.UTC)
        return RegistroTiempo(id, evento, "Registro $id", dia = dia, zona = ZoneOffset.UTC, startTime = inicio, endTime = inicio.plusSeconds(minutos * 60L))
    }

    private fun estadisticas(
        hoy: LocalDate,
        primerDia: LocalDate? = junio(7),
        eventos: List<Evento> = emptyList(),
        actividades: List<Actividad> = emptyList(),
        logs: List<ActivityLog> = emptyList(),
        registros: List<RegistroTiempo> = emptyList(),
    ) = Estadisticas(
        Jornadas(eventos, actividades, mapOf(1L to logs), registros, null, hoy.atTime(12, 0)), primerDia, hoy,
    )

    @Test
    fun elPeriodoActualLlegaHastaHoyYSeComparaConLosMismosDias() {
        val semana = Periodo.SEMANA.rango(junio(14), junio(16))
        assertEquals(Rango(junio(14), junio(16)), semana)
        assertEquals(Rango(junio(7), junio(9)), Periodo.SEMANA.anterior(semana))
        // Una semana completa se compara con otra completa, también si termina hoy.
        assertEquals(Rango(junio(7), junio(13)), Periodo.SEMANA.anterior(Periodo.SEMANA.rango(junio(14), junio(20))))
    }

    @Test
    fun losMesesDeDistintoLargoNoSeSalenDelSuyo() {
        val marzo = LocalDate.of(2026, 3, 1)
        val finDeFebrero = LocalDate.of(2026, 2, 28)
        val hastaEl30 = Periodo.MES.rango(marzo, marzo.withDayOfMonth(30))
        assertEquals(Rango(LocalDate.of(2026, 2, 1), finDeFebrero), Periodo.MES.anterior(hastaEl30))
        val febrero = Periodo.MES.rango(LocalDate.of(2026, 2, 1), marzo)
        assertEquals(finDeFebrero, febrero.hasta)
        // Febrero completo contra enero completo, con sus 31 días.
        assertEquals(LocalDate.of(2026, 1, 31), Periodo.MES.anterior(febrero).hasta)
    }

    @Test
    fun losGeneralesSeparanCadaEstado() {
        val e = estadisticas(
            hoy = junio(9),
            eventos = listOf(
                evento(1, junio(7)), evento(2, junio(7), omitido = true), evento(3, junio(8)),
                Evento(4, "Tarde", junio(9), 1200, 1260),
            ),
            actividades = listOf(actividad()),
            logs = listOf(con(junio(7), 20, 10), con(junio(8), 5)), // El 8 no llega al mínimo de 10.
            registros = listOf(registro(1, junio(7), 60, evento = 1), registro(2, junio(8), 15)),
        ).generales(Rango(junio(7), junio(9)))
        assertEquals((30 + 5 + 60 + 15) * 60L, e.segundos)
        assertEquals(5, e.sesiones)
        assertEquals(3, e.completadas) // El evento 1, la actividad del 7 y lo que no estaba en el plan.
        assertEquals(2, e.pendientes) // La actividad de hoy y el evento de la noche.
        assertEquals(1, e.aMedias)
        assertEquals(1, e.omitidas)
        assertEquals(1, e.sinRegistrar) // El evento 3, que no cuenta en el porcentaje.
        assertEquals(CompletionRate(2, 4), e.cumplimiento)
        assertEquals(e.segundos / 3, e.promedioDiario)
    }

    @Test
    fun unaActividadSinRegistrarEsUnFalloYLaDeHoyAunNo() {
        val e = estadisticas(junio(9), actividades = listOf(actividad()), logs = listOf(ActivityLog(junio(7), Marca.DESCANSO), con(junio(9), 5)))
        assertEquals(CompletionRate(0, 1), e.generales(Rango(junio(7), junio(9))).cumplimiento)
    }

    @Test
    fun losDiasAntesDelPrimerDatoNoBajanElPromedio() {
        val e = estadisticas(junio(13), primerDia = junio(12), registros = listOf(registro(1, junio(12), 60)))
        assertEquals(1800L, e.generales(Rango(junio(7), junio(13))).promedioDiario)
        val vacia = estadisticas(junio(13), primerDia = null).generales(Rango(junio(7), junio(13)))
        assertEquals(0L, vacia.promedioDiario)
        assertNull(vacia.cumplimiento.porcentaje)
    }

    @Test
    fun elTiempoSeReparteEntreCategoriasSinPerderElQueNoTiene() {
        val e = estadisticas(
            junio(8),
            eventos = listOf(evento(1, junio(8))),
            actividades = listOf(actividad()),
            logs = listOf(con(junio(7), 30)),
            registros = listOf(registro(1, junio(8), 60, evento = 1), registro(2, junio(8), 10)),
        ).elementos(Rango(junio(7), junio(8)))
        assertEquals(
            listOf(CategoriaTiempo.TRABAJO to 3600L, CategoriaTiempo.ESTUDIO to 1800L, null to 600L),
            e.porCategoria(),
        )
        assertEquals(listOf(junio(7) to 1800L, junio(8) to 4200L), e.segundosPorDia(listOf(junio(7), junio(8))))
    }

    @Test
    fun soloSeEstimaLoQueTieneLasDosDuraciones() {
        val e = estadisticas(
            junio(10),
            eventos = listOf(
                evento(1, junio(7), titulo = "Clase"), evento(2, junio(8), titulo = "clase "), evento(3, junio(9), titulo = "Clase"),
            ),
            actividades = listOf(actividad(duracion = null)),
            logs = listOf(con(junio(7), 30)),
            registros = listOf(registro(1, junio(7), 90, evento = 1), registro(2, junio(8), 60, evento = 2), registro(3, junio(8), 40)),
        ).elementos(Rango(junio(7), junio(9)))
        assertEquals(listOf(Estimacion("clase ", 2, 7200, 9000)), e.estimaciones())
    }

    @Test
    fun conPocosDatosNoSeAfirmaNada() {
        val a = estadisticas(junio(10), actividades = listOf(actividad()), logs = listOf(con(junio(7), 30))).analisis()
        assertNull(a.categorias)
        assertNull(a.porDiaDeSemana)
        assertNull(a.mitades)
        assertFalse(a.hayCostumbres)
        assertTrue(a.estimaciones.isEmpty())
        assertEquals(SEMANAS_DE_ANALISIS, a.constancia.size)
    }

    @Test
    fun conDatosSuficientesApareceLoQueSeRepite() {
        // La 1 se hace todos los días menos hoy, 60 minutos los martes y 40 los demás; la 2, nunca.
        val inicio = LocalDate.of(2026, 5, 3) // Domingo.
        val hoy = junio(27)
        val dias = Rango(inicio, junio(26)).dias
        val a = estadisticas(
            hoy, inicio,
            actividades = listOf(actividad(creada = inicio), actividad(2, creada = junio(14))),
            logs = dias.map { con(it, if (it.dayOfWeek == DayOfWeek.TUESDAY) 60 else 40) },
        ).analisis()
        assertEquals(CategoriaTiempo.ESTUDIO, a.categorias?.first()?.first)
        assertEquals(DayOfWeek.TUESDAY to 3600L, a.porDiaDeSemana?.maxBy { it.second })
        assertEquals(listOf("Actividad 1"), a.sueleCompletar.map { it.nombre })
        assertEquals(CompletionRate(0, 13), a.sueleFaltar.single().cumplimiento)
        assertEquals(CompletionRate(28, 28) to CompletionRate(27, 40), a.mitades)
        assertEquals(dias.size, a.estimaciones.single().veces)
    }

    @Test
    fun laTrayectoriaSigueLasReglasDeLasRachas() {
        val lunes = actividad(dias = setOf(DayOfWeek.MONDAY), creada = junio(1))
        val logs = listOf(con(junio(1), 20), con(junio(3), 40)) // El 3 no tocaba; el 8 y el 15 faltó.
        val hoy = junio(16)
        val t = lunes.trayectoria(logs, lunes.rachas(logs, hoy), hoy)
        assertEquals(3600L, t.segundos)
        assertEquals(1800L, t.promedio)
        assertEquals(YearMonth.of(2026, 6) to CompletionRate(1, 3), t.meses.last())
        assertEquals(MESES_DE_TRAYECTORIA, t.meses.size)
        assertEquals(junio(14) to 0L, t.semanas.last())
        assertEquals(3600L, t.semanas.single { it.second > 0 }.second)
        assertEquals(0L, lunes.trayectoria(emptyList(), lunes.rachas(emptyList(), hoy), hoy).promedio)
    }

    @Test
    fun elEjeDeTiempoUsaPasosQueSeLeenBien() {
        assertEquals(listOf(0L, 300L), marcasDeTiempo(0))
        assertEquals(listOf(0L, 1800L, 3600L, 5400L), marcasDeTiempo(5000))
        assertEquals(listOf(0L, 7200L, 14400L, 21600L), marcasDeTiempo(21600))
        assertTrue(marcasDeTiempo(1_000_000).let { it.size <= 5 && it.last() >= 1_000_000 })
    }
}
