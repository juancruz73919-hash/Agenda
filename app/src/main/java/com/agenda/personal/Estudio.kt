package com.agenda.personal

import com.agenda.personal.datos.Ficha
import com.agenda.personal.datos.Mazo
import com.agenda.personal.datos.TipoEvaluacion
import java.io.Serializable
import java.time.LocalDate
import kotlin.random.Random

/** Cuántas tarjetas distintas tiene una tanda de repaso. */
const val FICHAS_POR_TANDA = 20

/** Cuántos días antes de un parcial vuelven a salir todas las del mazo. */
const val DIAS_REPASO_FINAL = 3L

/** El intervalo más largo entre dos repasos. */
private const val INTERVALO_MAXIMO = 180

/** Qué tan bien se supo una respuesta. */
enum class Recuerdo { NO, CON_ESFUERZO, SI }

/** Si la última vez se supo la respuesta. */
val Ficha.sabida: Boolean get() = ultimo != null && intervalo > 0

/** El día en que toca repasarla, según lo bien que se supo. Null si es nueva. */
val Ficha.proxima: LocalDate? get() = ultimo?.plusDays(intervalo.toLong())

/**
 * Si hoy hay que repasarla. Las nuevas, siempre. En los días antes del [parcial] tocan todas las que no
 * se hayan visto en ese tramo, aunque por su intervalo faltara más.
 */
fun Ficha.toca(hoy: LocalDate, parcial: LocalDate?): Boolean {
    val visto = ultimo ?: return true
    if (proxima!! <= hoy) return true
    val repasoFinal = parcial?.minusDays(DIAS_REPASO_FINAL) ?: return false
    return hoy in repasoFinal..parcial && visto < repasoFinal
}

/**
 * Cómo queda la tarjeta después de responderla [hoy]. Cada acierto aleja más el siguiente repaso: 1 día,
 * 3, 8, 20, 50… Lo que cuesta vuelve al mismo plazo y lo que no se sabe empieza de nuevo. Repasarla antes
 * de tiempo no la aleja más.
 */
fun Ficha.respondida(recuerdo: Recuerdo, hoy: LocalDate): Ficha {
    val anticipada = proxima?.let { it > hoy } ?: false
    val nuevo = when {
        recuerdo == Recuerdo.NO -> 0
        intervalo == 0 -> 1
        recuerdo == Recuerdo.CON_ESFUERZO || anticipada -> intervalo
        intervalo == 1 -> 3
        else -> (intervalo * 5 + 1) / 2
    }
    return copy(ultimo = hoy, intervalo = nuevo.coerceAtMost(INTERVALO_MAXIMO))
}

/** Un mazo con sus tarjetas y el parcial para el que se prepara, si su materia tiene uno con fecha. */
data class EstadoMazo(val mazo: Mazo, val fichas: List<Ficha>, val parcial: FechaEvaluacion?, val hoy: LocalDate) {
    val porRepasar: List<Ficha> = fichas.filter { it.toca(hoy, parcial?.evento?.fecha) }
    val sabidas: Int = fichas.count { it.sabida }
}

/** Primero los mazos con el parcial más cercano y luego los demás, por nombre. Una entrega no se estudia. */
fun estadosDeMazos(mazos: List<Mazo>, fichas: List<Ficha>, materias: List<EstadoMateria>, hoy: LocalDate): List<EstadoMazo> {
    val porMazo = fichas.groupBy { it.mazoId }
    val parciales = materias.proximas(hoy).filter { it.evaluacion.tipo != TipoEvaluacion.ENTREGA }
    return mazos.map { mazo ->
        EstadoMazo(mazo, porMazo[mazo.id].orEmpty(), parciales.find { it.materia.id == mazo.materiaId }, hoy)
    }.sortedBy { it.parcial?.evento?.fecha ?: LocalDate.MAX }
}

/** Una tanda: primero las ya vistas, de la más atrasada a la menos, y luego las nuevas, en su orden. */
fun List<Ficha>.tanda(azar: Random = Random): List<Long> {
    val (nuevas, vistas) = partition { it.ultimo == null }
    return (vistas.shuffled(azar).sortedBy { it.proxima } + nuevas).take(FICHAS_POR_TANDA).map { it.id }
}

/** Un repaso en marcha. Lo que no se sabe vuelve al final de la [cola], hasta que se sepa. */
data class Repaso(val cola: List<Long>, val total: Int = cola.size, val falladas: Set<Long> = emptySet()) :
    Serializable {
    val actual: Long? get() = cola.firstOrNull()
    val hechas: Int get() = total - cola.size

    fun responder(recuerdo: Recuerdo): Repaso {
        val id = cola.first()
        val resto = cola.drop(1)
        return if (recuerdo == Recuerdo.NO) copy(cola = resto + id, falladas = falladas + id) else copy(cola = resto)
    }

    /** Sin las que se borraron mientras tanto. */
    fun soloCon(existen: Set<Long>): Repaso =
        if (cola.all { it in existen }) this else cola.filter { it in existen }.let { copy(cola = it, total = hechas + it.size) }
}
