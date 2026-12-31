package com.agenda.personal.datos

import com.agenda.personal.R

/** Lo que se puede aprender. Los nombres se guardan en la base de datos: no renombrarlos. */
enum class Idioma(val nombre: Int) { INGLES(R.string.ingles) }

/**
 * Una palabra y lo que significa. [significado] puede tener varias respuestas separadas por comas, y cada
 * una, una aclaración entre paréntesis: `su (de él), suyo`. El [id] es 0 mientras no se ha guardado.
 */
data class Tarjeta(
    val id: Long = 0,
    val palabra: String,
    val significado: String,
    val aciertos: Int = 0,
    val fallos: Int = 0,
    val idioma: Idioma = Idioma.INGLES,
)

/** Un tema de gramática, como el pasado progresivo. Solo el título es obligatorio. */
data class Tema(
    val id: Long = 0,
    val titulo: String,
    val descripcion: String = "",
    val reglas: String = "",
    val ejemplo1: String = "",
    val ejemplo2: String = "",
    val idioma: Idioma = Idioma.INGLES,
)
