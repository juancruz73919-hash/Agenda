package com.agenda.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import com.agenda.personal.Asistencia
import com.agenda.personal.ClaseDelDia
import com.agenda.personal.Horario
import com.agenda.personal.R
import com.agenda.personal.datos.AlmacenHorario
import com.agenda.personal.datos.Clase
import com.agenda.personal.datos.FechasPeriodo
import com.agenda.personal.datos.MarcaClase
import com.agenda.personal.datos.MarcaDeClase
import com.agenda.personal.datos.Materia
import com.agenda.personal.diasDeLaSemana
import com.agenda.personal.fechaCorta
import com.agenda.personal.nombreDelPeriodo
import com.agenda.personal.rangoCorto
import java.time.LocalDate

private const val CLASES_A_LA_VISTA = 8

/** El horario de un periodo, día por día. Sus clases salen solas en el calendario. */
@Composable
internal fun PantallaHorario(
    horario: Horario,
    almacen: AlmacenHorario,
    materias: List<Materia>,
    periodo: Int,
    alCerrar: () -> Unit,
) {
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es una nueva.
    var enFechas by rememberSaveable { mutableStateOf(false) }

    val formulario = enFormulario
    if (formulario != null) {
        EditorClase(horario, almacen, formulario, materias, periodo) { enFormulario = null }
        return
    }
    if (enFechas) {
        FormularioFechas(
            periodo = periodo,
            fechas = horario.fechasDe(periodo),
            alGuardar = {
                almacen.guardarFechas(periodo, it)
                enFechas = false
            },
            alCerrar = { enFechas = false },
        )
        return
    }
    SubPantalla(R.string.horario, alCerrar, R.string.nueva_clase, { enFormulario = 0 }) {
        TarjetaTocable({ enFechas = true }) {
            Text(
                stringResource(R.string.clases_de, nombreDelPeriodo(periodo)),
                style = MaterialTheme.typography.titleSmall,
            )
            Nota(horario.fechasDe(periodo).enTexto())
        }
        val porId = materias.associateBy { it.id }
        val suyas = horario.clases.filter { it.materiaId in porId }
        if (suyas.isEmpty()) {
            Text(
                stringResource(R.string.sin_clases),
                Modifier.padding(20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        diasDeLaSemana.forEach { dia ->
            val delDia = suyas.filter { it.dia == dia }
            if (delDia.isNotEmpty()) TituloDeLista(dia.enEspanol())
            delDia.forEach { clase ->
                val materia = porId.getValue(clase.materiaId)
                TarjetaTocable({ enFormulario = clase.id }) {
                    FilaClase(materia, materia.nombre, clase.horasYSalon())
                }
            }
        }
    }
}

/** Las clases de una materia y a cuáles se faltó. */
@Composable
internal fun PantallaAsistencia(
    materia: Materia,
    horario: Horario,
    almacen: AlmacenHorario,
    hoy: LocalDate,
    alAbrirClase: (Long, LocalDate) -> Unit,
    alCerrar: () -> Unit,
) {
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es una nueva.
    var todas by rememberSaveable { mutableStateOf(false) }
    val formulario = enFormulario
    if (formulario != null) {
        EditorClase(horario, almacen, formulario, listOf(materia), materia.periodo) { enFormulario = null }
        return
    }
    SubPantalla(R.string.clases_y_faltas, alCerrar, R.string.nueva_clase, { enFormulario = 0 }) {
        val suyas = horario.clases.filter { it.materiaId == materia.id }.sortedBy { diasDeLaSemana.indexOf(it.dia) }
        val historial = remember(horario, materia, hoy) {
            val dadas = horario.de(materia).filter { it.fecha <= hoy }.map { it.fecha to it }
            (dadas + horario.faltasSueltas(materia).map { it.fecha to it }).sortedByDescending { it.first }.map { it.second }
        }
        Tarjeta {
            Text(materia.nombre, style = MaterialTheme.typography.titleLarge)
            TextoAsistencia(horario.asistencia(materia))
        }
        if (suyas.isEmpty()) {
            Text(
                stringResource(R.string.materia_sin_clases),
                Modifier.padding(20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            TituloDeLista(stringResource(R.string.cada_semana))
            suyas.forEach { clase ->
                TarjetaTocable({ enFormulario = clase.id }) {
                    FilaClase(materia, clase.dia.enEspanol(), clase.horasYSalon())
                }
            }
        }
        if (historial.isNotEmpty()) {
            TituloDeLista(stringResource(R.string.hasta_hoy))
            Nota(stringResource(R.string.ayuda_faltas), Modifier.padding(horizontal = 4.dp))
        }
        historial.take(if (todas) historial.size else CLASES_A_LA_VISTA).forEach {
            when (it) {
                is ClaseDelDia -> TarjetaTocable({ alAbrirClase(it.clase.id, it.fecha) }) {
                    FilaMarca(it.fecha.fechaCorta(), rangoCorto(it.inicio, it.fin), it.marca)
                }
                is MarcaDeClase -> Tarjeta {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            FilaMarca(it.fecha.fechaCorta(), stringResource(R.string.fuera_del_horario), it.marca)
                        }
                        IconButton(onClick = { almacen.borrarMarca(it.id) }) {
                            Icon(
                                painterResource(R.drawable.ic_borrar),
                                stringResource(R.string.quitar_falta),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        if (!todas && historial.size > CLASES_A_LA_VISTA) {
            TextButton(onClick = { todas = true }) { Text(stringResource(R.string.ver_los_resultados, historial.size)) }
        }
    }
}

/** Lo que pasó con una clase de un día, y el camino a su materia. */
@Composable
internal fun DialogoClase(
    clase: ClaseDelDia,
    asistencia: Asistencia,
    hoy: LocalDate,
    alMarcar: (MarcaClase?) -> Unit,
    alAbrirMateria: () -> Unit,
    alCerrar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(clase.materia.nombre) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${clase.fecha.fechaCorta()}, ${rangoCorto(clase.inicio, clase.fin)}")
                if (clase.clase.salon.isNotEmpty()) Text(clase.clase.salon)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val futura = clase.fecha > hoy
                    @Composable
                    fun opcion(marca: MarcaClase?, texto: Int) = FilterChip(
                        selected = clase.marca == marca,
                        onClick = { alMarcar(marca) },
                        label = { Text(stringResource(texto)) },
                    )
                    opcion(null, if (futura) R.string.hay_clase else R.string.fui)
                    if (!futura || clase.marca == MarcaClase.FALTE) opcion(MarcaClase.FALTE, R.string.falte)
                    opcion(MarcaClase.NO_HUBO, if (futura) R.string.no_hay_clase else R.string.no_hubo_clase)
                }
                TextoAsistencia(asistencia)
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text(stringResource(R.string.listo)) } },
        dismissButton = { TextButton(onClick = alAbrirMateria) { Text(stringResource(R.string.abrir_materia)) } },
    )
}

/** Cuántas faltas van y cuántas quedan. En rojo cuando ya no se puede faltar. */
@Composable
internal fun TextoAsistencia(asistencia: Asistencia) {
    val quedan = asistencia.quedan
    Text(
        if (quedan == null) {
            stringResource(R.string.faltas_van, asistencia.faltas)
        } else {
            val cuenta = stringResource(R.string.faltas_de, asistencia.faltas, asistencia.permitidas!!)
            val resto = when {
                quedan > 0 -> pluralStringResource(R.plurals.faltas_quedan, quedan, quedan)
                quedan == 0 -> stringResource(R.string.faltas_ninguna)
                else -> stringResource(R.string.faltas_pasadas, -quedan)
            }
            "$cuenta. $resto"
        },
        style = MaterialTheme.typography.bodyMedium,
        color = if (quedan != null && quedan <= 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
    if (asistencia.clases > 0) {
        Nota(pluralStringResource(R.plurals.faltas_parte, asistencia.clases, asistencia.porcentaje, asistencia.clases))
    }
}

@Composable
private fun FilaClase(materia: Materia, titulo: String, detalle: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(10.dp).background(materia.color.borde, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium)
            Nota(detalle)
        }
    }
}

@Composable
private fun FilaMarca(titulo: String, detalle: String, marca: MarcaClase?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo)
            Nota(detalle)
        }
        Text(
            stringResource(
                when (marca) {
                    null -> R.string.fui
                    MarcaClase.FALTE -> R.string.falte
                    MarcaClase.NO_HUBO -> R.string.no_hubo_clase
                },
            ),
            style = MaterialTheme.typography.labelLarge,
            color = if (marca == MarcaClase.FALTE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Por ejemplo "8 – 10am · Salón 204". */
internal fun Clase.horasYSalon(): String = listOf(rangoCorto(inicio, fin), salon).filter { it.isNotEmpty() }.joinToString(" · ")

@Composable
private fun FechasPeriodo.enTexto() = stringResource(R.string.del_al, desde.fechaCorta(), hasta.fechaCorta())
