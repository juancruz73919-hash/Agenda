package com.agenda.personal.datos

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Una clase fija: se repite cada semana, el mismo [dia] y a la misma hora, entre las [FechasPeriodo] de su
 * materia. [inicio] y [fin] son minutos desde la medianoche.
 */
data class Clase(
    val id: Long = 0,
    val materiaId: Long,
    val dia: DayOfWeek,
    override val inicio: Int,
    override val fin: Int,
    val salon: String = "",
) : Tramo

/** El primer y el último día de clases de un periodo, ambos incluidos. */
data class FechasPeriodo(val desde: LocalDate, val hasta: LocalDate)

/** Los nombres se guardan en la base de datos: no renombrarlos. */
enum class MarcaClase { FALTE, NO_HUBO }

/**
 * Lo que pasó con la clase de una [fecha]; sin una, se da por hecho que la persona fue. [claseId] es null si
 * esa clase se quitó del horario: la falta sigue contando en su materia.
 */
data class MarcaDeClase(
    val id: Long = 0,
    val materiaId: Long,
    val claseId: Long?,
    val fecha: LocalDate,
    val marca: MarcaClase,
)
