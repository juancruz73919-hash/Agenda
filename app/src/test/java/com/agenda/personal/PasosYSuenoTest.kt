package com.agenda.personal

import com.agenda.personal.datos.Adjuntos
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.BaseBienestar
import com.agenda.personal.datos.OrigenPasos
import com.agenda.personal.datos.Sueno
import com.agenda.personal.datos.TipoRegistro
import com.agenda.personal.datos.TramoDePasos
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class PasosYSuenoTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base = BaseBienestar(contexto)
    private val almacen = AlmacenBienestar(base, Adjuntos(contexto, "comidas"))
    private val zona = ZoneId.of("America/Bogota")
    private val hoy = LocalDate.now(zona)
    private val ayer = hoy.minusDays(1)
    private val ahora = hoy.atTime(20, 0).atZone(zona).toInstant()
    private val contador = ContadorDePrueba()
    private val salud = SaludDePrueba()
    private val programadas = ArrayList<Boolean>()
    private val automaticos =
        PasosYSueno(almacen, contador, salud, CoroutineScope(Dispatchers.Unconfined)) { programadas += it }

    private fun a(dia: LocalDate, hora: Int): Instant = dia.atTime(hora, 0).atZone(zona).toInstant()
    private fun sincronizar() = runBlocking { automaticos.sincronizar(ahora, zona) }
    private fun encender(celular: Boolean = false, healthConnect: Boolean = false) =
        almacen.guardar(almacen.ajustes().copy(contarPasos = celular, healthConnect = healthConnect))

    private fun noche(despertar: LocalDate, acostarse: Int, levantarse: Int, externo: String? = null) =
        suenoDe(despertar, acostarse, levantarse, zona)!!.let { (inicio, fin) ->
            Sueno(zona = zona, startTime = inicio, endTime = fin, externo = externo)
        }

    @After
    fun cerrar() = base.close()

    @Test
    fun apagadoNoLeeNada() {
        contador.horas[a(hoy, 8)] = 500
        salud.pasos[hoy] = 900
        sincronizar()
        assertTrue(almacen.pasos(ayer, hoy).isEmpty())
        assertEquals(0, contador.veces)
        assertTrue(programadas.isEmpty())
    }

    @Test
    fun leerOtraVezNoSumaDosVeces() {
        encender(celular = true)
        contador.empezo = a(ayer, 21)
        contador.horas[a(ayer, 23)] = 300
        contador.horas[a(hoy, 8)] = 500
        sincronizar()
        sincronizar()
        assertEquals(mapOf(ayer to 300, hoy to 500), almacen.pasos(ayer, hoy))
        contador.horas[a(hoy, 8)] = 800
        contador.horas[a(hoy, 9)] = 1000
        sincronizar()
        assertEquals(1800, almacen.pasos(hoy, hoy)[hoy])
        assertEquals(0, contador.veces) // Contando bien no se reinicia: se perdería lo que falte por leer.
        assertEquals(a(hoy.minusDays(9), 0), contador.desde)
    }

    @Test
    fun loQueElSistemaYaOlvidoNoSePierde() {
        encender(celular = true)
        contador.empezo = a(ayer, 21)
        contador.horas[a(hoy, 8)] = 500
        sincronizar()
        // Se reinició la cuenta a mitad de hora: solo llega una parte.
        contador.horas.clear()
        contador.horas[a(hoy, 8)] = 40
        contador.horas[a(hoy, 9)] = 60
        sincronizar()
        assertEquals(560, almacen.pasos(hoy, hoy)[hoy])
    }

    @Test
    fun alRestaurarEnOtroCelularEmpiezaAContar() {
        encender(celular = true)
        sincronizar()
        assertTrue(contador.contando)
        assertFalse(automaticos.falloElCelular)
    }

    @Test
    fun siPasaUnDiaSinPasosVuelveAEmpezar() {
        encender(celular = true)
        contador.empezo = a(ayer, 21) // Aún no hace un día: se espera.
        sincronizar()
        assertEquals(0, contador.veces)
        contador.empezo = a(ayer, 19)
        sincronizar()
        assertEquals(1, contador.veces)
    }

    @Test
    fun cambiarDeZonaNoRepitePasos() {
        encender(celular = true)
        contador.empezo = a(ayer, 21)
        contador.horas[a(hoy, 8)] = 500
        sincronizar()
        runBlocking { automaticos.sincronizar(ahora, ZoneId.of("America/Mexico_City")) }
        assertEquals(500, almacen.pasos(hoy.minusDays(2), hoy.plusDays(1)).values.sum())
    }

    @Test
    fun sinPermisoNoLeeYLoGuardadoSigue() {
        encender(celular = true)
        contador.empezo = a(ayer, 21)
        contador.horas[a(hoy, 8)] = 500
        sincronizar()
        contador.permiso = false
        contador.horas[a(hoy, 9)] = 500
        sincronizar()
        assertEquals(500, almacen.pasos(hoy, hoy)[hoy])
    }

    @Test
    fun conDosOrigenesValeElMayor() {
        encender(celular = true, healthConnect = true)
        contador.empezo = a(ayer, 21)
        contador.horas[a(hoy, 8)] = 3000
        contador.horas[a(hoy, 9)] = 2000
        contador.horas[a(ayer, 9)] = 700
        salud.pasos[hoy] = 6000
        salud.pasos[ayer] = 400
        sincronizar()
        assertEquals(mapOf(ayer to 700, hoy to 6000), almacen.pasos(ayer, hoy))
        salud.pasos[hoy] = 5500 // Un reloj puede corregir hacia abajo.
        sincronizar()
        assertEquals(5500, almacen.pasos(hoy, hoy)[hoy])
        assertEquals(2, almacen.cuantos(TipoRegistro.PASOS)) // Días, no lecturas.
        assertEquals(ResumenPasos(2, 3100, 1), almacen.pasos(ayer, hoy).resumenDePasos(5500))
    }

    @Test
    fun respetaLosPermisosDeHealthConnect() {
        encender(healthConnect = true)
        salud.dados = setOf(PERMISO_SUENO)
        salud.pasos[hoy] = 6000
        salud.suenos = listOf(noche(hoy, 1380, 420, "a"))
        sincronizar()
        assertTrue(almacen.pasos(hoy, hoy).isEmpty())
        assertEquals("a", almacen.suenos(hoy, hoy).single().externo)
        salud.falla = true
        sincronizar()
        assertTrue(automaticos.falloHealthConnect)
        salud.falla = false
        sincronizar()
        assertFalse(automaticos.falloHealthConnect)
    }

    @Test
    fun elSuenoEscritoAManoManda() {
        encender(healthConnect = true)
        almacen.guardar(noche(hoy, 1400, 400))
        salud.suenos = listOf(noche(hoy, 1380, 420, "hoy"), noche(ayer, 1380, 420, "ayer"))
        sincronizar()
        assertNull(almacen.suenos(hoy, hoy).single().externo)
        assertEquals("ayer", almacen.suenos(ayer, ayer).single().externo)
    }

    @Test
    fun actualizaLaNocheSinPerderLaCalidad() {
        encender(healthConnect = true)
        salud.suenos = listOf(noche(hoy, 1380, 300, "a"))
        sincronizar()
        almacen.guardar(almacen.suenos(hoy, hoy).single().copy(calidad = 4, notas = "Bien"))
        salud.suenos = listOf(noche(hoy, 1380, 420, "a"))
        sincronizar()
        assertEquals(8 * 3600L, almacen.suenos(hoy, hoy).single().actualDurationSeconds)
        // La app del reloj la borra y la crea de nuevo.
        salud.suenos = listOf(noche(hoy, 1390, 430, "b"))
        sincronizar()
        val final = almacen.suenos(hoy, hoy).single()
        assertEquals(listOf("b", 4, "Bien"), listOf(final.externo, final.calidad, final.notas))
    }

    @Test
    fun loBorradoOCorregidoNoVuelve() {
        encender(healthConnect = true)
        salud.suenos = listOf(noche(hoy, 1380, 420, "hoy"), noche(ayer, 1380, 420, "ayer"))
        sincronizar()
        almacen.borrarSueno(almacen.suenos(ayer, ayer).single().id)
        val mia = almacen.suenos(hoy, hoy).single()
        almacen.guardar(mia.copy(endTime = mia.endTime.minusSeconds(3600)))
        sincronizar()
        assertTrue(almacen.suenos(ayer, ayer).isEmpty())
        val corregida = almacen.suenos(hoy, hoy).single()
        assertNull(corregida.externo)
        assertEquals(7 * 3600L, corregida.actualDurationSeconds)
    }

    @Test
    fun borrarTodoNoLoTraeDeVuelta() {
        encender(celular = true, healthConnect = true)
        contador.empezo = a(ayer, 21)
        contador.horas[a(hoy, 8)] = 500
        salud.suenos = listOf(noche(ayer, 1380, 420, "a"))
        sincronizar()
        almacen.borrarTodo(setOf(TipoRegistro.PASOS, TipoRegistro.SUENO))
        sincronizar()
        assertEquals(0, almacen.cuantos(TipoRegistro.PASOS))
        assertEquals(0, almacen.cuantos(TipoRegistro.SUENO))
        val manana = LocalDate.now().plusDays(1)
        almacen.guardarPasos(OrigenPasos.CELULAR, listOf(TramoDePasos(a(manana, 8).epochSecond / 3600, manana, 70)))
        assertEquals(70, almacen.pasos(manana, manana)[manana])
    }

    @Test
    fun encenderYApagarElCelular() {
        runBlocking {
            automaticos.encenderCelular()
            assertTrue(contador.contando)
            assertTrue(almacen.ajustes().contarPasos)
            automaticos.apagarCelular()
        }
        assertFalse(contador.contando)
        assertFalse(almacen.ajustes().contarPasos)
        assertEquals(listOf(true, false), listOf(programadas.first(), programadas.last()))
    }

    /** La base como la dejaba la versión 0.35.0. */
    @Test
    fun actualizarConservaLoRegistrado() {
        almacen.guardar(noche(hoy, 1380, 420).copy(calidad = 5, notas = "Antes"))
        base.writableDatabase.volverABienestar1()
        base.close()
        val nueva = BaseBienestar(contexto)
        val despues = AlmacenBienestar(nueva, Adjuntos(contexto, "comidas"))
        assertEquals("Antes", despues.suenos(hoy, hoy).single().notas)
        despues.guardarPasos(OrigenPasos.HEALTH_CONNECT, listOf(TramoDePasos(hoy.toEpochDay(), hoy, 10)))
        assertEquals(10, despues.pasos(hoy, hoy)[hoy])
        nueva.close()
    }
}
