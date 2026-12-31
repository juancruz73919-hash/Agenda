package com.agenda.personal

/** Un trozo de una nota tal como se muestra. El texto de la nota se guarda en Markdown. */
sealed interface BloqueNota {
    /** [nivel] 1 es un título; 2, un subtítulo; y 3, uno más pequeño. */
    data class Titulo(val nivel: Int, val texto: String) : BloqueNota

    /** Conserva los saltos de línea que se escribieron. */
    data class Parrafo(val texto: String) : BloqueNota

    /** Un punto de una lista: [marca] es "•" o su número, y [nivel] cuánto está metido hacia adentro. */
    data class Punto(val nivel: Int, val marca: String, val texto: String) : BloqueNota

    data class Codigo(val texto: String) : BloqueNota

    /** [archivo] es el nombre con el que se guardó el adjunto. */
    data class Imagen(val nombre: String, val archivo: String) : BloqueNota
}

/** Un trozo de texto con un solo estilo. */
data class Parte(
    val texto: String,
    val negrita: Boolean = false,
    val cursiva: Boolean = false,
    val codigo: Boolean = false,
    val enlace: String? = null,
)

private val titulo = Regex("^(#{1,3})\\s+(.+)$")
private val punto = Regex("^(\\s*)([-*+]|\\d{1,9}[.)])\\s+(.*)$")
private val imagen = Regex("!\\[([^\\[\\]\\n]*)]\\(([^()\\s]+)\\)")
private const val CERCA = "```"

/** Separa el texto de una nota en bloques. Lo que no reconoce queda como texto normal. */
fun bloquesDe(cuerpo: String): List<BloqueNota> {
    val bloques = mutableListOf<BloqueNota>()
    val parrafo = mutableListOf<String>()
    fun cerrarParrafo() {
        if (parrafo.isNotEmpty()) bloques += BloqueNota.Parrafo(parrafo.joinToString("\n"))
        parrafo.clear()
    }

    var codigo: MutableList<String>? = null
    for (linea in cuerpo.lines()) {
        val abierto = codigo
        if (abierto != null) {
            if (linea.trim() == CERCA) {
                bloques += BloqueNota.Codigo(abierto.joinToString("\n"))
                codigo = null
            } else {
                abierto += linea
            }
            continue
        }
        val esTitulo = titulo.find(linea)
        val esPunto = punto.find(linea)
        when {
            linea.trimStart().startsWith(CERCA) -> {
                cerrarParrafo()
                codigo = mutableListOf()
            }
            linea.isBlank() -> cerrarParrafo()
            esTitulo != null -> {
                cerrarParrafo()
                bloques += BloqueNota.Titulo(esTitulo.groupValues[1].length, esTitulo.groupValues[2].trim())
            }
            esPunto != null -> {
                cerrarParrafo()
                val (sangria, marca, texto) = esPunto.destructured
                val nivel = (sangria.replace("\t", "  ").length / 2).coerceAtMost(4)
                bloques += BloqueNota.Punto(nivel, if (marca[0].isDigit()) marca else "•", texto)
            }
            else -> {
                // Una imagen va en su propio bloque aunque se haya escrito en medio de una línea.
                var desde = 0
                for (encontrada in imagen.findAll(linea)) {
                    linea.substring(desde, encontrada.range.first).trim().let { if (it.isNotEmpty()) parrafo += it }
                    cerrarParrafo()
                    bloques += BloqueNota.Imagen(encontrada.groupValues[1], encontrada.groupValues[2])
                    desde = encontrada.range.last + 1
                }
                linea.substring(desde).trimEnd().let { if (it.isNotBlank()) parrafo += it }
            }
        }
    }
    cerrarParrafo()
    // Un código sin cerrar llega hasta el final.
    codigo?.let { bloques += BloqueNota.Codigo(it.joinToString("\n")) }
    return bloques
}

private val estilos = Regex(
    "`([^`\\n]+)`" +
        "|\\*\\*(.+?)\\*\\*" +
        "|\\*([^*\\s](?:[^*\\n]*[^*\\s])?)\\*" +
        // La dirección puede llevar un par de paréntesis, como las de Wikipedia.
        "|\\[([^\\[\\]\\n]+)]\\(([^()\\s]*(?:\\([^()\\s]*\\)[^()\\s]*)?)\\)" +
        "|((?:https?://|www\\.)[^\\s<>*`]+)",
)

/** Separa un texto según su estilo: negrita, cursiva, código y enlaces. */
fun partesDe(texto: String): List<Parte> {
    val partes = mutableListOf<Parte>()
    var desde = 0
    fun hasta(fin: Int) {
        if (fin > desde) partes += Parte(texto.substring(desde, fin))
    }
    for (encontrado in estilos.findAll(texto)) {
        val (codigo, negrita, cursiva, nombre, direccion, suelta) = encontrado.destructured
        var fin = encontrado.range.last + 1
        val nuevas = when {
            codigo.isNotEmpty() -> listOf(Parte(codigo, codigo = true))
            negrita.isNotEmpty() -> partesDe(negrita).map { it.copy(negrita = true) }
            cursiva.isNotEmpty() -> partesDe(cursiva).map { it.copy(cursiva = true) }
            nombre.isNotEmpty() -> {
                val enlace = direccion.comoEnlace()
                // Sin una dirección que se pueda abrir se deja como se escribió.
                if (enlace == null) listOf(Parte(encontrado.value)) else listOf(Parte(nombre, enlace = enlace))
            }
            else -> {
                val limpia = suelta.sinPuntuacionFinal()
                fin -= suelta.length - limpia.length
                listOf(Parte(limpia, enlace = limpia.comoEnlace()))
            }
        }
        hasta(encontrado.range.first)
        partes += nuevas
        desde = fin
    }
    hasta(texto.length)
    return partes
}

/** Solo direcciones de internet, correo o teléfono: una nota pegada de otro sitio no abre nada más. */
private fun String.comoEnlace(): String? = when {
    Regex("^(https?://|mailto:|tel:).+", RegexOption.IGNORE_CASE).matches(this) -> this
    Regex("^[\\w-]+\\.[\\w.-]+([/?#].*)?$").matches(this) -> "https://$this"
    else -> null
}

private fun String.sinPuntuacionFinal(): String {
    var fin = length
    while (fin > 0 && (this[fin - 1] in ".,;:!?'\"" || this[fin - 1] == ')' && '(' !in this)) fin--
    return substring(0, fin)
}

/** El texto sin marcas de formato, para el resumen de la lista. */
fun textoPlano(cuerpo: String): String = bloquesDe(cuerpo).mapNotNull { bloque ->
    when (bloque) {
        is BloqueNota.Titulo -> bloque.texto
        is BloqueNota.Parrafo -> bloque.texto
        is BloqueNota.Punto -> bloque.texto
        is BloqueNota.Codigo -> bloque.texto
        is BloqueNota.Imagen -> null
    }
}.joinToString(" ") { texto -> partesDe(texto).joinToString("") { it.texto } }.replace(Regex("\\s+"), " ").trim()

/** Lo que ponen los botones del editor. */
enum class Formato { TITULO, SUBTITULO, LISTA, NEGRITA, ENLACE, CODIGO }

/** Un texto y lo que hay seleccionado en él; sin selección, [inicio] y [fin] son el cursor. */
data class Seleccion(val texto: String, val inicio: Int, val fin: Int = inicio)

/** Aplica el formato a lo seleccionado. En títulos y listas, a las líneas enteras; repetirlo lo quita. */
fun Seleccion.con(formato: Formato): Seleccion = when (formato) {
    Formato.TITULO -> conPrefijo("# ")
    Formato.SUBTITULO -> conPrefijo("## ")
    Formato.LISTA -> conPrefijo("- ")
    Formato.NEGRITA -> rodeada("**", "**")
    Formato.ENLACE -> {
        val nueva = rodeada("[", "](https://)")
        // El cursor queda donde sigue: en el nombre, si falta, o al final de la dirección.
        if (inicio == fin) nueva else Seleccion(nueva.texto, nueva.fin + "](https://".length)
    }
    Formato.CODIGO -> {
        val enLineas = '\n' in texto.substring(inicio, fin) || lineas().let { (desde, hasta) -> desde == hasta }
        if (!enLineas) {
            rodeada("`", "`")
        } else {
            val antes = if (inicio == 0 || texto[inicio - 1] == '\n') "" else "\n"
            val despues = if (fin == texto.length || texto[fin] == '\n') "" else "\n"
            rodeada("$antes$CERCA\n", "\n$CERCA$despues")
        }
    }
}

/** Pone [bloque] en una línea propia después de lo seleccionado, con el cursor en la siguiente. */
fun Seleccion.insertar(bloque: String): Seleccion {
    val antes = if (fin == 0 || texto[fin - 1] == '\n') "" else "\n"
    val nuevo = "$antes$bloque\n"
    return Seleccion(texto.substring(0, fin) + nuevo + texto.substring(fin), fin + nuevo.length)
}

/** El marcado de una imagen adjunta. */
fun marcaDeImagen(nombre: String, archivo: String) = "![${nombre.replace(Regex("[\\[\\]\\n]"), " ").trim()}]($archivo)"

/** Quita del texto las imágenes que usan ese [archivo]. */
fun sinImagen(texto: String, archivo: String): String =
    imagen.replace(texto) { if (it.groupValues[2] == archivo) "" else it.value }

private fun Seleccion.rodeada(antes: String, despues: String) = Seleccion(
    texto.substring(0, inicio) + antes + texto.substring(inicio, fin) + despues + texto.substring(fin),
    inicio + antes.length,
    fin + antes.length,
)

/** Dónde empieza la primera línea seleccionada y dónde acaba la última. */
private fun Seleccion.lineas(): Pair<Int, Int> {
    val desde = texto.lastIndexOf('\n', inicio - 1) + 1
    val hasta = texto.indexOf('\n', fin).let { if (it == -1) texto.length else it }
    return desde to hasta
}

private val prefijos = Regex("^(#{1,3}|[-*+]) ")

private fun Seleccion.conPrefijo(prefijo: String): Seleccion {
    val (desde, hasta) = lineas()
    val antes = texto.substring(desde, hasta)
    val lineas = antes.split('\n')
    val quitar = lineas.all { it.startsWith(prefijo) }
    val despues = lineas.joinToString("\n") {
        // Una línea es título o lista, no las dos cosas.
        val limpia = it.replace(prefijos, "")
        if (quitar) limpia else prefijo + limpia
    }
    val nuevo = texto.replaceRange(desde, hasta, despues)
    if (inicio != fin) return Seleccion(nuevo, desde, desde + despues.length)
    return Seleccion(nuevo, (fin + despues.length - antes.length).coerceAtLeast(desde))
}
