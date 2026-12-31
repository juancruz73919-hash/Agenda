package com.agenda.personal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.ControlAvisos
import com.agenda.personal.R
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenRutinas
import com.agenda.personal.datos.Rutina
import com.agenda.personal.enEspanol
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * Devuelve cómo insertar una rutina en un día desde cualquier pestaña. Si choca con algo que ya
 * estaba, pregunta antes, y después ofrece deshacer en [mensajes].
 */
@Composable
internal fun insertadorDeRutinas(
    almacen: AlmacenRutinas,
    eventos: AlmacenEventos,
    avisos: ControlAvisos,
    pedirPermiso: () -> Unit,
    mensajes: SnackbarHostState,
): (Rutina, LocalDate) -> Unit {
    var enDuda by rememberSaveable { mutableStateOf<Pair<Rutina, LocalDate>?>(null) }
    val alcance = rememberCoroutineScope()
    val recursos = LocalResources.current

    fun insertar(rutina: Rutina, dia: LocalDate) {
        val creados = avisos.cambiar { almacen.insertar(rutina, dia) }
        if (rutina.eventos.any { it.alarma?.activa == true }) pedirPermiso()
        alcance.launch {
            // El mensaje anterior hablaba de otra rutina: que no tape este.
            mensajes.currentSnackbarData?.dismiss()
            val respuesta = mensajes.showSnackbar(
                message = recursos.getString(R.string.rutina_insertada, rutina.nombre, dia.enEspanol().lowercase()),
                actionLabel = recursos.getString(R.string.deshacer),
                duration = SnackbarDuration.Long,
            )
            if (respuesta == SnackbarResult.ActionPerformed) avisos.cambiar { almacen.quitar(creados) }
        }
    }

    enDuda?.let { (rutina, dia) ->
        val choques = remember(rutina, dia) { rutina.choques(eventos.entre(dia, dia)) }
        AlertDialog(
            onDismissRequest = { enDuda = null },
            title = { Text(stringResource(R.string.insertar_igual, rutina.nombre)) },
            text = {
                Text(
                    stringResource(
                        R.string.rutina_choca,
                        dia.enEspanol().lowercase(),
                        choques.joinToString { it.titulo },
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        enDuda = null
                        insertar(rutina, dia)
                    },
                ) { Text(stringResource(R.string.insertar)) }
            },
            dismissButton = {
                TextButton(onClick = { enDuda = null }) { Text(stringResource(R.string.cancelar)) }
            },
        )
    }
    return { rutina, dia ->
        if (rutina.choques(eventos.entre(dia, dia)).isEmpty()) insertar(rutina, dia) else enDuda = rutina to dia
    }
}

/** El botón que cambia crear un evento por insertar una de las [rutinas] en ese mismo día. */
@Composable
internal fun ElegirRutina(rutinas: List<Rutina>, alElegir: (Rutina) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { abierto = true }) {
        Icon(painterResource(R.drawable.ic_rutina), contentDescription = null, Modifier.size(20.dp))
        Text(stringResource(R.string.insertar_rutina), Modifier.padding(start = 8.dp))
    }
    if (abierto) {
        AlertDialog(
            onDismissRequest = { abierto = false },
            title = { Text(stringResource(R.string.insertar_rutina)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    rutinas.forEach { rutina ->
                        val cantidad = rutina.eventos.size
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { alElegir(rutina) }
                                .padding(vertical = 10.dp),
                        ) {
                            Text(rutina.nombre)
                            Nota(pluralStringResource(R.plurals.cantidad_eventos, cantidad, cantidad))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { abierto = false }) { Text(stringResource(R.string.cancelar)) }
            },
        )
    }
}
