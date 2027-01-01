package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.Avance
import com.agenda.personal.datos.Logro
import com.agenda.personal.datos.MedidaLogro
import com.agenda.personal.datos.MedidaMision
import com.agenda.personal.datos.Mision
import java.time.LocalDate

/** Lo que da cumplir un día, aparte de 1 punto por cada minuto con sesión. */
const val XP_DIA_CUMPLIDO = 20

/** Un día cumplido suma además los días que lleva la racha, hasta este tope. */
const val XP_RACHA_MAXIMA = 10

/** Subir del nivel 1 al 2 cuesta esto, y cada nivel siguiente cuesta [XP_MAS_POR_NIVEL] más. */
const val XP_PRIMER_NIVEL = 100
const val XP_MAS_POR_NIVEL = 50

/** El nivel que se alcanza con [xp] puntos: lleva [enNivel] de los [paraSubir] que pide el siguiente. */
data class Nivel(val numero: Int, val xp: Long, val enNivel: Long, val paraSubir: Long) {
    val fraccion: Float get() = enNivel.toFloat() / paraSubir
}

/** [costo] es lo que pide pasar al nivel 2, y [aumento], lo que se encarece cada nivel siguiente. */
fun nivelDe(xp: Long, costo: Int = XP_PRIMER_NIVEL, aumento: Int = XP_MAS_POR_NIVEL): Nivel {
    var numero = 1
    var resto = xp
    var pide = costo.toLong()
    while (resto >= pide) {
        resto -= pide
        pide += aumento
        numero++
    }
    return Nivel(numero, xp, resto, pide)
}

/** Proporcional a lo que pide, para que una misión difícil dé más que una fácil. */
val Mision.recompensa: Int
    get() = when (medida) {
        MedidaMision.DIAS -> cantidad * 10
        MedidaMision.MINUTOS -> maxOf(cantidad / 5, 1)
    }

/** Una misión en pie y cómo va esta semana, en días o en minutos. */
data class EstadoMision(val mision: Mision, val llevas: Int, val semanasCumplidas: Int) {
    val cumplida: Boolean get() = llevas >= mision.cantidad
}

/** [llevas] está en la unidad de la medida; en horas va con decimales. */
data class EstadoLogro(
    val logro: Logro,
    val llevas: Double,
    val conseguido: LocalDate?,
    /** Pasó la fecha límite sin conseguirlo. */
    val vencido: Boolean,
) {
    val fraccion: Float
        get() = if (conseguido != null) 1f else (llevas / logro.cantidad).toFloat().coerceIn(0f, 1f)
}

/** Lo que pasó en un día de una actividad. */
private class DiaDeActividad(val segundos: Long, val hecho: Boolean, val tocaba: Boolean, val fallo: Boolean)

/**
 * Niveles, misiones y logros, calculados enteros desde el historial. Nada de esto se guarda, así que
 * corregir un día pasado lo deja todo coherente, aunque eso signifique bajar de nivel.
 */
class Progreso(
    actividades: List<Actividad>,
    registros: Map<Long, List<ActivityLog>>,
    misiones: List<Mision>,
    logros: List<Logro>,
    avances: Map<Long, List<Avance>>,
    private val hoy: LocalDate,
    /** Puntos que se suman a los del tiempo y los días cumplidos: los de las series y los récords del gimnasio. */
    extras: Map<Long, Map<LocalDate, Long>> = emptyMap(),
) {
    private val dias = actividades.associate { it.id to diasDe(it, registros[it.id].orEmpty()) }

    /** Los puntos que dio cada día, por actividad. */
    private val puntos: Map<Long, Map<LocalDate, Long>>

    val misiones: List<EstadoMision>

    /** Los premios de todas las semanas cumplidas, también de las misiones terminadas. */
    val premiosDeMisiones: Long

    init {
        val porActividad = dias.mapValues { (id, suyos) -> puntosDe(suyos, extras[id].orEmpty()) }
        val estados = misiones.map { mision ->
            evaluar(mision, dias.getValue(mision.actividadId), porActividad.getValue(mision.actividadId))
        }
        this.misiones = estados.filter { it.mision.hasta == null }
        premiosDeMisiones = estados.sumOf { it.semanasCumplidas * it.mision.recompensa.toLong() }
        puntos = porActividad
    }

    val niveles: Map<Long, Nivel> = puntos.mapValues { (_, suyos) -> nivelDe(suyos.values.sum()) }

    /** Suma la experiencia de todas las actividades. */
    val general: Nivel = nivelDe(niveles.values.sumOf { it.xp })

    val logros: List<EstadoLogro> = logros.map { evaluar(it, avances[it.id].orEmpty()) }

    /** Cuántas actividades se cumplieron cada día. */
    val cumplidosPorDia: Map<LocalDate, Int> = contar { it.hecho }

    /** Cuántas actividades se fallaron cada día. Ni hoy ni lo que perdonó la gracia cuentan. */
    val fallosPorDia: Map<LocalDate, Int> = contar { it.fallo }

    private fun contar(condicion: (DiaDeActividad) -> Boolean): Map<LocalDate, Int> =
        dias.values.flatMap { suyos -> suyos.filterValues(condicion).keys }.groupingBy { it }.eachCount()

    private fun diasDe(actividad: Actividad, registros: List<ActivityLog>): Map<LocalDate, DiaDeActividad> {
        val pasados = registros.filter { it.dia <= hoy }
        val estados = actividad.rachas(pasados, hoy).dias
        val segundos = pasados.associate { it.dia to it.totalSegundos }
        return (estados.keys + segundos.keys).sorted().associateWith {
            DiaDeActividad(
                segundos = segundos[it] ?: 0,
                hecho = estados[it] == EstadoDia.HECHO,
                tocaba = it.dayOfWeek in actividad.reglaDe(it).dias,
                fallo = estados[it] == EstadoDia.FALLO,
            )
        }
    }

    private fun puntosDe(
        dias: Map<LocalDate, DiaDeActividad>,
        extras: Map<LocalDate, Long>,
    ): MutableMap<LocalDate, Long> {
        val puntos = LinkedHashMap<LocalDate, Long>()
        val rachas = rachaPorDia(dias)
        dias.forEach { (fecha, dia) ->
            val porCumplir = when {
                !dia.hecho -> 0
                dia.tocaba -> XP_DIA_CUMPLIDO + minOf(rachas.getValue(fecha), XP_RACHA_MAXIMA)
                else -> XP_DIA_CUMPLIDO
            }
            puntos[fecha] = dia.segundos / 60 + porCumplir
        }
        extras.forEach { (fecha, xp) -> if (fecha <= hoy) puntos[fecha] = (puntos[fecha] ?: 0) + xp }
        return puntos
    }

    /** La racha con la que terminó cada día, contando solo desde el primero de [dias]. */
    private fun rachaPorDia(dias: Map<LocalDate, DiaDeActividad>): Map<LocalDate, Int> {
        var racha = 0
        return dias.mapValues { (_, dia) ->
            if (dia.hecho && dia.tocaba) racha++ else if (dia.fallo) racha = 0
            racha
        }
    }

    /** Cuenta las semanas de la misión y suma en [puntos] su recompensa, el día en que se cumplió. */
    private fun evaluar(
        mision: Mision,
        dias: Map<LocalDate, DiaDeActividad>,
        puntos: MutableMap<LocalDate, Long>,
    ): EstadoMision {
        var llevas = 0
        var cumplidas = 0
        var semana = mision.desde
        while (semana <= hoy && (mision.hasta == null || semana < mision.hasta)) {
            var segundos = 0L
            var hechos = 0
            var cumplida = false
            for (n in 0L..6L) {
                val fecha = semana.plusDays(n)
                val dia = dias[fecha] ?: continue
                segundos += dia.segundos
                if (dia.hecho) hechos++
                llevas = if (mision.medida == MedidaMision.DIAS) hechos else (segundos / 60).toInt()
                if (!cumplida && llevas >= mision.cantidad) {
                    cumplida = true
                    cumplidas++
                    puntos[fecha] = (puntos[fecha] ?: 0) + mision.recompensa
                }
            }
            semana = semana.plusDays(7)
            if (semana <= hoy) llevas = 0
        }
        return EstadoMision(mision, llevas, cumplidas)
    }

    private fun evaluar(logro: Logro, avances: List<Avance>): EstadoLogro {
        val fin = minOf(hoy, logro.hasta ?: hoy)
        val elegidos = if (logro.actividadId == null) dias.keys else setOf(logro.actividadId)

        fun <T> sumar(porActividad: Map<Long, Map<LocalDate, T>>, valor: (T) -> Long): Map<LocalDate, Long> =
            elegidos.flatMap { porActividad[it].orEmpty().entries }
                .groupingBy { it.key }
                .fold(0L) { suma, entrada -> suma + valor(entrada.value) }

        // Cada serie es cuánto se llevaba al terminar cada día.
        val series: List<Map<LocalDate, Double>> = when (logro.medida) {
            MedidaLogro.DIAS -> listOf(sumar(dias) { if (it.hecho) 1 else 0 }.desde(logro.desde).acumular { it.toDouble() })
            MedidaLogro.HORAS -> listOf(sumar(dias) { it.segundos }.desde(logro.desde).acumular { it / 3600.0 })
            // El nivel no empieza de cero en una fecha.
            MedidaLogro.NIVEL -> listOf(sumar(puntos) { it }.acumular { nivelDe(it).numero.toDouble() })
            // Las rachas de dos actividades no se suman: vale la mejor.
            MedidaLogro.RACHA -> elegidos.map { id ->
                rachaPorDia(dias[id].orEmpty().desde(logro.desde)).mapValues { it.value.toDouble() }
            }
            MedidaLogro.MANUAL -> listOf(
                avances.groupingBy { it.dia }.fold(0L) { suma, it -> suma + it.cantidad }.acumular { it.toDouble() },
            )
        }
        val hastaElFin = series.map { serie -> serie.filterKeys { it <= fin } }
        val conseguido = hastaElFin.mapNotNull { serie ->
            serie.entries.firstOrNull { it.value >= logro.cantidad }?.key
        }.minOrNull()
        val inicial = if (logro.medida == MedidaLogro.NIVEL) 1.0 else 0.0
        return EstadoLogro(
            logro = logro,
            llevas = hastaElFin.maxOfOrNull { it.values.lastOrNull() ?: inicial } ?: inicial,
            conseguido = conseguido,
            vencido = conseguido == null && logro.hasta != null && logro.hasta < hoy,
        )
    }
}

private fun <T> Map<LocalDate, T>.desde(fecha: LocalDate?): Map<LocalDate, T> =
    if (fecha == null) this else filterKeys { it >= fecha }

private fun Map<LocalDate, Long>.acumular(valor: (Long) -> Double): Map<LocalDate, Double> {
    var suma = 0L
    return toSortedMap().mapValues { (_, cantidad) ->
        suma += cantidad
        valor(suma)
    }
}

/** Algo que se acaba de alcanzar y merece celebrarse. */
sealed interface Novedad {
    data class SubioActividad(val actividadId: Long, val nivel: Int) : Novedad
    data class SubioGeneral(val nivel: Int) : Novedad
    data class MisionCumplida(val mision: Mision) : Novedad
    data class LogroConseguido(val logro: Logro) : Novedad
}

/** Lo alcanzado desde [antes]. Lo que se acaba de crear no cuenta, aunque nazca ya cumplido. */
fun Progreso.novedadesDesde(antes: Progreso): List<Novedad> = buildList {
    niveles.forEach { (id, nivel) ->
        val previo = antes.niveles[id]
        if (previo != null && nivel.numero > previo.numero) add(Novedad.SubioActividad(id, nivel.numero))
    }
    if (general.numero > antes.general.numero) add(Novedad.SubioGeneral(general.numero))
    misiones.forEach { estado ->
        val previa = antes.misiones.find { it.mision == estado.mision }
        if (previa != null && estado.semanasCumplidas > previa.semanasCumplidas) {
            add(Novedad.MisionCumplida(estado.mision))
        }
    }
    logros.forEach { estado ->
        val previo = antes.logros.find { it.logro == estado.logro }
        if (previo != null && previo.conseguido == null && estado.conseguido != null) {
            add(Novedad.LogroConseguido(estado.logro))
        }
    }
}
