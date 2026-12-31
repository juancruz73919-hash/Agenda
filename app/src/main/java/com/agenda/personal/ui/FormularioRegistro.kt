package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.BorradorRegistro
import com.agenda.personal.Clave
import com.agenda.personal.Lapso
import com.agenda.personal.R
import com.agenda.personal.TipoElemento
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.TiempoReal
import com.agenda.personal.duracionCorta
import com.agenda.personal.enEspanol
import com.agenda.personal.horaCorta
import com.agenda.personal.lapso
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private enum class DialogoRegistro { FECHA, INICIO, FIN }

/** Para anotar algo que ya se hizo, o corregir las horas del [original]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormularioRegistro(
    borrador: BorradorRegistro,
    original: TiempoReal?,
    actividades: List<Actividad>,
    hoy: LocalDate,
    alCambiar: (BorradorRegistro) -> Unit,
    alGuardar: (Lapso, ZoneId) -> Unit,
    alCerrar: () -> Unit,
) {
    var dialogo by remember { mutableStateOf<DialogoRegistro?>(null) }
    val zona = original?.zona ?: ZoneId.systemDefault()
    val lapso = borrador.lapso(zona, original)
    val error = when {
        lapso == null -> R.string.error_duracion
        lapso.fin > Instant.now() -> R.string.error_futuro
        else -> null
    }
    val tipo = borrador.clave?.tipo
    // Lo que viene de la agenda ya tiene nombre, color y categoría.
    val suelto = tipo == null || tipo == TipoElemento.LIBRE
    BackHandler(onBack = alCerrar)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val nuevo = borrador.tiempoId == 0L
                    Text(stringResource(if (nuevo) R.string.agregar_hecho else R.string.corregir_horas), maxLines = 1)
                },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
                actions = {
                    Button(
                        onClick = { alGuardar(lapso!!, zona) },
                        enabled = borrador.nombre.isNotBlank() && error == null,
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
            if (borrador.tiempoId == 0L && tipo != TipoElemento.EVENTO && actividades.isNotEmpty()) {
                Text(stringResource(R.string.que_hiciste), color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = suelto,
                        onClick = { if (!suelto) alCambiar(borrador.copy(clave = null, nombre = "")) },
                        label = { Text(stringResource(R.string.otra_cosa)) },
                    )
                    actividades.forEach {
                        val clave = Clave(TipoElemento.ACTIVIDAD, it.id)
                        FilterChip(
                            selected = borrador.clave == clave,
                            onClick = { alCambiar(borrador.copy(clave = clave, nombre = it.nombre)) },
                            label = { Text(it.nombre) },
                        )
                    }
                }
            } else if (!suelto) {
                Text(borrador.nombre, style = MaterialTheme.typography.titleLarge)
            }
            if (suelto) {
                OutlinedTextField(
                    value = borrador.nombre,
                    onValueChange = { alCambiar(borrador.copy(nombre = it)) },
                    label = { Text(stringResource(R.string.nombre)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Colores(borrador.color) { alCambiar(borrador.copy(color = it)) }
                CampoCategoria(borrador.categoria) { alCambiar(borrador.copy(categoria = it)) }
            }
            if (tipo == TipoElemento.EVENTO) {
                // El evento es de ese día: para cambiarlo se cambia el evento.
                Text(borrador.dia.enEspanol(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Dato(R.string.fecha, borrador.dia.enEspanol()) { dialogo = DialogoRegistro.FECHA }
            }
            Dato(R.string.empieza, horaCorta(borrador.inicio)) { dialogo = DialogoRegistro.INICIO }
            Dato(R.string.termina, horaCorta(borrador.fin)) { dialogo = DialogoRegistro.FIN }
            if (error != null) {
                Text(
                    stringResource(error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else if (lapso != null) {
                val duracion = duracionCorta(lapso.segundos)
                val pausa = lapso.fin.epochSecond - lapso.inicio.epochSecond - lapso.segundos
                val texto = if (pausa >= 60) {
                    stringResource(R.string.dura_con_pausas, duracion, duracionCorta(pausa))
                } else {
                    stringResource(R.string.dura, duracion)
                }
                val siguiente = if (borrador.terminaAlDiaSiguiente) {
                    " " + stringResource(R.string.termina_al_dia_siguiente)
                } else {
                    ""
                }
                Text(
                    "$texto.$siguiente",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (suelto) {
                OutlinedTextField(
                    value = borrador.notas,
                    onValueChange = { alCambiar(borrador.copy(notas = it)) },
                    label = { Text(stringResource(R.string.notas_opcionales)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    val cerrar = { dialogo = null }
    when (dialogo) {
        DialogoRegistro.FECHA -> ElegirFecha(borrador.dia, cerrar, hasta = hoy) { alCambiar(borrador.copy(dia = it)) }
        DialogoRegistro.INICIO -> ElegirHora(R.string.empieza, borrador.inicio, cerrar) {
            alCambiar(borrador.copy(inicio = it))
        }
        DialogoRegistro.FIN -> ElegirHora(R.string.termina, borrador.fin, cerrar) { alCambiar(borrador.copy(fin = it)) }
        null -> Unit
    }
}
