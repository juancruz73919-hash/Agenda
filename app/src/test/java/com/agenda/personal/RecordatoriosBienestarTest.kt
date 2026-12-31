package com.agenda.personal

import android.content.Context
import com.agenda.personal.datos.Adjuntos
import com.agenda.personal.datos.Agua
import com.agenda.personal.datos.AjustesAvisos
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenAvisos
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.Aviso
import com.agenda.personal.datos.BaseBienestar
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Comida
import com.agenda.personal.datos.Recordatorio
import com.agenda.personal.datos.TipoComida
import com.agenda.personal.datos.TipoRecordatorio
import java.time.DayOfWeek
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
class RecordatoriosBienestarTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base = BaseDatos(contexto)
    private val deBienestar = BaseBienestar(contexto)
    private val almacen = AlmacenBienestar(deBienestar, Adjuntos(contexto, "comidas"))
    private val zona = ZoneId.of("America/Bogota")
    private val lunes = LocalDate.of(2026, 6, 1)
    private var ahora = lunes.atStartOfDay(zona).toInstant()
    private var programado: Instant? = null
    private var hizoEjercicio = false
    private val mostrados = mutableListOf<Aviso>()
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
        bienestar = RecordatoriosBienestar(almacen) { hizoEjercicio },
    )

    private fun poner(recordatorio: Recordatorio) = control.cambiar { almacen.guardar(recordatorio) }
    private fun proximo() = programado?.let { LocalDateTime.ofInstant(it, zona) }
    private fun revisarA(momento: LocalDateTime) {
        ahora = momento.atZone(zona).toInstant()
        control.revisar()
    }

    @After
    fun cerrar() {
        base.close()
        deBienestar.close()
    }

    @Test
    fun elAguaAvisaHastaLlegarAlObjetivo() {
        poner(Recordatorio(TipoRecordatorio.AGUA, true, desde = 480, hasta = 720, cada = 120))
        assertEquals(lunes.atTime(8, 0), proximo())
        revisarA(lunes.atTime(8, 0))
        assertEquals("Hora de tomar agua", mostrados.single().titulo)
        assertEquals(lunes.atTime(10, 0), proximo())
        almacen.guardar(Agua(0, lunes, 540, 2000))
        revisarA(lunes.atTime(10, 0))
        assertEquals(1, mostrados.size)
        revisarA(lunes.atTime(12, 0))
        assertEquals(lunes.plusDays(1).atTime(8, 0), proximo())
        revisarA(lunes.plusDays(1).atTime(8, 0))
        assertEquals(2, mostrados.size)
    }

    @Test
    fun conElCelularApagadoLlegaUnSoloAvisoDeAgua() {
        poner(Recordatorio(TipoRecordatorio.AGUA, true, desde = 480, hasta = 1200, cada = 60))
        revisarA(lunes.atTime(15, 30))
        assertEquals(listOf(lunes.atTime(15, 0)), mostrados.map { it.momento })
        revisarA(lunes.plusDays(3).atTime(7, 0)) // Lo de días pasados ya no sirve.
        assertEquals(1, mostrados.size)
    }

    @Test
    fun loYaRegistradoNoSeRecuerda() {
        poner(Recordatorio(TipoRecordatorio.ALMUERZO, true, desde = 780))
        poner(Recordatorio(TipoRecordatorio.EJERCICIO, true, desde = 1020))
        almacen.guardar(Comida(0, lunes, 720, TipoComida.MERIENDA, "Fruta"))
        revisarA(lunes.atTime(13, 0))
        assertEquals("¿Ya almorzaste?", mostrados.single().titulo)
        hizoEjercicio = true
        revisarA(lunes.atTime(17, 0))
        assertEquals(1, mostrados.size)
        almacen.guardar(Comida(0, lunes.plusDays(1), 720, TipoComida.ALMUERZO, "Sopa"))
        revisarA(lunes.plusDays(1).atTime(13, 0))
        assertEquals(1, mostrados.size)
    }

    @Test
    fun soloSuenaEnSusDiasYSePuedeApagar() {
        val sueno = Recordatorio(TipoRecordatorio.SUENO, true, desde = 480, dias = setOf(DayOfWeek.SUNDAY))
        poner(sueno)
        assertEquals(LocalDate.of(2026, 6, 7).atTime(8, 0), proximo())
        poner(sueno.copy(activo = false))
        assertNull(proximo())
        poner(sueno)
        control.cambiar { ajustes.guardar(ajustes.actuales.copy(activas = false)) }
        assertNull(proximo())
        assertTrue(mostrados.isEmpty())
    }
}
