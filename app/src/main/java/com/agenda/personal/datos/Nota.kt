package com.agenda.personal.datos

import java.io.Serializable

/** Un espacio de la biblioteca, como Programación o Historia. Una nota está en una o en ninguna. */
data class Coleccion(val id: Long = 0, val nombre: String, val color: ColorEvento = ColorEvento.AZUL)

/** Una nota completa. [cuerpo] está en Markdown y [editada], en milisegundos. */
data class Nota(
    val id: Long = 0,
    val titulo: String,
    val cuerpo: String = "",
    val coleccionId: Long? = null,
    val favorita: Boolean = false,
    val etiquetas: List<String> = emptyList(),
    val adjuntos: List<Adjunto> = emptyList(),
    val editada: Long = 0,
)

/** Lo que muestra una lista: el comienzo de la nota, sin marcas de formato. */
data class ResumenNota(
    val id: Long,
    val titulo: String,
    val extracto: String,
    val coleccionId: Long?,
    val favorita: Boolean,
    val etiquetas: List<String>,
    val editada: Long,
)

/**
 * Un archivo copiado a la app. [archivo] es el nombre con el que se guardó, que no se repite, y
 * [nombre], el que tenía.
 */
data class Adjunto(val archivo: String, val nombre: String, val tipo: String, val bytes: Long) : Serializable {
    val esImagen get() = tipo.startsWith("image/")
}

/** Con qué se puede relacionar una nota. */
enum class TipoVinculo { ACTIVIDAD, PROYECTO, NOTA }

data class Vinculo(val tipo: TipoVinculo, val id: Long) : Serializable

/** Qué notas mostrar. Lo que es null o está vacío no filtra. */
data class FiltroNotas(
    val texto: String = "",
    val coleccionId: Long? = null,
    val etiqueta: String? = null,
    val soloFavoritas: Boolean = false,
)
