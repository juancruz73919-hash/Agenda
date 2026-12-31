package com.agenda.personal.datos

import java.io.Serializable
import java.time.LocalDate

const val MINUTOS_DEL_DIA = 24 * 60

/** Los nombres se guardan en la base de datos: no renombrarlos. */
enum class ColorEvento { AZUL, ROJO, AMARILLO, LAVANDA, VERDE }

/**
 * Un evento de la agenda. [inicio] y [fin] son minutos desde la medianoche;
 * [fin] puede ser [MINUTOS_DEL_DIA]. Con [todoElDia] las horas no se muestran.
 * El [id] es 0 mientras no se ha guardado.
 */
data class Evento(
    val id: Long = 0,
    val titulo: String = "",
    val fecha: LocalDate,
    val inicio: Int,
    val fin: Int,
    val todoElDia: Boolean = false,
    val color: ColorEvento = ColorEvento.AZUL,
    val notas: String = "",
    val alarma: Alarma? = null,
) : Serializable
