package com.agenda.personal

import com.agenda.personal.datos.Agua
import com.agenda.personal.datos.AjustesBienestar
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.Animo
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Medicion
import com.agenda.personal.datos.Medida
import com.agenda.personal.datos.Recordatorio
import com.agenda.personal.datos.Sueno
import com.agenda.personal.datos.TipoComida
import com.agenda.personal.datos.TipoRecordatorio
import com.agenda.personal.datos.UnidadAgua
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// Los promedios salen solo de los días con registro: de los demás no se sabe nada, así que no son cero.

data class ResumenSueno(val dias: Int, val promedioSegundos: Long, val calidad: Double?)

/** Lo dormido en cada día, por el día del despertar. Una siesta se suma a la noche. */
fun List<Sueno>.porDia(): Map<LocalDate, Long> =
    groupBy { it.despertar }.mapValues { (_, suyos) -> suyos.sumOf { it.actualDurationSeconds } }

fun List<Sueno>.resumen(): ResumenSueno {
    val dias = porDia()
    return ResumenSueno(
        dias = dias.size,
        promedioSegundos = if (dias.isEmpty()) 0 else dias.values.sum() / dias.size,
        calidad = mapNotNull { it.calidad }.takeIf { it.isNotEmpty() }?.average(),
    )
}

/** El sueño que terminó el día [despertar], o null si las dos horas son iguales. */
fun suenoDe(despertar: LocalDate, acostarse: Int, levantarse: Int, zona: ZoneId): Pair<Instant, Instant>? {
    fun a(dia: LocalDate, minuto: Int) = dia.atTime(minuto / 60, minuto % 60).atZone(zona).toInstant()
    val inicio = a(if (acostarse < levantarse) despertar else despertar.minusDays(1), acostarse)
    val fin = a(despertar, levantarse)
    return if (acostarse == levantarse || fin <= inicio) null else inicio to fin
}

const val NOMBRE_SUENO = "Sueño"

/** Como lo muestran la línea de tiempo y, si la persona quiere, las estadísticas. */
fun Sueno.comoElemento(dia: LocalDate) = Elemento(
    clave = Clave(TipoElemento.SUENO, id),
    dia = dia,
    nombre = NOMBRE_SUENO,
    categoria = CategoriaTiempo.DESCANSO,
    color = ColorEvento.LAVANDA,
    estado = EstadoElemento.HECHO,
    planeado = false,
    programado = null,
    estimadoSegundos = null,
    tiempos = listOf(this),
    notas = notas,
)

data class ResumenAgua(val dias: Int, val promedioMl: Int, val cumplidos: Int)

fun List<Agua>.mlPorDia(): Map<LocalDate, Int> = groupBy { it.dia }.mapValues { (_, suyos) -> suyos.sumOf { it.ml } }

fun List<Agua>.resumen(objetivoMl: Int): ResumenAgua {
    val dias = mlPorDia()
    return ResumenAgua(
        dias = dias.size,
        promedioMl = if (dias.isEmpty()) 0 else dias.values.sum() / dias.size,
        cumplidos = dias.values.count { it >= objetivoMl },
    )
}

private val AjustesBienestar.mlPorUnidad: Double
    get() = when (unidad) {
        UnidadAgua.ML -> 1.0
        UnidadAgua.VASOS -> vasoMl.toDouble()
        UnidadAgua.ONZAS -> 29.5735
    }

/** Los mililitros en la unidad elegida, en centésimas y con un solo decimal. */
fun AjustesBienestar.enUnidad(ml: Int): Long = (ml / mlPorUnidad * 10).roundToLong() * 10

/** Lo contrario de [enUnidad]. */
fun AjustesBienestar.aMl(centesimas: Long): Int = (centesimas * mlPorUnidad / 100).roundToInt()

/** Por ejemplo "750 ml", "1 vaso" o "8,5 oz". */
fun AjustesBienestar.enTexto(ml: Int): String {
    val cantidad = enUnidad(ml)
    val nombre = when (unidad) {
        UnidadAgua.ML -> "ml"
        UnidadAgua.VASOS -> if (cantidad == 100L) "vaso" else "vasos"
        UnidadAgua.ONZAS -> "oz"
    }
    return "${enDecimal(cantidad)} $nombre"
}

/** Unas centésimas sin ceros de más, por ejemplo "70,5". */
fun enDecimal(centesimas: Long): String {
    val texto = aCantidad(centesimas)
    return if ('.' in texto) texto.trimEnd('0').replace('.', ',') else texto
}

/** El puesto en la escala, desde 0, del [valor] de un ánimo, que va de 0 a 100. */
fun List<String>.nivelDe(valor: Int): Int = (valor * lastIndex / 100.0).roundToInt()

fun List<String>.valorDe(nivel: Int): Int = (nivel * 100.0 / lastIndex).roundToInt()

fun List<Animo>.promedio(): Int? = if (isEmpty()) null else map { it.valor }.average().roundToInt()

data class ResumenPasos(val dias: Int, val promedio: Int, val cumplidos: Int)

/** De [AlmacenBienestar.pasos]. */
fun Map<LocalDate, Int>.resumenDePasos(objetivo: Int) = ResumenPasos(
    dias = size,
    promedio = if (isEmpty()) 0 else (values.sumOf { it.toLong() } / size).toInt(),
    cumplidos = values.count { it >= objetivo },
)

/** Con punto de miles, por ejemplo "8.432". */
fun enMiles(numero: Long): String = "$numero".reversed().chunked(3).joinToString(".").reversed()

/** El índice de masa corporal en centésimas, de un peso y una altura también en centésimas, o null si falta uno. */
fun masaCorporal(peso: Long?, altura: Long?): Long? {
    if (peso == null || altura == null || altura == 0L) return null
    val metros = altura / 10_000.0
    return (peso / (metros * metros)).roundToLong()
}

/** Lo medido en cada fecha. Si un día se midió dos veces, vale la última. */
fun List<Medicion>.historiaDe(medida: Medida): List<Pair<LocalDate, Long>> =
    mapNotNull { m -> m.valores[medida]?.let { m.dia to it.toLong() } }.toMap().toList().sortedBy { it.first }

/** Marcas redondas para un eje que no empieza en cero, de [minimo] a [maximo] en centésimas. */
fun marcasEntre(minimo: Long, maximo: Long): List<Long> {
    val ideal = ((maximo - minimo) / 4).coerceAtLeast(10)
    var potencia = 10L
    while (potencia * 10 <= ideal) potencia *= 10
    val paso = listOf(1, 2, 5, 10).map { it * potencia }.first { it >= ideal }
    val primera = Math.floorDiv(minimo, paso)
    val ultima = -Math.floorDiv(-maximo, paso)
    return (primera..maxOf(ultima, primera + 1)).map { it * paso }
}

/** El ejercicio que ya está en la agenda: con tiempo registrado o marcado como hecho. */
fun Collection<Elemento>.deEjercicio(): List<Elemento> = filter {
    it.categoria == CategoriaTiempo.EJERCICIO && (it.tiempos.isNotEmpty() || it.estado == EstadoElemento.HECHO)
}

data class ResumenEjercicio(val dias: Int, val sesiones: Int, val segundos: Long)

/** De una lista de [deEjercicio]. Lo que solo se marcó como hecho cuenta como una sesión sin duración. */
fun List<Elemento>.resumenDeEjercicio() = ResumenEjercicio(
    dias = distinctBy { it.dia }.size,
    sesiones = sumOf { it.tiempos.size.coerceAtLeast(1) },
    segundos = sumOf { it.realSegundos },
)

/** Los días con ejercicio de cada una de las últimas semanas, por el domingo en que empieza. */
fun Estadisticas.semanasDeEjercicio(): List<Pair<LocalDate, Int>> =
    List(SEMANAS_DE_ANALISIS) { hoy.inicioDeSemana().minusWeeks(SEMANAS_DE_ANALISIS - 1L - it) }.map { domingo ->
        domingo to elementos(Rango(domingo, minOf(hoy, domingo.plusDays(6)))).deEjercicio().resumenDeEjercicio().dias
    }

/** Lo que [ControlAvisos] necesita saber del bienestar. [hizoEjercicio] lo responde la agenda. */
class RecordatoriosBienestar(
    private val almacen: AlmacenBienestar,
    private val hizoEjercicio: (LocalDate) -> Boolean,
) {
    fun activos(): List<Recordatorio> = almacen.configurados().filter { it.activo }

    /** Si ese [dia] ya se registró lo que se iba a recordar: entonces no hace falta avisar. */
    fun cumplido(tipo: TipoRecordatorio, dia: LocalDate): Boolean = when (tipo) {
        TipoRecordatorio.AGUA -> almacen.agua(dia, dia).sumOf { it.ml } >= almacen.ajustes().objetivoMl
        TipoRecordatorio.SUENO -> almacen.suenos(dia, dia).isNotEmpty()
        TipoRecordatorio.EJERCICIO -> hizoEjercicio(dia)
        TipoRecordatorio.DESAYUNO -> comio(TipoComida.DESAYUNO, dia)
        TipoRecordatorio.ALMUERZO -> comio(TipoComida.ALMUERZO, dia)
        TipoRecordatorio.CENA -> comio(TipoComida.CENA, dia)
    }

    private fun comio(tipo: TipoComida, dia: LocalDate) = almacen.comidas(dia, dia).any { it.tipo == tipo }
}
