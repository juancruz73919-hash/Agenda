package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.RegistroTiempo
import com.agenda.personal.datos.Sueno
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** Un rango de fechas, ambas incluidas. */
data class Rango(val desde: LocalDate, val hasta: LocalDate) {
    val dias: List<LocalDate>
        get() = generateSequence(desde) { it.plusDays(1) }.takeWhile { it <= hasta }.toList()
}

enum class Periodo {
    DIA,
    SEMANA,
    MES,
    ;

    fun inicio(dia: LocalDate): LocalDate = when (this) {
        DIA -> dia
        SEMANA -> dia.inicioDeSemana()
        MES -> dia.withDayOfMonth(1)
    }

    fun mover(inicio: LocalDate, cuantos: Long): LocalDate = when (this) {
        DIA -> inicio.plusDays(cuantos)
        SEMANA -> inicio.plusWeeks(cuantos)
        MES -> inicio.plusMonths(cuantos)
    }

    /** Los días que ya llegaron del periodo que empieza en [inicio]. */
    fun rango(inicio: LocalDate, hoy: LocalDate) = Rango(inicio, minOf(hoy, mover(inicio, 1).minusDays(1)))

    /**
     * El periodo de antes. Si [actual] va por la mitad, solo sus primeros días, los mismos que lleva
     * [actual]: comparar tres días con una semana entera siempre parecería una caída.
     */
    fun anterior(actual: Rango): Rango {
        val desde = mover(actual.desde, -1)
        val fin = actual.desde.minusDays(1)
        val completo = actual.hasta == mover(actual.desde, 1).minusDays(1)
        return Rango(desde, if (completo) fin else minOf(fin, desde.plusDays(actual.dias.size - 1L)))
    }
}

/**
 * Si cuenta como cumplido, o null si no entra en el porcentaje. Sigue las reglas de las rachas: una
 * actividad que tocaba y no se registró es un fallo. De un evento sin registrar no se sabe si se
 * hizo, así que no cuenta. Tampoco lo que hoy aún se puede hacer ni lo que no estaba en el plan.
 */
fun Elemento.cumplio(hoy: LocalDate): Boolean? = when {
    !planeado -> null
    estado == EstadoElemento.HECHO -> true
    estado == EstadoElemento.OMITIDO -> false
    estado == EstadoElemento.PARCIAL && dia < hoy -> false
    estado == EstadoElemento.SIN_REGISTRAR && clave.tipo == TipoElemento.ACTIVIDAD -> false
    else -> null
}

fun Collection<Elemento>.cumplimiento(hoy: LocalDate): CompletionRate = mapNotNull { it.cumplio(hoy) }.tasa()

private fun Collection<Boolean>.tasa() = CompletionRate(count { it }, size)

data class Generales(
    val segundos: Long,
    val sesiones: Int,
    /** También lo que se hizo sin estar en el plan. */
    val completadas: Int,
    val pendientes: Int,
    val aMedias: Int,
    val omitidas: Int,
    val sinRegistrar: Int,
    val cumplimiento: CompletionRate,
    /** Los días del periodo desde que hay datos. */
    val dias: Int,
) {
    val promedioDiario: Long get() = if (dias == 0) 0 else segundos / dias
}

fun Collection<Elemento>.generales(dias: Int, hoy: LocalDate): Generales {
    // Dormir suma tiempo, pero no es una actividad completada.
    val propios = filter { it.clave.tipo != TipoElemento.SUENO }
    fun cuantos(vararg estados: EstadoElemento) = propios.count { it.estado in estados }
    return Generales(
        segundos = sumOf { it.realSegundos },
        sesiones = propios.sumOf { it.tiempos.size },
        completadas = cuantos(EstadoElemento.HECHO),
        pendientes = cuantos(EstadoElemento.PENDIENTE, EstadoElemento.EN_CURSO),
        aMedias = cuantos(EstadoElemento.PARCIAL),
        omitidas = cuantos(EstadoElemento.OMITIDO),
        sinRegistrar = cuantos(EstadoElemento.SIN_REGISTRAR),
        cumplimiento = cumplimiento(hoy),
        dias = dias,
    )
}

/** El tiempo de cada categoría que tuvo alguno, de más a menos. Null es sin categoría. */
fun Collection<Elemento>.porCategoria(): List<Pair<CategoriaTiempo?, Long>> =
    groupBy { it.categoria }
        .map { (categoria, suyos) -> categoria to suyos.sumOf { it.realSegundos } }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }

fun Collection<Elemento>.segundosPorDia(dias: List<LocalDate>): List<Pair<LocalDate, Long>> {
    val porDia = groupBy { it.dia }
    return dias.map { dia -> dia to porDia[dia].orEmpty().sumOf { it.realSegundos } }
}

/** Cuánto se calculó que duraría algo y cuánto duró, sumando las [veces] que se midió. */
data class Estimacion(val nombre: String, val veces: Int, val estimado: Long, val real: Long)

/** Lo que tiene duración estimada y tiempo registrado, agrupado: lo demás no se puede comparar. */
fun Collection<Elemento>.estimaciones(): List<Estimacion> =
    filter { it.estimadoSegundos != null && it.tiempos.isNotEmpty() }
        .porNombre()
        .map { suyos ->
            Estimacion(
                nombre = suyos.last().nombre,
                veces = suyos.size,
                estimado = suyos.sumOf { it.estimadoSegundos ?: 0 },
                real = suyos.sumOf { it.realSegundos },
            )
        }

/** Junta lo de cada actividad. Los eventos se repiten sin estar unidos: se juntan por el título. */
private fun Collection<Elemento>.porNombre(): Collection<List<Elemento>> = groupBy {
    if (it.clave.tipo == TipoElemento.ACTIVIDAD) it.clave else it.nombre.trim().lowercase()
}.values

/**
 * Las estadísticas de los días que se pidan. No guarda nada: todo sale de la línea de tiempo.
 * Con [suenos], lo dormido cuenta como descanso el día en que se despertó.
 */
class Estadisticas(
    private val jornadas: Jornadas,
    val primerDia: LocalDate?,
    val hoy: LocalDate,
    suenos: List<Sueno> = emptyList(),
    private val sinEjercicio: Boolean = false,
) {
    /** Las mismas, con lo que la persona eligió que se vea en las generales. */
    fun mostrando(suenos: List<Sueno>, ejercicio: Boolean) = Estadisticas(
        jornadas, (suenos.map { it.despertar } + listOfNotNull(primerDia)).minOrNull(), hoy, suenos, !ejercicio,
    )

    private val suenosPorDia = suenos.groupBy { it.despertar }

    fun elementos(rango: Rango): List<Elemento> = diasConDatos(rango).flatMap { dia ->
        jornadas.elementos(dia).filterNot { sinEjercicio && it.categoria == CategoriaTiempo.EJERCICIO } +
            suenosPorDia[dia].orEmpty().map { it.comoElemento(dia) }
    }

    fun generales(rango: Rango): Generales = elementos(rango).generales(diasConDatos(rango).size, hoy)

    /** Los días anteriores al primer dato no se cuentan como días sin hacer nada. */
    private fun diasConDatos(rango: Rango) = rango.dias.filter { primerDia != null && it in primerDia..hoy }

    fun analisis(): Analisis {
        val semanas = List(SEMANAS_DE_ANALISIS) { hoy.inicioDeSemana().minusWeeks(SEMANAS_DE_ANALISIS - 1L - it) }
        val rango = Rango(semanas.first(), hoy)
        return Analisis(elementos(rango), diasConDatos(rango), semanas, hoy)
    }
}

/**
 * Las de todo el historial hasta [ahora], a partir de lo que guarda cada módulo. Lo que está en marcha
 * cuenta cuando se guarda.
 */
fun estadisticasDe(
    eventos: List<Evento>,
    actividades: List<Actividad>,
    registrosDeActividades: Map<Long, List<ActivityLog>>,
    registros: List<RegistroTiempo>,
    ahora: LocalDateTime,
): Estadisticas {
    val hoy = ahora.toLocalDate()
    val primerDia = listOfNotNull(
        eventos.minOfOrNull { it.fecha },
        registros.minOfOrNull { it.dia },
        actividades.minOfOrNull { it.creada },
        registrosDeActividades.values.flatten().minOfOrNull { it.dia },
    ).minOrNull()?.takeIf { it <= hoy }
    return Estadisticas(Jornadas(eventos, actividades, registrosDeActividades, registros, null, ahora), primerDia, hoy)
}

const val SEMANAS_DE_ANALISIS = 8

/** Con menos de esto no se afirma nada: unos pocos casos no muestran una costumbre. */
const val MINIMO_DIAS_CON_TIEMPO = 5
const val MINIMO_CASOS = 5
const val MINIMO_CASOS_POR_MITAD = 10
const val MINIMO_POR_DIA_DE_SEMANA = 3
const val MINIMO_MEDICIONES = 3

private const val SUELE_COMPLETAR = 80
private const val SUELE_FALTAR = 50

data class Costumbre(val nombre: String, val cumplimiento: CompletionRate)

/** Tendencias de las últimas semanas. Cada una es null cuando aún no hay datos suficientes. */
class Analisis(elementos: List<Elemento>, dias: List<LocalDate>, semanas: List<LocalDate>, hoy: LocalDate) {
    val segundos: Long = elementos.sumOf { it.realSegundos }
    private val hayTiempo =
        elementos.filter { it.realSegundos > 0 }.distinctBy { it.dia }.size >= MINIMO_DIAS_CON_TIEMPO

    /** De más a menos tiempo; la primera es a la que más se dedica. */
    val categorias: List<Pair<CategoriaTiempo?, Long>>? = elementos.porCategoria().takeIf { hayTiempo }

    private val costumbres: List<Costumbre> = elementos
        .filter { it.cumplio(hoy) != null }
        .porNombre()
        .filter { it.size >= MINIMO_CASOS }
        .map { suyos -> Costumbre(suyos.last().nombre, suyos.cumplimiento(hoy)) }

    /** Falso si nada se ha repetido lo suficiente como para hablar de costumbres. */
    val hayCostumbres: Boolean = costumbres.isNotEmpty()

    val sueleCompletar: List<Costumbre> = costumbres
        .filter { it.cumplimiento.fraccion * 100 >= SUELE_COMPLETAR }
        .sortedByDescending { it.cumplimiento.fraccion }

    val sueleFaltar: List<Costumbre> = costumbres
        .filter { it.cumplimiento.fraccion * 100 <= SUELE_FALTAR }
        .sortedBy { it.cumplimiento.fraccion }

    /** El promedio de cada día de la semana, sin hoy, que aún no termina. */
    val porDiaDeSemana: List<Pair<DayOfWeek, Long>>? = run {
        val terminados = dias.filter { it < hoy }.groupBy { it.dayOfWeek }
        val porDia = elementos.groupBy { it.dia.dayOfWeek }
        diasDeLaSemana.map { dia ->
            val fechas = terminados[dia].orEmpty()
            val suma = porDia[dia].orEmpty().filter { it.dia < hoy }.sumOf { it.realSegundos }
            fechas.size to (dia to if (fechas.isEmpty()) 0 else suma / fechas.size)
        }.takeIf { todos -> hayTiempo && todos.all { it.first >= MINIMO_POR_DIA_DE_SEMANA } }?.map { it.second }
    }

    /** El cumplimiento de cada semana, por el domingo en que empieza. */
    val constancia: List<Pair<LocalDate, CompletionRate>> = run {
        val porSemana = elementos.groupBy { it.dia.inicioDeSemana() }
        semanas.map { it to porSemana[it].orEmpty().cumplimiento(hoy) }
    }

    /** El cumplimiento de la primera mitad de las semanas y el de la segunda. */
    val mitades: Pair<CompletionRate, CompletionRate>? = run {
        val (antes, ahora) = constancia.map { it.second }.chunked(semanas.size / 2).map { mitad ->
            CompletionRate(mitad.sumOf { it.hechos }, mitad.sumOf { it.total })
        }
        (antes to ahora).takeIf { minOf(antes.total, ahora.total) >= MINIMO_CASOS_POR_MITAD }
    }

    /** Lo medido varias veces, primero donde más se aleja lo real de lo estimado. */
    val estimaciones: List<Estimacion> = elementos.estimaciones()
        .filter { it.veces >= MINIMO_MEDICIONES }
        .sortedByDescending { Math.abs(it.real - it.estimado) / it.veces }
}

private val CompletionRate.fraccion: Float get() = if (total == 0) 0f else hechos.toFloat() / total

/** Lo que se ha hecho de una actividad desde el principio. */
data class Trayectoria(
    val segundos: Long,
    val sesiones: Int,
    /** El tiempo de cada una de las últimas semanas, por el domingo en que empieza. */
    val semanas: List<Pair<LocalDate, Long>>,
    /** El cumplimiento de cada uno de los últimos meses. */
    val meses: List<Pair<YearMonth, CompletionRate>>,
) {
    val promedio: Long get() = if (sesiones == 0) 0 else segundos / sesiones
}

fun Actividad.trayectoria(registros: List<ActivityLog>, rachas: StreakStats, hoy: LocalDate): Trayectoria {
    val porSemana = registros.groupBy { it.dia.inicioDeSemana() }
    val porMes = rachas.dias.entries.groupBy { YearMonth.from(it.key) }
    return Trayectoria(
        segundos = registros.sumOf { it.totalSegundos },
        sesiones = registros.sumOf { it.sesiones.size },
        semanas = List(SEMANAS_DE_ANALISIS) { n ->
            val domingo = hoy.inicioDeSemana().minusWeeks(SEMANAS_DE_ANALISIS - 1L - n)
            domingo to porSemana[domingo].orEmpty().sumOf { it.totalSegundos }
        },
        meses = List(MESES_DE_TRAYECTORIA) { n ->
            val mes = YearMonth.from(hoy).minusMonths(MESES_DE_TRAYECTORIA - 1L - n)
            mes to porMes[mes].orEmpty().mapNotNull { (dia, estado) ->
                when (estado) {
                    // Hecho sin que tocara: no cuenta en el porcentaje, igual que en las rachas.
                    EstadoDia.HECHO -> if (dia.dayOfWeek in reglaDe(dia).dias) true else null
                    EstadoDia.FALLO, EstadoDia.PERDONADO -> false
                    else -> null
                }
            }.tasa()
        },
    )
}

const val MESES_DE_TRAYECTORIA = 6

private const val DIA = 86_400L

/** Las líneas del eje de una gráfica de tiempo: de cero a [maximo], en pasos fáciles de leer. */
fun marcasDeTiempo(maximo: Long): List<Long> {
    val minutos = listOf(5, 10, 15, 30, 60, 120, 180, 240, 360, 720).map { it * 60L }
    val paso = minutos.firstOrNull { it * 4 >= maximo }
        ?: (DIA * -Math.floorDiv(-maximo, DIA * 4))
    val ultima = (-Math.floorDiv(-maximo, paso)).coerceAtLeast(1)
    return (0..ultima).map { it * paso }
}
