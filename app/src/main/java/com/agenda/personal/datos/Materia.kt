package com.agenda.personal.datos

/**
 * Una materia de un semestre. [periodo] es el año por diez más el número del periodo: 20262 es 2026-2.
 * [creditos] es lo que pesa en el promedio; con 0 no lo cambia. Sin [faltasPermitidas] no hay un límite.
 */
data class Materia(
    val id: Long = 0,
    val nombre: String,
    val color: ColorEvento = ColorEvento.AZUL,
    val creditos: Int,
    val periodo: Int,
    val faltasPermitidas: Int? = null,
)

/** Los nombres se guardan en la base de datos: no renombrarlos. */
enum class TipoEvaluacion { PARCIAL, ENTREGA, QUIZ, OTRO }

/**
 * Algo que se califica en una materia. [porcentaje] y [nota] van en centésimas: 3000 es 30 % y 450 es 4,5.
 * Sin [nota] es que aún no se la han dado. La fecha y la alarma viven solo en su [evento] del
 * calendario, así que moverlo allí también la mueve aquí.
 */
data class Evaluacion(
    val id: Long = 0,
    val materiaId: Long,
    val nombre: String,
    val tipo: TipoEvaluacion = TipoEvaluacion.PARCIAL,
    val porcentaje: Int = 0,
    val nota: Int? = null,
    val evento: Evento? = null,
)

/** De 0 a [maxima], y se aprueba desde [aprueba]. En centésimas, como las notas. */
data class Escala(val maxima: Int = 500, val aprueba: Int = 300)
