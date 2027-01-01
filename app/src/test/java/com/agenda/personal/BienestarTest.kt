package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.Agua
import com.agenda.personal.datos.AjustesBienestar
import com.agenda.personal.datos.Animo
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.ESCALA_INICIAL
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.Medicion
import com.agenda.personal.datos.Medida
import com.agenda.personal.datos.Recordatorio
import com.agenda.personal.datos.RegistroTiempo
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.Sueno
import com.agenda.personal.datos.TipoRecordatorio
import com.agenda.personal.datos.UnidadAgua
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BienestarTest {
    private val zona = ZoneId.of("America/Bogota")
    private val lunes = LocalDate.of(2026, 6, 1)
    private val martes = lunes.plusDays(1)

    private fun sueno(despertar: LocalDate, acostarse: Int, levantarse: Int, calidad: Int? = null, id: Long = 0): Sueno {
        val (inicio, fin) = suenoDe(despertar, acostarse, levantarse, zona)!!
        return Sueno(id, zona, inicio, fin, calidad)
    }

    @Test
    fun acostarseAntesDeMedianocheEsDelDiaAnterior() {
        val noche = sueno(martes, 1380, 420)
        assertEquals(8 * 3600L, noche.actualDurationSeconds)
        assertEquals(lunes, noche.dia)
        assertEquals(martes, noche.despertar)
        val tarde = sueno(martes, 60, 420) // Se acostó a la 1am: el mismo día.
        assertEquals(6 * 3600L, tarde.actualDurationSeconds)
        assertEquals(martes, tarde.dia)
        assertNull(suenoDe(martes, 420, 420, zona))
    }

    @Test
    fun laNocheDelCambioDeHoraDuraLoQueDuroDeVerdad() {
        // En Nueva York, el 8 de marzo de 2026 las 2am pasaron a ser las 3am.
        val (inicio, fin) = suenoDe(LocalDate.of(2026, 3, 8), 1380, 420, ZoneId.of("America/New_York"))!!
        assertEquals(7L, Duration.between(inicio, fin).toHours())
    }

    @Test
    fun losPromediosNoCuentanLosDiasSinRegistro() {
        val suenos = listOf(sueno(lunes, 1380, 420, 4), sueno(lunes, 840, 900), sueno(martes.plusDays(5), 0, 420, 5))
        assertEquals(ResumenSueno(2, 8 * 3600L, 4.5), suenos.resumen()) // La siesta suma a la noche del lunes.
        assertEquals(ResumenSueno(0, 0, null), emptyList<Sueno>().resumen())
        val agua = listOf(Agua(0, lunes, 480, 1500), Agua(0, lunes, 900, 500), Agua(0, martes, 480, 1000))
        assertEquals(ResumenAgua(2, 1500, 1), agua.resumen(2000))
        assertNull(emptyList<Animo>().promedio())
    }

    @Test
    fun elAguaSeVeEnLaUnidadElegida() {
        val vasos = AjustesBienestar()
        assertEquals("1 vaso", vasos.enTexto(250))
        assertEquals("1,5 vasos", vasos.enTexto(375))
        assertEquals("0 vasos", vasos.enTexto(0))
        assertEquals(375, vasos.aMl(150))
        assertEquals("750 ml", vasos.copy(unidad = UnidadAgua.ML).enTexto(750))
        val onzas = vasos.copy(unidad = UnidadAgua.ONZAS)
        assertEquals("8,5 oz", onzas.enTexto(250))
        assertEquals(237, onzas.aMl(800))
    }

    @Test
    fun cambiarLaEscalaConservaElAnimo() {
        ESCALA_INICIAL.indices.forEach { assertEquals(it, ESCALA_INICIAL.nivelDe(ESCALA_INICIAL.valorDe(it))) }
        val tres = listOf("Mal", "Neutral", "Bien")
        assertEquals(2, tres.nivelDe(ESCALA_INICIAL.valorDe(4)))
        assertEquals(1, tres.nivelDe(ESCALA_INICIAL.valorDe(2)))
        assertEquals(0, tres.nivelDe(ESCALA_INICIAL.valorDe(0)))
        val siete = List(7) { "$it" }
        siete.indices.forEach { assertEquals(it, siete.nivelDe(siete.valorDe(it))) }
    }

    @Test
    fun laHistoriaDeUnaMedidaTieneUnValorPorDia() {
        val mediciones = listOf(
            Medicion(1, lunes, mapOf(Medida.PESO to 7050)),
            Medicion(2, martes, mapOf(Medida.CINTURA to 8000)),
            Medicion(3, martes, mapOf(Medida.PESO to 7000)),
            Medicion(4, martes, mapOf(Medida.PESO to 6990)),
        )
        assertEquals(listOf(lunes to 7050L, martes to 6990L), mediciones.historiaDe(Medida.PESO))
        assertEquals("70,5", enDecimal(7050))
        assertEquals("80", enDecimal(8000))
    }

    @Test
    fun lasMarcasDelPesoCubrenLosDatosSinEmpezarEnCero() {
        for ((minimo, maximo) in listOf(6990L to 7050L, 7000L to 7000L, 50L to 99_999L)) {
            val marcas = marcasEntre(minimo, maximo)
            assertTrue(marcas.first() <= minimo && marcas.last() >= maximo && marcas.size in 2..7)
        }
        assertTrue(marcasEntre(6990, 7050).first() > 6000)
    }

    @Test
    fun elRecordatorioDelAguaSuenaVariasVecesEnSusDias() {
        val agua = Recordatorio(TipoRecordatorio.AGUA, true, desde = 480, hasta = 750, cada = 120)
        assertEquals(listOf(480, 600, 720), agua.minutos(lunes))
        assertEquals(emptyList<Int>(), agua.copy(dias = setOf(DayOfWeek.TUESDAY)).minutos(lunes))
        assertEquals(listOf(480), agua.copy(hasta = 300).minutos(lunes))
        assertEquals(listOf(480), agua.copy(tipo = TipoRecordatorio.SUENO).minutos(lunes))
    }

    private fun registro(id: Long, dia: LocalDate, categoria: CategoriaTiempo): RegistroTiempo {
        val inicio = dia.atTime(8, 0).atZone(zona).toInstant()
        return RegistroTiempo(id, null, "R$id", categoria, dia = dia, zona = zona, startTime = inicio, endTime = inicio.plusSeconds(1800))
    }

    private fun jornadas(suenos: List<Sueno> = emptyList()) = Jornadas(
        eventos = emptyList(),
        actividades = listOf(
            Actividad(
                1, "Correr", ColorEvento.VERDE, null, lunes, listOf(Regla(lunes, DayOfWeek.entries.toSet(), 600, 0)),
                categoria = CategoriaTiempo.EJERCICIO,
            ),
        ),
        registrosDeActividades = mapOf(1L to listOf(ActivityLog(lunes, Marca.HECHO))),
        registros = listOf(registro(1, martes, CategoriaTiempo.EJERCICIO), registro(2, martes, CategoriaTiempo.ESTUDIO)),
        enMarcha = null,
        ahora = martes.atTime(12, 0),
        suenos = suenos,
    )

    @Test
    fun elEjercicioSaleDeLaAgendaSinDuplicarse() {
        val estadisticas = Estadisticas(jornadas(), lunes, martes)
        // El martes "Correr" sigue pendiente: no cuenta.
        assertEquals(
            ResumenEjercicio(2, 2, 1800),
            estadisticas.elementos(Rango(lunes, martes)).deEjercicio().resumenDeEjercicio(),
        )
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 0, 2), estadisticas.semanasDeEjercicio().map { it.second })
    }

    @Test
    fun lasEstadisticasGeneralesSoloMuestranLoElegido() {
        val rango = Rango(lunes, martes)
        val todas = Estadisticas(jornadas(), lunes, martes)
        assertEquals(3600L, todas.generales(rango).segundos)
        val conSueno = todas.mostrando(listOf(sueno(martes, 1380, 420, id = 1)), ejercicio = true)
        val generales = conSueno.generales(rango)
        assertEquals(9 * 3600L, generales.segundos)
        assertEquals(todas.generales(rango).completadas, generales.completadas) // Dormir no es una tarea.
        assertEquals(todas.generales(rango).sesiones, generales.sesiones)
        assertEquals(CategoriaTiempo.DESCANSO, conSueno.elementos(rango).porCategoria().first().first)
        assertEquals(1800L, todas.mostrando(emptyList(), ejercicio = false).generales(rango).segundos)
    }

    @Test
    fun elSuenoOcupaLaLineaDeTiempoPeroNoElPlan() {
        val dias = jornadas(listOf(sueno(martes, 1380, 420, id = 7)))
        assertEquals(listOf(1380 to 1440), dias.linea(lunes).real.map { it.inicio to it.fin })
        val delMartes = dias.linea(martes)
        assertTrue(delMartes.real.any { it.elemento.clave == Clave(TipoElemento.SUENO, 7) && it.inicio == 0 && it.fin == 420 })
        assertEquals(420, delMartes.huecos.first().inicio)
        assertTrue(delMartes.elementos.none { it.clave.tipo == TipoElemento.SUENO })
    }

    @Test
    fun unDiaSeComparaConElAnterior() {
        val rango = Periodo.DIA.rango(martes, martes)
        assertEquals(Rango(martes, martes), rango)
        assertEquals(Rango(lunes, lunes), Periodo.DIA.anterior(rango))
    }

    @Test
    fun losPasosLlevanPuntoDeMiles() {
        assertEquals(listOf("0", "999", "8.432", "1.000.000"), listOf(0L, 999, 8432, 1_000_000).map(::enMiles))
    }

    @Test
    fun laMasaCorporalNecesitaPesoYAltura() {
        assertEquals(2422L, masaCorporal(7000, 17000)) // 70 kg y 170 cm.
        assertEquals(null, masaCorporal(7000, null))
        assertEquals(null, masaCorporal(null, 17000))
    }
}
