package com.agenda.personal.datos

import java.time.LocalDate

/** Lo que pide una misión en una semana. Los nombres se guardan en la base de datos: no renombrarlos. */
enum class MedidaMision { DIAS, MINUTOS }

/**
 * Un reto que se repite cada semana, de domingo a sábado, desde la que empieza en [desde] y hasta
 * antes de la que empieza en [hasta] (null: sigue en pie).
 */
data class Mision(
    val id: Long = 0,
    val actividadId: Long,
    val medida: MedidaMision,
    val cantidad: Int,
    val desde: LocalDate,
    val hasta: LocalDate? = null,
)

/** Cómo se mide un logro. Los nombres se guardan en la base de datos: no renombrarlos. */
enum class MedidaLogro {
    /** Días cumplidos. */
    DIAS,
    HORAS,

    /** Días cumplidos seguidos, con las mismas reglas de la racha. */
    RACHA,
    NIVEL,

    /** Algo que la app no puede ver, como libros leídos: suma los [Avance] que anota la persona. */
    MANUAL,
}

/**
 * Una meta que se pone la persona, y el logro que queda al alcanzarla. Que se consiguió no se guarda:
 * sale del historial.
 * [actividadId] null es cualquier actividad. [unidad] solo se usa en [MedidaLogro.MANUAL].
 * [desde] null cuenta todo el historial. Lo hecho después de [hasta] ya no cuenta.
 */
data class Logro(
    val id: Long = 0,
    val nombre: String,
    val color: ColorEvento = ColorEvento.AMARILLO,
    val medida: MedidaLogro,
    val actividadId: Long? = null,
    val cantidad: Int,
    val unidad: String = "",
    val desde: LocalDate? = null,
    val hasta: LocalDate? = null,
)

/** Lo que se anotó a mano para un logro de [MedidaLogro.MANUAL]. */
data class Avance(val id: Long = 0, val logroId: Long, val dia: LocalDate, val cantidad: Int)
