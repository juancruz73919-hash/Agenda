package com.agenda.personal.datos

import java.time.LocalDate

/** El título que se gana al llegar a [nivel]. */
data class Rango(val nivel: Int, val nombre: String)

/**
 * Algo en lo que la persona quiere subir de nivel, como el gimnasio o programar. Su experiencia es la de
 * sus [actividades]. Del nivel 1 al 2 pide [costo], y cada nivel siguiente, [aumento] más.
 * [icono] es un emoji. [rangos] va del nivel más bajo al más alto.
 */
data class Habilidad(
    val id: Long = 0,
    val nombre: String,
    val icono: String,
    val color: ColorEvento,
    val actividades: Set<Long> = emptySet(),
    val atributos: Set<Long> = emptySet(),
    val costo: Int,
    val aumento: Int,
    val rangos: List<Rango> = emptyList(),
)

/** Una cualidad del personaje, como la fuerza. Vale la suma de los niveles de sus habilidades. */
data class Atributo(val id: Long = 0, val nombre: String, val icono: String)

/** Algo real que la persona se permite a cambio de monedas. */
data class Premio(val id: Long = 0, val nombre: String, val icono: String, val precio: Int)

/** Un premio canjeado. Guarda lo que costó ese día: cambiar o borrar el premio no la toca. */
data class Compra(val id: Long = 0, val nombre: String, val icono: String, val precio: Int, val dia: LocalDate)

/** [vidaDesde] es el día en que se encendió la vida, o null si está apagada. [dano] es lo que quita un fallo. */
data class Personaje(
    val nombre: String = "",
    val avatar: String = "🧙",
    val sonido: Boolean = true,
    val vidaDesde: LocalDate? = null,
    val dano: Int = 10,
)
