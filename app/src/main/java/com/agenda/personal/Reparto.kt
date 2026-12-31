package com.agenda.personal

import com.agenda.personal.datos.MINUTOS_DEL_DIA
import com.agenda.personal.datos.Tramo

/** Un tramo muy corto se dibuja como si durara esto, para que se pueda leer y tocar. */
const val DURACION_MINIMA_VISIBLE = 25

/** Lugar de un [tramo] dentro de su día: ocupa la [columna] de [columnas] iguales. */
data class Bloque<T : Tramo>(val tramo: T, val desde: Int, val hasta: Int, val columna: Int, val columnas: Int)

/** Reparte los tramos de un día para que los que coinciden queden lado a lado. */
fun <T : Tramo> repartir(tramos: List<T>): List<Bloque<T>> {
    val resultado = mutableListOf<Bloque<T>>()
    val grupo = mutableListOf<Bloque<T>>()
    val finDeColumna = mutableListOf<Int>()

    fun cerrarGrupo() {
        grupo.mapTo(resultado) { it.copy(columnas = finDeColumna.size) }
        grupo.clear()
        finDeColumna.clear()
    }

    for (tramo in tramos.sortedWith(compareBy({ it.inicio }, { -it.fin }))) {
        val desde = tramo.inicio.coerceAtMost(MINUTOS_DEL_DIA - DURACION_MINIMA_VISIBLE)
        val hasta = tramo.fin.coerceAtLeast(desde + DURACION_MINIMA_VISIBLE)
        if (finDeColumna.all { it <= desde }) cerrarGrupo()
        var columna = finDeColumna.indexOfFirst { it <= desde }
        if (columna == -1) {
            columna = finDeColumna.size
            finDeColumna += hasta
        } else {
            finDeColumna[columna] = hasta
        }
        grupo += Bloque(tramo, desde, hasta, columna, 1)
    }
    cerrarGrupo()
    return resultado
}
