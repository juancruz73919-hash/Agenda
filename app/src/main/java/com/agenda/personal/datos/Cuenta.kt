package com.agenda.personal.datos

import java.io.Serializable
import java.time.LocalDate

/** Los nombres se guardan en la base de datos: no renombrarlos. */
enum class TipoCuenta { EXAMEN, VIAJE, CUMPLEANOS, OTRO }

/** Los días antes entre los que se elige cuándo avisar. 0 es el mismo día. */
val DIAS_DE_AVISO = listOf(30, 7, 3, 1, 0)

/**
 * Una cuenta regresiva. Si es la de un evento del calendario tiene [eventoId], y su título, fecha, hora y
 * color son los de ese evento: aquí solo se leen. [minuto] es la hora, o null si es de todo el día.
 * Con [anual] vuelve a empezar cada año. [desde] es cuándo se empezó a contar.
 * Avisa [diasDeAviso] días antes, a la hora [minutoDeAviso], si está [avisar].
 */
data class Cuenta(
    val id: Long = 0,
    val eventoId: Long? = null,
    val titulo: String,
    val fecha: LocalDate,
    val minuto: Int? = null,
    val color: ColorEvento = ColorEvento.LAVANDA,
    val tipo: TipoCuenta = TipoCuenta.OTRO,
    val anual: Boolean = false,
    val destacada: Boolean = false,
    val desde: LocalDate,
    val avisar: Boolean = true,
    val diasDeAviso: Set<Int> = setOf(7, 1, 0),
    val minutoDeAviso: Int = 9 * 60,
) : Serializable
