package com.agenda.personal.datos

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Los nombres se guardan en la base de datos: no renombrarlos. */
enum class Musculo { PECHO, ESPALDA, PIERNAS, HOMBROS, BRAZOS, ABDOMEN, OTRO }

/** Qué se anota en cada serie. Los nombres se guardan en la base de datos: no renombrarlos. */
enum class TipoEjercicio { PESO, REPETICIONES, TIEMPO }

/** Los nombres se guardan en la base de datos: no renombrarlos. */
enum class UnidadPeso(val simbolo: String, val gramos: Double) { KG("kg", 1000.0), LB("lb", 453.59237) }

/** [unidad] es cómo se escribe y se ve su peso, que se guarda siempre en gramos. */
data class Ejercicio(
    val id: Long = 0,
    val nombre: String,
    val musculo: Musculo,
    val tipo: TipoEjercicio = TipoEjercicio.PESO,
    val unidad: UnidadPeso = UnidadPeso.KG,
)

/** [cantidad] son repeticiones o, en un ejercicio de tiempo, segundos. Sin peso, [gramos] es 0. */
data class Serie(val id: Long = 0, val gramos: Int = 0, val cantidad: Int)

/** Un ejercicio dentro de un entrenamiento. Puede no tener series todavía. */
data class EjercicioHecho(val ejercicioId: Long, val series: List<Serie> = emptyList())

/**
 * Un entrenamiento. Sin [segundos], está en curso. Su tiempo cuenta para la actividad [actividadId]
 * con la sesión [sesionId], o sin ella si ese rato ya estaba registrado.
 */
data class Entrenamiento(
    val id: Long = 0,
    val nombre: String,
    val actividadId: Long?,
    val dia: LocalDate,
    val zona: ZoneId,
    val inicio: Instant,
    val segundos: Long? = null,
    val notas: String = "",
    val sesionId: Long? = null,
    val ejercicios: List<EjercicioHecho> = emptyList(),
) {
    val enCurso: Boolean get() = segundos == null
    val series: Int get() = ejercicios.sumOf { it.series.size }
}

/** Con los que empieza la app. Se pueden cambiar o borrar. */
internal val EJERCICIOS_INICIALES = listOf(
    Ejercicio(0, "Press de banca", Musculo.PECHO),
    Ejercicio(0, "Flexiones", Musculo.PECHO, TipoEjercicio.REPETICIONES),
    Ejercicio(0, "Dominadas", Musculo.ESPALDA, TipoEjercicio.REPETICIONES),
    Ejercicio(0, "Jalón al pecho", Musculo.ESPALDA),
    Ejercicio(0, "Remo con barra", Musculo.ESPALDA),
    Ejercicio(0, "Peso muerto", Musculo.ESPALDA),
    Ejercicio(0, "Sentadilla", Musculo.PIERNAS),
    Ejercicio(0, "Prensa de piernas", Musculo.PIERNAS),
    Ejercicio(0, "Zancadas", Musculo.PIERNAS),
    Ejercicio(0, "Press militar", Musculo.HOMBROS),
    Ejercicio(0, "Elevaciones laterales", Musculo.HOMBROS),
    Ejercicio(0, "Curl de bíceps", Musculo.BRAZOS),
    Ejercicio(0, "Extensión de tríceps", Musculo.BRAZOS),
    Ejercicio(0, "Abdominales", Musculo.ABDOMEN, TipoEjercicio.REPETICIONES),
    Ejercicio(0, "Plancha", Musculo.ABDOMEN, TipoEjercicio.TIEMPO),
)
