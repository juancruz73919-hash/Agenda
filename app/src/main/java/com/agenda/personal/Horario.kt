package com.agenda.personal

import com.agenda.personal.datos.Clase
import com.agenda.personal.datos.FechasPeriodo
import com.agenda.personal.datos.MarcaClase
import com.agenda.personal.datos.MarcaDeClase
import com.agenda.personal.datos.Materia
import com.agenda.personal.datos.Tramo
import java.time.LocalDate
import java.time.LocalDateTime

/** Hasta cuántos días adelante se busca la próxima clase: más que unas vacaciones entre semestres. */
private const val DIAS_PROXIMA_CLASE = 60L

/** Una clase en una fecha concreta. */
data class ClaseDelDia(val clase: Clase, val materia: Materia, val fecha: LocalDate, val marca: MarcaClase?) : Tramo {
    override val inicio get() = clase.inicio
    override val fin get() = clase.fin

    /** Por ejemplo "Cálculo · Salón 204". */
    val nombre: String get() = listOf(materia.nombre, clase.salon).filter { it.isNotEmpty() }.joinToString(" · ")

    fun termino(ahora: LocalDateTime): Boolean = fecha.atStartOfDay().plusMinutes(fin.toLong()) <= ahora
}

/** Las [faltas] de una materia frente a las [clases] de todo su periodo, sin las que no hubo. */
data class Asistencia(val faltas: Int, val clases: Int, val permitidas: Int?) {
    /** Cuántas veces más se puede faltar. Negativo si ya se pasó; null si no hay un límite. */
    val quedan: Int? = permitidas?.let { it - faltas }

    /** Hacia abajo, para no decir que se llegó al 20 % antes de tiempo. */
    val porcentaje: Int = if (clases == 0) 0 else faltas * 100 / clases
}

/**
 * Las clases fijas puestas en sus fechas. Nada de esto se guarda: sale del horario, de las fechas de cada
 * periodo y de las marcas, así que cambiar cualquiera de ellos actualiza el calendario y las faltas.
 */
class Horario(
    val clases: List<Clase>,
    materias: List<Materia>,
    private val marcas: List<MarcaDeClase>,
    private val fechas: Map<Int, FechasPeriodo>,
) {
    private val materias = materias.associateBy { it.id }
    private val porDia = clases.groupBy { it.dia }
    private val marcasPorFecha = marcas.associateBy { it.claseId to it.fecha }

    /** Si aún no se han elegido, el semestre entero. */
    fun fechasDe(periodo: Int): FechasPeriodo = fechas[periodo] ?: fechasPropuestas(periodo)

    fun tieneFechas(periodo: Int): Boolean = periodo in fechas

    /** Las de ese día, también las que no hubo, por hora. */
    fun en(dia: LocalDate): List<ClaseDelDia> = porDia[dia.dayOfWeek].orEmpty().mapNotNull { clase ->
        val materia = materias[clase.materiaId] ?: return@mapNotNull null
        val suyas = fechasDe(materia.periodo)
        if (dia < suyas.desde || dia > suyas.hasta) return@mapNotNull null
        ClaseDelDia(clase, materia, dia, marcasPorFecha[clase.id to dia]?.marca)
    }.sortedBy { it.inicio }

    fun en(claseId: Long, dia: LocalDate): ClaseDelDia? = en(dia).find { it.clase.id == claseId }

    /** La que sigue, o la que está pasando ahora. */
    fun proxima(ahora: LocalDateTime): ClaseDelDia? {
        if (clases.isEmpty()) return null
        return (0..DIAS_PROXIMA_CLASE).firstNotNullOfOrNull { dias ->
            en(ahora.toLocalDate().plusDays(dias)).find { it.marca == null && !it.termino(ahora) }
        }
    }

    /** Todas las de una materia, de la primera a la última del periodo. */
    fun de(materia: Materia): List<ClaseDelDia> {
        val suyas = fechasDe(materia.periodo)
        val dias = clases.filter { it.materiaId == materia.id }.mapTo(HashSet()) { it.dia }
        if (dias.isEmpty()) return emptyList()
        return generateSequence(suyas.desde) { it.plusDays(1) }.takeWhile { it <= suyas.hasta }
            .filter { it.dayOfWeek in dias }
            .flatMap { en(it) }
            .filter { it.materia.id == materia.id }
            .toList()
    }

    /** Las faltas a clases que ya no están en el horario, porque se quitaron, se movieron o cambió el periodo. */
    fun faltasSueltas(materia: Materia): List<MarcaDeClase> = marcas.filter {
        it.materiaId == materia.id && it.marca == MarcaClase.FALTE && (it.claseId == null || en(it.claseId, it.fecha) == null)
    }

    fun asistencia(materia: Materia): Asistencia {
        val sueltas = faltasSueltas(materia).size
        val suyas = de(materia).filter { it.marca != MarcaClase.NO_HUBO }
        return Asistencia(suyas.count { it.marca != null } + sueltas, suyas.size + sueltas, materia.faltasPermitidas)
    }

    /** Las de otras filas del horario que se cruzan con [clase] en el mismo periodo de [materia]. */
    fun choques(clase: Clase, materia: Materia): List<Pair<Clase, Materia>> = porDia[clase.dia].orEmpty().mapNotNull {
        val otra = materias[it.materiaId] ?: return@mapNotNull null
        val seCruzan = it.id != clase.id && otra.periodo == materia.periodo && it.inicio < clase.fin && clase.inicio < it.fin
        if (seCruzan) it to otra else null
    }
}

/** El primer periodo del año va hasta junio y los demás, desde julio, igual que [periodo]. */
fun fechasPropuestas(periodo: Int): FechasPeriodo {
    val anio = periodo / 10
    return if (periodo % 10 == 1) {
        FechasPeriodo(LocalDate.of(anio, 1, 1), LocalDate.of(anio, 6, 30))
    } else {
        FechasPeriodo(LocalDate.of(anio, 7, 1), LocalDate.of(anio, 12, 31))
    }
}
