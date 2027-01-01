package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.Ritmo
import com.agenda.personal.duracionCorta

/** Elige cuánto duran los bloques y descansos antes de empezar. Propone lo último que se usó. */
@Composable
fun ElegirRitmo(inicial: Ritmo, minimoMinutos: Int, alEmpezar: (Ritmo) -> Unit, alCerrar: () -> Unit) {
    var trabajo by rememberSaveable { mutableIntStateOf(inicial.trabajo) }
    var descanso by rememberSaveable { mutableIntStateOf(inicial.descanso) }
    var largo by rememberSaveable { mutableIntStateOf(inicial.descansoLargo) }
    var bloques by rememberSaveable { mutableIntStateOf(inicial.bloques) }

    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(stringResource(R.string.modo_enfoque)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.ayuda_enfoque), Modifier.padding(bottom = 8.dp))
                Cantidad(R.string.minutos_trabajo, trabajo, 5..180 step 5) { trabajo = it }
                Cantidad(R.string.minutos_descanso, descanso, 1..60 step 1) { descanso = it }
                Cantidad(R.string.minutos_descanso_largo, largo, 5..120 step 5) { largo = it }
                Cantidad(R.string.bloques_por_vuelta, bloques, 1..12 step 1) { bloques = it }
                if (trabajo < minimoMinutos) {
                    Text(
                        stringResource(R.string.bloque_corto, duracionCorta(minimoMinutos * 60L)),
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { alEmpezar(Ritmo(trabajo, descanso, largo, bloques)) }) {
                Text(stringResource(R.string.empezar))
            }
        },
        dismissButton = {
            TextButton(onClick = alCerrar) { Text(stringResource(R.string.cancelar)) }
        },
    )
}

/** Un número entre dos botones, que solo toma los [valores] posibles. [texto] es como se muestra. */
@Composable
internal fun Cantidad(
    etiqueta: Int,
    valor: Int,
    valores: IntProgression,
    texto: String = "$valor",
    alCambiar: (Int) -> Unit,
) {
    val nombre = stringResource(etiqueta)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(nombre, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
        IconButton(onClick = { alCambiar(valor - valores.step) }, enabled = valor > valores.first) {
            Icon(painterResource(R.drawable.ic_menos), stringResource(R.string.reducir, nombre))
        }
        Text(
            texto,
            Modifier.widthIn(min = 32.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        IconButton(onClick = { alCambiar(valor + valores.step) }, enabled = valor < valores.last) {
            Icon(painterResource(R.drawable.ic_mas), stringResource(R.string.aumentar, nombre))
        }
    }
}
