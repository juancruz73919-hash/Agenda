package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Clase
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.MarcaClase
import com.agenda.personal.datos.MarcaDeClase
import com.agenda.personal.datos.Materia
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.RegistroTiempo
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TimerSession
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LineaDeTiempoTest {
    private val zona = ZoneId.of("America/Bogota")
    private val lunes = LocalDate.of(2026, 6, 1)
    private val martes = lunes.plusDays(1)
    private val ahora = martes.atTime(12, 0)
    private val todos = DayOfWeek.entries.toSet()

    private fun hora(dia: LocalDate, minuto: Int) =
        dia.atStartOfDay().plusMinutes(minuto.toLong()).atZone(zona).toInstant()

    private fun evento(id: Long, inicio: Int, fin: Int, dia: LocalDate = martes, omitido: Boolean = false) =
        Evento(id, "Evento $id", dia, inicio, fin, omitido = omitido)

    private fun actividad(id: Long, dias: Set<DayOfWeek> = todos, duracion: Int? = 30, creada: LocalDate = lunes) =
        Actividad(id, "Actividad $id", ColorEvento.VERDE, duracion, creada, listOf(Regla(creada, dias, 600, 0)))

    private fun sesion(id: Long, actividad: Long, dia: LocalDate, inicio: Int, fin: Int, segundos: Long? = null) =
        TimerSession(id, actividad, dia, zona, hora(dia, inicio), hora(dia, fin), segundos ?: ((fin - inicio) * 60L))

    private fun registro(id: Long, dia: LocalDate, inicio: Int, fin: Int, evento: Long? = null) =
        RegistroTiempo(id, evento, "Registro $id", dia = dia, zona = zona, startTime = hora(dia, inicio), endTime = hora(dia, fin))

    private fun jornadas(
        eventos: List<Evento> = emptyList(),
        actividades: List<Actividad> = emptyList(),
        logs: Map<Long, List<ActivityLog>> = emptyMap(),
        registros: List<RegistroTiempo> = emptyList(),
        enMarcha: TimerSession? = null,
        momento: LocalDateTime = ahora,
    ) = Jornadas(eventos, actividades, logs, registros, enMarcha, momento)

    private fun Jornadas.estados(dia: LocalDate) = elementos(dia).associate { it.nombre to it.estado }

    @Test
    fun unDiaSinNadaEsUnSoloHuecoPartidoEnLaHoraActual() {
        val vacias = jornadas()
        assertEquals(listOf(Hueco(0, 720, true), Hueco(720, 1440, false)), vacias.linea(martes).huecos)
        assertEquals(listOf(Hueco(0, 1440, true)), vacias.linea(lunes).huecos)
        assertEquals(listOf(Hueco(0, 1440, false)), vacias.linea(martes.plusDays(1)).huecos)
    }

    @Test
    fun losHuecosNoCuentanLoPlaneadoNiLoHechoNiLosRatosMuyCortos() {
        val linea = jornadas(
            eventos = listOf(evento(1, 0, 480), evento(2, 540, 1440)),
            registros = listOf(registro(1, martes, 470, 500), registro(2, martes, 510, 530)),
        ).linea(martes)
        // De 500 a 510 y de 530 a 540 hay 10 minutos: no se muestran.
        assertEquals(emptyList<Hueco>(), linea.huecos)
    }

    @Test
    fun elEstadoDeUnEventoNoInventaQueSeHizo() {
        val estados = jornadas(
            eventos = listOf(
                evento(1, 480, 540),
                evento(2, 480, 540),
                evento(3, 480, 540, omitido = true),
                evento(4, 700, 760), // Aún no termina.
                evento(5, 0, 60).copy(todoElDia = true),
            ),
            registros = listOf(registro(9, martes, 490, 560, evento = 1)),
        ).estados(martes)
        assertEquals(
            mapOf(
                "Evento 1" to EstadoElemento.HECHO,
                "Evento 2" to EstadoElemento.SIN_REGISTRAR,
                "Evento 3" to EstadoElemento.OMITIDO,
                "Evento 4" to EstadoElemento.PENDIENTE,
                "Evento 5" to EstadoElemento.PENDIENTE,
            ),
            estados,
        )
    }

    @Test
    fun lasActividadesFlexiblesNoTienenHoraProgramada() {
        val actividades = listOf(
            actividad(1),
            actividad(2),
            actividad(3),
            actividad(4),
            actividad(5, dias = setOf(DayOfWeek.MONDAY)),
            actividad(6, dias = setOf(DayOfWeek.MONDAY)),
        )
        val dia = jornadas(
            actividades = actividades,
            logs = mapOf(
                1L to listOf(ActivityLog(martes, Marca.HECHO)),
                2L to listOf(ActivityLog(martes, null, listOf(sesion(1, 2, martes, 480, 485)))),
                3L to listOf(ActivityLog(martes, Marca.DESCANSO)),
                6L to listOf(ActivityLog(martes, null, listOf(sesion(2, 6, martes, 500, 530)))),
            ),
        )
        assertEquals(
            mapOf(
                "Actividad 1" to EstadoElemento.HECHO,
                "Actividad 2" to EstadoElemento.PARCIAL,
                "Actividad 3" to EstadoElemento.DESCANSO,
                "Actividad 4" to EstadoElemento.PENDIENTE,
                "Actividad 6" to EstadoElemento.HECHO, // No tocaba, pero se hizo. La 5 no aparece.
            ),
            dia.estados(martes),
        )
        val elementos = dia.elementos(martes)
        assertTrue(elementos.all { it.programado == null })
        assertEquals(listOf("Actividad 3", "Actividad 6"), elementos.filterNot { it.planeado }.map { it.nombre }.sorted())
        assertEquals(EstadoElemento.SIN_REGISTRAR, dia.estados(lunes)["Actividad 4"])
        // Antes de crearla no se esperaba nada de ella.
        assertEquals(emptyList<Elemento>(), dia.elementos(lunes.minusDays(1)))
    }

    @Test
    fun loQuePasaDeMedianocheSeVeEnLosDosDiasYSeCuentaUnaVez() {
        val dia = jornadas(
            actividades = listOf(actividad(1)),
            logs = mapOf(1L to listOf(ActivityLog(lunes, null, listOf(sesion(1, 1, lunes, 1380, 1500))))),
            registros = listOf(registro(7, lunes, 1200, 1440)), // Acaba justo a medianoche.
        )
        val delLunes = dia.linea(lunes)
        val delMartes = dia.linea(martes)
        assertEquals(setOf(1200 to 1440, 1380 to 1440), delLunes.real.map { it.inicio to it.fin }.toSet())
        val resto = delMartes.real.single()
        assertEquals(0 to 60, resto.inicio to resto.fin)
        assertEquals(lunes, resto.elemento.dia)
        assertEquals(60, delMartes.huecos.first().inicio)
        assertEquals(6 * 3600L, delLunes.elementos.resumen().realSegundos)
        assertEquals(0L, delMartes.elementos.resumen().realSegundos)
    }

    @Test
    fun elTemporizadorAbiertoApareceEnCurso() {
        val abierta = sesion(0, 1, martes, 690, 720, segundos = 1200)
        val dia = jornadas(actividades = listOf(actividad(1)), enMarcha = abierta)
        val elemento = dia.elementos(martes).single()
        assertEquals(EstadoElemento.EN_CURSO, elemento.estado)
        assertEquals(1200L, elemento.realSegundos)
        assertEquals(690 to 720, dia.linea(martes).real.single().let { it.inicio to it.fin })
    }

    @Test
    fun elResumenSeparaElPlanDeLoQueSalioFueraDeEl() {
        val resumen = jornadas(
            eventos = listOf(evento(1, 480, 540), evento(2, 600, 660)),
            actividades = listOf(actividad(1), actividad(2, duracion = null)),
            logs = mapOf(1L to listOf(ActivityLog(martes, null, listOf(sesion(1, 1, martes, 420, 460, 1800))))),
            registros = listOf(registro(1, martes, 480, 550, evento = 1), registro(2, martes, 560, 580)),
        ).elementos(martes).resumen()
        assertEquals(ResumenPlan((60 + 60 + 30) * 60L, (70 + 30 + 20) * 60L, 20 * 60L, 2, 4), resumen)
    }

    private fun borrador(inicio: Int, fin: Int) = BorradorRegistro(nombre = "Leer", dia = lunes, inicio = inicio, fin = fin)

    @Test
    fun lasHorasDelFormulario() {
        assertEquals(3600L, borrador(540, 600).lapso(zona, null)?.segundos)
        assertEquals(Lapso(hora(lunes, 1410), hora(martes, 30), 3600), borrador(1410, 30).lapso(zona, null))
        assertEquals(hora(martes, 0), borrador(1380, 1440).lapso(zona, null)?.fin)
        assertNull(borrador(540, 540).lapso(zona, null))
    }

    @Test
    fun corregirConservaLosSegundosYLasPausas() {
        val original = sesion(5, 1, lunes, 540, 600, segundos = 2400).let {
            it.copy(startTime = it.startTime.plusSeconds(20), endTime = it.endTime.plusSeconds(20))
        }
        val igual = borrador(540, 600)
        assertEquals(Lapso(original.startTime, original.endTime, 2400), igual.lapso(zona, original))
        // Dura 20 min más, y los 20 de pausa se siguen descontando.
        val largo = igual.copy(fin = 620).lapso(zona, original)!!
        assertEquals(original.startTime, largo.inicio)
        assertEquals(60 * 60 - 20L, largo.segundos)
        // Más corta que la pausa: ya no cabe.
        assertEquals(10 * 60 - 20L, igual.copy(fin = 550).lapso(zona, original)?.segundos)
        // Una sesión de segundos se puede dejar como estaba.
        val breve = original.copy(endTime = original.startTime.plusSeconds(30), actualDurationSeconds = 30)
        assertEquals(30L, igual.copy(fin = 540).lapso(zona, breve)?.segundos)
    }

    @Test
    fun laNocheQueSeAtrasaLaHoraNoRompeLaLinea() {
        // En Nueva York, el 1 de noviembre de 2026 la 1:30am pasa dos veces.
        val nuevaYork = ZoneId.of("America/New_York")
        val noche = LocalDate.of(2026, 11, 1)
        val inicio = noche.atTime(1, 50).atZone(nuevaYork).withEarlierOffsetAtOverlap().toInstant()
        val sesion = TimerSession(1, 1, noche, nuevaYork, inicio, inicio.plusSeconds(1200), 1200)
        val bloque = jornadas(
            actividades = listOf(actividad(1)),
            logs = mapOf(1L to listOf(ActivityLog(noche, null, listOf(sesion)))),
        ).linea(noche).real.single()
        assertTrue(bloque.fin >= bloque.inicio)
        assertEquals(1200L, bloque.tiempo.actualDurationSeconds)
    }

    @Test
    fun elHuecoTocadoProponeUnaHoraDentroDeEl() {
        val hueco = Hueco(500, 1000, true)
        assertEquals(500 to 560, hueco.propuesta(510))
        assertEquals(720 to 780, hueco.propuesta(755))
        assertEquals(960 to 1000, hueco.propuesta(999))
    }

    @Test
    fun lasClasesOcupanSuLugarSinContarComoPlanNiComoTiempo() {
        val materia = Materia(1, "Cálculo", creditos = 3, periodo = 20261)
        val clases = listOf(
            Clase(1, 1, martes.dayOfWeek, 480, 600, "204"), Clase(2, 1, martes.dayOfWeek, 780, 840),
            Clase(3, 1, martes.dayOfWeek, 900, 960), Clase(4, 1, martes.dayOfWeek, 620, 660),
        )
        val marcas = listOf(
            MarcaDeClase(1, 1, 3, martes, MarcaClase.NO_HUBO), MarcaDeClase(2, 1, 4, martes, MarcaClase.FALTE),
        )
        val horario = Horario(clases, listOf(materia), marcas, emptyMap())
        val jornadas = Jornadas(listOf(evento(7, 700, 720)), emptyList(), emptyMap(), emptyList(), null, ahora, horario = horario)
        val linea = jornadas.linea(martes)
        assertEquals(
            setOf(480 to EstadoElemento.HECHO, 620 to EstadoElemento.OMITIDO, 780 to EstadoElemento.PENDIENTE),
            linea.plan.filter { it.elemento.clave.tipo == TipoElemento.CLASE }.map { it.inicio to it.elemento.estado }.toSet(),
        )
        assertEquals(Hueco(840, 1440, pasado = false), linea.huecos.last()) // La que no hubo deja el rato libre.
        assertEquals(listOf("Evento 7"), linea.elementos.map { it.nombre })
        assertEquals(1, jornadas.elementos(martes).resumen().planeados)
        assertEquals(
            listOf("Cálculo · 204", "Cálculo", "Evento 7", "Cálculo"),
            jornadas.conClases(martes).map { it.nombre },
        )
    }
}
