package com.agenda.personal

/** Una pregunta sacada de una nota, en Markdown. Si es [larga] conviene partirla en varias. */
data class Sugerencia(val pregunta: String, val respuesta: String) {
    val larga: Boolean get() = respuesta.length > RESPUESTA_LARGA
}

private const val RESPUESTA_LARGA = 400

/** Lo que se deja en lugar de la palabra que hay que recordar. */
private const val HUECO = "_____"

private val conPregunta = Regex("^(.{2,300}?\\?[*]*)\\s*(.*)$")
private val conDosPuntos = Regex("^(.{2,80}?)\\s*:(?:\\s+(.*))?$")
private val conGuion = Regex("^(.{2,60}?)\\s+[-–—]\\s+(.+)$")
private val dosPuntosEnNegrita = Regex("^(\\*{1,2})([^*]+):\\1")
private val negrita = Regex("\\*\\*(.+?)\\*\\*")

/**
 * Las preguntas que se pueden sacar de una nota sin inventar nada: todo sale de su texto. Reconoce una
 * pregunta escrita con su respuesta, `término: definición`, las palabras en negrita de una frase, que se
 * vuelven un hueco, y cada título con lo que tiene debajo si de ahí no salió nada más preciso.
 */
fun sugerenciasDe(titulo: String, cuerpo: String): List<Sugerencia> {
    val bloques = bloquesDe(cuerpo).filter { it !is BloqueNota.Imagen }
    val sugerencias = mutableListOf<Sugerencia>()
    var desde = 0
    var encabezado: String? = null
    val sinTitulos = bloques.none { it is BloqueNota.Titulo }
    for (i in 0..bloques.size) {
        val bloque = bloques.getOrNull(i)
        if (bloque != null && bloque !is BloqueNota.Titulo) continue
        val seccion = bloques.subList(desde, i)
        val precisas = precisasDe(seccion)
        // Sin títulos, la nota entera responde por el suyo.
        val pregunta = encabezado ?: titulo.takeIf { sinTitulos }
        if (pregunta != null && seccion.isNotEmpty() && (precisas.isEmpty() || pregunta.trimEnd('*').endsWith("?"))) {
            sugerencias += Sugerencia(pregunta, seccion.enMarkdown())
        }
        sugerencias += precisas
        encabezado = (bloque as? BloqueNota.Titulo)?.texto
        desde = i + 1
    }
    return sugerencias.filter { it.respuesta.isNotBlank() }.distinctBy { it.pregunta.sinTildes() }
}

private fun precisasDe(seccion: List<BloqueNota>): List<Sugerencia> {
    val sugerencias = mutableListOf<Sugerencia>()
    var i = 0
    while (i < seccion.size) {
        val bloque = seccion[i++]
        val lineas = when (bloque) {
            is BloqueNota.Parrafo -> bloque.texto.lines().map { it.trim() }
            is BloqueNota.Punto -> listOf(bloque.texto.trim())
            else -> continue
        }

        /** Lo que sigue: una lista entera, lo que está metido debajo de un punto, o un solo bloque. */
        fun siguiente(soloLista: Boolean): String {
            val nivel = (bloque as? BloqueNota.Punto)?.nivel ?: -1
            val puntos = seccion.drop(i).takeWhile { it is BloqueNota.Punto && it.nivel > nivel }
            val suyos = when {
                puntos.isNotEmpty() -> puntos
                soloLista || bloque is BloqueNota.Punto -> emptyList()
                else -> seccion.drop(i).take(1)
            }
            i += suyos.size
            return suyos.enMarkdown()
        }

        var j = 0
        while (j < lineas.size) {
            val linea = lineas[j++]
            val esUltima = j == lineas.size
            val pregunta = conPregunta.find(linea)
            if (pregunta != null) {
                val (texto, resto) = pregunta.destructured
                val respuesta = when {
                    resto.any(Char::isLetterOrDigit) -> resto
                    // Lo que sigue en el párrafo, hasta la próxima pregunta.
                    !esUltima -> lineas.drop(j).takeWhile { conPregunta.find(it) == null }
                        .also { j += it.size }.joinToString("\n")
                    else -> siguiente(soloLista = false)
                }
                if (respuesta.isNotBlank()) sugerencias += Sugerencia(texto, respuesta)
                continue
            }
            val definicion = definicionDe(linea)
            if (definicion != null) {
                val (termino, resto) = definicion
                val respuesta = resto.ifEmpty { if (esUltima) siguiente(soloLista = true) else "" }
                if (respuesta.isNotBlank()) {
                    sugerencias += Sugerencia(termino, respuesta)
                    continue
                }
            }
            sugerencias += huecosDe(linea)
        }
    }
    return sugerencias
}

/** El término y su definición, que queda vacía si la línea termina en dos puntos. */
private fun definicionDe(linea: String): Pair<String, String>? {
    val normal = linea.replace(dosPuntosEnNegrita, "$1$2$1:")
    val (termino, resto) = (conDosPuntos.find(normal) ?: conGuion.find(normal))?.destructured ?: return null
    val limpio = partesDe(termino).joinToString("") { it.texto }.trim()
    // Con un punto en medio ya no es un término, sino el final de otra frase.
    if (limpio.none(Char::isLetter) || ". " in limpio) return null
    return limpio to resto.trim()
}

/** Una pregunta por cada palabra en negrita, con un hueco en su lugar. */
private fun huecosDe(linea: String): List<Sugerencia> = negrita.findAll(linea).mapNotNull { encontrada ->
    val resto = linea.removeRange(encontrada.range)
    // Una línea casi toda en negrita es un título, no una frase con algo que recordar.
    if (resto.split(' ').count { palabra -> palabra.any(Char::isLetterOrDigit) } < 3) return@mapNotNull null
    Sugerencia(linea.replaceRange(encontrada.range, HUECO), encontrada.groupValues[1])
}.toList()

/** El texto de unos bloques, con su formato. */
private fun List<BloqueNota>.enMarkdown(): String = buildString {
    var anterior: BloqueNota? = null
    for (bloque in this@enMarkdown) {
        if (anterior != null) append(if (anterior is BloqueNota.Punto && bloque is BloqueNota.Punto) "\n" else "\n\n")
        when (bloque) {
            is BloqueNota.Titulo -> append("#".repeat(bloque.nivel)).append(' ').append(bloque.texto)
            is BloqueNota.Parrafo -> append(bloque.texto)
            is BloqueNota.Punto ->
                append("  ".repeat(bloque.nivel)).append(if (bloque.marca == "•") "-" else bloque.marca)
                    .append(' ').append(bloque.texto)
            is BloqueNota.Codigo -> append("```\n").append(bloque.texto).append("\n```")
            is BloqueNota.Imagen -> Unit
        }
        anterior = bloque
    }
}
