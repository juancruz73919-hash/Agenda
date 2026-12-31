package com.agenda.personal.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.agenda.personal.datos.ColorEvento

private val colores = darkColorScheme(
    primary = Color(0xFF8AB8E6),
    onPrimary = Color(0xFF0B2239),
    primaryContainer = Color(0xFF1D4467),
    onPrimaryContainer = Color(0xFFD5E8FA),
    secondaryContainer = Color(0xFF1D4467),
    onSecondaryContainer = Color(0xFFD5E8FA),
    secondary = Color(0xFF8AB8E6),
    background = Color(0xFF101215),
    onBackground = Color(0xFFE3E5E8),
    surface = Color(0xFF101215),
    onSurface = Color(0xFFE3E5E8),
    onSurfaceVariant = Color(0xFF9DA3AB),
    surfaceContainer = Color(0xFF1B1E22),
    surfaceContainerHigh = Color(0xFF212529),
    surfaceContainerHighest = Color(0xFF2A2E33),
    outline = Color(0xFF50565E),
    outlineVariant = Color(0xFF262A2F),
    error = Color(0xFFF08A73),
)

/** Color de fondo del bloque; todos admiten texto blanco encima. */
val ColorEvento.fondo: Color
    get() = when (this) {
        ColorEvento.AZUL -> Color(0xFF0A639C)
        ColorEvento.ROJO -> Color(0xFFA8321A)
        ColorEvento.AMARILLO -> Color(0xFF8F6508)
        ColorEvento.LAVANDA -> Color(0xFF575A9C)
        ColorEvento.VERDE -> Color(0xFF17663F)
    }

/** El mismo tono, más claro, para contornos finos sobre el fondo oscuro. */
val ColorEvento.borde: Color
    get() = lerp(fondo, Color.White, 0.3f)

/** La llama de las rachas. */
val colorRacha = Color(0xFFF2A65A)

/** Marcas de ingresos, gastos y saldo; se distinguen también con daltonismo. */
val colorIngreso = Color(0xFF00A888)
val colorGasto = Color(0xFFE76624)
val colorSaldo = Color(0xFF338CED)

/** El periodo con el que se compara, al lado de [colorSaldo]. */
val colorAnterior = Color(0xFF7C838C)

/** Tema de la app: siempre oscuro, sin importar el modo del celular. */
@Composable
fun AgendaTheme(contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colores, content = contenido)
}
