package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.datos.AlmacenListas
import com.agenda.personal.datos.Articulo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Lista

/** Lo que se ve de las listas en Inicio. */
@Composable
internal fun ResumenListas(almacen: AlmacenListas) {
    val (listas, pendientes) = remember(almacen.version) {
        almacen.listas().size to almacen.articulos().count { !it.marcado }
    }
    Nota(
        when {
            listas == 0 -> stringResource(R.string.listas_vacio)
            pendientes == 0 -> stringResource(R.string.listas_al_dia)
            else -> pluralStringResource(R.plurals.listas_pendientes, pendientes, pendientes)
        },
    )
}

/** Las listas o, si hay una abierta, lo que tiene. */
@Composable
internal fun PantallaListas(almacen: AlmacenListas, alCerrar: () -> Unit) {
    var abierta by rememberSaveable { mutableStateOf<Long?>(null) }
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es una nueva.
    var articuloEnFormulario by rememberSaveable { mutableStateOf<Long?>(null) }
    val listas = remember(almacen.version) { almacen.listas() }
    val articulos = remember(almacen.version) { almacen.articulos().groupBy { it.listaId } }
    val lista = listas.find { it.id == abierta }
    val suyos = articulos[abierta].orEmpty()
    val articulo = suyos.find { it.id == articuloEnFormulario }
    val formulario = enFormulario

    AlLlegar(TipoHallazgo.LISTA) { abierta = it.id }

    when {
        formulario != null -> FormularioLista(
            lista = listas.find { it.id == formulario },
            alGuardar = {
                abierta = almacen.guardar(it)
                enFormulario = null
            },
            alBorrar = {
                almacen.borrar(formulario)
                enFormulario = null
                abierta = null
            },
            alCerrar = { enFormulario = null },
        )
        articulo != null -> FormularioArticulo(
            articulo = articulo,
            alGuardar = {
                almacen.guardarArticulo(it)
                articuloEnFormulario = null
            },
            alBorrar = {
                almacen.borrarArticulo(articulo.id)
                articuloEnFormulario = null
            },
            alCerrar = { articuloEnFormulario = null },
        )
        lista != null -> DetalleLista(
            lista = lista,
            articulos = suyos,
            almacen = almacen,
            alEditar = { enFormulario = lista.id },
            alEditarArticulo = { articuloEnFormulario = it },
            alCerrar = { abierta = null },
        )
        else -> SubPantalla(R.string.listas, alCerrar, R.string.nueva_lista, { enFormulario = 0 }) {
            if (listas.isEmpty()) Sugerencias { abierta = almacen.guardar(it) }
            listas.forEach { TarjetaLista(it, articulos[it.id].orEmpty()) { abierta = it.id } }
        }
    }
}

/** Para empezar con un toque, sin escribir el nombre. */
@Composable
private fun Sugerencias(alCrear: (Lista) -> Unit) {
    Text(
        stringResource(R.string.sin_listas),
        Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            R.string.lista_mercado to ColorEvento.VERDE,
            R.string.lista_compras to ColorEvento.AZUL,
            R.string.lista_por_llevar to ColorEvento.AMARILLO,
        ).forEach { (titulo, color) ->
            val nombre = stringResource(titulo)
            SuggestionChip(onClick = { alCrear(Lista(nombre = nombre, color = color)) }, label = { Text(nombre) })
        }
    }
}

@Composable
private fun TarjetaLista(lista: Lista, articulos: List<Articulo>, alAbrir: () -> Unit) {
    val pendientes = articulos.filter { !it.marcado }
    TarjetaTocable(alAbrir) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(lista.nombre, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (articulos.isNotEmpty()) {
                    val marcados = articulos.size - pendientes.size
                    Nota(stringResource(R.string.progreso_de, "$marcados", "${articulos.size}"))
                }
            }
            if (articulos.isNotEmpty()) {
                Barra(1f - pendientes.size.toFloat() / articulos.size, lista.color.borde)
            }
            Text(
                when {
                    articulos.isEmpty() -> stringResource(R.string.lista_vacia)
                    pendientes.isEmpty() -> stringResource(R.string.lista_completa)
                    else -> pendientes.joinToString { it.nombre }
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Lo que falta, en el orden en que se escribió, y debajo lo ya marcado. El campo para agregar no se desplaza. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetalleLista(
    lista: Lista,
    articulos: List<Articulo>,
    almacen: AlmacenListas,
    alEditar: () -> Unit,
    alEditarArticulo: (Long) -> Unit,
    alCerrar: () -> Unit,
) {
    val (marcados, pendientes) = articulos.partition { it.marcado }
    var confirmar by rememberSaveable { mutableStateOf<Confirmacion?>(null) }
    var repetido by rememberSaveable { mutableStateOf<String?>(null) }
    // Lo último que se agregó, para que quede a la vista aunque la lista sea larga.
    var recien by remember { mutableStateOf<Long?>(null) }
    val desplazamiento = rememberLazyListState()
    LaunchedEffect(recien) {
        val lugar = pendientes.indexOfFirst { it.id == recien }
        if (lugar >= 0) desplazamiento.animateScrollToItem(lugar)
        recien = null
    }
    BackHandler(onBack = alCerrar)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(lista.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                .imePadding(),
        ) {
            CampoNuevo(
                R.string.agregar_a_la_lista,
                R.string.agregar_articulo,
                Modifier.padding(horizontal = 12.dp),
            ) { nombre ->
                val antes = pendientes.map { it.id }
                val id = almacen.agregar(lista.id, nombre)
                repetido = nombre.takeIf { id in antes }
                recien = id
            }
            repetido?.let {
                Nota(stringResource(R.string.ya_estaba, it), Modifier.padding(start = 28.dp, end = 28.dp, top = 4.dp))
            }
            LazyColumn(
                Modifier.weight(1f),
                state = desplazamiento,
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(pendientes, key = { it.id }) {
                    FilaArticulo(it, lista.color.borde, Modifier.animateItem(), almacen::marcar, alEditarArticulo)
                }
                if (pendientes.isEmpty()) {
                    item(key = "aviso") {
                        Text(
                            stringResource(if (marcados.isEmpty()) R.string.lista_sin_nada else R.string.lista_completa),
                            Modifier.padding(8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (marcados.isNotEmpty()) {
                    item(key = "marcados") {
                        Row(Modifier.animateItem(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.marcados, marcados.size),
                                Modifier
                                    .weight(1f)
                                    .padding(start = 4.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Confirmacion.entries.forEach {
                                TextButton(onClick = { confirmar = it }) { Text(stringResource(it.boton)) }
                            }
                        }
                    }
                }
                items(marcados, key = { it.id }) {
                    FilaArticulo(it, lista.color.borde, Modifier.animateItem(), almacen::marcar, alEditarArticulo)
                }
            }
        }
    }
    confirmar?.let { accion ->
        Confirmar(
            titulo = stringResource(accion.titulo),
            texto = stringResource(accion.texto),
            boton = stringResource(accion.boton),
            alConfirmar = {
                when (accion) {
                    Confirmacion.DESMARCAR -> almacen.desmarcarTodo(lista.id)
                    Confirmacion.QUITAR -> almacen.borrarMarcados(lista.id)
                }
                confirmar = null
            },
        ) { confirmar = null }
    }
}

/** Lo que cambia varios artículos a la vez, que no se puede deshacer. */
private enum class Confirmacion(val boton: Int, val titulo: Int, val texto: Int) {
    DESMARCAR(R.string.desmarcar_todo, R.string.confirmar_desmarcar, R.string.desmarcar_texto),
    QUITAR(R.string.quitar_marcados, R.string.confirmar_quitar, R.string.quitar_texto),
}

/** Tocar cualquier parte de la fila la marca, que es lo que más se hace. El lápiz la cambia o la borra. */
@Composable
private fun FilaArticulo(
    articulo: Articulo,
    color: Color,
    modifier: Modifier,
    alMarcar: (Long, Boolean) -> Unit,
    alEditar: (Long) -> Unit,
) {
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .toggleable(articulo.marcado, role = Role.Checkbox) { alMarcar(articulo.id, it) }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = articulo.marcado,
                    onCheckedChange = null, // Lo hace la fila.
                    colors = CheckboxDefaults.colors(checkedColor = color),
                )
                Text(
                    articulo.nombre,
                    color = MaterialTheme.colorScheme.run { if (articulo.marcado) onSurfaceVariant else onSurface },
                    textDecoration = if (articulo.marcado) TextDecoration.LineThrough else null,
                )
            }
            IconButton(onClick = { alEditar(articulo.id) }) {
                Icon(
                    painterResource(R.drawable.ic_editar),
                    stringResource(R.string.editar_articulo_de, articulo.nombre),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Pantalla para crear una lista, o cambiarla si [lista] no es null. */
@Composable
private fun FormularioLista(
    lista: Lista?,
    alGuardar: (Lista) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(lista?.nombre.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(lista?.color ?: ColorEvento.AZUL) }
    var confirmarBorrado by remember { mutableStateOf(false) }
    PantallaFormulario(
        titulo = if (lista == null) R.string.nueva_lista else R.string.editar_lista,
        valido = nombre.isNotBlank(),
        alGuardar = { alGuardar(Lista(lista?.id ?: 0, nombre.trim(), color)) },
        alCerrar = alCerrar,
        alBorrar = { confirmarBorrado = true }.takeIf { lista != null },
    ) {
        CampoNombre(nombre) { nombre = it }
        Colores(color) { color = it }
    }
    if (confirmarBorrado) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_lista),
            stringResource(R.string.borrar_lista_texto, lista?.nombre.orEmpty()),
            alBorrar,
        ) { confirmarBorrado = false }
    }
}

@Composable
private fun FormularioArticulo(
    articulo: Articulo,
    alGuardar: (Articulo) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(articulo.nombre) }
    PantallaFormulario(
        titulo = R.string.editar_articulo,
        valido = nombre.isNotBlank(),
        alGuardar = { alGuardar(articulo.copy(nombre = nombre.trim())) },
        alCerrar = alCerrar,
        alBorrar = alBorrar,
    ) { CampoNombre(nombre) { nombre = it } }
}
