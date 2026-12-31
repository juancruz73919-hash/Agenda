package com.agenda.personal

import com.agenda.personal.datos.Escala
import com.agenda.personal.datos.Evaluacion
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Materia
import java.time.LocalDate

/** El 100 %, en centésimas. */
const val TODO = 10_000

/** Desde aquí la materia se da por terminada: tres notas del 33 % suman 99, no 100. */
private const val CASI_TODO = 9_900

/** Cómo va una materia frente a la nota con la que se aprueba. */
sealed interface Situacion {
    data object SinNotas : Situacion
    data object Aprobada : Situacion
    data object Perdida : Situacion

    /** Aún no termina, pero ya aprueba aunque saque 0 en lo que falta. */
    data object Asegurada : Situacion

    /** Aún no termina, pero no llega ni con la nota máxima en lo que falta. */
    data object NoAlcanza : Situacion

    /** Aprueba si promedia al menos [nota] en el [porcentaje] que falta. */
    data class Necesita(val nota: Int, val porcentaje: Int) : Situacion
}

/** Una materia con sus evaluaciones. Todo se calcula con enteros, en centésimas. */
data class EstadoMateria(val materia: Materia, val evaluaciones: List<Evaluacion>, val escala: Escala) {
    private val calificadas = evaluaciones.filter { it.nota != null }
    private val puntos = calificadas.sumOf { it.nota!!.toLong() * it.porcentaje }

    /** El porcentaje de la materia que ya tiene nota. */
    val evaluado: Int = calificadas.sumOf { it.porcentaje }
    val terminada: Boolean = evaluado >= CASI_TODO

    /** El de lo calificado hasta ahora, sin redondear hacia arriba. Null si nada con porcentaje tiene nota. */
    val promedio: Int? = if (evaluado == 0) null else (puntos / evaluado).toInt()

    val situacion: Situacion = when {
        promedio == null -> Situacion.SinNotas
        terminada -> if (promedio >= escala.aprueba) Situacion.Aprobada else Situacion.Perdida
        else -> {
            val resto = TODO - evaluado
            val faltan = escala.aprueba.toLong() * TODO - puntos
            // Hacia arriba: con la nota que se muestra tiene que alcanzar.
            val nota = (faltan + resto - 1) / resto
            when {
                faltan <= 0 -> Situacion.Asegurada
                nota > escala.maxima -> Situacion.NoAlcanza
                else -> Situacion.Necesita(nota.toInt(), resto)
            }
        }
    }

    /** Lo que se puede repartir todavía, sin contar la evaluación [salvo]. */
    fun disponible(salvo: Long): Int = TODO - evaluaciones.filter { it.id != salvo }.sumOf { it.porcentaje }
}

/** El promedio de las materias que ya tienen notas, según sus créditos. */
fun List<EstadoMateria>.promedio(): Int? {
    val conNotas = filter { it.promedio != null }
    val creditos = conNotas.sumOf { it.materia.creditos }
    return if (creditos == 0) null else conNotas.sumOf { it.promedio!! * it.materia.creditos } / creditos
}

/** Una evaluación con fecha que aún no tiene nota. */
data class FechaEvaluacion(val materia: Materia, val evaluacion: Evaluacion, val evento: Evento)

/** Las que vienen desde [hoy], de la más cercana a la más lejana. */
fun List<EstadoMateria>.proximas(hoy: LocalDate): List<FechaEvaluacion> = flatMap { estado ->
    estado.evaluaciones.mapNotNull { evaluacion ->
        evaluacion.evento
            ?.takeIf { it.fecha >= hoy && evaluacion.nota == null }
            ?.let { FechaEvaluacion(estado.materia, evaluacion, it) }
    }
}.sortedWith(compareBy({ it.evento.fecha }, { if (it.evento.todoElDia) 0 else it.evento.inicio }))

/** El periodo de esta fecha: el 1 hasta junio y el 2 desde julio. */
fun LocalDate.periodo(): Int = year * 10 + if (monthValue <= 6) 1 else 2

/** Por ejemplo "2026-2". */
fun nombreDelPeriodo(periodo: Int): String = "${periodo / 10}-${periodo % 10}"

/** Una nota o un porcentaje para leer, con un decimal al menos si [conDecimal]: "4,0", "3,75", "30". */
fun centesimas(valor: Int, conDecimal: Boolean = true): String {
    val resto = valor % 100
    val fraccion = when {
        resto == 0 -> if (conDecimal) ",0" else ""
        resto % 10 == 0 -> ",${resto / 10}"
        else -> "," + resto.toString().padStart(2, '0')
    }
    return "${valor / 100}$fraccion"
}
