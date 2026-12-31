package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.EstadoProyecto
import com.agenda.personal.EstadoTarea
import com.agenda.personal.R
import com.agenda.personal.datos.AlmacenProyectos
import com.agenda.personal.datos.Tarea
import com.agenda.personal.fechaCorta
import com.agenda.personal.paso
import java.time.LocalDate

/** La lista de proyectos o, si hay uno [abierto], sus tareas. */
@Composable
internal fun PantallaProyectos(
    almacen: AlmacenProyectos,
    proyectos: List<EstadoProyecto>,
    abierto: Long?,
    hoy: LocalDate,
    alAbrir: (Long?) -> Unit,
    notas: @Composable (proyectoId: Long) -> Unit,
    alCerrar: () -> Unit,
) {
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es uno nuevo.
    var tareaEnFormulario by rememberSaveable { mutableStateOf<Long?>(null) }
    val estado = proyectos.find { it.proyecto.id == abierto }

    val formulario = enFormulario
    if (formulario != null) {
        FormularioProyecto(
            proyecto = proyectos.find { it.proyecto.id == formulario }?.proyecto,
            hoy = hoy,
            alGuardar = {
                alAbrir(almacen.guardar(it))
                enFormulario = null
            },
            alBorrar = {
                almacen.borrar(formulario)
                enFormulario = null
                alAbrir(null)
            },
            alCerrar = { enFormulario = null },
        )
        return
    }

    val tarea = estado?.tareas?.flatMap { it.subtareas + it.tarea }?.find { it.id == tareaEnFormulario }
    if (tarea != null) {
        FormularioTarea(
            tarea = tarea,
            subtareas = estado.tareas.find { it.tarea.id == tarea.id }?.subtareas.orEmpty().size,
            hoy = hoy,
            alGuardar = {
                almacen.guardarTarea(it)
                tareaEnFormulario = null
            },
            alBorrar = {
                almacen.borrarTarea(tarea.id)
                tareaEnFormulario = null
            },
            alCerrar = { tareaEnFormulario = null },
        )
        return
    }

    if (estado != null) {
        DetalleProyecto(
            estado = estado,
            hoy = hoy,
            alEditar = { enFormulario = estado.proyecto.id },
            alTocarTarea = { tareaEnFormulario = it },
            alMarcar = { tareas, hecha -> almacen.marcar(tareas.map { it.id }, hoy.takeIf { hecha }) },
            alCrear = { nombre, padreId ->
                almacen.guardarTarea(Tarea(proyectoId = estado.proyecto.id, padreId = padreId, nombre = nombre))
            },
            notas = { notas(estado.proyecto.id) },
            alCerrar = { alAbrir(null) },
        )
        return
    }

    SubPantalla(R.string.proyectos, alCerrar, R.string.nuevo_proyecto, { enFormulario = 0 }) {
        if (proyectos.isEmpty()) {
            Text(
                stringResource(R.string.sin_proyectos),
                Modifier.padding(20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val (terminados, enCurso) = proyectos.partition { it.terminado }
        listOf(
            // Primero lo que vence antes; sin fecha, al final.
            R.string.en_curso_proyectos to enCurso.sortedBy { it.proyecto.limite ?: LocalDate.MAX },
            R.string.terminados to terminados.sortedByDescending { it.terminadoEl },
        ).forEach { (titulo, suyos) ->
            if (suyos.isNotEmpty()) {
                Text(
                    stringResource(titulo),
                    Modifier.padding(start = 4.dp, top = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            suyos.forEach {
                TarjetaTocable({ alAbrir(it.proyecto.id) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(it.proyecto.nombre, style = MaterialTheme.typography.titleMedium)
                        AvanceProyecto(it, hoy)
                    }
                }
            }
        }
    }
}

/** La barra, los pasos hechos y la fecha: la de entrega o, si ya acabó, la del último paso. */
@Composable
private fun AvanceProyecto(estado: EstadoProyecto, hoy: LocalDate) {
    val limite = estado.proyecto.limite
    Barra(estado.fraccion, estado.proyecto.color.borde)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Nota(
            if (estado.pasos == 0) {
                stringResource(R.string.sin_pasos)
            } else {
                pluralStringResource(R.plurals.pasos_hechos, estado.pasos, estado.hechos, estado.pasos)
            },
            Modifier.weight(1f),
        )
        val terminado = estado.terminadoEl
        if (terminado != null) {
            Nota(stringResource(R.string.terminado_el, terminado.fechaCorta()))
        } else if (limite != null) {
            Limite(limite, estado.vencido(hoy))
        }
    }
}

@Composable
private fun Limite(fecha: LocalDate, vencida: Boolean) {
    Text(
        stringResource(if (vencida) R.string.vencio_el else R.string.hasta_el, fecha.fechaCorta()),
        style = MaterialTheme.typography.bodySmall,
        color = if (vencida) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetalleProyecto(
    estado: EstadoProyecto,
    hoy: LocalDate,
    alEditar: () -> Unit,
    alTocarTarea: (Long) -> Unit,
    alMarcar: (List<Tarea>, hecha: Boolean) -> Unit,
    alCrear: (nombre: String, padreId: Long?) -> Unit,
    notas: @Composable () -> Unit,
    alCerrar: () -> Unit,
) {
    // La tarea a la que se le están añadiendo subtareas.
    var dividiendo by rememberSaveable { mutableStateOf<Long?>(null) }
    val color = estado.proyecto.color.borde
    BackHandler(onBack = alCerrar)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(estado.proyecto.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
                actions = {
                    IconButton(onClick = alEditar) {
                        Icon(painterResource(R.drawable.ic_editar), stringResource(R.string.editar))
                    }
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Tarjeta {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AvanceProyecto(estado, hoy)
                    if (estado.proyecto.notas.isNotEmpty()) Text(estado.proyecto.notas, Modifier.padding(top = 6.dp))
                }
            }
            estado.tareas.forEach { tarea ->
                TarjetaTarea(
                    estado = tarea,
                    hoy = hoy,
                    color = color,
                    dividiendo = dividiendo == tarea.tarea.id,
                    alTocar = alTocarTarea,
                    alMarcar = alMarcar,
                    alDividir = { dividiendo = tarea.tarea.id.takeIf { it != dividiendo } },
                    alCrear = { alCrear(it, tarea.tarea.id) },
                )
            }
            CampoNuevo(R.string.nueva_tarea, R.string.agregar_tarea) { alCrear(it, null) }
            notas()
        }
    }
}

@Composable
private fun TarjetaTarea(
    estado: EstadoTarea,
    hoy: LocalDate,
    color: Color,
    dividiendo: Boolean,
    alTocar: (Long) -> Unit,
    alMarcar: (List<Tarea>, hecha: Boolean) -> Unit,
    alDividir: () -> Unit,
    alCrear: (String) -> Unit,
) {
    val tarea = estado.tarea
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilaTarea(tarea, estado.hecha, hoy, color, Modifier.weight(1f), alTocar, { alMarcar(estado.pasos, it) }) {
                    if (estado.subtareas.isNotEmpty()) {
                        Nota(stringResource(R.string.progreso_de, "${estado.hechos}", "${estado.pasos.size}"))
                    }
                }
                IconButton(onClick = alDividir) {
                    Icon(
                        painterResource(if (dividiendo) R.drawable.ic_menos else R.drawable.ic_mas),
                        stringResource(
                            if (dividiendo) R.string.dejar_de_dividir else R.string.dividir_tarea,
                            tarea.nombre,
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(Modifier.padding(start = 28.dp)) {
                estado.subtareas.forEach { subtarea ->
                    FilaTarea(subtarea, subtarea.hecha != null, hoy, color, Modifier, alTocar, {
                        alMarcar(listOf(subtarea), it)
                    })
                }
                if (dividiendo) {
                    CampoNuevo(R.string.nueva_subtarea, R.string.agregar_subtarea, Modifier.padding(8.dp), alCrear)
                }
            }
        }
    }
}

/** La casilla marca la tarea; el resto de la fila la abre para cambiarla. */
@Composable
private fun FilaTarea(
    tarea: Tarea,
    hecha: Boolean,
    hoy: LocalDate,
    color: Color,
    modifier: Modifier,
    alTocar: (Long) -> Unit,
    alMarcar: (Boolean) -> Unit,
    detalle: @Composable () -> Unit = {},
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val descripcion = stringResource(R.string.marcar_tarea, tarea.nombre)
        Checkbox(
            checked = hecha,
            onCheckedChange = alMarcar,
            modifier = Modifier.semantics { contentDescription = descripcion },
            colors = CheckboxDefaults.colors(checkedColor = color),
        )
        Column(
            Modifier
                .weight(1f)
                .clickable { alTocar(tarea.id) }
                .padding(vertical = 10.dp, horizontal = 4.dp),
        ) {
            Text(
                tarea.nombre,
                color = if (hecha) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (hecha) TextDecoration.LineThrough else null,
            )
            detalle()
            tarea.limite?.let { Limite(it, !hecha && it.paso(hoy)) }
        }
    }
}

/** Un campo que se vacía al agregar, para escribir varias seguidas sin cerrar el teclado. */
@Composable
internal fun CampoNuevo(etiqueta: Int, agregar: Int, modifier: Modifier = Modifier, alCrear: (String) -> Unit) {
    var nombre by rememberSaveable { mutableStateOf("") }
    val crear = {
        if (nombre.isNotBlank()) {
            alCrear(nombre.trim())
            nombre = ""
        }
    }
    OutlinedTextField(
        value = nombre,
        onValueChange = { nombre = it },
        label = { Text(stringResource(etiqueta)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { crear() }),
        trailingIcon = {
            IconButton(onClick = crear, enabled = nombre.isNotBlank()) {
                Icon(painterResource(R.drawable.ic_mas), stringResource(agregar))
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}
