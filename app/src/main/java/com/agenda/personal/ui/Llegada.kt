package com.agenda.personal.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.agenda.personal.Pedido
import com.agenda.personal.TipoHallazgo

/** Lo que se tocó en la búsqueda, hasta que su pantalla lo abre. */
internal class Llegada {
    var pedido: Pedido? by mutableStateOf(null)
}

internal val LocalLlegada = staticCompositionLocalOf<Llegada> { error("Falta quien la provea") }

/**
 * Llama a [abrir] si se llegó a esta pantalla desde la búsqueda para ver algo de esos [tipos]. Va antes de
 * lo que la pantalla pueda tener abierto, para que no lo tape.
 */
@Composable
internal fun AlLlegar(vararg tipos: TipoHallazgo, abrir: (Pedido) -> Unit) {
    val llegada = LocalLlegada.current
    val pedido = llegada.pedido?.takeIf { it.tipo in tipos } ?: return
    LaunchedEffect(pedido) {
        abrir(pedido)
        llegada.pedido = null
    }
}
