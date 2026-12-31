package com.agenda.personal

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.agenda.personal.ui.Modulo

/**
 * Cómo quiere la persona su pantalla de inicio. [modulos] siempre los tiene todos, también los
 * [ocultos], para que al volver a mostrar uno recupere su lugar. El [destacado] va primero y nunca está oculto.
 */
data class OrdenInicio(
    val modulos: List<Modulo> = Modulo.entries,
    val ocultos: Set<Modulo> = emptySet(),
    val destacado: Modulo? = Modulo.CUENTAS,
) {
    /** Los que se ven debajo del destacado. */
    val visibles: List<Modulo> get() = modulos.filter { it != destacado && it !in ocultos }

    fun mover(modulo: Modulo, posicion: Int): OrdenInicio {
        val resto = modulos - modulo
        val lugar = posicion.coerceIn(0, resto.size)
        return copy(modulos = resto.take(lugar) + modulo + resto.drop(lugar))
    }

    fun mostrar(modulo: Modulo, visible: Boolean): OrdenInicio =
        if (visible) {
            copy(ocultos = ocultos - modulo)
        } else {
            copy(ocultos = ocultos + modulo, destacado = destacado.takeIf { it != modulo })
        }

    /** Solo hay un destacado: elegir otro lo reemplaza y tocar el mismo lo quita. */
    fun alternarDestacado(modulo: Modulo): OrdenInicio =
        if (modulo == destacado) copy(destacado = null) else copy(ocultos = ocultos - modulo, destacado = modulo)
}

/** Los módulos de una lista de nombres guardada. Los que no conoce esta versión se ignoran. */
private fun modulosDe(nombres: String): List<Modulo> =
    nombres.split(',').mapNotNull { nombre -> Modulo.entries.find { it.name == nombre } }.distinct()

/** Completa un orden guardado con los módulos que se crearon después: cada uno va detrás del que lo precede en [Modulo]. */
internal fun List<Modulo>.conLosNuevos(): List<Modulo> {
    val completa = toMutableList()
    Modulo.entries.forEachIndexed { i, modulo ->
        if (modulo !in completa) completa.add(if (i == 0) 0 else completa.indexOf(Modulo.entries[i - 1]) + 1, modulo)
    }
    return completa
}

/** Guarda el [OrdenInicio]. */
class AjustesInicio(contexto: Context) {
    private val datos = contexto.getSharedPreferences("inicio", Context.MODE_PRIVATE)

    /** Las pantallas lo observan. */
    var orden: OrdenInicio by mutableStateOf(leer())
        private set

    fun guardar(nuevo: OrdenInicio) {
        datos.edit()
            .putString("orden", nuevo.modulos.joinToString(",") { it.name })
            .putString("ocultos", nuevo.ocultos.joinToString(",") { it.name })
            .putString("destacado", nuevo.destacado?.name.orEmpty())
            .apply()
        orden = nuevo
    }

    /** Borra lo elegido, así que un módulo nuevo también puede cambiar el orden inicial. */
    fun restablecer() {
        datos.edit().clear().apply()
        orden = OrdenInicio()
    }

    private fun leer(): OrdenInicio {
        val modulos = datos.getString("orden", null) ?: return OrdenInicio()
        return OrdenInicio(
            modulos = modulosDe(modulos).conLosNuevos(),
            ocultos = modulosDe(datos.getString("ocultos", null).orEmpty()).toSet(),
            destacado = modulosDe(datos.getString("destacado", null).orEmpty()).firstOrNull(),
        )
    }
}
