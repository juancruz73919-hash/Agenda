package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.datos.Cuenta
import com.agenda.personal.datos.DIAS_DE_AVISO
import com.agenda.personal.datos.TipoCuenta
import com.agenda.personal.fechaCorta
import com.agenda.personal.horaCorta
import java.time.LocalDate

private enum class DialogoCuenta { FECHA, HORA, HORA_AVISO, BORRAR }

private val TipoCuenta.nombre: Int
    get() = when (this) {
        TipoCuenta.EXAMEN -> R.string.cuenta_tipo_examen
        TipoCuenta.VIAJE -> R.string.cuenta_tipo_viaje
        TipoCuenta.CUMPLEANOS -> R.string.cuenta_tipo_cumpleanos
        TipoCuenta.OTRO -> R.string.cuenta_tipo_otro
    }

/**
 * Para crear una cuenta (con [cuenta] en null) o cambiar una. En la de un evento, el nombre, la fecha y
 * el color solo se ven: se cambian en el evento.
 */
@Composable
internal fun FormularioCuenta(
    cuenta: Cuenta?,
    hoy: LocalDate,
    alGuardar: (Cuenta) -> Unit,
    alBorrar: () -> Unit,
    alElegirEvento: () -> Unit,
    alEditarEvento: (eventoId: Long) -> Unit,
    alCerrar: () -> Unit,
) {
    var borrador by rememberSaveable {
        mutableStateOf(cuenta ?: Cuenta(titulo = "", fecha = hoy, desde = hoy))
    }
    // Una cuenta nueva empieza sin fecha, para que no se guarde con la de hoy por descuido.
    var conFecha by rememberSaveable { mutableStateOf(cuenta != null) }
    var dialogo by remember { mutableStateOf<DialogoCuenta?>(null) }
    val eventoId = cuenta?.eventoId
    val yaPaso = conFecha && eventoId == null && !borrador.anual && borrador.fecha < hoy
    val sinDias = borrador.avisar && borrador.diasDeAviso.isEmpty()

    PantallaFormulario(
        titulo = if (cuenta == null) R.string.titulo_nueva_cuenta else R.string.editar_cuenta,
        valido = !sinDias && (eventoId != null || (borrador.titulo.isNotBlank() && conFecha && !yaPaso)),
        alGuardar = {
            // Si se cambia por una fecha nueva, se vuelve a contar desde hoy.
            val desde = if (cuenta != null && eventoId == null && borrador.fecha != cuenta.fecha) hoy else borrador.desde
            alGuardar(borrador.copy(titulo = borrador.titulo.trim(), desde = desde))
        },
        alCerrar = alCerrar,
        alBorrar = { dialogo = DialogoCuenta.BORRAR }.takeIf { cuenta != null },
    ) {
        if (eventoId != null) {
            // Del evento y no del borrador, por si se acaba de cambiar.
            Text(cuenta.titulo, style = MaterialTheme.typography.titleLarge)
            Text(cuenta.fecha.fechaCorta() + cuenta.minuto?.let { ", ${horaCorta(it)}" }.orEmpty())
            Ayuda(R.string.ayuda_cuenta_de_evento)
            OutlinedButton(onClick = { alEditarEvento(eventoId) }) { Text(stringResource(R.string.editar_evento)) }
        } else {
            if (cuenta == null) {
                OutlinedButton(onClick = alElegirEvento) { Text(stringResource(R.string.elegir_del_calendario)) }
            }
            OutlinedTextField(
                value = borrador.titulo,
                onValueChange = { borrador = borrador.copy(titulo = it) },
                label = { Text(stringResource(R.string.que_esperas)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TipoCuenta.entries.forEach {
                FilterChip(
                    selected = it == borrador.tipo,
                    onClick = {
                        // Un cumpleaños se repite; al elegir otra cosa se quita solo si se puso así.
                        val anual = when {
                            it == TipoCuenta.CUMPLEANOS -> true
                            borrador.tipo == TipoCuenta.CUMPLEANOS -> false
                            else -> borrador.anual
                        }
                        borrador = borrador.copy(tipo = it, anual = anual && eventoId == null)
                    },
                    label = { Text(stringResource(it.nombre)) },
                    leadingIcon = { Icon(painterResource(it.icono), contentDescription = null, Modifier.size(18.dp)) },
                )
            }
        }
        if (eventoId == null) {
            Colores(borrador.color) { borrador = borrador.copy(color = it) }
            Dato(R.string.fecha, if (conFecha) borrador.fecha.fechaCorta() else stringResource(R.string.elegir_fecha)) {
                dialogo = DialogoCuenta.FECHA
            }
            if (yaPaso) {
                Text(
                    stringResource(R.string.fecha_ya_paso),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Dato(R.string.hora_opcional, borrador.minuto?.let(::horaCorta) ?: stringResource(R.string.todo_el_dia)) {
                dialogo = DialogoCuenta.HORA
            }
            if (borrador.minuto != null) {
                TextButton(onClick = { borrador = borrador.copy(minuto = null) }) { Text(stringResource(R.string.quitar_hora)) }
            }
            Interruptor(R.string.cada_ano, borrador.anual) { borrador = borrador.copy(anual = it) }
        }
        Column {
            Interruptor(R.string.destacar, borrador.destacada) { borrador = borrador.copy(destacada = it) }
            Ayuda(R.string.ayuda_destacar)
        }
        Interruptor(R.string.avisarme, borrador.avisar) { borrador = borrador.copy(avisar = it) }
        if (borrador.avisar) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DIAS_DE_AVISO.forEach {
                    val puesto = it in borrador.diasDeAviso
                    FilterChip(
                        selected = puesto,
                        onClick = {
                            val dias = if (puesto) borrador.diasDeAviso - it else borrador.diasDeAviso + it
                            borrador = borrador.copy(diasDeAviso = dias)
                        },
                        label = { Text(textoDiasAntes(it)) },
                    )
                }
            }
            if (sinDias) Ayuda(R.string.elige_dias_de_aviso)
            Dato(R.string.hora_aviso, horaCorta(borrador.minutoDeAviso)) { dialogo = DialogoCuenta.HORA_AVISO }
            val empieza = if (eventoId != null) cuenta.minuto else borrador.minuto
            if (0 in borrador.diasDeAviso && empieza != null && empieza <= borrador.minutoDeAviso) {
                Ayuda(R.string.aviso_despues_de_empezar)
            }
        }
    }

    val cerrar = { dialogo = null }
    when (dialogo) {
        DialogoCuenta.FECHA -> ElegirFecha(borrador.fecha, cerrar) {
            borrador = borrador.copy(fecha = it)
            conFecha = true
        }
        DialogoCuenta.HORA -> ElegirHora(R.string.hora_opcional, borrador.minuto ?: (8 * 60), cerrar) {
            borrador = borrador.copy(minuto = it)
        }
        DialogoCuenta.HORA_AVISO -> ElegirHora(R.string.hora_aviso, borrador.minutoDeAviso, cerrar) {
            borrador = borrador.copy(minutoDeAviso = it)
        }
        DialogoCuenta.BORRAR -> ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_cuenta),
            if (eventoId == null) cuenta?.titulo.orEmpty() else stringResource(R.string.borrar_cuenta_de_evento, cuenta.titulo),
            alBorrar,
            cerrar,
        )
        null -> Unit
    }
}
