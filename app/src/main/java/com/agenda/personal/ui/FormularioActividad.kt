package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Regla
import com.agenda.personal.diasDeLaSemana
import com.agenda.personal.inicial
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Una actividad nueva empieza con reglas amables: 5 minutos bastan y se perdona un fallo por semana. */
private const val MINIMO_INICIAL = "5"
private const val GRACIA_INICIAL = "7"

/** Pantalla para crear una actividad, o cambiarla si [actividad] no es null. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormularioActividad(
    actividad: Actividad?,
    hoy: LocalDate,
    alGuardar: (Actividad) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    val regla = actividad?.reglaActual
    var nombre by rememberSaveable { mutableStateOf(actividad?.nombre.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(actividad?.color ?: ColorEvento.AZUL) }
    var categoria by rememberSaveable { mutableStateOf(actividad?.categoria) }
    var dias by rememberSaveable { mutableStateOf(regla?.dias ?: DayOfWeek.entries.toSet()) }
    var duracion by rememberSaveable { mutableStateOf(enCampo(actividad?.duracionMinutos)) }
    var minimo by rememberSaveable {
        mutableStateOf(regla?.let { enCampo(it.minimoSegundos / 60) } ?: MINIMO_INICIAL)
    }
    var gracia by rememberSaveable {
        mutableStateOf(regla?.let { enCampo(it.graciaDias) } ?: GRACIA_INICIAL)
    }
    var alarma by rememberSaveable { mutableStateOf(actividad?.alarma) }
    var confirmarBorrado by remember { mutableStateOf(false) }

    val duracionMinutos = duracion.toIntOrNull()?.takeIf { it > 0 }
    val minimoMinutos = minimo.toIntOrNull() ?: 0
    val minimoValido = duracionMinutos == null || minimoMinutos <= duracionMinutos
    BackHandler(onBack = alCerrar)

    fun guardar() {
        val nueva = Regla(
            // Nunca antes de la última, por si el celular volvió a una zona donde aún es ayer.
            desde = maxOf(hoy, regla?.desde ?: hoy),
            dias = dias,
            minimoSegundos = minimoMinutos * 60,
            graciaDias = gracia.toIntOrNull() ?: 0,
        )
        val anteriores = actividad?.reglas.orEmpty()
        val sinCambios = regla != null && nueva.copy(desde = regla.desde) == regla
        alGuardar(
            Actividad(
                id = actividad?.id ?: 0,
                nombre = nombre.trim(),
                color = color,
                duracionMinutos = duracionMinutos,
                creada = actividad?.creada ?: hoy,
                reglas = if (sinCambios) anteriores else anteriores + nueva,
                alarma = alarma,
                categoria = categoria,
            ),
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val texto = if (actividad == null) R.string.nueva_actividad else R.string.editar_actividad
                    Text(stringResource(texto))
                },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
                actions = {
                    if (actividad != null) {
                        IconButton(onClick = { confirmarBorrado = true }) {
                            Icon(painterResource(R.drawable.ic_borrar), stringResource(R.string.borrar))
                        }
                    }
                    Button(
                        onClick = ::guardar,
                        enabled = nombre.isNotBlank() && dias.isNotEmpty() && minimoValido,
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(stringResource(R.string.guardar)) }
                },
            )
        },
    ) { margenes ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = nombre,
                onValueChange = { nombre = it },
                label = { Text(stringResource(R.string.nombre)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Colores(color) { color = it }
            CampoCategoria(categoria) { categoria = it }
            Text(
                stringResource(R.string.dias_que_toca),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DiasDeLaSemana(dias) { dias = it }
            AlarmaDeActividad(alarma) { alarma = it }
            Numero(duracion, R.string.duracion_estimada, stringResource(R.string.ayuda_duracion)) {
                duracion = it
            }
            Numero(
                minimo,
                R.string.minimo,
                stringResource(if (minimoValido) R.string.ayuda_minimo else R.string.error_minimo),
                error = !minimoValido,
            ) { minimo = it }
            Numero(gracia, R.string.gracia, stringResource(R.string.ayuda_gracia)) { gracia = it }
            if (actividad != null) {
                Text(
                    stringResource(R.string.cambio_desde_hoy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (confirmarBorrado) {
        AlertDialog(
            onDismissRequest = { confirmarBorrado = false },
            title = { Text(stringResource(R.string.confirmar_borrar_actividad)) },
            text = { Text(actividad?.nombre.orEmpty()) },
            confirmButton = {
                TextButton(onClick = alBorrar) { Text(stringResource(R.string.borrar)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmarBorrado = false }) {
                    Text(stringResource(R.string.cancelar))
                }
            },
        )
    }
}

/** Un número opcional: el cero se muestra vacío. */
private fun enCampo(numero: Int?): String = numero?.takeIf { it > 0 }?.toString().orEmpty()

@Composable
internal fun Numero(
    valor: String,
    etiqueta: Int,
    ayuda: String,
    error: Boolean = false,
    digitos: Int = 3,
    alCambiar: (String) -> Unit,
) {
    OutlinedTextField(
        value = valor,
        onValueChange = { alCambiar(it.filter(Char::isDigit).take(digitos)) },
        label = { Text(stringResource(etiqueta)) },
        supportingText = { Text(ayuda) },
        isError = error,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun DiasDeLaSemana(elegidos: Set<DayOfWeek>, alCambiar: (Set<DayOfWeek>) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        diasDeLaSemana.forEach { dia ->
            BotonDia(dia, dia in elegidos, Modifier.weight(1f)) {
                alCambiar(if (dia in elegidos) elegidos - dia else elegidos + dia)
            }
        }
    }
}

@Composable
private fun BotonDia(dia: DayOfWeek, elegido: Boolean, modifier: Modifier, alCambiar: () -> Unit) {
    val nombre = dia.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es"))
    val colores = MaterialTheme.colorScheme
    Box(
        modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(if (elegido) colores.primary else colores.surfaceContainerHighest)
            .toggleable(elegido, role = Role.Checkbox) { alCambiar() }
            .semantics { contentDescription = nombre },
        contentAlignment = Alignment.Center,
    ) {
        Text(dia.inicial(), color = if (elegido) colores.onPrimary else colores.onSurface)
    }
}
