package com.agenda.personal.datos

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Las paletas para elegir, todas oscuras. Sus colores están en `Tema.kt`. Se guardan por su nombre. */
enum class Paleta { AZUL, NEGRO, BOSQUE, VIOLETA, VINO, CAFE }

/** Guarda la paleta elegida. */
class Apariencia(contexto: Context) {
    private val datos = contexto.getSharedPreferences("apariencia", Context.MODE_PRIVATE)

    /** Las pantallas la observan. Una que ya no exista vuelve a la primera. */
    var paleta: Paleta by mutableStateOf(
        Paleta.entries.find { it.name == datos.getString("paleta", null) } ?: Paleta.AZUL,
    )
        private set

    fun elegir(nueva: Paleta) {
        paleta = nueva
        datos.edit().putString("paleta", nueva.name).apply()
    }
}
