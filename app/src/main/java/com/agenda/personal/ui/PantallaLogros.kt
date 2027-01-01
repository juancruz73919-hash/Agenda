package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.EstadoLogro
import com.agenda.personal.R
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenLogros
import com.agenda.personal.datos.Avance
import com.agenda.personal.datos.Logro
import com.agenda.personal.datos.MedidaLogro
import com.agenda.personal.fechaCorta
import java.time.LocalDate

/** Las metas de la persona y, cuando las alcanza, sus logros. Tocar una permite cambiarla. */
@Composable
internal fun PantallaLogros(
    almacen: AlmacenLogros,
    actividades: List<Actividad>,
    logros: List<EstadoLogro>,
    hoy: LocalDate,
    alCerrar: () -> Unit,
) {
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es uno nuevo.
    var porAnotar by rememberSaveable { mutableStateOf<Long?>(null) }

    AlLlegar(TipoHallazgo.LOGRO) { enFormulario = it.id }

    val formulario = enFormulario
    if (formulario != null) {
        val avances = remember(almacen.version) { almacen.avances() }
        FormularioLogro(
            logro = logros.find { it.logro.id == formulario }?.logro,
            avances = avances[formulario].orEmpty(),
            actividades = actividades,
            hoy = hoy,
            alGuardar = {
                almacen.guardarLogro(it)
                enFormulario = null
            },
            alBorrar = {
                almacen.borrarLogro(formulario)
                enFormulario = null
            },
            alBorrarAvance = almacen::borrarAvance,
            alCerrar = { enFormulario = null },
        )
        return
    }

    val anotado = logros.find { it.logro.id == porAnotar }?.logro
    if (anotado != null) {
        AnotarAvance(anotado, hoy, almacen::anotar) { porAnotar = null }
        return
    }

    SubPantalla(R.string.logros, alCerrar, R.string.nuevo_logro, { enFormulario = 0 }) {
        if (logros.isEmpty()) {
            Text(
                stringResource(R.string.sin_logros),
                Modifier.padding(20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val (conseguidos, faltan) = logros.partition { it.conseguido != null }
        val (vencidos, enCamino) = faltan.partition { it.vencido }
        listOf(
            R.string.en_camino to enCamino,
            R.string.conseguidos to conseguidos.sortedByDescending { it.conseguido },
            R.string.vencidos to vencidos,
        ).forEach { (titulo, suyos) ->
            if (suyos.isNotEmpty()) {
                Text(
                    stringResource(titulo),
                    Modifier.padding(start = 4.dp, top = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            suyos.forEach { estado ->
                TarjetaTocable({ enFormulario = estado.logro.id }) {
                    ResumenLogro(
                        estado = estado,
                        actividad = actividades.find { it.id == estado.logro.actividadId }?.nombre,
                        alAnotar = { porAnotar = estado.logro.id },
                    )
                }
            }
        }
    }
}

@Composable
private fun ResumenLogro(estado: EstadoLogro, actividad: String?, alAnotar: () -> Unit) {
    val logro = estado.logro
    val conseguido = estado.conseguido
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(
            painterResource(R.drawable.ic_logro),
            contentDescription = null,
            tint = if (conseguido != null) logro.color.borde else MaterialTheme.colorScheme.outline,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(logro.nombre, style = MaterialTheme.typography.titleMedium)
            Nota(logro.enTexto(actividad))
            if (conseguido != null) {
                Nota(stringResource(R.string.conseguido_el, conseguido.fechaCorta()))
            } else {
                Barra(estado.fraccion, logro.color.borde)
                val limite = logro.hasta?.let { " · " + stringResource(R.string.hasta_el, it.fechaCorta()) }.orEmpty()
                Nota(stringResource(R.string.progreso_de, recortado(estado.llevas), "${logro.cantidad}") + limite)
            }
            if (logro.medida == MedidaLogro.MANUAL && !estado.vencido) {
                TextButton(onClick = alAnotar) { Text(stringResource(R.string.anotar)) }
            }
        }
    }
}

/** Lo que pide, por ejemplo "Programar · 100 horas". */
@Composable
private fun Logro.enTexto(actividad: String?): String {
    val pide = when (medida) {
        MedidaLogro.DIAS -> pluralStringResource(R.plurals.logro_dias, cantidad, cantidad)
        MedidaLogro.HORAS -> pluralStringResource(R.plurals.logro_horas, cantidad, cantidad)
        MedidaLogro.RACHA -> pluralStringResource(R.plurals.logro_racha, cantidad, cantidad)
        MedidaLogro.NIVEL -> stringResource(R.string.logro_nivel, cantidad)
        MedidaLogro.MANUAL -> return "$cantidad $unidad".trim()
    }
    return "${actividad ?: stringResource(R.string.todas_las_actividades)} · $pide"
}

/** Con un decimal como mucho y sin redondear hacia arriba: 99,96 no debe parecer 100. */
private fun recortado(valor: Double): String {
    val decimas = (valor * 10).toLong()
    return if (decimas % 10 == 0L) "${decimas / 10}" else "${decimas / 10},${decimas % 10}"
}

@Composable
private fun AnotarAvance(logro: Logro, hoy: LocalDate, alGuardar: (Avance) -> Unit, alCerrar: () -> Unit) {
    var cantidad by rememberSaveable { mutableStateOf("1") }
    var dia by rememberSaveable { mutableStateOf(hoy) }
    var eligiendo by remember { mutableStateOf(false) }
    val numero = cantidad.toIntOrNull() ?: 0
    PantallaFormulario(
        titulo = R.string.anotar,
        valido = numero > 0,
        alGuardar = {
            alGuardar(Avance(logroId = logro.id, dia = dia, cantidad = numero))
            alCerrar()
        },
        alCerrar = alCerrar,
    ) {
        Text(logro.nombre, style = MaterialTheme.typography.titleLarge)
        Numero(cantidad, R.string.cantidad, logro.unidad, digitos = 5) { cantidad = it }
        Dato(R.string.fecha, dia.fechaCorta()) { eligiendo = true }
    }
    if (eligiendo) ElegirFecha(dia, { eligiendo = false }, hasta = hoy) { dia = it }
}
