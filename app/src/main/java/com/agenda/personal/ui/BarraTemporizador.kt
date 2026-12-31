package com.agenda.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.ControlTemporizador
import com.agenda.personal.R
import com.agenda.personal.Temporizador
import com.agenda.personal.datos.Actividad
import com.agenda.personal.formatoReloj
import kotlinx.coroutines.delay

/** El mini reproductor: qué está en marcha, cuánto va y los botones para pausar y terminar. */
@Composable
fun BarraTemporizador(
    actividad: Actividad,
    temporizador: Temporizador,
    control: ControlTemporizador,
    alTerminar: () -> Unit,
) {
    var ahora by remember(temporizador) { mutableStateOf(control.ahora()) }
    // Solo refresca la pantalla: el tiempo se calcula con las horas guardadas.
    LaunchedEffect(temporizador) {
        while (temporizador.corriendo) {
            ahora = control.ahora()
            if (temporizador.vencido(ahora)) control.recuperar()
            delay(1000 - temporizador.transcurrido(ahora).toMillis() % 1000)
        }
    }
    val objetivo = temporizador.objetivo
    val milis = temporizador.visible(ahora).toMillis()
    // La cuenta regresiva redondea hacia arriba, para llegar a 0:00 justo al terminar.
    val segundos = if (objetivo != null) (milis + 999) / 1000 else milis / 1000

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column {
            Row(
                Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(12.dp)
                        .background(actividad.color.fondo, CircleShape),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        actividad.nombre,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!temporizador.corriendo) {
                        Text(
                            stringResource(R.string.en_pausa),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    formatoReloj(segundos),
                    // Cifras del mismo ancho, para que el texto no tiemble cada segundo.
                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                )
                Row {
                    if (temporizador.corriendo) {
                        IconButton(onClick = control::pausar) {
                            Icon(painterResource(R.drawable.ic_pausar), stringResource(R.string.pausar))
                        }
                    } else {
                        IconButton(onClick = control::reanudar) {
                            Icon(painterResource(R.drawable.ic_iniciar), stringResource(R.string.reanudar))
                        }
                    }
                    IconButton(onClick = alTerminar) {
                        Icon(painterResource(R.drawable.ic_terminar), stringResource(R.string.terminar))
                    }
                }
            }
            if (objetivo != null) {
                LinearProgressIndicator(
                    progress = { 1f - milis.toFloat() / objetivo.toMillis() },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                    drawStopIndicator = { },
                )
            }
        }
    }
}
