package com.agenda.personal

import com.agenda.personal.datos.Ejercicio
import com.agenda.personal.datos.EjercicioHecho
import com.agenda.personal.datos.Entrenamiento
import com.agenda.personal.datos.Musculo
import com.agenda.personal.datos.Serie
import com.agenda.personal.datos.TipoEjercicio
import com.agenda.personal.datos.UnidadPeso
import com.agenda.personal.ui.serieDe
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntrenamientosTest {
    private val banca = Ejercicio(1, "Press de banca", Musculo.PECHO)
    private val plancha = Ejercicio(2, "Plancha", Musculo.ABDOMEN, TipoEjercicio.TIEMPO)
    private var serieId = 0L

    private fun kilos(kg: Int, veces: Int) = Serie(++serieId, kg * 1000, veces)

    private fun entreno(id: Long, dia: Int, vararg series: Serie, ejercicio: Long = 1, segundos: Long? = 3600) =
        Entrenamiento(
            id, "Pecho", 7, LocalDate.of(2026, 6, dia), ZoneOffset.UTC,
            LocalDate.of(2026, 6, dia).atStartOfDay().toInstant(ZoneOffset.UTC), segundos,
            ejercicios = listOf(EjercicioHecho(ejercicio, series.toList())),
        )

    private fun historial(vararg entrenos: Entrenamiento) = HistorialGym(entrenos.toList(), listOf(banca, plancha))

    @Test
    fun laPrimeraVezNoEsRecordYDespuesSoloLaMejorSerie() {
        val primero = entreno(1, 1, kilos(50, 10), kilos(60, 5))
        // 65 y 70 superan los 60, pero el récord es 70. 20 x 20 no lo es: son más repeticiones con mucho menos peso.
        val segundo = entreno(2, 3, kilos(20, 20), kilos(65, 3), kilos(70, 3))
        val historial = historial(segundo, primero)
        assertEquals(setOf(segundo.ejercicios[0].series[2].id), historial.records)
        assertEquals(mapOf(2L to 1), historial.recordsPorEntrenamiento)
        assertEquals(primero, historial.anterior(1, segundo)?.entrenamiento)
        assertNull(historial.anterior(1, primero))
    }

    @Test
    fun masRepeticionesConElMismoPesoTambienEsRecord() {
        val historial = historial(entreno(1, 1, kilos(60, 5)), entreno(2, 2, kilos(60, 8)), entreno(3, 3, kilos(60, 8)))
        assertEquals(setOf(2L), historial.recordsPorEntrenamiento.keys)
        assertEquals(76_000, historial.marcas(1)?.maxima)
    }

    @Test
    fun elTiempoSeMidePorLaSerieMasLarga() {
        val historial = historial(
            entreno(1, 1, Serie(1, 0, 60), ejercicio = 2),
            entreno(2, 2, Serie(2, 0, 90), ejercicio = 2),
        )
        assertEquals(setOf(2L), historial.records)
    }

    @Test
    fun sumaExperienciaSoloAlTerminarYConActividad() {
        val uno = entreno(1, 1, kilos(50, 10), kilos(50, 10))
        val dos = entreno(2, 2, kilos(60, 10))
        val enCurso = entreno(3, 3, kilos(70, 10), segundos = null)
        val dias = historial(uno, dos, enCurso).experiencia().getValue(7)
        assertEquals(mapOf(uno.dia to 2L * XP_SERIE, dos.dia to (XP_SERIE + XP_RECORD).toLong()), dias)
        assertTrue(historial(uno.copy(actividadId = null)).experiencia().isEmpty())
    }

    @Test
    fun lasLibrasSeGuardanSinPerderLoEscrito() {
        for (centesimas in 25L..60_000L step 25) {
            assertEquals(centesimas, UnidadPeso.LB.centesimas(UnidadPeso.LB.enGramos(centesimas)))
        }
        val enLibras = banca.copy(unidad = UnidadPeso.LB)
        assertEquals("45,5 lb × 8", serieDe(enLibras, "45.5", "8")?.enTexto(enLibras))
        assertEquals("1:30", Serie(0, 0, 90).enTexto(plancha))
    }

    @Test
    fun rechazaSeriesSinSentido() {
        assertNull(serieDe(banca, "", "8"))
        assertNull(serieDe(banca, "60", ""))
        assertNull(serieDe(banca, "60", "0"))
        assertNull(serieDe(banca, "99999", "1"))
        assertEquals(Serie(0, 0, 45), serieDe(plancha, "", "45"))
    }
}
