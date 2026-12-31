package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.agenda.personal.ControlAvisos
import com.agenda.personal.R
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.MINUTOS_DEL_DIA
import com.agenda.personal.enEspanol
import com.agenda.personal.horaCorta
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private enum class Dialogo { FECHA, INICIO, FIN, BORRAR }

/** El formulario que además guarda o borra. Al terminar deja el borrador en null. */
@Composable
internal fun EditorEvento(
    evento: Evento,
    almacen: AlmacenEventos,
    avisos: ControlAvisos,
    anticipacionInicial: Int,
    pedirPermiso: () -> Unit,
    alCambiar: (Evento?) -> Unit,
    alGuardar: () -> Unit = {},
    alPrincipio: @Composable () -> Unit = {},
) {
    FormularioEvento(
        evento = evento,
        anticipacionInicial = anticipacionInicial,
        alCambiar = alCambiar,
        alGuardar = {
            avisos.cambiar {
                val id = almacen.guardar(evento.copy(titulo = evento.titulo.trim()))
                almacen.contarDias(id, evento.cuentaRegresiva)
            }
            if (evento.alarma?.activa == true || evento.cuentaRegresiva) pedirPermiso()
            alGuardar()
            alCambiar(null)
        },
        alBorrar = {
            avisos.cambiar { almacen.borrar(evento.id) }
            alCambiar(null)
        },
        alCerrar = { alCambiar(null) },
        alPrincipio = alPrincipio,
    )
}

/**
 * Pantalla para crear un evento o cambiar uno guardado. Los eventos de una rutina no tienen fecha:
 * van sin [conFecha].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormularioEvento(
    evento: Evento,
    anticipacionInicial: Int,
    alCambiar: (Evento) -> Unit,
    alGuardar: () -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
    conFecha: Boolean = true,
    alPrincipio: @Composable () -> Unit = {},
) {
    var dialogo by remember { mutableStateOf<Dialogo?>(null) }
    val horasValidas = evento.todoElDia || evento.fin > evento.inicio
    BackHandler(onBack = alCerrar)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val texto = if (evento.id == 0L) R.string.nuevo_evento else R.string.editar_evento
                    Text(stringResource(texto))
                },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
                actions = {
                    if (evento.id != 0L) {
                        IconButton(onClick = { dialogo = Dialogo.BORRAR }) {
                            Icon(painterResource(R.drawable.ic_borrar), stringResource(R.string.borrar))
                        }
                    }
                    Button(
                        onClick = alGuardar,
                        enabled = evento.titulo.isNotBlank() && horasValidas,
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
            alPrincipio()
            OutlinedTextField(
                value = evento.titulo,
                onValueChange = { alCambiar(evento.copy(titulo = it)) },
                label = { Text(stringResource(R.string.titulo)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Colores(evento.color) { alCambiar(evento.copy(color = it)) }
            CampoCategoria(evento.categoria) { alCambiar(evento.copy(categoria = it)) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(evento.todoElDia, role = Role.Switch) {
                        alCambiar(evento.copy(todoElDia = it))
                    }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.todo_el_dia), Modifier.weight(1f))
                Switch(checked = evento.todoElDia, onCheckedChange = null)
            }
            if (conFecha) Dato(R.string.fecha, evento.fecha.enEspanol()) { dialogo = Dialogo.FECHA }
            if (!evento.todoElDia) {
                Dato(R.string.empieza, horaCorta(evento.inicio)) { dialogo = Dialogo.INICIO }
                Dato(R.string.termina, horaCorta(evento.fin)) { dialogo = Dialogo.FIN }
                if (!horasValidas) {
                    Text(
                        stringResource(R.string.error_horas),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            AlarmaDeEvento(evento, anticipacionInicial, conFecha) { alCambiar(evento.copy(alarma = it)) }
            if (conFecha) Column {
                Interruptor(R.string.cuentas, evento.cuentaRegresiva) { alCambiar(evento.copy(cuentaRegresiva = it)) }
                Ayuda(R.string.ayuda_contar_dias)
            }
            OutlinedTextField(
                value = evento.notas,
                onValueChange = { alCambiar(evento.copy(notas = it)) },
                label = { Text(stringResource(R.string.notas)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val cerrar = { dialogo = null }
    when (dialogo) {
        Dialogo.FECHA -> ElegirFecha(evento.fecha, cerrar) { alCambiar(evento.copy(fecha = it)) }
        Dialogo.INICIO -> ElegirHora(R.string.empieza, evento.inicio, cerrar) { inicio ->
            // Al mover el inicio se conserva la duración, sin pasar de la medianoche.
            val duracion = (evento.fin - evento.inicio).coerceAtLeast(15)
            val fin = (inicio + duracion).coerceAtMost(MINUTOS_DEL_DIA)
            alCambiar(evento.copy(inicio = inicio, fin = fin))
        }
        Dialogo.FIN -> ElegirHora(R.string.termina, evento.fin, cerrar) { fin ->
            // Terminar a las 12am es terminar al final de ese día.
            alCambiar(evento.copy(fin = if (fin == 0) MINUTOS_DEL_DIA else fin))
        }
        Dialogo.BORRAR -> AlertDialog(
            onDismissRequest = cerrar,
            title = { Text(stringResource(R.string.confirmar_borrar)) },
            text = { Text(evento.titulo) },
            confirmButton = {
                TextButton(onClick = alBorrar) { Text(stringResource(R.string.borrar)) }
            },
            dismissButton = {
                TextButton(onClick = cerrar) { Text(stringResource(R.string.cancelar)) }
            },
        )
        null -> Unit
    }
}

@Composable
internal fun Dato(etiqueta: Int, valor: String, alTocar: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = alTocar)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(etiqueta), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor)
    }
}

@Composable
internal fun Colores(elegido: ColorEvento, alElegir: (ColorEvento) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ColorEvento.entries.forEach { color ->
            val nombre = stringResource(
                when (color) {
                    ColorEvento.AZUL -> R.string.color_azul
                    ColorEvento.ROJO -> R.string.color_rojo
                    ColorEvento.AMARILLO -> R.string.color_amarillo
                    ColorEvento.LAVANDA -> R.string.color_lavanda
                    ColorEvento.VERDE -> R.string.color_verde
                },
            )
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(color == elegido, role = Role.RadioButton) { alElegir(color) }
                    .semantics { contentDescription = nombre }
                    .border(
                        2.dp,
                        if (color == elegido) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                        CircleShape,
                    )
                    .padding(7.dp)
                    .background(color.fondo, CircleShape),
            )
        }
    }
}

/** Con [hasta], los días posteriores no se pueden elegir. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ElegirFecha(
    fecha: LocalDate,
    alCerrar: () -> Unit,
    hasta: LocalDate = LocalDate.MAX,
    alElegir: (LocalDate) -> Unit,
) {
    // El selector de Material trabaja con la medianoche en UTC.
    val estado = rememberDatePickerState(
        initialSelectedDateMillis = fecha.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = remember(hasta) { fechasHasta(hasta) },
    )
    DatePickerDialog(
        onDismissRequest = alCerrar,
        confirmButton = {
            TextButton(
                onClick = {
                    estado.selectedDateMillis?.let {
                        alElegir(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    alCerrar()
                },
            ) { Text(stringResource(R.string.aceptar)) }
        },
        dismissButton = {
            TextButton(onClick = alCerrar) { Text(stringResource(R.string.cancelar)) }
        },
    ) { DatePicker(estado) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ElegirHora(titulo: Int, minuto: Int, alCerrar: () -> Unit, alElegir: (Int) -> Unit) {
    val estado = rememberTimePickerState(
        initialHour = minuto / 60 % 24,
        initialMinute = minuto % 60,
        is24Hour = false,
    )
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(stringResource(titulo)) },
        text = { TimePicker(estado) },
        confirmButton = {
            TextButton(
                onClick = {
                    alElegir(estado.hour * 60 + estado.minute)
                    alCerrar()
                },
            ) { Text(stringResource(R.string.aceptar)) }
        },
        dismissButton = {
            TextButton(onClick = alCerrar) { Text(stringResource(R.string.cancelar)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
internal fun fechasHasta(ultima: LocalDate) = object : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long) =
        Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() <= ultima

    override fun isSelectableYear(year: Int) = year <= ultima.year
}
