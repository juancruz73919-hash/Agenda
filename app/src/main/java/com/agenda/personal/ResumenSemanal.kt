package com.agenda.personal

import android.content.res.Resources
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.Avance
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.Logro
import com.agenda.personal.datos.Mision
import java.time.LocalDate

/** Cuántos nombres se escriben en la notificación antes de resumir el resto. */
private const val NOMBRES_EN_EL_AVISO = 3

/** Una racha viva al terminar la semana. */
data class RachaDeSemana(val nombre: String, val dias: Int)

/**
 * Lo logrado en una semana, de domingo a sábado. No tiene dinero ni datos de salud: así la notificación,
 * que se lee sin desbloquear el celular, no puede mostrar nada de los módulos protegidos.
 */
data class ResumenSemanal(
    val rango: Rango,
    val generales: Generales,
    /** Los mismos días de la semana anterior, o null si aún no había datos. */
    val anteriores: Generales?,
    /** El día con más tiempo registrado, o null si no hubo ninguno. */
    val mejorDia: Pair<LocalDate, Long>?,
    /** A lo que se dedicó más tiempo. La categoría null es "sin categoría". */
    val categoria: Pair<CategoriaTiempo?, Long>?,
    /** De la más larga a la más corta, desde dos días. */
    val rachas: List<RachaDeSemana>,
    /** El nivel general al terminar la semana, y cuántos se subieron en ella. */
    val nivel: Int,
    val nivelesSubidos: Int,
    val misionesCumplidas: Int,
    val misiones: Int,
    /** Los nombres de los logros conseguidos en la semana. */
    val logros: List<String>,
    /** Las tareas y subtareas de proyectos que se hicieron. */
    val pasos: Int,
    val proyectosTerminados: List<String>,
) {
    /** Si se hizo algo. Una semana sin nada no se anuncia. */
    val hayAlgo: Boolean
        get() = generales.segundos > 0 || generales.completadas > 0 || pasos > 0 || logros.isNotEmpty()
}

/** De dónde salen los resúmenes. Como las estadísticas, nada se guarda: corregir un día corrige su semana. */
class ResumenesSemanales(
    private val estadisticas: Estadisticas,
    private val actividades: List<Actividad>,
    private val registros: Map<Long, List<ActivityLog>>,
    private val misiones: List<Mision>,
    private val logros: List<Logro>,
    private val avances: Map<Long, List<Avance>>,
    private val proyectos: List<EstadoProyecto>,
    /** La experiencia de los entrenamientos, como en [Progreso]. */
    private val extras: Map<Long, Map<LocalDate, Long>> = emptyMap(),
) {
    private val hoy = estadisticas.hoy

    /** El domingo de la semana que conviene mostrar primero: la última completa que tenga datos o, si no, esta. */
    val semanaInicial: LocalDate = run {
        val esta = hoy.inicioDeSemana()
        if (estadisticas.primerDia != null && estadisticas.primerDia < esta) esta.minusWeeks(1) else esta
    }

    /** El de la semana que empieza el [domingo]. La actual llega hasta hoy. */
    fun de(domingo: LocalDate): ResumenSemanal {
        val rango = Periodo.SEMANA.rango(domingo, hoy)
        val previo = Periodo.SEMANA.anterior(rango)
        val elementos = estadisticas.elementos(rango)
        val alTerminar = progreso(rango.hasta)
        val pasos = proyectos.flatMap { it.tareas }.flatMap { it.pasos }
        return ResumenSemanal(
            rango = rango,
            generales = estadisticas.generales(rango),
            anteriores = estadisticas.primerDia?.takeIf { it <= previo.hasta }?.let { estadisticas.generales(previo) },
            mejorDia = elementos.segundosPorDia(rango.dias).maxByOrNull { it.second }?.takeIf { it.second > 0 },
            categoria = elementos.porCategoria().firstOrNull(),
            rachas = rachas(rango.hasta),
            nivel = alTerminar.general.numero,
            nivelesSubidos = (alTerminar.general.numero - progreso(domingo.minusDays(1)).general.numero).coerceAtLeast(0),
            misionesCumplidas = alTerminar.misiones.count { it.cumplida },
            misiones = alTerminar.misiones.size,
            logros = alTerminar.logros.filter { it.conseguido != null && it.conseguido in rango }.map { it.logro.nombre },
            pasos = pasos.count { it.hecha != null && it.hecha in rango },
            proyectosTerminados = proyectos.filter { it.terminadoEl?.let { dia -> dia in rango } == true }
                .map { it.proyecto.nombre },
        )
    }

    fun elementos(rango: Rango): List<Elemento> = estadisticas.elementos(rango)

    private operator fun Rango.contains(dia: LocalDate) = dia in desde..hasta

    /** El progreso como estaba al terminar el día [hasta], con las misiones que había, aunque después se quitaran. */
    private fun progreso(hasta: LocalDate) = Progreso(
        actividades = actividades,
        registros = registros,
        misiones = misiones.filter { it.desde <= hasta }
            .map { if (it.hasta != null && it.hasta > hasta) it.copy(hasta = null) else it },
        logros = logros,
        avances = avances,
        hoy = hasta,
        extras = extras,
    )

    private fun rachas(hasta: LocalDate): List<RachaDeSemana> {
        // Visto desde el día siguiente, para que un fallo del último día ya cuente. Hoy aún se puede cumplir.
        val desde = minOf(hasta.plusDays(1), hoy)
        return actividades.map { actividad ->
            val suyos = registros[actividad.id].orEmpty().filter { it.dia <= hasta }
            RachaDeSemana(actividad.nombre, actividad.rachas(suyos, desde).currentStreak)
        }.filter { it.dias >= 2 }.sortedByDescending { it.dias }
    }
}

/** El texto de la notificación: primero las cifras, que es lo que se ve sin desplegarla. */
fun ResumenSemanal.enTexto(recursos: Resources): String {
    fun nombres(lista: List<String>) = lista.take(NOMBRES_EN_EL_AVISO).joinToString() +
        if (lista.size > NOMBRES_EN_EL_AVISO) "…" else ""
    val cifras = listOfNotNull(
        generales.segundos.takeIf { it > 0 }?.let(::duracionCorta),
        generales.completadas.takeIf { it > 0 }
            ?.let { recursos.getQuantityString(R.plurals.semana_completadas, it, it) },
        generales.cumplimiento.porcentaje?.let { recursos.getString(R.string.semana_cumplimiento, it) },
    ).joinToString(" · ")
    return listOfNotNull(
        cifras.ifEmpty { null },
        logros.takeIf { it.isNotEmpty() }?.let { recursos.getString(R.string.semana_logros, nombres(it)) },
        nivel.takeIf { nivelesSubidos > 0 }?.let { recursos.getString(R.string.semana_subiste, it) },
        misiones.takeIf { misionesCumplidas > 0 }
            ?.let { recursos.getString(R.string.semana_misiones, misionesCumplidas, it) },
        rachas.firstOrNull()?.let {
            recursos.getString(
                R.string.semana_racha, it.nombre, recursos.getQuantityString(R.plurals.dias_racha, it.dias, it.dias),
            )
        },
        proyectosTerminados.takeIf { it.isNotEmpty() }
            ?.let { recursos.getString(R.string.semana_proyectos, nombres(it)) },
        pasos.takeIf { it > 0 }?.let { recursos.getQuantityString(R.plurals.semana_pasos, it, it) },
    ).joinToString("\n")
}
