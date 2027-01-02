package com.agenda.personal.datos

import java.io.Serializable
import kotlin.math.roundToInt

/** Calorías y gramos de cada macronutriente, todo en centésimas: 2,7 g es 270. */
data class Nutrientes(
    val kcal: Int = 0,
    val proteina: Int = 0,
    val carbohidratos: Int = 0,
    val grasa: Int = 0,
) : Serializable {
    operator fun plus(otro: Nutrientes) = Nutrientes(
        kcal + otro.kcal, proteina + otro.proteina, carbohidratos + otro.carbohidratos, grasa + otro.grasa,
    )

    operator fun times(veces: Double) = Nutrientes(
        (kcal * veces).roundToInt(), (proteina * veces).roundToInt(),
        (carbohidratos * veces).roundToInt(), (grasa * veces).roundToInt(),
    )
}

/** Algo que se come, con lo que traen 100 gramos. Sin [id], es de los que incluye la app. */
data class Alimento(val id: Long = 0, val nombre: String, val por100: Nutrientes) : Serializable

/**
 * Cuánto se comió de un alimento. Guarda sus propios valores, no los del alimento: corregir o borrar
 * uno no cambia lo que ya se registró.
 */
data class Ingrediente(val nombre: String, val gramos: Int, val por100: Nutrientes) : Serializable {
    val aporte: Nutrientes get() = por100 * (gramos / 100.0)
}

fun Iterable<Ingrediente>.total(): Nutrientes = fold(Nutrientes()) { suma, uno -> suma + uno.aporte }

/** Una comida que se repite, para anotarla con un toque. */
data class ComidaFrecuente(
    val id: Long = 0,
    val nombre: String,
    val tipo: TipoComida,
    val ingredientes: List<Ingrediente>,
)

/** Los nombres se guardan en la base de datos: no renombrarlos. */
enum class Sexo { HOMBRE, MUJER }

/** Cuánto se mueve la persona. Los nombres se guardan en la base de datos: no renombrarlos. */
enum class NivelActividad(val factor: Double) { POCA(1.2), LIGERA(1.375), MODERADA(1.55), ALTA(1.725) }

/** Qué se busca con la meta de calorías. Los nombres se guardan en la base de datos: no renombrarlos. */
enum class FinDeMeta(val factor: Double) { BAJAR(0.85), MANTENER(1.0), SUBIR(1.1) }

/** Lo que se respondió para sugerir una meta de calorías. El peso y la altura salen de las medidas. */
data class PerfilCalorias(
    val sexo: Sexo? = null,
    val nacimiento: Int? = null,
    val actividad: NivelActividad? = null,
    val fin: FinDeMeta? = null,
)
