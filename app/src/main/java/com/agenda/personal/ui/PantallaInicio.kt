package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.agenda.personal.R
import com.agenda.personal.enEspanol
import java.time.LocalDate

@Composable
fun PantallaInicio() {
    var hoy by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var dia by rememberSaveable { mutableStateOf(hoy) }

    // Si la app quedó abierta de un día para otro, actualiza "hoy" al volver a ella.
    LifecycleResumeEffect(Unit) {
        val ahora = LocalDate.now()
        if (dia == hoy) dia = ahora
        hoy = ahora
        onPauseOrDispose { }
    }

    ContenidoInicio(dia = dia, hoy = hoy, alCambiarDia = { dia = it })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContenidoInicio(
    dia: LocalDate,
    hoy: LocalDate,
    alCambiarDia: (LocalDate) -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
    ) { margenes ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(margenes)
                .padding(horizontal = 16.dp),
        ) {
            Text(text = dia.enEspanol(), style = MaterialTheme.typography.titleLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = { alCambiarDia(dia.minusDays(1)) }) {
                    Text(stringResource(R.string.dia_anterior))
                }
                TextButton(onClick = { alCambiarDia(hoy) }, enabled = dia != hoy) {
                    Text(stringResource(R.string.hoy))
                }
                TextButton(onClick = { alCambiarDia(dia.plusDays(1)) }) {
                    Text(stringResource(R.string.dia_siguiente))
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.sin_actividades),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun VistaPrevia() {
    val hoy = LocalDate.of(2026, 1, 1)
    AgendaTheme {
        ContenidoInicio(dia = hoy, hoy = hoy, alCambiarDia = {})
    }
}
