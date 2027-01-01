package com.agenda.personal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Paleta
import com.agenda.personal.ui.SUAVE_SOBRE_COLOR
import com.agenda.personal.ui.borde
import com.agenda.personal.ui.colorAnterior
import com.agenda.personal.ui.colorGasto
import com.agenda.personal.ui.colorIngreso
import com.agenda.personal.ui.colorRacha
import com.agenda.personal.ui.colorSaldo
import com.agenda.personal.ui.colores
import com.agenda.personal.ui.fondo
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los contrastes mínimos de WCAG: 4,5 para texto y 3 para iconos y gráficas. */
class PaletasTest {
    private fun contraste(a: Color, b: Color): Float {
        val (oscuro, claro) = listOf(a.luminance(), b.luminance()).sorted()
        return (claro + 0.05f) / (oscuro + 0.05f)
    }

    private fun exigir(minimo: Float, paleta: Paleta, que: String, color: Color, fondo: Color) {
        val contraste = contraste(color, fondo)
        assertTrue("$paleta, $que: $contraste", contraste >= minimo)
    }

    @Test
    fun todoSeLeeEnTodasLasPaletas() {
        for (paleta in Paleta.entries) with(paleta.colores) {
            for (fondo in listOf(background, surfaceContainer, surfaceContainerHigh, surfaceContainerHighest)) {
                exigir(4.5f, paleta, "texto", onSurface, fondo)
                exigir(4.5f, paleta, "texto suave", onSurfaceVariant, fondo)
                exigir(4.5f, paleta, "principal", primary, fondo)
                exigir(4.5f, paleta, "error", error, fondo)
            }
            exigir(4.5f, paleta, "botón", onPrimary, primary)
            exigir(4.5f, paleta, "contenedor", onPrimaryContainer, primaryContainer)
            // Los bloques de color de Inicio, Finanzas y Actividades llevan texto blanco, y el suave es algo transparente.
            for (bloque in ColorEvento.entries.map { it.fondo } + primaryContainer) {
                val suave = Color.White.copy(alpha = SUAVE_SOBRE_COLOR).compositeOver(bloque)
                exigir(4.5f, paleta, "texto suave sobre $bloque", suave, bloque)
            }
            val marcas = listOf(colorRacha, colorIngreso, colorGasto, colorSaldo, colorAnterior)
            for (marca in marcas + ColorEvento.entries.map { it.borde }) {
                exigir(3f, paleta, "marca $marca", marca, surfaceContainer)
            }
        }
    }
}
