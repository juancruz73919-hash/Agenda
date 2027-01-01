package com.agenda.personal.datos

import android.content.Context
import androidx.core.content.edit
import com.agenda.personal.Descanso
import java.time.Duration
import java.time.Instant

/** Lo que dura un descanso mientras no se elija otra cosa, en segundos. */
const val DESCANSO_INICIAL = 90

/**
 * Guarda cuánto se descansa en cada ejercicio y el descanso abierto. Va aparte de la base de datos
 * porque no es historial: un descanso terminado no se guarda en ninguna parte.
 */
class AlmacenDescanso(contexto: Context) {
    private val datos = contexto.getSharedPreferences("descanso", Context.MODE_PRIVATE)

    /** Si el descanso empieza solo al anotar una serie. */
    var automatico: Boolean
        get() = datos.getBoolean("automatico", true)
        set(valor) = datos.edit { putBoolean("automatico", valor) }

    /** Los segundos elegidos para el ejercicio o, si no tiene, los de todos. */
    fun segundos(ejercicioId: Long): Int =
        datos.getInt(claveDe(ejercicioId), datos.getInt("segundos", DESCANSO_INICIAL))

    fun guardarSegundos(ejercicioId: Long, segundos: Int) = datos.edit { putInt(claveDe(ejercicioId), segundos) }

    /** Vale para todos, también los que tenían los suyos. */
    fun guardarParaTodos(segundos: Int) = datos.edit {
        datos.all.keys.filter { it.startsWith(DE_EJERCICIO) }.forEach(::remove)
        putInt("segundos", segundos)
    }

    fun olvidar(ejercicioId: Long) = datos.edit { remove(claveDe(ejercicioId)) }

    fun abierto(): Descanso? {
        if (!datos.contains("abierto_desde")) return null
        return Descanso(
            entrenamientoId = datos.getLong("abierto_entrenamiento", 0),
            ejercicioId = datos.getLong("abierto_ejercicio", 0),
            desde = Instant.ofEpochMilli(datos.getLong("abierto_desde", 0)),
            total = Duration.ofSeconds(datos.getLong("abierto_segundos", 0)),
            avisado = datos.getBoolean("abierto_avisado", false),
        )
    }

    /** Escribe antes de seguir (commit): la alarma puede sonar con la app recién cerrada. */
    fun guardar(descanso: Descanso?) = datos.edit(commit = true) {
        if (descanso == null) {
            datos.all.keys.filterNot(::seCopia).forEach(::remove)
        } else {
            putLong("abierto_entrenamiento", descanso.entrenamientoId)
            putLong("abierto_ejercicio", descanso.ejercicioId)
            putLong("abierto_desde", descanso.desde.toEpochMilli())
            putLong("abierto_segundos", descanso.total.seconds)
            putBoolean("abierto_avisado", descanso.avisado)
        }
    }

    companion object {
        private const val DE_EJERCICIO = "ejercicio_"
        private fun claveDe(ejercicioId: Long) = "$DE_EJERCICIO$ejercicioId"

        /** El descanso abierto no va en la copia de seguridad: solo vale en el momento. */
        fun seCopia(clave: String): Boolean = !clave.startsWith("abierto_")
    }
}
