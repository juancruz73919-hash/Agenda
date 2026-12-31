package com.agenda.personal.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val coloresClaros = lightColorScheme(primary = Color(0xFF2F5D8A))
private val coloresOscuros = darkColorScheme(primary = Color(0xFF9CC7F0))

/** Tema de la app; sigue el modo claro u oscuro del celular. */
@Composable
fun AgendaTheme(contenido: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) coloresOscuros else coloresClaros,
        content = contenido,
    )
}
