package com.agenda.personal.datos

import java.time.LocalDate

/** Algo grande que se divide en pasos. Su avance no se guarda: sale de sus tareas. */
data class Proyecto(
    val id: Long = 0,
    val nombre: String,
    val color: ColorEvento = ColorEvento.AZUL,
    val notas: String = "",
    val limite: LocalDate? = null,
)

/**
 * Un paso de un proyecto, o una subtarea si tiene [padreId]. Las subtareas no se dividen más.
 * [hecha] es el día en que se marcó. En una tarea con subtareas no se usa: mandan ellas.
 */
data class Tarea(
    val id: Long = 0,
    val proyectoId: Long,
    val padreId: Long? = null,
    val nombre: String,
    val limite: LocalDate? = null,
    val hecha: LocalDate? = null,
)
