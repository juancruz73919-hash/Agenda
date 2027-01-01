package com.agenda.personal.datos

import java.time.LocalDate

/** Un grupo de tarjetas de estudio. Con [materiaId], se prepara para sus parciales. */
data class Mazo(
    val id: Long = 0,
    val nombre: String,
    val color: ColorEvento = ColorEvento.AZUL,
    val materiaId: Long? = null,
)

/**
 * Una tarjeta de estudio. Los dos textos están en Markdown, como las notas. [notaId] es la nota de la que
 * salió, si sigue existiendo. [ultimo] es el día en que se repasó por última vez, null si es nueva, e
 * [intervalo], a cuántos días de ese toca otra vez: 0 es que no se supo.
 */
data class Ficha(
    val id: Long = 0,
    val mazoId: Long,
    val pregunta: String,
    val respuesta: String,
    val notaId: Long? = null,
    val ultimo: LocalDate? = null,
    val intervalo: Int = 0,
)
