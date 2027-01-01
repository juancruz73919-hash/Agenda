package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.Horario
import com.agenda.personal.R
import com.agenda.personal.datos.AlmacenHorario
import com.agenda.personal.datos.Clase
import com.agenda.personal.datos.FechasPeriodo
import com.agenda.personal.datos.MINUTOS_DEL_DIA
import com.agenda.personal.datos.Materia
import com.agenda.personal.fechaCorta
import com.agenda.personal.horaCorta
import com.agenda.personal.nombreDelPeriodo
import com.agenda.personal.rangoCorto

private enum class DialogoClases { INICIO, FIN, DESDE, HASTA, BORRAR }

/** El formulario de la clase [claseId], o de una nueva si es 0, para alguna de las [materias] del [periodo]. */
@Composable
internal fun EditorClase(
    horario: Horario,
    almacen: AlmacenHorario,
    claseId: Long,
    materias: List<Materia>,
    periodo: Int,
    alCerrar: () -> Unit,
) {
    FormularioClase(
        clase = horario.clases.find { it.id == claseId },
        materias = materias,
        horario = horario,
        periodo = periodo,
        alGuardar = { clases, fechas ->
            fechas?.let { almacen.guardarFechas(periodo, it) }
            almacen.guardar(clases)
            alCerrar()
        },
        alBorrar = {
            almacen.borrar(claseId)
            alCerrar()
        },
        alCerrar = alCerrar,
    )
}

/**
 * Pantalla para crear clases, una por cada día elegido, o cambiar una. La primera del periodo pide además
 * entre qué fechas hay clases; después se cambian desde el horario.
 */
@Composable
private fun FormularioClase(
    clase: Clase?,
    materias: List<Materia>,
    horario: Horario,
    periodo: Int,
    alGuardar: (List<Clase>, FechasPeriodo?) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var materiaId by rememberSaveable { mutableStateOf(clase?.materiaId ?: materias.singleOrNull()?.id) }
    var dias by rememberSaveable { mutableStateOf(setOfNotNull(clase?.dia)) }
    var inicio by rememberSaveable { mutableStateOf(clase?.inicio ?: (8 * 60)) }
    var fin by rememberSaveable { mutableStateOf(clase?.fin ?: (10 * 60)) }
    var salon by rememberSaveable { mutableStateOf(clase?.salon.orEmpty()) }
    val pideFechas = rememberSaveable { !horario.tieneFechas(periodo) }
    var desde by rememberSaveable { mutableStateOf(horario.fechasDe(periodo).desde) }
    var hasta by rememberSaveable { mutableStateOf(horario.fechasDe(periodo).hasta) }
    var dialogo by remember { mutableStateOf<DialogoClases?>(null) }

    val materia = materias.find { it.id == materiaId }
    val horasValidas = fin > inicio
    val clases = if (materia == null) {
        emptyList()
    } else {
        dias.map { Clase(clase?.id ?: 0, materia.id, it, inicio, fin, salon.trim()) }
    }

    PantallaFormulario(
        titulo = if (clase == null) R.string.nueva_clase else R.string.editar_clase,
        valido = clases.isNotEmpty() && horasValidas && hasta >= desde,
        alGuardar = { alGuardar(clases, FechasPeriodo(desde, hasta).takeIf { pideFechas }) },
        alCerrar = alCerrar,
        alBorrar = { dialogo = DialogoClases.BORRAR }.takeIf { clase != null },
    ) {
        if (clase != null || materias.size == 1) {
            Text(materia?.nombre.orEmpty(), style = MaterialTheme.typography.titleLarge)
        } else {
            TituloCampo(R.string.materia)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                materias.forEach {
                    FilterChip(selected = it.id == materiaId, onClick = { materiaId = it.id }, label = { Text(it.nombre) })
                }
            }
        }
        TituloCampo(if (clase == null) R.string.dias_de_clase else R.string.dia_de_clase)
        DiasDeLaSemana(dias) { nuevos ->
            // Una que ya existe es de un solo día: elegir otro la mueve.
            dias = if (clase == null) nuevos else (nuevos - dias).ifEmpty { dias }
        }
        Dato(R.string.empieza, horaCorta(inicio)) { dialogo = DialogoClases.INICIO }
        Dato(R.string.termina, horaCorta(fin)) { dialogo = DialogoClases.FIN }
        if (!horasValidas) Error(stringResource(R.string.error_horas))
        if (materia != null && horasValidas) {
            clases.flatMap { horario.choques(it, materia) }.forEach { (otra, suya) ->
                Error(
                    stringResource(
                        R.string.se_cruza_con, suya.nombre, otra.dia.enEspanol().lowercase(), rangoCorto(otra.inicio, otra.fin),
                    ),
                )
            }
        }
        OutlinedTextField(
            value = salon,
            onValueChange = { salon = it },
            label = { Text(stringResource(R.string.salon_opcional)) },
            placeholder = { Text(stringResource(R.string.ejemplo_salon)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (pideFechas) {
            CamposFechas(periodo, FechasPeriodo(desde, hasta)) { dialogo = it }
        }
    }

    val cerrar = { dialogo = null }
    when (dialogo) {
        null -> Unit
        DialogoClases.INICIO -> ElegirHora(R.string.empieza, inicio, cerrar) {
            // Como en los eventos: al mover el inicio se conserva la duración.
            val duracion = (fin - inicio).coerceAtLeast(15)
            inicio = it
            fin = (it + duracion).coerceAtMost(MINUTOS_DEL_DIA)
        }
        DialogoClases.FIN -> ElegirHora(R.string.termina, fin, cerrar) { fin = if (it == 0) MINUTOS_DEL_DIA else it }
        DialogoClases.DESDE -> ElegirFecha(desde, cerrar) { desde = it }
        DialogoClases.HASTA -> ElegirFecha(hasta, cerrar) { hasta = it }
        DialogoClases.BORRAR -> AlertDialog(
            onDismissRequest = cerrar,
            title = { Text(stringResource(R.string.confirmar_borrar_clase)) },
            text = { Text(stringResource(R.string.ayuda_borrar_clase)) },
            confirmButton = { TextButton(onClick = alBorrar) { Text(stringResource(R.string.borrar)) } },
            dismissButton = { TextButton(onClick = cerrar) { Text(stringResource(R.string.cancelar)) } },
        )
    }
}

/** Entre qué días hay clases en el [periodo]. */
@Composable
internal fun FormularioFechas(
    periodo: Int,
    fechas: FechasPeriodo,
    alGuardar: (FechasPeriodo) -> Unit,
    alCerrar: () -> Unit,
) {
    var desde by rememberSaveable { mutableStateOf(fechas.desde) }
    var hasta by rememberSaveable { mutableStateOf(fechas.hasta) }
    var dialogo by remember { mutableStateOf<DialogoClases?>(null) }
    PantallaFormulario(
        titulo = R.string.fechas_de_clases,
        valido = hasta >= desde,
        alGuardar = { alGuardar(FechasPeriodo(desde, hasta)) },
        alCerrar = alCerrar,
    ) { CamposFechas(periodo, FechasPeriodo(desde, hasta)) { dialogo = it } }
    val cerrar = { dialogo = null }
    if (dialogo == DialogoClases.DESDE) ElegirFecha(desde, cerrar) { desde = it }
    if (dialogo == DialogoClases.HASTA) ElegirFecha(hasta, cerrar) { hasta = it }
}

@Composable
private fun CamposFechas(periodo: Int, fechas: FechasPeriodo, alTocar: (DialogoClases) -> Unit) {
    Dato(R.string.primer_dia, fechas.desde.fechaCorta()) { alTocar(DialogoClases.DESDE) }
    Dato(R.string.ultimo_dia, fechas.hasta.fechaCorta()) { alTocar(DialogoClases.HASTA) }
    if (fechas.hasta < fechas.desde) Error(stringResource(R.string.error_fechas_clases))
    Nota(stringResource(R.string.ayuda_fechas_clases, nombreDelPeriodo(periodo)))
}

@Composable
private fun Error(texto: String) =
    Text(texto, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
