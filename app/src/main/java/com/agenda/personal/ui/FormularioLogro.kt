package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.Avance
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Logro
import com.agenda.personal.datos.MedidaLogro
import com.agenda.personal.fechaCorta
import java.time.LocalDate

private enum class FechaLogro { DESDE, HASTA }

/** Pantalla para crear un logro, o cambiarlo si [logro] no es null. */
@Composable
internal fun FormularioLogro(
    logro: Logro?,
    avances: List<Avance>,
    actividades: List<Actividad>,
    hoy: LocalDate,
    alGuardar: (Logro) -> Unit,
    alBorrar: () -> Unit,
    alBorrarAvance: (Long) -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(logro?.nombre.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(logro?.color ?: ColorEvento.AMARILLO) }
    var medida by rememberSaveable { mutableStateOf(logro?.medida ?: MedidaLogro.DIAS) }
    var actividadId by rememberSaveable { mutableStateOf(logro?.actividadId) }
    var cantidad by rememberSaveable { mutableStateOf(logro?.cantidad?.toString().orEmpty()) }
    var unidad by rememberSaveable { mutableStateOf(logro?.unidad.orEmpty()) }
    var desde by rememberSaveable { mutableStateOf(logro?.desde) }
    var hasta by rememberSaveable { mutableStateOf(logro?.hasta) }
    var eligiendo by remember { mutableStateOf<FechaLogro?>(null) }
    var confirmarBorrado by remember { mutableStateOf(false) }

    val manual = medida == MedidaLogro.MANUAL
    val conDesde = !manual && medida != MedidaLogro.NIVEL
    val numero = cantidad.toIntOrNull() ?: 0
    val limite = hasta
    val limiteValido = limite == null || limite >= ((if (conDesde) desde else null) ?: LocalDate.MIN)

    PantallaFormulario(
        titulo = if (logro == null) R.string.nuevo_logro else R.string.editar_logro,
        valido = nombre.isNotBlank() && numero > 0 && limiteValido,
        alGuardar = {
            alGuardar(
                Logro(
                    id = logro?.id ?: 0,
                    nombre = nombre.trim(),
                    color = color,
                    medida = medida,
                    actividadId = actividadId.takeUnless { manual },
                    cantidad = numero,
                    unidad = if (manual) unidad.trim() else "",
                    desde = desde.takeIf { conDesde },
                    hasta = hasta,
                ),
            )
        },
        alCerrar = alCerrar,
        alBorrar = { confirmarBorrado = true }.takeIf { logro != null },
    ) {
        OutlinedTextField(
            value = nombre,
            onValueChange = { nombre = it },
            label = { Text(stringResource(R.string.nombre)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Colores(color) { color = it }
        TituloCampo(R.string.que_pide)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MedidaLogro.entries.forEach {
                FilterChip(selected = it == medida, onClick = { medida = it }, label = { Text(stringResource(it.nombre)) })
            }
        }
        Numero(
            cantidad,
            if (medida == MedidaLogro.NIVEL) R.string.nivel_a_alcanzar else R.string.cantidad,
            stringResource(medida.ayuda),
            digitos = 5,
        ) { cantidad = it }
        if (manual) {
            OutlinedTextField(
                value = unidad,
                onValueChange = { unidad = it.take(20) },
                label = { Text(stringResource(R.string.unidad)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            TituloCampo(R.string.actividad)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = actividadId == null,
                    onClick = { actividadId = null },
                    label = { Text(stringResource(R.string.todas)) },
                )
                actividades.forEach {
                    FilterChip(
                        selected = it.id == actividadId,
                        onClick = { actividadId = it.id },
                        label = { Text(it.nombre) },
                    )
                }
            }
        }
        if (conDesde) {
            TituloCampo(R.string.contar)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = desde == null,
                    onClick = { desde = null },
                    label = { Text(stringResource(R.string.todo_mi_historial)) },
                )
                FilterChip(
                    selected = desde != null,
                    onClick = { desde = desde ?: hoy },
                    label = { Text(stringResource(R.string.desde_una_fecha)) },
                )
            }
            desde?.let { Dato(R.string.desde, it.fechaCorta()) { eligiendo = FechaLogro.DESDE } }
        }
        Dato(R.string.fecha_limite, hasta?.fechaCorta() ?: stringResource(R.string.sin_fecha_limite)) {
            eligiendo = FechaLogro.HASTA
        }
        if (!limiteValido) {
            Text(
                stringResource(R.string.error_fecha_limite),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (hasta != null) {
            TextButton(onClick = { hasta = null }) { Text(stringResource(R.string.quitar_fecha_limite)) }
        }
        if (manual && avances.isNotEmpty()) {
            TituloCampo(R.string.avances)
            avances.asReversed().forEach {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val texto = stringResource(R.string.avance_en, it.cantidad, it.dia.fechaCorta())
                    Text(texto, Modifier.weight(1f))
                    IconButton(onClick = { alBorrarAvance(it.id) }) {
                        Icon(
                            painterResource(R.drawable.ic_borrar),
                            stringResource(R.string.borrar_avance, it.dia.fechaCorta()),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    val cerrar = { eligiendo = null }
    when (eligiendo) {
        FechaLogro.DESDE -> ElegirFecha(desde ?: hoy, cerrar, hasta = hoy) { desde = it }
        FechaLogro.HASTA -> ElegirFecha(hasta ?: hoy, cerrar) { hasta = it }
        null -> Unit
    }
    if (confirmarBorrado) {
        AlertDialog(
            onDismissRequest = { confirmarBorrado = false },
            title = { Text(stringResource(R.string.confirmar_borrar_logro)) },
            text = { Text(logro?.nombre.orEmpty()) },
            confirmButton = {
                TextButton(onClick = alBorrar) { Text(stringResource(R.string.borrar)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmarBorrado = false }) { Text(stringResource(R.string.cancelar)) }
            },
        )
    }
}

/** Lo común de los formularios a pantalla completa. Con [alBorrar], ofrece borrar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PantallaFormulario(
    titulo: Int,
    valido: Boolean,
    alGuardar: () -> Unit,
    alCerrar: () -> Unit,
    alBorrar: (() -> Unit)? = null,
    boton: Int = R.string.guardar,
    campos: @Composable () -> Unit,
) {
    BackHandler(onBack = alCerrar)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(titulo)) },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
                actions = {
                    if (alBorrar != null) {
                        IconButton(onClick = alBorrar) {
                            Icon(painterResource(R.drawable.ic_borrar), stringResource(R.string.borrar))
                        }
                    }
                    Button(
                        onClick = alGuardar,
                        enabled = valido,
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(stringResource(boton)) }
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
        ) { campos() }
    }
}

@Composable
internal fun TituloCampo(texto: Int) =
    Text(stringResource(texto), color = MaterialTheme.colorScheme.onSurfaceVariant)

private val MedidaLogro.nombre: Int
    get() = when (this) {
        MedidaLogro.DIAS -> R.string.medida_dias
        MedidaLogro.HORAS -> R.string.medida_horas
        MedidaLogro.RACHA -> R.string.medida_racha
        MedidaLogro.NIVEL -> R.string.medida_nivel
        MedidaLogro.MANUAL -> R.string.medida_manual
    }

private val MedidaLogro.ayuda: Int
    get() = when (this) {
        MedidaLogro.DIAS -> R.string.ayuda_medida_dias
        MedidaLogro.HORAS -> R.string.ayuda_medida_horas
        MedidaLogro.RACHA -> R.string.ayuda_medida_racha
        MedidaLogro.NIVEL -> R.string.ayuda_medida_nivel
        MedidaLogro.MANUAL -> R.string.ayuda_medida_manual
    }
