package com.agenda.personal

import com.agenda.personal.datos.Evento
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class RepartoTest {
    private fun evento(titulo: String, inicio: Int, fin: Int) =
        Evento(titulo = titulo, fecha = LocalDate.of(2026, 1, 6), inicio = inicio, fin = fin)

    private fun lugares(vararg eventos: Evento) =
        repartir(eventos.toList()).associate { it.evento.titulo to (it.columna to it.columnas) }

    @Test
    fun losEventosSeguidosUsanTodoElAncho() {
        assertEquals(
            mapOf("a" to (0 to 1), "b" to (0 to 1)),
            lugares(evento("a", 420, 480), evento("b", 480, 540)),
        )
    }

    @Test
    fun losEventosQueCoincidenQuedanLadoALado() {
        // "c" empieza cuando "b" ya terminó, así que reutiliza su columna.
        assertEquals(
            mapOf("a" to (0 to 2), "b" to (1 to 2), "c" to (1 to 2), "d" to (0 to 1)),
            lugares(
                evento("a", 600, 780),
                evento("b", 600, 660),
                evento("c", 660, 720),
                evento("d", 780, 840),
            ),
        )
    }

    @Test
    fun unEventoMuyCortoAlFinalDelDiaNoSeSaleDeLaCuadricula() {
        val bloque = repartir(listOf(evento("a", 1435, 1440))).single()
        assertEquals(1440 - DURACION_MINIMA_VISIBLE to 1440, bloque.desde to bloque.hasta)
    }
}
