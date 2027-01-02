package com.agenda.personal.datos

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Un rato dormido, de noche o de siesta. Para el bienestar cuenta en [despertar], el día en que
 * terminó: la noche del domingo es el sueño del lunes. En la línea de tiempo empieza en [dia].
 */
data class Sueno(
    override val id: Long = 0,
    override val zona: ZoneId,
    override val startTime: Instant,
    override val endTime: Instant,
    /** De 1 a [CALIDAD_MAXIMA], o null si no se dijo. */
    val calidad: Int? = null,
    val notas: String = "",
    /** El id que le dio Health Connect, o null si lo escribió la persona. */
    val externo: String? = null,
) : TiempoReal {
    override val dia: LocalDate get() = inicioLocal.toLocalDate()
    val despertar: LocalDate get() = finLocal.toLocalDate()
    override val actualDurationSeconds: Long get() = endTime.epochSecond - startTime.epochSecond
}

const val CALIDAD_MAXIMA = 5

/** Agua que se tomó de una vez. Se guarda en mililitros, sin importar la unidad que se muestre. */
data class Agua(val id: Long = 0, val dia: LocalDate, val minuto: Int, val ml: Int)

/** Los nombres se guardan en la base de datos: no renombrarlos. */
enum class TipoComida { DESAYUNO, ALMUERZO, CENA, MERIENDA }

data class Comida(
    val id: Long = 0,
    val dia: LocalDate,
    val minuto: Int,
    val tipo: TipoComida,
    val nombre: String,
    val descripcion: String = "",
    val notas: String = "",
    val fotos: List<Adjunto> = emptyList(),
    /** Lo que se comió, con sus gramos. Puede no haberse anotado. */
    val ingredientes: List<Ingrediente> = emptyList(),
)

/**
 * Cómo se sintió la persona un día, de 0 (lo peor) a 100 (lo mejor). Va así y no como un puesto de
 * la escala para que cambiar la escala no cambie lo que ya se registró.
 */
data class Animo(val dia: LocalDate, val valor: Int, val notas: String = "")

/** Lo que se puede medir. Los nombres se guardan en la base de datos: no renombrarlos. */
enum class Medida(val unidad: String) {
    PESO("kg"),
    ALTURA("cm"),
    CINTURA("cm"),
    CADERA("cm"),
    PECHO("cm"),
    BRAZO("cm"),
    PIERNA("cm"),
}

/** Lo que se midió un día. Los [valores] van en centésimas: 70,5 kg es 7050. */
data class Medicion(
    val id: Long = 0,
    val dia: LocalDate,
    val valores: Map<Medida, Int>,
    val notas: String = "",
)

/** Los nombres se guardan en la base de datos: no renombrarlos. */
enum class UnidadAgua { ML, VASOS, ONZAS }

/** Lo que se configura del módulo. */
data class AjustesBienestar(
    val unidad: UnidadAgua = UnidadAgua.VASOS,
    val vasoMl: Int = 250,
    val objetivoMl: Int = 2000,
    /** Los nombres de la escala del ánimo, de lo peor a lo mejor. */
    val escala: List<String> = ESCALA_INICIAL,
    /** Si el sueño y las comidas salen en Mi día. */
    val enMiDia: Boolean = true,
    /** Si el sueño cuenta como descanso en las estadísticas generales. */
    val suenoEnEstadisticas: Boolean = false,
    /** Si el tiempo de ejercicio cuenta en las estadísticas generales. */
    val ejercicioEnEstadisticas: Boolean = true,
    val objetivoPasos: Int = 8_000,
    /** Si este celular cuenta los pasos. Además hace falta el permiso, que la persona puede quitar. */
    val contarPasos: Boolean = false,
    /** Si se leen los pasos y el sueño de Health Connect. También necesita sus permisos. */
    val healthConnect: Boolean = false,
    /** Las calorías al día, o null si no se quiere una meta. */
    val objetivoKcal: Int? = null,
    val perfil: PerfilCalorias = PerfilCalorias(),
)

/** De dónde salen unos pasos. Los nombres se guardan en la base de datos: no renombrarlos. */
enum class OrigenPasos { CELULAR, HEALTH_CONNECT }

/** Los pasos de un rato. El [tramo] los distingue para no sumar dos veces lo que se vuelve a leer. */
data class TramoDePasos(val tramo: Long, val dia: LocalDate, val pasos: Int)

val ESCALA_INICIAL = listOf("Muy mal", "Mal", "Neutral", "Bien", "Muy bien")

/** Qué se recuerda. El [codigo] se guarda en el historial de avisos y los nombres, en la base: no cambiarlos. */
enum class TipoRecordatorio(val codigo: Long, val horaInicial: Int) {
    AGUA(1, 8 * 60),
    SUENO(2, 8 * 60),
    EJERCICIO(3, 17 * 60),
    DESAYUNO(4, 9 * 60),
    ALMUERZO(5, 13 * 60),
    CENA(6, 20 * 60),
}

/**
 * Un aviso que se repite los [dias] elegidos a la hora [desde]. El del agua, además, vuelve a sonar
 * [cada] tantos minutos [hasta] otra hora. Todos empiezan apagados.
 */
data class Recordatorio(
    val tipo: TipoRecordatorio,
    val activo: Boolean = false,
    val desde: Int = tipo.horaInicial,
    val hasta: Int = 20 * 60,
    val cada: Int = 120,
    val dias: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
) {
    /** Los minutos del [dia] en los que suena. */
    fun minutos(dia: LocalDate): List<Int> = when {
        dia.dayOfWeek !in dias -> emptyList()
        tipo == TipoRecordatorio.AGUA -> (desde..maxOf(desde, hasta) step cada).toList()
        else -> listOf(desde)
    }
}

/** Cada clase de registro, para borrarlos por separado. */
enum class TipoRegistro { SUENO, AGUA, COMIDAS, ANIMO, MEDIDAS, PASOS }
