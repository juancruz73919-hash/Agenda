package com.agenda.personal.datos

import java.time.LocalDate

/**
 * Algo para lo que se aparta dinero. [centavos] es cuánto cuesta y [fecha], para cuándo se quiere.
 * [compra] es el gasto con el que se compró: con él la meta está cumplida y ya no aparta nada.
 */
data class MetaAhorro(
    val id: Long = 0,
    val nombre: String,
    val centavos: Long,
    val fecha: LocalDate? = null,
    val compra: Long? = null,
)

/**
 * Dinero que se aparta para una meta o, con [centavos] negativos, que se devuelve al disponible. No es
 * un gasto: el dinero sigue siendo de la persona, así que el saldo no cambia.
 * [operacion] identifica el registro desde que se abre el formulario, para no guardarlo dos veces.
 */
data class Aporte(
    val id: Long = 0,
    val operacion: String,
    val metaId: Long,
    val centavos: Long,
    val fecha: LocalDate,
)
