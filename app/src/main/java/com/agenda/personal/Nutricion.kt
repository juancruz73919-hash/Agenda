package com.agenda.personal

import com.agenda.personal.datos.Alimento
import com.agenda.personal.datos.Comida
import com.agenda.personal.datos.FinDeMeta
import com.agenda.personal.datos.NivelActividad
import com.agenda.personal.datos.Nutrientes
import com.agenda.personal.datos.Sexo
import com.agenda.personal.datos.total
import java.time.LocalDate
import kotlin.math.roundToInt

/** La meta que se puede escribir. Por debajo de 1.200 al día hace falta un profesional. */
val METAS_KCAL = 1_200..9_999

/** Las calorías de unas centésimas, por ejemplo "1.250 kcal". */
fun enKcal(centesimas: Int): String = "${enMiles((centesimas / 100.0).roundToInt().toLong())} kcal"

/** Con un solo decimal, por ejemplo "6,7 g". */
fun enGramos(centesimas: Int): String = "${enDecimal((centesimas / 10.0).roundToInt() * 10L)} g"

/** Lo que se comió cada día. Solo están los días con algún alimento anotado. */
fun List<Comida>.nutrientesPorDia(): Map<LocalDate, Nutrientes> = filter { it.ingredientes.isNotEmpty() }
    .groupBy { it.dia }
    .mapValues { (_, suyas) -> suyas.flatMap { it.ingredientes }.total() }

/** El promedio de los días con registro, o null si no hay ninguno. */
fun Map<LocalDate, Nutrientes>.promedio(): Nutrientes? =
    if (isEmpty()) null else values.reduce(Nutrientes::plus) * (1.0 / size)

/** Los que tienen todas las palabras de [texto], primero los que empiezan así. Sin texto, todos. */
fun List<Alimento>.buscar(texto: String): List<Alimento> {
    val palabras = palabrasDe(texto)
    if (palabras.isEmpty()) return this
    val inicio = palabras.joinToString(" ")
    return map { it to it.nombre.sinTildes() }
        .filter { (_, nombre) -> palabras.all { it in nombre } }
        .sortedBy { (_, nombre) ->
            when {
                nombre.startsWith(inicio) -> 0
                palabras.all { palabra -> palabrasDe(nombre).any { it.trimStart('(').startsWith(palabra) } } -> 1
                else -> 2
            }
        }
        .map { it.first }
}

/** Una meta de calorías al día, o por qué no se puede sugerir. */
sealed interface SugerenciaDeMeta {
    data class Meta(val kcal: Int) : SugerenciaDeMeta

    /** La fórmula es para adultos. */
    data object Menor : SugerenciaDeMeta

    /** Ya está por debajo del peso saludable: la app no le sugiere bajar más. */
    data object PesoBajo : SugerenciaDeMeta
}

/**
 * El gasto en reposo según Mifflin-St Jeor, por la actividad y el fin, redondeado a 50. El [peso] y la
 * [altura] van en centésimas de kilo y de centímetro. Nunca menos de lo que se gasta en reposo.
 */
fun sugerirMeta(
    sexo: Sexo,
    edad: Int,
    peso: Int,
    altura: Int,
    actividad: NivelActividad,
    fin: FinDeMeta,
): SugerenciaDeMeta {
    if (edad < 18) return SugerenciaDeMeta.Menor
    val masa = masaCorporal(peso.toLong(), altura.toLong()) ?: 0
    if (fin == FinDeMeta.BAJAR && masa < 1_850) return SugerenciaDeMeta.PesoBajo
    val reposo = 10 * (peso / 100.0) + 6.25 * (altura / 100.0) - 5 * edad + if (sexo == Sexo.HOMBRE) 5 else -161
    val meta = maxOf(reposo * actividad.factor * fin.factor, reposo)
    return SugerenciaDeMeta.Meta(((meta / 50).roundToInt() * 50).coerceIn(METAS_KCAL))
}
