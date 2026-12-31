package com.agenda.personal

import com.agenda.personal.datos.Tarjeta
import java.io.Serializable
import kotlin.random.Random

/** Cuántas tarjetas tiene una ronda de práctica. */
const val TARJETAS_POR_RONDA = 10

/** Cuántos aciertos más que fallos hacen falta para dar una palabra por aprendida. */
private const val PARA_APRENDER = 3

val Tarjeta.aprendida: Boolean get() = aciertos - fallos >= PARA_APRENDER

// Una coma dentro de un paréntesis es parte de la aclaración.
private val separador = Regex("[,;/](?![^(]*\\))")
private val aclaracion = Regex("\\([^)]*\\)")
private val apostrofo = Regex("['’`´]")
private val simbolos = Regex("[^\\p{L}\\p{N}]+")
private val articulo = Regex("^(to|the|an?|el|la|los|las|una?) (?=.)")

/** Lo que cuenta de una respuesta: sin tildes, mayúsculas, signos ni el artículo o el "to" del comienzo. */
private fun String.limpio(): String =
    replace(apostrofo, "").sinTildes().replace(simbolos, " ").trim().replace(articulo, "")

private fun String.partes(): List<String> = split(separador).map { it.trim() }.filter { it.limpio().isNotEmpty() }

/** Si se puede practicar: que tenga alguna respuesta posible, y no solo signos. */
fun esRespuesta(texto: String): Boolean = texto.partes().any { it.replace(aclaracion, "").limpio().isNotEmpty() }

/** Si todo lo que se escribió, que puede ser más de una cosa, está entre las [validas]. */
private fun aciertaCon(respuesta: String, validas: List<String>): Boolean {
    val aceptadas = validas.flatMap { listOf(it.limpio(), it.replace(aclaracion, "").limpio()) }.toSet() - ""
    val dadas = respuesta.partes().map { it.limpio() }
    return dadas.isNotEmpty() && dadas.all { it in aceptadas }
}

/**
 * Si [respuesta] es lo que pide la tarjeta. Al revés, del español a la palabra, vale cualquier palabra de
 * [todas] que comparta un significado con ella: "un, una" es tanto "a" como "an".
 */
fun Tarjeta.acierta(respuesta: String, alReves: Boolean, todas: List<Tarjeta>): Boolean {
    if (!alReves) return aciertaCon(respuesta, significado.partes())
    val suyos = significado.partes().map { it.limpio() }.toSet()
    val dadas = respuesta.partes().map { it.limpio() }.toSet()
    // Primero la palabra, que descarta casi todas.
    val iguales = todas.filter { otra ->
        otra.palabra.partes().any { it.limpio() in dadas } &&
            otra.significado.partes().any { it.limpio() in suyos }
    }
    return aciertaCon(respuesta, (iguales + this).flatMap { it.palabra.partes() })
}

/**
 * Las que tocan en una ronda: la mitad ya practicadas, empezando por las que más se fallan, y la mitad
 * nuevas, en su orden. Si faltan de un lado se completa con el otro, y al final con las aprendidas.
 */
fun List<Tarjeta>.paraPracticar(azar: Random = Random): List<Tarjeta> {
    val (aprendidas, faltan) = partition { it.aprendida }
    val (nuevas, practicadas) = faltan.partition { it.aciertos + it.fallos == 0 }
    val repaso = practicadas.shuffled(azar).sortedBy { it.aciertos - it.fallos }
        .take(maxOf(TARJETAS_POR_RONDA / 2, TARJETAS_POR_RONDA - nuevas.size))
    return (repaso + nuevas + aprendidas.shuffled(azar)).take(TARJETAS_POR_RONDA).shuffled(azar)
}

/** Una ronda en marcha. Con [acierto] en null, la tarjeta actual está sin responder. */
data class Ronda(
    val tarjetas: List<Long>,
    val alReves: Boolean,
    val lugar: Int = 0,
    val acierto: Boolean? = null,
    val falladas: List<Long> = emptyList(),
) : Serializable {
    val actual: Long? get() = tarjetas.getOrNull(lugar)
    val esLaUltima: Boolean get() = lugar == tarjetas.lastIndex

    fun responder(bien: Boolean): Ronda =
        copy(acierto = bien, falladas = if (bien) falladas else falladas + tarjetas[lugar])

    fun siguiente(): Ronda = copy(lugar = lugar + 1, acierto = null)
}
