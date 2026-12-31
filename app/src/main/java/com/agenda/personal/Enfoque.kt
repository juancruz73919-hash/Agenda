package com.agenda.personal

import java.time.Duration
import java.time.Instant

/** Cuánto duran los bloques de trabajo y los descansos, en minutos, y cada cuántos toca el largo. */
data class Ritmo(
    val trabajo: Int = 25,
    val descanso: Int = 5,
    val descansoLargo: Int = 15,
    val bloques: Int = 4,
)

/** Después de este rato sin empezar el siguiente bloque, el modo enfoque se cierra solo. */
val ESPERA_MAXIMA: Duration = Duration.ofHours(2)

/**
 * El modo enfoque sobre una actividad. No cuenta el trabajo: cada bloque es un [Temporizador] normal
 * con cuenta regresiva y deja su propia sesión. Aquí solo está por cuál bloque va y el descanso, que
 * no se registra en ninguna parte.
 *
 * [bloque] es el que está en marcha o el último terminado, contando desde 1.
 * [descansoDesde] es cuándo empezó el descanso, o null mientras se trabaja.
 * [avisado] dice si ya se avisó que el descanso terminó.
 */
data class Enfoque(
    val actividadId: Long,
    val ritmo: Ritmo,
    val bloque: Int = 1,
    val descansoDesde: Instant? = null,
    val avisado: Boolean = false,
) {
    val descansoLargo: Boolean get() = bloque % ritmo.bloques == 0

    val minutosDescanso: Int get() = if (descansoLargo) ritmo.descansoLargo else ritmo.descanso

    /** Cuándo termina el descanso, o null mientras se trabaja. */
    val termina: Instant? get() = descansoDesde?.plus(duracionDescanso)

    /** Lo que falta de descanso; cero si ya terminó. */
    fun restante(ahora: Instant): Duration =
        termina?.let { Duration.between(ahora, it).coerceIn(Duration.ZERO, duracionDescanso) } ?: Duration.ZERO

    fun siguienteBloque() = copy(bloque = bloque + 1, descansoDesde = null, avisado = false)

    /** El lugar del bloque en su vuelta: con cuatro bloques, el quinto vuelve a ser el 1. */
    val posicion: Int get() = (bloque - 1) % ritmo.bloques + 1

    private val duracionDescanso: Duration get() = Duration.ofMinutes(minutosDescanso.toLong())
}
