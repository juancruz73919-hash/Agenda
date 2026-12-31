package com.agenda.personal

import com.agenda.personal.datos.PALABRAS_INICIALES
import com.agenda.personal.datos.Tarjeta
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdiomasTest {
    private val todas = PALABRAS_INICIALES.mapIndexed { i, (palabra, significado) ->
        Tarjeta(i + 1L, palabra, significado)
    }

    private fun tarjeta(palabra: String) = todas.first { it.palabra == palabra }
    private fun significa(palabra: String, respuesta: String) = tarjeta(palabra).acierta(respuesta, false, todas)
    private fun seDice(palabra: String, respuesta: String) = tarjeta(palabra).acierta(respuesta, true, todas)

    @Test
    fun sonCienPalabrasDistintasYTodasSePuedenResponder() {
        assertEquals(100, todas.distinctBy { it.palabra.lowercase() }.size)
        todas.forEach { tarjeta ->
            assertTrue(tarjeta.palabra, esRespuesta(tarjeta.palabra) && esRespuesta(tarjeta.significado))
            assertTrue(tarjeta.palabra, seDice(tarjeta.palabra, tarjeta.palabra))
            assertTrue(tarjeta.palabra, significa(tarjeta.palabra, tarjeta.significado))
            tarjeta.significado.replace(Regex("\\([^)]*\\)"), "").split(",").forEach {
                assertTrue("${tarjeta.palabra}: $it", significa(tarjeta.palabra, it))
            }
        }
    }

    @Test
    fun valeCualquierSignificadoSinImportarTildesNiSignos() {
        assertTrue(significa("time", "Hora"))
        assertTrue(significa("time", " el tiempo. "))
        assertTrue(significa("time", "vez, hora"))
        assertFalse(significa("time", "hora, casa"))
        assertTrue(significa("what", "¿que?"))
        assertTrue(significa("his", "su"))
        assertTrue(significa("his", "su de él"))
        assertTrue(significa("will", "futuro"))
        assertTrue(significa("the", "la"))
        assertFalse(significa("time", ""))
        assertFalse(significa("time", " , "))
        assertFalse(significa("time", "tiemp"))
    }

    @Test
    fun alRevesValeOtraPalabraConElMismoSignificado() {
        assertTrue(seDice("have", "to have"))
        assertTrue(seDice("to", "to"))
        assertTrue(seDice("a", "an")) // Las dos son "un, una".
        assertTrue(seDice("do", "make"))
        assertFalse(seDice("his", "her")) // La aclaración dice de quién es.
        assertFalse(seDice("the", "her"))
        assertTrue(Tarjeta(200, "don't", "no (con verbos)").acierta("dont", true, todas))
    }

    @Test
    fun laRondaEmpiezaPorLasQueMasSeFallan() {
        val aprendidas = List(8) { Tarjeta(it + 1L, "a$it", "x", aciertos = 5) }
        val nuevas = List(8) { Tarjeta(it + 11L, "n$it", "x") }
        val falladas = List(4) { Tarjeta(it + 21L, "f$it", "x", fallos = 2) }
        val ronda = (aprendidas + nuevas + falladas).paraPracticar(Random(1))
        assertEquals(TARJETAS_POR_RONDA, ronda.distinct().size)
        assertTrue(ronda.containsAll(falladas))
        assertTrue(ronda.none { it.aprendida })
        assertEquals(aprendidas.toSet(), aprendidas.paraPracticar().toSet()) // Con menos, salen todas.
    }

    @Test
    fun laRondaRecuerdaLoFallado() {
        val fin = Ronda(listOf(7, 8), alReves = false).responder(false).siguiente().also {
            assertEquals(8L, it.actual)
            assertNull(it.acierto)
            assertTrue(it.esLaUltima)
        }.responder(true).siguiente()
        assertNull(fin.actual)
        assertEquals(listOf(7L), fin.falladas)
    }
}
