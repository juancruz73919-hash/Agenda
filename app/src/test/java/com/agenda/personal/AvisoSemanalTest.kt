package com.agenda.personal

import android.content.Context
import com.agenda.personal.datos.AjustesAvisos
import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenAvisos
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.Aviso
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.TipoAviso
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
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
@Config(sdk = [35])
class AvisoSemanalTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base = BaseDatos(contexto)
    private val zona = ZoneId.of("America/Bogota")
    private val miercoles = LocalDate.of(2026, 6, 10)
    private val domingo = LocalDate.of(2026, 6, 14)
    private var ahora = miercoles.atStartOfDay(zona).toInstant()
    private var programado: Instant? = null
    private val mostrados = mutableListOf<Aviso>()
    private val pedidos = mutableListOf<LocalDate>()
    private var completadas = 12
    private val ajustes = AjustesAvisos(contexto)
    private val control = ControlAvisos(
        AlmacenEventos(base),
        AlmacenActividades(base),
        AlmacenFinanzas(base, contexto.getSharedPreferences("prueba", Context.MODE_PRIVATE)),
        AlmacenAvisos(base),
        ajustes,
        object : SistemaAvisos {
            override fun programar(cuando: Instant) { programado = cuando }
            override fun cancelar() { programado = null }
            override fun mostrar(aviso: Aviso) { mostrados += aviso }
        },
        contexto.resources,
        enMarcha = { null },
        reloj = { ahora },
        zona = { zona },
        resumenSemanal = {
            pedidos += it
            resumen(it)
        },
    )

    private fun resumen(desde: LocalDate) = ResumenSemanal(
        rango = Rango(desde, desde.plusDays(6)),
        generales = Generales(completadas * 1800L, completadas, completadas, 0, 0, 0, 0, CompletionRate(completadas, 15), 7),
        anteriores = null,
        mejorDia = null,
        categoria = CategoriaTiempo.ESTUDIO to 3600L,
        rachas = listOf(RachaDeSemana("Leer", 9)),
        nivel = 4,
        nivelesSubidos = 1,
        misionesCumplidas = 2,
        misiones = 3,
        logros = if (completadas == 0) emptyList() else listOf("Leer 8 días"),
        pasos = 0,
        proyectosTerminados = emptyList(),
    )

    private fun proximo() = programado?.let { LocalDateTime.ofInstant(it, zona) }
    private fun revisarA(momento: LocalDateTime) {
        ahora = momento.atZone(zona).toInstant()
        control.revisar()
    }

    @After
    fun cerrar() = base.close()

    @Test
    fun cadaDomingoALas9LlegaElDeLaSemanaQueTermino() {
        control.revisar()
        assertEquals(domingo.atTime(9, 0), proximo())
        assertTrue(pedidos.isEmpty()) // Programarlo no calcula nada.
        revisarA(domingo.atTime(9, 0))
        control.revisar()
        val aviso = mostrados.single()
        assertEquals(TipoAviso.SEMANA, aviso.tipo)
        assertEquals("Esto lograste la semana pasada", aviso.titulo)
        assertEquals(
            """
            6 h · 12 completadas · 80 % de cumplimiento
            Logros: Leer 8 días
            Subiste al nivel general 4
            Misiones cumplidas: 2 de 3
            Mejor racha: Leer, 9 días
            """.trimIndent(),
            aviso.texto,
        )
        assertEquals(listOf(domingo.minusDays(7)), pedidos)
        assertEquals(domingo.plusDays(7).atTime(9, 0), proximo())
    }

    @Test
    fun conElCelularApagadoElDomingoLlegaDespuesUnaSolaVez() {
        control.revisar()
        revisarA(domingo.plusDays(9).atTime(7, 0)) // Pasaron dos domingos: solo sirve el último.
        assertEquals(listOf(domingo.plusDays(7).atTime(9, 0)), mostrados.map { it.momento })
        assertEquals(listOf(domingo), pedidos)
        revisarA(domingo.plusDays(10).atTime(7, 0))
        assertEquals(1, mostrados.size)
    }

    @Test
    fun unaSemanaSinNadaNoSeAnuncia() {
        completadas = 0
        control.revisar()
        revisarA(domingo.atTime(9, 0))
        assertTrue(mostrados.isEmpty())
        assertEquals(domingo.plusDays(7).atTime(9, 0), proximo())
    }

    @Test
    fun seCambiaLaHoraYSePuedeApagar() {
        control.cambiar { ajustes.guardar(ajustes.actuales.copy(semanal = Alarma(20 * 60))) }
        assertEquals(domingo.atTime(20, 0), proximo())
        assertEquals(Alarma(20 * 60), AjustesAvisos(contexto).actuales.semanal)
        control.cambiar { ajustes.guardar(ajustes.actuales.copy(semanal = Alarma(20 * 60, activa = false))) }
        assertNull(proximo())
        revisarA(domingo.atTime(20, 0))
        assertTrue(mostrados.isEmpty())
    }
}
