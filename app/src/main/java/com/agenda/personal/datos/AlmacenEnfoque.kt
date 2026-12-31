package com.agenda.personal.datos

import android.content.Context
import androidx.core.content.edit
import com.agenda.personal.Enfoque
import com.agenda.personal.Ritmo
import java.time.Instant

/**
 * Guarda el modo enfoque abierto y el último ritmo elegido. Va aparte de la base de datos porque no
 * es historial: el tiempo trabajado ya queda en las sesiones. Escribe antes de seguir (commit), para
 * que un cierre repentino no lo deje atrás del temporizador.
 */
class AlmacenEnfoque(contexto: Context) {
    private val datos = contexto.getSharedPreferences("enfoque", Context.MODE_PRIVATE)

    var ritmo: Ritmo
        get() {
            val inicial = Ritmo()
            return Ritmo(
                trabajo = datos.getInt("trabajo", inicial.trabajo),
                descanso = datos.getInt("descanso", inicial.descanso),
                descansoLargo = datos.getInt("descanso_largo", inicial.descansoLargo),
                bloques = datos.getInt("bloques", inicial.bloques),
            )
        }
        set(valor) = datos.edit(commit = true) {
            putInt("trabajo", valor.trabajo)
            putInt("descanso", valor.descanso)
            putInt("descanso_largo", valor.descansoLargo)
            putInt("bloques", valor.bloques)
        }

    /** El abierto usa siempre el último [ritmo], que solo cambia al empezar otro. */
    fun abierto(): Enfoque? {
        if (!datos.contains("actividad")) return null
        return Enfoque(
            actividadId = datos.getLong("actividad", 0),
            ritmo = ritmo,
            bloque = datos.getInt("bloque", 1),
            descansoDesde = if (datos.contains("descanso_desde")) {
                Instant.ofEpochMilli(datos.getLong("descanso_desde", 0))
            } else {
                null
            },
            avisado = datos.getBoolean("avisado", false),
        )
    }

    fun guardar(enfoque: Enfoque?) = datos.edit(commit = true) {
        listOf("actividad", "bloque", "descanso_desde", "avisado").forEach(::remove)
        if (enfoque != null) {
            putLong("actividad", enfoque.actividadId)
            putInt("bloque", enfoque.bloque)
            enfoque.descansoDesde?.let { putLong("descanso_desde", it.toEpochMilli()) }
            putBoolean("avisado", enfoque.avisado)
        }
    }
}
