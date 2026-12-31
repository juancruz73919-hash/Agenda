package com.agenda.personal.datos

/** Una lista rápida, como la del mercado. Se puede usar muchas veces: basta con desmarcar todo. */
data class Lista(
    val id: Long = 0,
    val nombre: String,
    val color: ColorEvento = ColorEvento.AZUL,
)

/** Algo de una lista. [marcado] es que ya está comprado, empacado o hecho. */
data class Articulo(
    val id: Long = 0,
    val listaId: Long,
    val nombre: String,
    val marcado: Boolean = false,
)
