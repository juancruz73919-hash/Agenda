package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.EstadoMision
import com.agenda.personal.R
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenLogros
import com.agenda.personal.datos.MedidaMision
import com.agenda.personal.datos.Mision
import com.agenda.personal.inicioDeSemana
import com.agenda.personal.recompensa
import java.time.LocalDate

/** Los retos de esta semana. Tocar uno permite cambiarlo o quitarlo. */
@Composable
internal fun PantallaMisiones(
    almacen: AlmacenLogros,
    actividades: List<Actividad>,
    misiones: List<EstadoMision>,
    hoy: LocalDate,
    alCerrar: () -> Unit,
) {
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es una nueva.
    val formulario = enFormulario
    if (formulario != null) {
        val semana = hoy.inicioDeSemana()
        FormularioMision(
            mision = misiones.find { it.mision.id == formulario }?.mision,
            actividades = actividades,
            semana = semana,
            alGuardar = almacen::guardarMision,
            alQuitar = { almacen.terminarMision(formulario, semana) },
            alCerrar = { enFormulario = null },
        )
        return
    }

    val crear = { enFormulario = 0 }.takeIf { actividades.isNotEmpty() }
    SubPantalla(R.string.misiones, alCerrar, R.string.nueva_mision, crear) {
        if (misiones.isEmpty()) {
            val texto = if (crear == null) R.string.mision_sin_actividades else R.string.sin_misiones
            Text(
                stringResource(texto),
                Modifier.padding(20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        misiones.forEach { estado ->
            val actividad = actividades.find { it.id == estado.mision.actividadId } ?: return@forEach
            TarjetaTocable({ enFormulario = estado.mision.id }) { ResumenMision(estado, actividad) }
        }
    }
}

@Composable
private fun ResumenMision(estado: EstadoMision, actividad: Actividad) {
    val mision = estado.mision
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(actividad.nombre, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(
                if (estado.cumplida) {
                    stringResource(R.string.mision_cumplida)
                } else {
                    stringResource(R.string.mision_premio, mision.recompensa)
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Barra((estado.llevas.toFloat() / mision.cantidad).coerceAtMost(1f), actividad.color.borde)
        val cantidad = pluralStringResource(
            if (mision.medida == MedidaMision.DIAS) R.plurals.dias_racha else R.plurals.minutos,
            mision.cantidad,
            mision.cantidad,
        )
        val cumplidas = estado.semanasCumplidas
        val historial =
            if (cumplidas == 0) "" else " · " + pluralStringResource(R.plurals.semanas_cumplidas, cumplidas, cumplidas)
        Nota(stringResource(R.string.mision_progreso, estado.llevas, cantidad) + historial)
    }
}

@Composable
private fun FormularioMision(
    mision: Mision?,
    actividades: List<Actividad>,
    semana: LocalDate,
    alGuardar: (Mision) -> Unit,
    alQuitar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var actividadId by rememberSaveable { mutableStateOf(mision?.actividadId ?: actividades.first().id) }
    var medida by rememberSaveable { mutableStateOf(mision?.medida ?: MedidaMision.DIAS) }
    var cantidad by rememberSaveable { mutableStateOf("${mision?.cantidad ?: 3}") }
    val numero = cantidad.toIntOrNull() ?: 0
    val valida = if (medida == MedidaMision.DIAS) numero in 1..7 else numero > 0
    val nueva = Mision(mision?.id ?: 0, actividadId, medida, maxOf(numero, 1), semana)

    PantallaFormulario(
        titulo = if (mision == null) R.string.nueva_mision else R.string.editar_mision,
        valido = valida,
        alGuardar = {
            // Guardar sin cambios no debe partir su historial en dos.
            if (mision == null || mision.medida != medida || mision.cantidad != numero) alGuardar(nueva)
            alCerrar()
        },
        alCerrar = alCerrar,
        alBorrar = {
            alQuitar()
            alCerrar()
        }.takeIf { mision != null },
    ) {
        // La recompensa ya ganada es de una actividad, así que una misión no cambia de dueña.
        if (mision == null) {
            TituloCampo(R.string.actividad)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                actividades.forEach {
                    FilterChip(
                        selected = it.id == actividadId,
                        onClick = { actividadId = it.id },
                        label = { Text(it.nombre) },
                    )
                }
            }
        } else {
            Text(actividades.first { it.id == actividadId }.nombre, style = MaterialTheme.typography.titleLarge)
        }
        TituloCampo(R.string.que_pide)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MedidaMision.entries.forEach {
                FilterChip(selected = it == medida, onClick = { medida = it }, label = { Text(stringResource(it.nombre)) })
            }
        }
        Numero(
            cantidad,
            R.string.cantidad,
            when {
                valida -> stringResource(R.string.premio_por_cumplir, nueva.recompensa)
                medida == MedidaMision.DIAS -> stringResource(R.string.error_dias_semana)
                else -> ""
            },
            error = !valida,
            digitos = 4,
        ) { cantidad = it }
        if (mision != null) Nota(stringResource(R.string.cambio_desde_semana))
    }
}

private val MedidaMision.nombre: Int
    get() = when (this) {
        MedidaMision.DIAS -> R.string.medida_dias
        MedidaMision.MINUTOS -> R.string.medida_minutos
    }
