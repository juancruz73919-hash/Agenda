package com.agenda.personal.datos

import java.io.Serializable
import java.time.LocalDate

const val MINUTOS_DEL_DIA = 24 * 60

/** Los nombres se guardan en la base de datos: no renombrarlos. */
enum class ColorEvento { AZUL, ROJO, AMARILLO, LAVANDA, VERDE }

/** Un trozo del día, en minutos desde la medianoche. [fin] puede ser [MINUTOS_DEL_DIA]. */
interface Tramo {
    val inicio: Int
    val fin: Int
}

/**
 * Un evento de la agenda. [inicio] y [fin] son minutos desde la medianoche;
 * [fin] puede ser [MINUTOS_DEL_DIA]. Con [todoElDia] las horas no se muestran.
 * El [id] es 0 mientras no se ha guardado.
 * [cuentaRegresiva] es que se cuentan los días que faltan; se cambia con [AlmacenEventos.contarDias].
 * [omitido] es que la persona marcó que no lo hizo; se cambia con [AlmacenEventos.marcarOmitido].
 */
data class Evento(
    val id: Long = 0,
    val titulo: String = "",
    val fecha: LocalDate,
    override val inicio: Int,
    override val fin: Int,
    val todoElDia: Boolean = false,
    val color: ColorEvento = ColorEvento.AZUL,
    val notas: String = "",
    val alarma: Alarma? = null,
    val categoria: CategoriaTiempo? = null,
    val omitido: Boolean = false,
    val cuentaRegresiva: Boolean = false,
) : Tramo, Serializable
