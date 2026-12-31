package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.Regla
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class EstadoDia {
    HECHO,

    /** Tocaba y no se hizo, pero la gracia salvó la racha. */
    PERDONADO,
    FALLO,
    DESCANSO,

    /** Hoy, mientras aún se puede cumplir. */
    PENDIENTE,

    /** No tocaba. */
    LIBRE,
}

/** Días cumplidos de los que tocaban, por ejemplo 22 de 25. */
data class CompletionRate(val hechos: Int, val total: Int) {
    val porcentaje: Int? get() = if (total == 0) null else Math.round(hechos * 100f / total)
}

data class StreakStats(
    val currentStreak: Int,
    val bestStreak: Int,
    val weeklyCompletionRate: CompletionRate,
    val monthlyCompletionRate: CompletionRate,
    /** Estado de cada día desde el primero que cuenta hasta hoy. */
    val dias: Map<LocalDate, EstadoDia>,
)

/** Rachas de la actividad según sus registros. Se recalculan enteras, así que editar ayer basta. */
fun Actividad.rachas(registros: Collection<ActivityLog>, hoy: LocalDate): StreakStats {
    val hechos = registros.filter { it.completado(reglaDe(it.dia)) }.mapTo(HashSet()) { it.dia }
    val descansos = registros.filter { it.marca == Marca.DESCANSO }.mapTo(HashSet()) { it.dia }
    val desde = minOf(creada, hechos.minOrNull() ?: creada)
    return calcularRachas(desde, hoy, hechos, descansos, ::reglaDe)
}

/**
 * Función pura: recorre los días de [desde] a [hoy] una sola vez.
 *
 * - Un día hecho suma 1. Uno hecho sin que tocara se ve en el historial, pero no suma ni cuenta en el %.
 * - Los días que no tocan, los de descanso y hoy mientras esté pendiente no suman, ni rompen, ni bajan el %.
 * - Un fallo se perdona si el último perdón fue hace al menos [Regla.graciaDias] días. La racha sigue
 *   sin sumar, y en el % sí cuenta como fallo.
 */
fun calcularRachas(
    desde: LocalDate,
    hoy: LocalDate,
    hechos: Set<LocalDate>,
    descansos: Set<LocalDate>,
    regla: (LocalDate) -> Regla,
): StreakStats {
    val dias = LinkedHashMap<LocalDate, EstadoDia>()
    val inicioSemana = hoy.inicioDeSemana()
    val inicioMes = hoy.withDayOfMonth(1)
    var semana = CompletionRate(0, 0)
    var mes = CompletionRate(0, 0)
    var actual = 0
    var mejor = 0
    var ultimoPerdon: LocalDate? = null

    var dia = desde
    while (dia <= hoy) {
        val vigente = regla(dia)
        val toca = dia.dayOfWeek in vigente.dias
        val estado = when {
            dia in hechos -> EstadoDia.HECHO
            dia in descansos -> EstadoDia.DESCANSO
            !toca -> EstadoDia.LIBRE
            dia == hoy -> EstadoDia.PENDIENTE
            actual > 0 && hayGracia(vigente.graciaDias, ultimoPerdon, dia) -> EstadoDia.PERDONADO
            else -> EstadoDia.FALLO
        }
        dias[dia] = estado

        val cumplido = estado == EstadoDia.HECHO && toca
        when {
            cumplido -> actual++
            estado == EstadoDia.PERDONADO -> ultimoPerdon = dia
            estado == EstadoDia.FALLO -> actual = 0
        }
        mejor = maxOf(mejor, actual)

        if (cumplido || estado == EstadoDia.PERDONADO || estado == EstadoDia.FALLO) {
            if (dia >= inicioSemana) semana = semana.sumar(cumplido)
            if (dia >= inicioMes) mes = mes.sumar(cumplido)
        }
        dia = dia.plusDays(1)
    }
    return StreakStats(actual, mejor, semana, mes, dias)
}

private fun hayGracia(graciaDias: Int, ultimoPerdon: LocalDate?, dia: LocalDate) =
    graciaDias > 0 &&
        (ultimoPerdon == null || ChronoUnit.DAYS.between(ultimoPerdon, dia) >= graciaDias)

private fun CompletionRate.sumar(cumplido: Boolean) =
    CompletionRate(hechos + if (cumplido) 1 else 0, total + 1)
