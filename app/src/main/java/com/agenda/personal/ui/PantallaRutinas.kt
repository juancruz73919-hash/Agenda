package com.agenda.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenRutinas
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Rutina
import com.agenda.personal.datos.SIN_FECHA
import com.agenda.personal.enEspanol
import com.agenda.personal.rangoCorto
import java.time.LocalDate

/** La hora que se propone para el primer evento de una rutina. */
private const val PRIMERA_HORA = 7 * 60
private const val ULTIMA_HORA = 23 * 60

/** Las rutinas guardadas, para crearlas, cambiarlas e insertarlas en un día. */
@Composable
internal fun PantallaRutinas(
    almacen: AlmacenRutinas,
    rutinas: List<Rutina>,
    eventos: AlmacenEventos,
    hoy: LocalDate,
    anticipacionInicial: Int,
    alInsertar: (Rutina, LocalDate) -> Unit,
    alCerrar: () -> Unit,
) {
    var borrador by rememberSaveable { mutableStateOf<Rutina?>(null) }
    var porInsertar by remember { mutableStateOf<Rutina?>(null) }

    AlLlegar(TipoHallazgo.RUTINA) { pedido -> borrador = rutinas.find { it.id == pedido.id } }

    val enEdicion = borrador
    if (enEdicion != null) {
        FormularioRutina(
            rutina = enEdicion,
            original = rutinas.find { it.id == enEdicion.id } ?: Rutina(),
            hoy = hoy,
            anticipacionInicial = anticipacionInicial,
            eventosDe = { eventos.entre(it, it) },
            alCambiar = { borrador = it },
            alGuardar = {
                almacen.guardar(enEdicion.copy(nombre = enEdicion.nombre.trim()))
                borrador = null
            },
            alBorrar = {
                almacen.borrar(enEdicion.id)
                borrador = null
            },
            alCerrar = { borrador = null },
        )
        return
    }

    SubPantalla(R.string.rutinas, alCerrar, R.string.nueva_rutina, { borrador = Rutina() }) {
        if (rutinas.isEmpty()) {
            Text(
                stringResource(R.string.sin_rutinas),
                Modifier.padding(20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        rutinas.forEach { rutina ->
            TarjetaTocable({ borrador = rutina }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(rutina.nombre, style = MaterialTheme.typography.titleMedium)
                    rutina.eventos.forEach { EventoDeRutina(it) }
                    FilledTonalButton(onClick = { porInsertar = rutina }, Modifier.padding(top = 4.dp)) {
                        Text(stringResource(R.string.insertar_en_un_dia))
                    }
                }
            }
        }
    }
    porInsertar?.let { rutina ->
        ElegirFecha(hoy, { porInsertar = null }) { alInsertar(rutina, it) }
    }
}

@Composable
internal fun ResumenRutinas(rutinas: List<Rutina>) {
    Nota(
        if (rutinas.isEmpty()) {
            stringResource(R.string.rutinas_vacio)
        } else {
            pluralStringResource(R.plurals.cantidad_rutinas, rutinas.size, rutinas.size)
        },
    )
}

/** El color, el nombre y las horas de un evento, en una línea. */
@Composable
private fun EventoDeRutina(evento: Evento, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(10.dp)
                .background(evento.color.borde, CircleShape),
        )
        Text(evento.titulo, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Nota(
            if (evento.todoElDia) stringResource(R.string.todo_el_dia) else rangoCorto(evento.inicio, evento.fin),
        )
    }
}

/** Pantalla para armar una rutina. Nada se guarda hasta tocar Guardar, tampoco sus eventos. */
@Composable
private fun FormularioRutina(
    rutina: Rutina,
    original: Rutina,
    hoy: LocalDate,
    anticipacionInicial: Int,
    eventosDe: (LocalDate) -> List<Evento>,
    alCambiar: (Rutina) -> Unit,
    alGuardar: () -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var evento by rememberSaveable { mutableStateOf<Evento?>(null) }
    var eligiendoDia by remember { mutableStateOf(false) }
    var diaVacio by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var confirmarBorrado by remember { mutableStateOf(false) }
    var confirmarSalida by remember { mutableStateOf(false) }

    evento?.let { actual ->
        FormularioEvento(
            evento = actual,
            anticipacionInicial = anticipacionInicial,
            alCambiar = { evento = it },
            alGuardar = {
                alCambiar(rutina.con(actual.copy(titulo = actual.titulo.trim())))
                evento = null
            },
            alBorrar = {
                alCambiar(rutina.sin(actual.id))
                evento = null
            },
            alCerrar = { evento = null },
            conFecha = false,
        )
        return
    }

    PantallaFormulario(
        titulo = if (rutina.id == 0L) R.string.nueva_rutina else R.string.editar_rutina,
        valido = rutina.nombre.isNotBlank() && rutina.eventos.isNotEmpty(),
        alGuardar = alGuardar,
        alCerrar = { if (rutina == original) alCerrar() else confirmarSalida = true },
        alBorrar = { confirmarBorrado = true }.takeIf { rutina.id != 0L },
    ) {
        CampoNombre(rutina.nombre) { alCambiar(rutina.copy(nombre = it)) }
        Column {
            rutina.eventos.forEach {
                EventoDeRutina(
                    it,
                    Modifier
                        .clickable { evento = it }
                        .padding(vertical = 14.dp),
                )
            }
        }
        Column {
            BotonAgregar(R.string.agregar_evento, R.drawable.ic_mas) {
                // Lo normal es que uno empiece cuando termina el anterior.
                val inicio = (rutina.eventos.filterNot { it.todoElDia }.maxOfOrNull { it.fin } ?: PRIMERA_HORA)
                    .coerceAtMost(ULTIMA_HORA)
                evento = Evento(fecha = SIN_FECHA, inicio = inicio, fin = inicio + 60)
            }
            BotonAgregar(R.string.copiar_de_un_dia, R.drawable.ic_calendario) { eligiendoDia = true }
            diaVacio?.let { Nota(stringResource(R.string.dia_sin_eventos, it.enEspanol().lowercase())) }
        }
        if (rutina.id != 0L) Ayuda(R.string.ayuda_rutina)
    }

    if (eligiendoDia) {
        ElegirFecha(hoy, { eligiendoDia = false }) { dia ->
            val delDia = eventosDe(dia)
            diaVacio = dia.takeIf { delDia.isEmpty() }
            alCambiar(delDia.fold(rutina) { nueva, suyo -> nueva.con(suyo.copy(id = 0)) })
        }
    }
    if (confirmarBorrado) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_rutina),
            stringResource(R.string.borrar_rutina_texto, original.nombre),
            alBorrar,
        ) { confirmarBorrado = false }
    }
    if (confirmarSalida) {
        AlertDialog(
            onDismissRequest = { confirmarSalida = false },
            title = { Text(stringResource(R.string.descartar_cambios)) },
            text = { Text(stringResource(R.string.descartar_rutina)) },
            confirmButton = { TextButton(onClick = alCerrar) { Text(stringResource(R.string.descartar)) } },
            dismissButton = {
                TextButton(onClick = { confirmarSalida = false }) { Text(stringResource(R.string.seguir_editando)) }
            },
        )
    }
}

@Composable
private fun BotonAgregar(texto: Int, icono: Int, alTocar: () -> Unit) {
    TextButton(onClick = alTocar) {
        Icon(painterResource(icono), contentDescription = null, Modifier.size(20.dp))
        Text(stringResource(texto), Modifier.padding(start = 8.dp))
    }
}
