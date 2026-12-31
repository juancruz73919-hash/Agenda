package com.agenda.personal.datos

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Si las pantallas privadas piden la huella y si ya se confirmó desde que se abrió la app. */
class Bloqueo(contexto: Context) {
    private val datos = contexto.getSharedPreferences("bloqueo", Context.MODE_PRIVATE)
    private val pantalla = contexto.getSystemService(KeyguardManager::class.java)

    /** Las pantallas lo observan. Apagado mientras la persona no lo encienda. */
    var activo: Boolean by mutableStateOf(datos.getBoolean("activo", false))
        private set

    // No se guarda: si el sistema cierra la app, se vuelve a pedir.
    private var abierto by mutableStateOf(false)

    val cerrado get() = activo && !abierto

    /** Si el celular tiene huella, PIN, patrón o contraseña. Sin eso no hay con qué confirmar. */
    val sePuedeConfirmar get() = pantalla.isDeviceSecure

    fun abrir() {
        abierto = true
    }

    fun cerrar() {
        abierto = false
    }

    private var regresoHasta = 0L

    /** Llamar antes de salir a elegir un archivo: volver pronto no pide otra vez la huella. */
    fun esperarRegreso() {
        regresoHasta = SystemClock.elapsedRealtime() + 2 * 60_000
    }

    fun alSalir() {
        if (regresoHasta == 0L) cerrar()
    }

    fun alVolver() {
        if (regresoHasta != 0L && SystemClock.elapsedRealtime() > regresoHasta) cerrar()
        regresoHasta = 0
    }

    fun alternar() {
        activo = !activo
        datos.edit().putBoolean("activo", activo).apply()
        abrir() // Se acaba de confirmar.
    }
}
