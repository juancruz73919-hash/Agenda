package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.datos.CategoriaTiempo

internal val CategoriaTiempo?.nombre: Int
    get() = when (this) {
        CategoriaTiempo.ESTUDIO -> R.string.cat_estudio
        CategoriaTiempo.TRABAJO -> R.string.cat_trabajo
        CategoriaTiempo.EJERCICIO -> R.string.cat_ejercicio
        CategoriaTiempo.ENTRETENIMIENTO -> R.string.cat_entretenimiento
        CategoriaTiempo.DESCANSO -> R.string.cat_descanso
        CategoriaTiempo.PERSONAL -> R.string.cat_personal
        null -> R.string.sin_categoria
    }

/** Elegir una categoría es opcional: tocar la elegida la quita. */
@Composable
internal fun CampoCategoria(elegida: CategoriaTiempo?, alElegir: (CategoriaTiempo?) -> Unit) {
    Column {
        Text(stringResource(R.string.categoria), color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoriaTiempo.entries.forEach {
                FilterChip(
                    selected = it == elegida,
                    onClick = { alElegir(if (it == elegida) null else it) },
                    label = { Text(stringResource(it.nombre)) },
                )
            }
        }
    }
}
