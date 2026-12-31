package com.agenda.personal

import com.agenda.personal.datos.AjustesAvisos
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenAvisos
import com.agenda.personal.datos.AlmacenCuentas
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.AlmacenUniversidad
import com.agenda.personal.datos.Aviso
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Cuenta
import com.agenda.personal.datos.Evaluacion
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Materia
import com.agenda.personal.datos.TipoCuenta
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Lo que se guarda de las cuentas regresivas y sus avisos. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class AlmacenCuentasTest {
    private class SistemaFalso : SistemaAvisos {
        var programado: Instant? = null
        val mostrados = mutableListOf<Aviso>()
        override fun programar(cuando: Instant) { programado = cuando }
        override fun cancelar() { programado = null }
        override fun mostrar(aviso: Aviso) { mostrados += aviso }
    }

    private val contexto = RuntimeEnvironment.getApplication()
    private val base = BaseDatos(contexto)
    private val eventos = AlmacenEventos(base)
    private val cuentas = AlmacenCuentas(base, eventos)
    private val hoy = LocalDate.of(2026, 6, 1)
    private val zona = ZoneId.of("America/Bogota")
    private val sistema = SistemaFalso()
    private var ahora = hoy.atStartOfDay()
    private val control = ControlAvisos(
        eventos, AlmacenActividades(base), AlmacenFinanzas(base, contexto.getSharedPreferences("prueba", 0)),
        AlmacenAvisos(base), AjustesAvisos(contexto), sistema, contexto.resources, { null },
        reloj = { ahora.atZone(zona).toInstant() }, zona = { zona }, cuentas = cuentas,
    )

    private fun viaje(dia: LocalDate = hoy.plusDays(20)) = Cuenta(titulo = "Viaje", fecha = dia, desde = hoy)
    private fun programado() = sistema.programado?.let { LocalDateTime.ofInstant(it, zona) }

    @After
    fun cerrar() = base.close()

    @Test
    fun guardaCambiaYBorra() {
        cuentas.guardar(viaje().copy(minuto = 420, color = ColorEvento.ROJO, tipo = TipoCuenta.VIAJE, anual = true))
        val guardada = cuentas.todas().single()
        assertEquals(
            viaje().copy(id = guardada.id, minuto = 420, color = ColorEvento.ROJO, tipo = TipoCuenta.VIAJE, anual = true),
            guardada,
        )
        val cambiada = guardada.copy(titulo = "Playa", minuto = null, diasDeAviso = setOf(30, 3), avisar = false)
        cuentas.guardar(cambiada)
        assertEquals(cambiada, cuentas.todas().single())
        cuentas.borrar(guardada.id)
        assertTrue(cuentas.todas().isEmpty())
    }

    @Test
    fun soloHayUnaDestacada() {
        cuentas.guardar(viaje().copy(titulo = "Uno", destacada = true))
        cuentas.guardar(viaje().copy(titulo = "Dos", destacada = true))
        assertEquals("Dos", cuentas.todas().single { it.destacada }.titulo)
    }

    @Test
    fun laDeUnEventoLoSigueYSeVaConEl() {
        val evento = Evento(titulo = "Concierto", fecha = hoy.plusDays(9), inicio = 1200, fin = 1260, color = ColorEvento.VERDE)
        val id = eventos.guardar(evento)
        eventos.contarDias(id, true, hoy)
        cuentas.guardar(cuentas.todas().single().copy(diasDeAviso = setOf(3)))
        eventos.contarDias(id, true, hoy) // Volver a guardar el evento no reinicia sus avisos.
        val cuenta = cuentas.todas().single()
        assertEquals(setOf(3), cuenta.diasDeAviso)
        assertEquals(listOf("Concierto", evento.fecha, 1200, ColorEvento.VERDE), listOf(cuenta.titulo, cuenta.fecha, cuenta.minuto, cuenta.color))
        assertTrue(eventos.conId(id)!!.cuentaRegresiva)

        eventos.guardar(eventos.conId(id)!!.copy(titulo = "Festival", fecha = hoy.plusDays(12), todoElDia = true))
        assertEquals("Festival", cuentas.todas().single().titulo)
        assertEquals(hoy.plusDays(12), cuentas.todas().single().fecha)
        assertNull(cuentas.todas().single().minuto)

        cuentas.borrar(cuenta.id)
        assertFalse(eventos.conId(id)!!.cuentaRegresiva)
        eventos.contarDias(id, true, hoy)
        eventos.borrar(id)
        assertTrue(cuentas.todas().isEmpty())
    }

    @Test
    fun unParcialEsUnExamenYCambiarSuNotaNoLoQuita() {
        val universidad = AlmacenUniversidad(base, eventos)
        universidad.guardarMateria(Materia(nombre = "Cálculo", creditos = 4, periodo = 20261))
        val fecha = Evento(fecha = hoy.plusDays(5), inicio = 480, fin = 600)
        universidad.guardarEvaluacion(Evaluacion(0, universidad.materias().single().id, "Parcial", evento = fecha))
        eventos.contarDias(universidad.evaluaciones().single().evento!!.id, true, hoy)
        // El formulario puede traer el evento sin saber que tiene cuenta.
        universidad.guardarEvaluacion(universidad.evaluaciones().single().copy(nota = 400, evento = fecha))
        assertEquals("Parcial · Cálculo", cuentas.todas().single().titulo)
        assertEquals(TipoCuenta.EXAMEN, cuentas.todas().single().tipo)
    }

    @Test
    fun avisaCadaDiaElegido() {
        control.cambiar { cuentas.guardar(viaje()) }
        val textos = mutableListOf<String>()
        while (sistema.programado != null && programado()!! < hoy.plusDays(21).atStartOfDay()) {
            ahora = programado()!!
            sistema.programado = null
            control.revisar()
            sistema.mostrados.filter { it.titulo == "Viaje" }.forEach { textos += "${ahora.toLocalDate()} ${it.texto}" }
            sistema.mostrados.clear()
        }
        assertEquals(
            listOf("2026-06-14 Faltan 7 días · Dom 21 Jun 2026", "2026-06-20 Es mañana", "2026-06-21 ¡Es hoy!"),
            textos,
        )
    }

    @Test
    fun conElCelularApagadoSoloDiceLoQueFaltaHoy() {
        control.cambiar { cuentas.guardar(viaje()) }
        ahora = hoy.plusDays(19).atTime(15, 0) // Se pasaron el de 7 días y el de la víspera.
        control.revisar()
        assertEquals(listOf("Es mañana"), sistema.mostrados.map { it.texto })
        control.revisar()
        assertEquals(1, sistema.mostrados.size)
        ahora = hoy.plusDays(21).atTime(8, 0)
        control.revisar()
        assertEquals(1, sistema.mostrados.size) // Ya pasó: avisar no sirve.
    }

    @Test
    fun unCumpleanosVuelveAAvisarElAnoSiguiente() {
        control.cambiar { cuentas.guardar(viaje(hoy).copy(anual = true, diasDeAviso = setOf(0))) }
        assertEquals(hoy.atTime(9, 0), programado())
        ahora = hoy.atTime(9, 0)
        control.revisar()
        assertEquals(hoy.plusYears(1).atTime(9, 0), programado())
    }

    @Test
    fun alActualizarSeConservaTodo() {
        eventos.guardar(Evento(titulo = "Yoga", fecha = hoy, inicio = 0, fin = 60))
        base.writableDatabase.volverALaVersion(10)
        base.close()
        val nueva = BaseDatos(contexto) // Sin use: en Android 8 la base no es AutoCloseable.
        val abiertos = AlmacenEventos(nueva)
        val nuevas = AlmacenCuentas(nueva, abiertos)
        assertEquals("Yoga", abiertos.entre(hoy, hoy).single().titulo)
        nuevas.guardar(viaje())
        assertEquals("Viaje", nuevas.todas().single().titulo)
        nueva.close()
    }
}
