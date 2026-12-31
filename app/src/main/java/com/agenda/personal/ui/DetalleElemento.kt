package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.Elemento
import com.agenda.personal.EstadoElemento
import com.agenda.personal.R
import com.agenda.personal.datos.TiempoReal
import com.agenda.personal.datos.Tramo
import com.agenda.personal.duracionCorta
import com.agenda.personal.enEspanol
import com.agenda.personal.horaCorta
import com.agenda.personal.minutoDeInicio
import com.agenda.personal.rangoCorto
import kotlin.math.abs

internal val EstadoElemento.nombre: Int
    get() = when (this) {
        EstadoElemento.PENDIENTE -> R.string.estado_pendiente
        EstadoElemento.EN_CURSO -> R.string.estado_en_curso
        EstadoElemento.HECHO -> R.string.hecho
        EstadoElemento.PARCIAL -> R.string.estado_parcial
        EstadoElemento.DESCANSO -> R.string.descanso
        EstadoElemento.OMITIDO -> R.string.estado_omitido
        EstadoElemento.SIN_REGISTRAR -> R.string.estado_sin_registrar
    }

internal fun Tramo.enHoras(): String = rangoCorto(inicio, fin)

internal fun TiempoReal.enHoras(): String = rangoCorto(minutoDeInicio(), minutoDeFin())

private fun TiempoReal.minutoDeFin() = finLocal.let { it.hour * 60 + it.minute }

/** Cuánto se alejó lo real de lo estimado, o null si falta alguno de los dos. */
@Composable
internal fun Elemento.diferencia(): String? {
    val estimado = estimadoSegundos ?: return null
    if (tiempos.isEmpty() || estado == EstadoElemento.EN_CURSO) return null
    return textoDiferencia(estimado, realSegundos)
}

@Composable
internal fun textoDiferencia(estimado: Long, real: Long): String {
    val diferencia = real - estimado
    return when {
        abs(diferencia) < 60 -> stringResource(R.string.diferencia_igual)
        diferencia > 0 -> stringResource(R.string.diferencia_mas, duracionCorta(diferencia))
        else -> stringResource(R.string.diferencia_menos, duracionCorta(-diferencia))
    }
}

/** Todo lo que se sabe de un elemento del día. [acciones] son los botones propios de su tipo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetalleElemento(
    elemento: Elemento,
    alCorregir: (TiempoReal) -> Unit,
    alBorrar: (TiempoReal) -> Unit,
    alCerrar: () -> Unit,
    acciones: @Composable () -> Unit,
) {
    var porBorrar by remember { mutableStateOf<TiempoReal?>(null) }
    BackHandler(onBack = alCerrar)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(elemento.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
            )
        },
    ) { margenes ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val sinDato = stringResource(R.string.sin_dato)
            val enCurso = elemento.estado == EstadoElemento.EN_CURSO
            Text(elemento.dia.enEspanol(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { acciones() }
            Linea(R.string.estado, stringResource(elemento.estado.nombre))
            Linea(R.string.categoria, stringResource(elemento.categoria.nombre))
            Linea(
                R.string.hora_programada,
                elemento.programado?.enHoras()
                    ?: stringResource(if (elemento.planeado) R.string.sin_hora_fija else R.string.fuera_del_plan),
            )
            Linea(R.string.inicio_real, elemento.tiempos.firstOrNull()?.let { horaCorta(it.minutoDeInicio()) } ?: sinDato)
            Linea(
                R.string.fin_real,
                elemento.tiempos.maxByOrNull { it.endTime }?.takeUnless { enCurso }
                    ?.let { horaCorta(it.minutoDeFin()) } ?: sinDato,
            )
            Linea(R.string.estimada, elemento.estimadoSegundos?.let(::duracionCorta) ?: sinDato)
            Linea(
                R.string.duracion_real,
                if (elemento.tiempos.isEmpty()) sinDato else duracionCorta(elemento.realSegundos),
            )
            elemento.diferencia()?.let { Linea(R.string.diferencia, it) }
            if (elemento.notas.isNotBlank()) {
                Text(stringResource(R.string.notas), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(elemento.notas)
            }
            // El que está en marcha aún no se ha guardado.
            val guardados = elemento.tiempos.filter { it.id != 0L }
            if (guardados.isNotEmpty()) {
                Text(stringResource(R.string.registros), style = MaterialTheme.typography.titleMedium)
                guardados.forEach { tiempo ->
                    val horas = tiempo.enHoras()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$horas · ${duracionCorta(tiempo.actualDurationSeconds)}", Modifier.weight(1f))
                        IconButton(onClick = { alCorregir(tiempo) }) {
                            Icon(
                                painterResource(R.drawable.ic_editar),
                                stringResource(R.string.editar_registro, horas),
                            )
                        }
                        IconButton(onClick = { porBorrar = tiempo }) {
                            Icon(
                                painterResource(R.drawable.ic_borrar),
                                stringResource(R.string.borrar_registro, horas),
                            )
                        }
                    }
                }
            }
        }
    }

    porBorrar?.let { tiempo ->
        AlertDialog(
            onDismissRequest = { porBorrar = null },
            title = { Text(stringResource(R.string.confirmar_borrar_registro)) },
            text = { Text("${elemento.nombre}, ${tiempo.enHoras()}") },
            confirmButton = {
                TextButton(
                    onClick = {
                        porBorrar = null
                        alBorrar(tiempo)
                    },
                ) { Text(stringResource(R.string.borrar)) }
            },
            dismissButton = {
                TextButton(onClick = { porBorrar = null }) { Text(stringResource(R.string.cancelar)) }
            },
        )
    }
}

@Composable
internal fun Linea(etiqueta: Int, valor: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(etiqueta), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor)
    }
}
