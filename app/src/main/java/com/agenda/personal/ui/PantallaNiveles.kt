package com.agenda.personal.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.Progreso
import com.agenda.personal.R
import com.agenda.personal.XP_DIA_CUMPLIDO
import com.agenda.personal.XP_RACHA_MAXIMA
import com.agenda.personal.XP_RECORD
import com.agenda.personal.XP_SERIE
import com.agenda.personal.datos.Actividad

/** El nivel general y el de cada actividad, de la más avanzada a la que menos. */
@Composable
internal fun PantallaNiveles(
    actividades: List<Actividad>,
    progreso: Progreso,
    alAbrirActividad: (Long) -> Unit,
    alCerrar: () -> Unit,
) {
    SubPantalla(R.string.niveles, alCerrar) {
        Tarjeta {
            Text(stringResource(R.string.nivel_general), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${progreso.general.numero}", style = MaterialTheme.typography.displaySmall)
            AvanceNivel(
                stringResource(R.string.xp_total, progreso.general.xp),
                progreso.general,
                MaterialTheme.colorScheme.primary,
            )
        }
        if (actividades.isEmpty()) Nota(stringResource(R.string.sin_niveles), Modifier.padding(8.dp))
        actividades.sortedByDescending { progreso.niveles.getValue(it.id).xp }.forEach {
            val nivel = progreso.niveles.getValue(it.id)
            TarjetaTocable({ alAbrirActividad(it.id) }) {
                AvanceNivel(stringResource(R.string.nivel_de, it.nombre, nivel.numero), nivel, it.color.borde)
            }
        }
        Tarjeta {
            Text(stringResource(R.string.como_se_gana), style = MaterialTheme.typography.titleSmall)
            Nota(
                stringResource(R.string.reglas_xp, XP_DIA_CUMPLIDO, XP_RACHA_MAXIMA, XP_SERIE, XP_RECORD),
                Modifier.padding(top = 8.dp),
            )
        }
    }
}
