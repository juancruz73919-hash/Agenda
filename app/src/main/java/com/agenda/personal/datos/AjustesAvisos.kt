package com.agenda.personal.datos

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDateTime

/**
 * Lo que se configura de las notificaciones. [anticipacion] es la que propone un evento nuevo.
 * [pendientes] es el resumen, a cierta hora, de las actividades del día que faltan. [semanal] es el de
 * los domingos, con lo logrado en la semana que terminó.
 */
data class Ajustes(
    val activas: Boolean = true,
    val anticipacion: Int = 10,
    val pendientes: Alarma = Alarma(minutos = 20 * 60),
    val semanal: Alarma = Alarma(minutos = 9 * 60),
)

/** Guarda los [Ajustes] y hasta qué hora se revisaron las alarmas. */
class AjustesAvisos(contexto: Context) {
    private val datos = contexto.getSharedPreferences("avisos", Context.MODE_PRIVATE)

    /** Las pantallas lo observan. */
    var actuales: Ajustes by mutableStateOf(leer())
        private set

    /** Hora local de la última revisión, o null si nunca hubo una. */
    var revisado: LocalDateTime?
        get() = datos.getString("revisado", null)?.let(LocalDateTime::parse)
        set(valor) = datos.edit().putString("revisado", valor?.toString()).apply()

    fun guardar(nuevos: Ajustes) {
        datos.edit()
            .putBoolean("activas", nuevos.activas)
            .putInt("anticipacion", nuevos.anticipacion)
            .putInt("pendientes_min", nuevos.pendientes.minutos)
            .putBoolean("pendientes_activa", nuevos.pendientes.activa)
            .putInt("semanal_min", nuevos.semanal.minutos)
            .putBoolean("semanal_activa", nuevos.semanal.activa)
            .apply()
        actuales = nuevos
    }

    private fun leer(): Ajustes {
        val inicial = Ajustes()
        return Ajustes(
            activas = datos.getBoolean("activas", inicial.activas),
            anticipacion = datos.getInt("anticipacion", inicial.anticipacion),
            pendientes = Alarma(
                minutos = datos.getInt("pendientes_min", inicial.pendientes.minutos),
                activa = datos.getBoolean("pendientes_activa", inicial.pendientes.activa),
            ),
            semanal = Alarma(
                minutos = datos.getInt("semanal_min", inicial.semanal.minutos),
                activa = datos.getBoolean("semanal_activa", inicial.semanal.activa),
            ),
        )
    }
}
