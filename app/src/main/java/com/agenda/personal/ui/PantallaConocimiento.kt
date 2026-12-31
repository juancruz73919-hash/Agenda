package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.datos.Coleccion
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.FiltroNotas
import com.agenda.personal.datos.ResumenNota
import com.agenda.personal.datos.TipoVinculo
import com.agenda.personal.datos.Vinculo
import com.agenda.personal.sinTildes

/** Lo que dice la tarjeta de la pestaña Más. Solo cantidades: puede verse con las notas bloqueadas. */
@Composable
internal fun ResumenConocimiento(almacen: AlmacenConocimiento) {
    val cuantas = remember(almacen.version) { almacen.cuantas() }
    Nota(
        if (cuantas == 0) {
            stringResource(R.string.conocimiento_vacio)
        } else {
            pluralStringResource(R.plurals.cantidad_notas, cuantas, cuantas)
        },
    )
}

/** La biblioteca: todas las notas, con búsqueda y filtros, y las colecciones que las agrupan. */
@Composable
internal fun PantallaConocimiento(
    almacen: AlmacenConocimiento,
    bloqueo: Bloqueo,
    notas: AbrirNotas,
    campana: @Composable () -> Unit,
    alCerrar: () -> Unit,
) {
    BackHandler(onBack = alCerrar) // Con las notas bloqueadas.
    Protegido(bloqueo, R.string.conocimiento, campana) {
        var enColecciones by rememberSaveable { mutableStateOf(false) }
        // Aquí arriba para que los filtros sigan al volver de las colecciones.
        var filtro by rememberSaveable(saver = guardaFiltro) { mutableStateOf(FiltroNotas()) }
        if (enColecciones) {
            PantallaColecciones(almacen) { enColecciones = false }
        } else {
            Biblioteca(almacen, filtro, { filtro = it }, notas, { enColecciones = true }, alCerrar)
        }
    }
}

private val guardaFiltro = listSaver<MutableState<FiltroNotas>, Any?>(
    save = { listOf(it.value.texto, it.value.coleccionId, it.value.etiqueta, it.value.soloFavoritas) },
    restore = { mutableStateOf(FiltroNotas(it[0] as String, it[1] as Long?, it[2] as String?, it[3] as Boolean)) },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Biblioteca(
    almacen: AlmacenConocimiento,
    pedido: FiltroNotas,
    alFiltrar: (FiltroNotas) -> Unit,
    notas: AbrirNotas,
    alVerColecciones: () -> Unit,
    alCerrar: () -> Unit,
) {
    val colecciones = remember(almacen.version) { almacen.colecciones() }
    val etiquetas = remember(almacen.version) { almacen.etiquetas() }
    // Lo que se borró desde que se eligió deja de filtrar.
    val coleccion = colecciones.find { it.id == pedido.coleccionId }
    val filtro = pedido.copy(coleccionId = coleccion?.id, etiqueta = pedido.etiqueta?.takeIf { it in etiquetas })
    val encontradas = remember(filtro, almacen.version) { almacen.notas(filtro) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.conocimiento)) },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
                actions = {
                    IconButton(onClick = alVerColecciones) {
                        Icon(painterResource(R.drawable.ic_coleccion), stringResource(R.string.colecciones))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { notas.crear(coleccion?.id) }) {
                Icon(painterResource(R.drawable.ic_mas), stringResource(R.string.nueva_nota))
            }
        },
    ) { margenes ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(margenes),
        ) {
            Buscador(pedido.texto) { alFiltrar(filtro.copy(texto = it)) }
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = filtro.soloFavoritas,
                    onClick = { alFiltrar(filtro.copy(soloFavoritas = !filtro.soloFavoritas)) },
                    label = { Text(stringResource(R.string.favoritas)) },
                )
                val todas = stringResource(R.string.todas_las_colecciones)
                FiltroConMenu(
                    texto = coleccion?.nombre ?: todas,
                    activo = coleccion != null,
                    opciones = listOf(null to todas) + colecciones.map { it.id to it.nombre },
                ) { alFiltrar(filtro.copy(coleccionId = it)) }
                if (etiquetas.isNotEmpty()) {
                    val cualquiera = stringResource(R.string.todas_las_etiquetas)
                    FiltroConMenu(
                        texto = filtro.etiqueta?.let { "#$it" } ?: cualquiera,
                        activo = filtro.etiqueta != null,
                        opciones = listOf(null to cualquiera) + etiquetas.map { it to "#$it" },
                    ) { alFiltrar(filtro.copy(etiqueta = it)) }
                }
            }
            if (encontradas.isEmpty()) {
                Vacio(stringResource(if (filtro == FiltroNotas()) R.string.sin_notas else R.string.sin_notas_encontradas))
            } else {
                LazyColumn(
                    // Deja ver la última nota por encima del botón de crear.
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(encontradas, key = { it.id }) { nota ->
                        TarjetaTocable({ notas.abrir(nota.id) }) {
                            ContenidoTarjeta(nota, colecciones.find { it.id == nota.coleccionId })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Buscador(texto: String, alCambiar: (String) -> Unit) {
    OutlinedTextField(
        value = texto,
        onValueChange = alCambiar,
        placeholder = { Text(stringResource(R.string.buscar_notas)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), contentDescription = null) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp),
    )
}

@Composable
private fun ContenidoTarjeta(nota: ResumenNota, coleccion: Coleccion?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                nota.titulo,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (nota.favorita) {
                Icon(
                    painterResource(R.drawable.ic_favorita),
                    stringResource(R.string.favorita),
                    Modifier
                        .padding(start = 8.dp)
                        .size(18.dp),
                    tint = colorRacha,
                )
            }
        }
        if (nota.extracto.isNotEmpty()) {
            Text(
                nota.extracto,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ColeccionYEtiquetas(coleccion, nota.etiquetas)
    }
}

@Composable
internal fun ColeccionYEtiquetas(coleccion: Coleccion?, etiquetas: List<String>) {
    if (coleccion == null && etiquetas.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (coleccion != null) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(coleccion.color.borde, CircleShape),
            )
            Text(coleccion.nombre, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            etiquetas.joinToString(" ") { "#$it" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Marca qué notas van con una actividad, un proyecto u otra nota. Cada toque se guarda. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ElegirNotas(almacen: AlmacenConocimiento, vinculo: Vinculo, alCrear: () -> Unit, alCerrar: () -> Unit) {
    var texto by rememberSaveable { mutableStateOf("") }
    val vinculadas = remember(vinculo, almacen.version) { almacen.vinculadas(vinculo).map { it.id }.toSet() }
    // Las que ya estaban van primero, pero marcar una no la mueve de sitio.
    val primeras = remember(vinculo) { vinculadas }
    val notas = remember(texto, vinculo, almacen.version) {
        almacen.notas(FiltroNotas(texto))
            .filter { vinculo.tipo != TipoVinculo.NOTA || it.id != vinculo.id }
            .sortedByDescending { it.id in primeras }
    }
    val deNota = vinculo.tipo == TipoVinculo.NOTA
    BackHandler(onBack = alCerrar)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (deNota) R.string.relacionar_notas else R.string.vincular_notas)) },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = alCrear) {
                Icon(painterResource(R.drawable.ic_mas), stringResource(R.string.nueva_nota))
            }
        },
    ) { margenes ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .imePadding(),
        ) {
            Buscador(texto) { texto = it }
            if (notas.isEmpty()) {
                Vacio(stringResource(if (texto.isBlank()) R.string.sin_notas else R.string.sin_notas_encontradas))
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp)) {
                    items(notas, key = { it.id }) { nota ->
                        FilaMarcable(nota.titulo, nota.extracto, nota.id in vinculadas) {
                            almacen.vincular(nota.id, vinculo, it)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FilaMarcable(titulo: String, detalle: String, marcada: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(marcada, role = Role.Checkbox, onValueChange = alCambiar)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked = marcada, onCheckedChange = null)
        Column {
            Text(titulo, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detalle.isNotEmpty()) {
                Text(
                    detalle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PantallaColecciones(almacen: AlmacenConocimiento, alCerrar: () -> Unit) {
    val colecciones = remember(almacen.version) { almacen.colecciones() }
    val porColeccion = remember(almacen.version) { almacen.notas().groupingBy { it.coleccionId }.eachCount() }
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es una nueva.
    val formulario = enFormulario
    if (formulario != null) {
        FormularioColeccion(
            coleccion = colecciones.find { it.id == formulario },
            colecciones = colecciones,
            alGuardar = {
                almacen.guardarColeccion(it)
                enFormulario = null
            },
            alBorrar = {
                almacen.borrarColeccion(formulario)
                enFormulario = null
            },
            alCerrar = { enFormulario = null },
        )
        return
    }
    SubPantalla(R.string.colecciones, alCerrar, R.string.nueva_coleccion, { enFormulario = 0 }) {
        if (colecciones.isEmpty()) {
            Text(
                stringResource(R.string.sin_colecciones),
                Modifier.padding(20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        colecciones.forEach {
            TarjetaTocable({ enFormulario = it.id }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(14.dp)
                            .background(it.color.borde, CircleShape),
                    )
                    Text(
                        it.nombre,
                        Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                    )
                    val cuantas = porColeccion[it.id] ?: 0
                    Nota(pluralStringResource(R.plurals.cantidad_notas, cuantas, cuantas))
                }
            }
        }
    }
}

/** Pantalla para crear una colección, o cambiarla si [coleccion] no es null. */
@Composable
internal fun FormularioColeccion(
    coleccion: Coleccion?,
    colecciones: List<Coleccion>,
    alGuardar: (Coleccion) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(coleccion?.nombre.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(coleccion?.color ?: ColorEvento.AZUL) }
    var confirmarBorrado by remember { mutableStateOf(false) }
    val limpio = nombre.trim()
    val repetida = colecciones.any { it.id != coleccion?.id && it.nombre.sinTildes() == limpio.sinTildes() }
    PantallaFormulario(
        titulo = if (coleccion == null) R.string.nueva_coleccion else R.string.editar_coleccion,
        valido = limpio.isNotEmpty() && !repetida,
        alGuardar = { alGuardar(Coleccion(coleccion?.id ?: 0, limpio, color)) },
        alCerrar = alCerrar,
        alBorrar = { confirmarBorrado = true }.takeIf { coleccion != null },
    ) {
        CampoNombre(nombre) { nombre = it.take(40) }
        if (repetida) Text(stringResource(R.string.coleccion_repetida), color = MaterialTheme.colorScheme.error)
        Colores(color) { color = it }
    }
    if (confirmarBorrado) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_coleccion),
            stringResource(R.string.borrar_coleccion_texto, coleccion?.nombre.orEmpty()),
            alBorrar,
        ) { confirmarBorrado = false }
    }
}
