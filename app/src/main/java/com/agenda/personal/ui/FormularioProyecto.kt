package com.agenda.personal.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.agenda.personal.R
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.Tarea
import com.agenda.personal.fechaCorta
import java.time.LocalDate

/** Pantalla para crear un proyecto, o cambiarlo si [proyecto] no es null. */
@Composable
internal fun FormularioProyecto(
    proyecto: Proyecto?,
    hoy: LocalDate,
    alGuardar: (Proyecto) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(proyecto?.nombre.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(proyecto?.color ?: ColorEvento.AZUL) }
    var limite by rememberSaveable { mutableStateOf(proyecto?.limite) }
    var notas by rememberSaveable { mutableStateOf(proyecto?.notas.orEmpty()) }
    var confirmarBorrado by remember { mutableStateOf(false) }

    PantallaFormulario(
        titulo = if (proyecto == null) R.string.nuevo_proyecto else R.string.editar_proyecto,
        valido = nombre.isNotBlank(),
        alGuardar = { alGuardar(Proyecto(proyecto?.id ?: 0, nombre.trim(), color, notas.trim(), limite)) },
        alCerrar = alCerrar,
        alBorrar = { confirmarBorrado = true }.takeIf { proyecto != null },
    ) {
        CampoNombre(nombre) { nombre = it }
        Colores(color) { color = it }
        CampoLimite(limite, hoy) { limite = it }
        OutlinedTextField(
            value = notas,
            onValueChange = { notas = it },
            label = { Text(stringResource(R.string.notas_opcionales)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (confirmarBorrado) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_proyecto),
            stringResource(R.string.borrar_proyecto_texto, proyecto?.nombre.orEmpty()),
            alBorrar,
        ) { confirmarBorrado = false }
    }
}

/** Pantalla para cambiar o borrar una tarea. Solo pregunta antes de borrar si tiene [subtareas]. */
@Composable
internal fun FormularioTarea(
    tarea: Tarea,
    subtareas: Int,
    hoy: LocalDate,
    alGuardar: (Tarea) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(tarea.nombre) }
    var limite by rememberSaveable { mutableStateOf(tarea.limite) }
    var confirmarBorrado by remember { mutableStateOf(false) }

    PantallaFormulario(
        titulo = if (tarea.padreId == null) R.string.editar_tarea else R.string.editar_subtarea,
        valido = nombre.isNotBlank(),
        alGuardar = { alGuardar(tarea.copy(nombre = nombre.trim(), limite = limite)) },
        alCerrar = alCerrar,
        alBorrar = { if (subtareas == 0) alBorrar() else confirmarBorrado = true },
    ) {
        CampoNombre(nombre) { nombre = it }
        CampoLimite(limite, hoy) { limite = it }
    }
    if (confirmarBorrado) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_tarea),
            pluralStringResource(R.plurals.borrar_tarea_texto, subtareas, tarea.nombre, subtareas),
            alBorrar,
        ) { confirmarBorrado = false }
    }
}

@Composable
internal fun CampoNombre(nombre: String, alCambiar: (String) -> Unit) {
    OutlinedTextField(
        value = nombre,
        onValueChange = alCambiar,
        label = { Text(stringResource(R.string.nombre)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CampoLimite(limite: LocalDate?, hoy: LocalDate, alCambiar: (LocalDate?) -> Unit) {
    var eligiendo by remember { mutableStateOf(false) }
    Dato(R.string.fecha_limite, limite?.fechaCorta() ?: stringResource(R.string.sin_fecha_limite)) { eligiendo = true }
    if (limite != null) {
        TextButton(onClick = { alCambiar(null) }) { Text(stringResource(R.string.quitar_fecha_limite)) }
    }
    if (eligiendo) ElegirFecha(limite ?: hoy, { eligiendo = false }) { alCambiar(it) }
}

@Composable
internal fun ConfirmarBorrado(titulo: String, texto: String, alBorrar: () -> Unit, alCerrar: () -> Unit) =
    Confirmar(titulo, texto, stringResource(R.string.borrar), alBorrar, alCerrar)

@Composable
internal fun Confirmar(
    titulo: String,
    texto: String,
    boton: String,
    alConfirmar: () -> Unit,
    alCerrar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(titulo) },
        text = { Text(texto) },
        confirmButton = { TextButton(onClick = alConfirmar) { Text(boton) } },
        dismissButton = { TextButton(onClick = alCerrar) { Text(stringResource(R.string.cancelar)) } },
    )
}
