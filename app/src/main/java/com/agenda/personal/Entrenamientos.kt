package com.agenda.personal

import com.agenda.personal.datos.Ejercicio
import com.agenda.personal.datos.Entrenamiento
import com.agenda.personal.datos.Serie
import com.agenda.personal.datos.TipoEjercicio
import com.agenda.personal.datos.UnidadPeso
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** La experiencia que un entrenamiento suma a su actividad, aparte de la de su tiempo. */
const val XP_SERIE = 2
const val XP_RECORD = 15

/** Con más repeticiones, la fórmula de la máxima exagera. */
private const val REPETICIONES_FIABLES = 12

/** Un entrenamiento de más de esto casi siempre es que se olvidó terminarlo. */
const val MINUTOS_MAXIMOS = 600

/** Lo que se levantaría una sola vez, en gramos, según la fórmula de Epley. */
fun Serie.maximaEstimada(): Int =
    if (cantidad <= 1) gramos else (gramos * (1 + minOf(cantidad, REPETICIONES_FIABLES) / 30.0)).roundToInt()

/** Lo mejor que se ha hecho en un ejercicio. Cada dato puede venir de una serie distinta. */
data class Marcas(val gramos: Int, val maxima: Int, val cantidad: Int)

fun List<Serie>.marcas(): Marcas? = if (isEmpty()) {
    null
} else {
    Marcas(maxOf { it.gramos }, maxOf { it.maximaEstimada() }, maxOf { it.cantidad })
}

/** Lo que se hizo de un ejercicio en un entrenamiento. */
data class Vez(val entrenamiento: Entrenamiento, val series: List<Serie>)

/**
 * Los récords y la experiencia, calculados del historial: corregir o borrar un entrenamiento los corrige.
 * La primera vez que se hace un ejercicio no es récord, porque no hay con qué compararla.
 */
class HistorialGym(entrenamientos: List<Entrenamiento>, ejercicios: List<Ejercicio>) {
    /** Del más antiguo al más nuevo. */
    private val enOrden = entrenamientos.sortedWith(ORDEN)
    private val tipos = ejercicios.associate { it.id to it.tipo }

    /** Cada vez que se hizo cada ejercicio, de la más antigua a la más nueva. */
    private val veces: Map<Long, List<Vez>> = enOrden
        .flatMap { uno -> uno.ejercicios.filter { it.series.isNotEmpty() }.map { it.ejercicioId to Vez(uno, it.series) } }
        .groupBy({ it.first }, { it.second })

    /** Las series que fueron récord, por su id. */
    val records: Set<Long>

    /** Cuántos ejercicios tuvieron récord en cada entrenamiento. */
    val recordsPorEntrenamiento: Map<Long, Int>

    init {
        val series = mutableSetOf<Long>()
        val cuantos = mutableMapOf<Long, Int>()
        veces.forEach { (ejercicioId, suyas) ->
            val tipo = tipos[ejercicioId] ?: return@forEach
            var antes: Marcas? = null
            suyas.forEach { vez ->
                val nuevas = antes?.let { vez.series.superan(it, tipo) }.orEmpty()
                if (nuevas.isNotEmpty()) {
                    series += nuevas.map { it.id }
                    cuantos.merge(vez.entrenamiento.id, 1, Int::plus)
                }
                antes = listOfNotNull(antes, vez.series.marcas()).reduce { a, b ->
                    Marcas(maxOf(a.gramos, b.gramos), maxOf(a.maxima, b.maxima), maxOf(a.cantidad, b.cantidad))
                }
            }
        }
        records = series
        recordsPorEntrenamiento = cuantos
    }

    fun de(ejercicioId: Long): List<Vez> = veces[ejercicioId].orEmpty()

    fun marcas(ejercicioId: Long): Marcas? = de(ejercicioId).flatMap { it.series }.marcas()

    /** La vez anterior a ese [entrenamiento]. */
    fun anterior(ejercicioId: Long, entrenamiento: Entrenamiento): Vez? =
        de(ejercicioId).lastOrNull { ORDEN.compare(it.entrenamiento, entrenamiento) < 0 }

    fun experiencia(entrenamiento: Entrenamiento): Int = if (entrenamiento.enCurso) {
        0
    } else {
        entrenamiento.series * XP_SERIE + (recordsPorEntrenamiento[entrenamiento.id] ?: 0) * XP_RECORD
    }

    /** La experiencia de cada día, por actividad. Lo que está en curso todavía no cuenta. */
    fun experiencia(): Map<Long, Map<LocalDate, Long>> = enOrden
        .filter { it.actividadId != null && !it.enCurso }
        .groupBy { it.actividadId!! }
        .mapValues { (_, suyos) ->
            suyos.groupBy { it.dia }.mapValues { (_, delDia) -> delDia.sumOf { experiencia(it).toLong() } }
        }
}

private val ORDEN = compareBy<Entrenamiento>({ it.inicio }, { it.id })

/** Las series que mejoran algo de [antes]. Si varias lo hacen, solo las mejores. */
private fun List<Serie>.superan(antes: Marcas, tipo: TipoEjercicio): List<Serie> {
    fun mejores(previo: Int, valor: (Serie) -> Int): List<Serie> {
        val mejor = maxBy(valor)
        return if (valor(mejor) > previo) listOf(mejor) else emptyList()
    }
    return if (tipo == TipoEjercicio.PESO) {
        (mejores(antes.gramos) { it.gramos } + mejores(antes.maxima) { it.maximaEstimada() }).distinct()
    } else {
        mejores(antes.cantidad) { it.cantidad }
    }
}

/** Un peso en centésimas de la unidad, para escribirlo o dibujarlo. */
fun UnidadPeso.centesimas(gramos: Int): Long = (gramos * 100 / this.gramos).roundToLong()

/** Lo contrario de [centesimas]. */
fun UnidadPeso.enGramos(centesimas: Long): Int = (centesimas * gramos / 100).roundToInt()

/** Por ejemplo "62,5 kg". */
fun UnidadPeso.formato(gramos: Int): String = "${enDecimal(centesimas(gramos))} $simbolo"

/** Por ejemplo "62,5 kg × 8", "12 rep." o "1:30". */
fun Serie.enTexto(ejercicio: Ejercicio): String = when (ejercicio.tipo) {
    TipoEjercicio.PESO -> "${ejercicio.unidad.formato(gramos)} × $cantidad"
    TipoEjercicio.REPETICIONES -> "$cantidad rep."
    TipoEjercicio.TIEMPO -> formatoReloj(cantidad.toLong())
}
