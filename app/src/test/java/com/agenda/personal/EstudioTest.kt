package com.agenda.personal

import com.agenda.personal.datos.Escala
import com.agenda.personal.datos.Evaluacion
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Ficha
import com.agenda.personal.datos.Materia
import com.agenda.personal.datos.Mazo
import com.agenda.personal.datos.TipoEvaluacion
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EstudioTest {
    private val hoy = LocalDate.of(2027, 3, 1)
    private val nueva = Ficha(1, 1, "p", "r")

    @Test
    fun cadaAciertoAlejaElSiguienteRepaso() {
        var ficha = nueva
        var dia = hoy
        val intervalos = List(8) {
            ficha = ficha.respondida(Recuerdo.SI, dia)
            dia = ficha.proxima!!
            ficha.intervalo
        }
        assertEquals(listOf(1, 3, 8, 20, 50, 125, 180, 180), intervalos)
    }

    @Test
    fun loQueCuestaNoSeAlejaYLoQueNoSeSabeEmpiezaDeNuevo() {
        val ficha = nueva.copy(ultimo = hoy.minusDays(8), intervalo = 8)
        assertEquals(8, ficha.respondida(Recuerdo.CON_ESFUERZO, hoy).intervalo)
        val fallada = ficha.respondida(Recuerdo.NO, hoy)
        assertTrue(fallada.toca(hoy, null)) // Aunque se salga antes de acertarla.
        assertFalse(fallada.sabida)
        val acertada = fallada.respondida(Recuerdo.SI, hoy)
        assertEquals(hoy.plusDays(1), acertada.proxima)
        assertEquals(acertada, acertada.respondida(Recuerdo.SI, hoy)) // Repetirla hoy no la aleja.
    }

    @Test
    fun antesDelParcialVuelvenTodasUnaVez() {
        val parcial = hoy.plusDays(10)
        val ficha = nueva.copy(ultimo = hoy, intervalo = 50)
        assertFalse(ficha.toca(hoy.plusDays(6), parcial))
        (7L..10).forEach { assertTrue(ficha.toca(hoy.plusDays(it), parcial)) }
        assertFalse(ficha.toca(hoy.plusDays(11), parcial))
        assertFalse(ficha.toca(hoy.plusDays(7), null))
        val repasada = ficha.respondida(Recuerdo.SI, hoy.plusDays(7))
        assertEquals(50, repasada.intervalo)
        assertFalse(repasada.toca(hoy.plusDays(9), parcial))
    }

    @Test
    fun elMazoUsaElParcialMasCercanoYNoLasEntregas() {
        val materia = Materia(5, "Cálculo", creditos = 4, periodo = 20271)
        fun evaluacion(nombre: String, tipo: TipoEvaluacion, dias: Long, nota: Int? = null) =
            Evaluacion(0, 5, nombre, tipo, nota = nota, evento = Evento(titulo = nombre, fecha = hoy.plusDays(dias), inicio = 0, fin = 60))
        val estado = EstadoMateria(
            materia,
            listOf(
                evaluacion("Taller", TipoEvaluacion.ENTREGA, 1),
                evaluacion("Parcial 2", TipoEvaluacion.PARCIAL, 20),
                evaluacion("Quiz", TipoEvaluacion.QUIZ, 2, nota = 400),
                evaluacion("Parcial 1", TipoEvaluacion.PARCIAL, 3),
            ),
            Escala(),
        )
        val vista = nueva.copy(ultimo = hoy.minusDays(1), intervalo = 50)
        val mazos = listOf(Mazo(1, "A"), Mazo(2, "B", materiaId = 5))
        val (b, a) = estadosDeMazos(mazos, listOf(vista, vista.copy(id = 2, mazoId = 2)), listOf(estado), hoy)
        assertEquals("Parcial 1", b.parcial?.evaluacion?.nombre)
        assertEquals(1, b.porRepasar.size)
        assertNull(a.parcial)
        assertEquals(0, a.porRepasar.size)
        assertEquals(1, a.sabidas)
    }

    @Test
    fun laTandaEmpiezaPorLasMasAtrasadasYLlegaA20() {
        val nuevas = (1L..30).map { nueva.copy(id = it) }
        val vistas = listOf(nueva.copy(id = 40, ultimo = hoy, intervalo = 1), nueva.copy(id = 41, ultimo = hoy, intervalo = 0))
        assertEquals(listOf(41L, 40L) + (1L..18), (nuevas + vistas).tanda())
    }

    @Test
    fun loQueNoSeSabeVuelveAlFinal() {
        var repaso = Repaso(listOf(1, 2, 3)).responder(Recuerdo.NO)
        assertEquals(listOf(2L, 3L, 1L), repaso.cola)
        assertEquals(0, repaso.hechas)
        repaso = repaso.responder(Recuerdo.SI)
        assertEquals(1, repaso.hechas)
        repaso = repaso.soloCon(setOf(1, 2)) // Se borró la 3.
        assertEquals(1L, repaso.actual)
        assertEquals(2, repaso.total)
        repaso = repaso.responder(Recuerdo.CON_ESFUERZO)
        assertNull(repaso.actual)
        assertEquals(setOf(1L), repaso.falladas)
    }
}
