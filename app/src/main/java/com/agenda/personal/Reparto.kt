package com.agenda.personal

import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.MINUTOS_DEL_DIA

/** Un evento muy corto se dibuja como si durara esto, para que se pueda leer y tocar. */
const val DURACION_MINIMA_VISIBLE = 25

/** Lugar de un evento dentro de su día: ocupa la [columna] de [columnas] iguales. */
data class Bloque(val evento: Evento, val desde: Int, val hasta: Int, val columna: Int, val columnas: Int)

/** Reparte los eventos de un día para que los que coinciden queden lado a lado. */
fun repartir(eventos: List<Evento>): List<Bloque> {
    val resultado = mutableListOf<Bloque>()
    val grupo = mutableListOf<Bloque>()
    val finDeColumna = mutableListOf<Int>()

    fun cerrarGrupo() {
        grupo.mapTo(resultado) { it.copy(columnas = finDeColumna.size) }
        grupo.clear()
        finDeColumna.clear()
    }

    for (evento in eventos.sortedWith(compareBy({ it.inicio }, { -it.fin }))) {
        val desde = evento.inicio.coerceAtMost(MINUTOS_DEL_DIA - DURACION_MINIMA_VISIBLE)
        val hasta = evento.fin.coerceAtLeast(desde + DURACION_MINIMA_VISIBLE)
        if (finDeColumna.all { it <= desde }) cerrarGrupo()
        var columna = finDeColumna.indexOfFirst { it <= desde }
        if (columna == -1) {
            columna = finDeColumna.size
            finDeColumna += hasta
        } else {
            finDeColumna[columna] = hasta
        }
        grupo += Bloque(evento, desde, hasta, columna, 1)
    }
    cerrarGrupo()
    return resultado
}
