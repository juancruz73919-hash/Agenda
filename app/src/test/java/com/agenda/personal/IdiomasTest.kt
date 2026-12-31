package com.agenda.personal

import com.agenda.personal.datos.MAS_PALABRAS
import com.agenda.personal.datos.PALABRAS_INICIALES
import com.agenda.personal.datos.Tarjeta
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdiomasTest {
    private val todas = (PALABRAS_INICIALES + MAS_PALABRAS).mapIndexed { i, (palabra, significado) ->
        Tarjeta(i + 1L, palabra, significado)
    }

    private fun tarjeta(palabra: String) = todas.first { it.palabra == palabra }
    private fun significa(palabra: String, respuesta: String) = tarjeta(palabra).acierta(respuesta, false, todas)
    private fun seDice(palabra: String, respuesta: String) = tarjeta(palabra).acierta(respuesta, true, todas)

    @Test
    fun sonMilPalabrasDistintasYTodasSePuedenResponder() {
        assertEquals(1000, todas.distinctBy { it.palabra.lowercase() }.size)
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
    fun laRondaMezclaRepasoYPalabrasNuevas() {
        val aprendidas = List(12) { Tarjeta(it + 1L, "a$it", "x", aciertos = 5) }
        val nuevas = List(8) { Tarjeta(it + 21L, "n$it", "x") }
        val falladas = List(4) { Tarjeta(it + 31L, "f$it", "x", fallos = 2) }
        val enCurso = List(4) { Tarjeta(it + 41L, "c$it", "x", aciertos = 1) }
        fun ronda(vararg grupos: List<Tarjeta>) = grupos.toList().flatten().paraPracticar(Random(1)).toSet()

        val ronda = ronda(aprendidas, nuevas, enCurso, falladas)
        assertEquals(TARJETAS_POR_RONDA, ronda.size)
        assertTrue(ronda.containsAll(falladas))
        assertEquals(1, ronda.count { it in enCurso })
        assertEquals(nuevas.take(5).toSet(), ronda.filter { it in nuevas }.toSet()) // Las más usadas primero.
        // Si falta de un lado, se completa con el otro.
        assertTrue(ronda(aprendidas, nuevas).containsAll(nuevas))
        assertTrue(ronda(aprendidas, falladas, enCurso).containsAll(falladas + enCurso))
        assertEquals(TARJETAS_POR_RONDA, ronda(aprendidas).size)
        assertEquals(falladas.toSet(), ronda(falladas)) // Con menos, salen todas.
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
