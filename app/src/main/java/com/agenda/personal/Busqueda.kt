package com.agenda.personal

import com.agenda.personal.ui.Modulo
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Qué se abre al tocar un resultado. */
enum class TipoHallazgo {
    MODULO, EVENTO, REGISTRO, ACTIVIDAD, MOVIMIENTO, PAGO_FIJO, META, DEUDA, CUENTA, PROYECTO, RUTINA, LISTA, NOTA,
    SUENO, COMIDA, ANIMO, MEDICION, MATERIA, TARJETA, TEMA, LOGRO, HABILIDAD, ATRIBUTO, PREMIO,
    EJERCICIO, ENTRENAMIENTO, MAZO, FICHA, ALIMENTO, FRECUENTE,
}

/** Lo que la búsqueda le pide a una pantalla que muestre. Para un módulo, [id] es su puesto en [Modulo]. */
data class Pedido(val tipo: TipoHallazgo, val id: Long, val dia: LocalDate? = null)

/**
 * Algo que se puede encontrar. [detalle] va debajo del [titulo]. En [textos] también se busca, pero de
 * ellos solo se muestra el trozo que coincide, y en [claves] se busca sin mostrarlas.
 */
class Hallazgo(
    val pedido: Pedido,
    val titulo: String,
    val detalle: String = "",
    val fecha: LocalDate? = null,
    val textos: List<String> = emptyList(),
    claves: List<String> = emptyList(),
) {
    // Quitar las tildes es lo lento: se hace una vez, al leer, y no con cada letra que se escribe.
    private val tituloPlano = titulo.sinTildes()
    private val visible = "$tituloPlano\n${detalle.sinTildes()}"
    private val todo = (listOf(visible) + (textos + claves).map { it.sinTildes() }).joinToString("\n")

    /** Qué tan bien coincide, desde 0, que es lo mejor, o null si falta alguna palabra. */
    internal fun relevancia(palabras: List<String>): Int? = when {
        palabras.any { it !in todo } -> null
        tituloPlano.startsWith(palabras.joinToString(" ")) -> 0
        palabras.all { palabra -> tituloPlano.split(' ').any { it.startsWith(palabra) } } -> 1
        palabras.all { it in tituloPlano } -> EN_TITULO
        else -> EN_OTRA_PARTE
    }

    /** El trozo de [textos] que explica por qué apareció, o null si ya se ve en el título o el detalle. */
    fun fragmento(palabras: List<String>): String? {
        val escondida = palabras.find { it !in visible } ?: return null
        val texto = textos.find { escondida in it.sinTildes() } ?: return null
        val lugar = texto.sinTildes().indexOf(escondida)
        val desde = (lugar - ANTES).coerceIn(0, texto.length)
        val hasta = (lugar + escondida.length + DESPUES).coerceIn(desde, texto.length)
        val trozo = texto.substring(desde, hasta).replace(espacios, " ").trim()
        return (if (desde > 0) "…" else "") + trozo + (if (hasta < texto.length) "…" else "")
    }
}

/**
 * Lo que se encuentra en un módulo. Sin [modulo], son los módulos mismos. Si ya viene [filtrado], coincide
 * todo, aunque sea en una parte que no está en sus hallazgos.
 */
data class Grupo(val modulo: Modulo?, val hallazgos: List<Hallazgo>, val filtrado: Boolean = false)

fun palabrasDe(texto: String): List<String> = texto.sinTildes().split(espacios).filter { it.isNotEmpty() }

/**
 * Lo que tiene todas las [palabras]. Dentro de un grupo va primero lo que mejor coincide y, entre iguales,
 * lo más cercano a [hoy]. Los grupos que solo coinciden en los detalles van al final.
 */
fun List<Grupo>.buscar(palabras: List<String>, hoy: LocalDate): List<Grupo> = mapNotNull { grupo ->
    val suyos = grupo.hallazgos
        .mapNotNull { hallazgo ->
            val puesto = hallazgo.relevancia(palabras) ?: if (grupo.filtrado) EN_OTRA_PARTE else null
            puesto?.let { hallazgo to it }
        }
        .sortedWith(
            compareBy({ it.second }, { (uno, _) -> uno.fecha?.let { abs(ChronoUnit.DAYS.between(hoy, it)) } ?: 0 }),
        )
    if (suyos.isEmpty()) null else grupo.copy(hallazgos = suyos.map { it.first }) to suyos.first().second
}.sortedBy { (_, mejor) -> mejor > EN_TITULO }.map { it.first }

/** Las partes de [texto] que coinciden, para resaltarlas. */
fun coincidencias(texto: String, palabras: List<String>): List<IntRange> {
    val plano = texto.sinTildes()
    if (plano.length != texto.length) return emptyList() // Las posiciones no corresponderían.
    return palabras.mapNotNull { palabra ->
        plano.indexOf(palabra).takeIf { it >= 0 }?.let { it until it + palabra.length }
    }
}

private const val EN_TITULO = 2
private const val EN_OTRA_PARTE = 3
private const val ANTES = 30
private const val DESPUES = 60
private val espacios = Regex("\\s+")
