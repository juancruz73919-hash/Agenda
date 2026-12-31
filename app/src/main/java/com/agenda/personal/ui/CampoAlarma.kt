package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.MINUTOS_DEL_DIA
import com.agenda.personal.duracionCorta
import com.agenda.personal.horaCorta
import com.agenda.personal.momentoDelAviso
import java.time.LocalDateTime

private val anticipaciones =
    listOf(0, 5, 10, 15, 30, 60, 2 * 60, MINUTOS_DEL_DIA, 2 * MINUTOS_DEL_DIA, 7 * MINUTOS_DEL_DIA)

/** La hora que se propone al encender el primer recordatorio de una actividad. */
private const val RECORDATORIO_INICIAL = 8 * 60

/** El interruptor de la alarma de un evento y, si está encendida, con cuánta anticipación avisa. */
@Composable
internal fun AlarmaDeEvento(
    evento: Evento,
    anticipacionInicial: Int,
    conFecha: Boolean = true,
    alCambiar: (Alarma?) -> Unit,
) {
    var eligiendo by remember { mutableStateOf(false) }
    val alarma = evento.alarma
    val activa = alarma?.activa == true
    Column {
        Interruptor(R.string.alarma, activa) {
            alCambiar(alarma?.copy(activa = it) ?: Alarma(anticipacionInicial, it))
        }
        if (alarma != null && activa) {
            Dato(R.string.avisar, textoAnticipacion(alarma.minutos)) { eligiendo = true }
            if (evento.todoElDia) Ayuda(R.string.ayuda_todo_el_dia)
            val momento = evento.momentoDelAviso().takeIf { conFecha }
            if (momento != null && momento <= LocalDateTime.now()) Ayuda(R.string.alarma_pasada)
        }
    }
    if (eligiendo && alarma != null) {
        ElegirAnticipacion(alarma.minutos, { eligiendo = false }) { alCambiar(alarma.copy(minutos = it)) }
    }
}

/** El recordatorio opcional de una actividad. Al encenderlo pide la hora. */
@Composable
internal fun AlarmaDeActividad(alarma: Alarma?, alCambiar: (Alarma?) -> Unit) {
    var eligiendo by remember { mutableStateOf(false) }
    val activa = alarma?.activa == true
    Column {
        Interruptor(R.string.recordatorio, activa) {
            alCambiar(alarma?.copy(activa = it) ?: Alarma(RECORDATORIO_INICIAL, it))
            eligiendo = it
        }
        if (alarma != null && activa) {
            Dato(R.string.hora_recordatorio, horaCorta(alarma.minutos)) { eligiendo = true }
        }
        Ayuda(R.string.ayuda_recordatorio)
    }
    if (eligiendo && alarma != null) {
        ElegirHora(R.string.hora_recordatorio, alarma.minutos, { eligiendo = false }) {
            alCambiar(alarma.copy(minutos = it))
        }
    }
}

@Composable
internal fun Interruptor(etiqueta: Int, activo: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(activo, role = Role.Switch, onValueChange = alCambiar)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(etiqueta), Modifier.weight(1f))
        Switch(checked = activo, onCheckedChange = null)
    }
}

@Composable
internal fun Ayuda(texto: Int) {
    Text(
        stringResource(texto),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Por ejemplo "10 min antes", "1 día antes" o "A la hora del evento". */
@Composable
internal fun textoAnticipacion(minutos: Int): String {
    if (minutos == 0) return stringResource(R.string.a_la_hora)
    val dias = minutos / MINUTOS_DEL_DIA
    val cantidad = if (dias > 0) {
        pluralStringResource(R.plurals.dias_racha, dias, dias)
    } else {
        duracionCorta(minutos * 60L)
    }
    return stringResource(R.string.antes, cantidad)
}

@Composable
internal fun ElegirAnticipacion(actual: Int, alCerrar: () -> Unit, alElegir: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(stringResource(R.string.anticipacion)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                anticipaciones.forEach { minutos ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(minutos == actual, role = Role.RadioButton) {
                                alElegir(minutos)
                                alCerrar()
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = minutos == actual, onClick = null)
                        Text(textoAnticipacion(minutos))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = alCerrar) { Text(stringResource(R.string.cancelar)) }
        },
    )
}
