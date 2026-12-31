package com.agenda.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.datos.Apariencia
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Paleta

internal val Paleta.nombre: Int
    get() = when (this) {
        Paleta.AZUL -> R.string.paleta_azul
        Paleta.NEGRO -> R.string.paleta_negro
        Paleta.BOSQUE -> R.string.paleta_bosque
        Paleta.VIOLETA -> R.string.paleta_violeta
        Paleta.VINO -> R.string.paleta_vino
        Paleta.CAFE -> R.string.paleta_cafe
    }

/** Las paletas, cada una pintada con sus propios colores. Tocar una la aplica en toda la app. */
@Composable
internal fun PantallaColores(apariencia: Apariencia, alCerrar: () -> Unit) {
    SubPantalla(R.string.colores, alCerrar) {
        Nota(stringResource(R.string.ayuda_colores), Modifier.padding(horizontal = 4.dp))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Paleta.entries.chunked(2).forEach { fila ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    fila.forEach {
                        Muestra(it, it == apariencia.paleta, Modifier.weight(1f)) { apariencia.elegir(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Muestra(paleta: Paleta, elegida: Boolean, modifier: Modifier, alElegir: () -> Unit) {
    val forma = RoundedCornerShape(12.dp)
    AgendaTheme(paleta) {
        val colores = MaterialTheme.colorScheme
        Column(
            modifier
                .clip(forma)
                .background(colores.background)
                .border(if (elegida) 2.dp else 1.dp, if (elegida) colores.primary else colores.outline, forma)
                .selectable(elegida, role = Role.RadioButton, onClick = alElegir)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(colores.surfaceContainer, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(ColorEvento.AZUL to 44, ColorEvento.VERDE to 28, ColorEvento.ROJO to 36).forEach { (color, alto) ->
                    Box(Modifier.weight(1f).height(alto.dp).background(color.fondo, formaBloque))
                }
                Box(
                    Modifier
                        .align(Alignment.Bottom)
                        .size(24.dp)
                        .background(colores.primaryContainer, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_mas),
                        contentDescription = null,
                        Modifier.size(16.dp),
                        tint = colores.onPrimaryContainer,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(paleta.nombre),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    color = colores.onBackground,
                )
                Box(
                    Modifier
                        .size(24.dp)
                        .background(colores.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (elegida) {
                        Icon(
                            painterResource(R.drawable.ic_hecho),
                            contentDescription = null,
                            Modifier.size(16.dp),
                            tint = colores.onPrimary,
                        )
                    }
                }
            }
        }
    }
}
