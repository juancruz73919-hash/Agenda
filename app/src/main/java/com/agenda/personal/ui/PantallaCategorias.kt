package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.TipoMovimiento
import com.agenda.personal.sinTildes

/** Las categorías de gastos y de ingresos, para añadir, renombrar o borrar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaCategorias(
    categorias: List<Categoria>,
    alGuardar: (Categoria) -> Unit,
    alBorrar: (Categoria) -> Unit,
    alCerrar: () -> Unit,
) {
    var enEdicion by remember { mutableStateOf<Categoria?>(null) }
    var porBorrar by remember { mutableStateOf<Categoria?>(null) }
    BackHandler(onBack = alCerrar)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.categorias)) },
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            listOf(TipoMovimiento.GASTO to R.string.gastos, TipoMovimiento.INGRESO to R.string.ingresos)
                .forEach { (tipo, titulo) ->
                    Tarjeta {
                        Text(stringResource(titulo), style = MaterialTheme.typography.titleMedium)
                        categorias.filter { it.tipo == tipo }.forEach {
                            Fila(it, alEditar = { enEdicion = it }, alBorrar = { porBorrar = it })
                        }
                        TextButton(onClick = { enEdicion = Categoria(tipo = tipo, nombre = "") }) {
                            Text(stringResource(R.string.nueva_categoria))
                        }
                    }
                }
        }
    }

    enEdicion?.let { NombrarCategoria(it, categorias, { enEdicion = null }, alGuardar) }
    porBorrar?.let { categoria ->
        AlertDialog(
            onDismissRequest = { porBorrar = null },
            title = { Text(stringResource(R.string.confirmar_borrar_categoria, categoria.nombre)) },
            text = {
                val fija = categorias.first { it.fija && it.tipo == categoria.tipo }
                Text(stringResource(R.string.pasan_a, fija.nombre))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        alBorrar(categoria)
                        porBorrar = null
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
private fun Fila(categoria: Categoria, alEditar: () -> Unit, alBorrar: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(categoria.nombre, Modifier.weight(1f))
        IconButton(onClick = alEditar) {
            Icon(
                painterResource(R.drawable.ic_editar),
                stringResource(R.string.editar_nombre, categoria.nombre),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // La fija no se borra porque recibe los movimientos de las demás.
        if (!categoria.fija) {
            IconButton(onClick = alBorrar) {
                Icon(
                    painterResource(R.drawable.ic_borrar),
                    stringResource(R.string.borrar_nombre, categoria.nombre),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Pide el nombre de una categoría nueva o guardada, sin dejar que se repita dentro de su tipo. */
@Composable
internal fun NombrarCategoria(
    categoria: Categoria,
    existentes: List<Categoria>,
    alCerrar: () -> Unit,
    alGuardar: (Categoria) -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(categoria.nombre) }
    val limpio = nombre.trim()
    val repetida = existentes.any {
        it.tipo == categoria.tipo && it.id != categoria.id && it.nombre.sinTildes() == limpio.sinTildes()
    }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = {
            val titulo = if (categoria.id == 0L) R.string.nueva_categoria else R.string.editar_categoria
            Text(stringResource(titulo))
        },
        text = {
            OutlinedTextField(
                value = nombre,
                onValueChange = { nombre = it.take(30) },
                label = { Text(stringResource(R.string.nombre)) },
                isError = repetida,
                supportingText = if (repetida) {
                    { Text(stringResource(R.string.categoria_repetida)) }
                } else {
                    null
                },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    alGuardar(categoria.copy(nombre = limpio))
                    alCerrar()
                },
                enabled = limpio.isNotEmpty() && !repetida,
            ) { Text(stringResource(R.string.aceptar)) }
        },
        dismissButton = {
            TextButton(onClick = alCerrar) { Text(stringResource(R.string.cancelar)) }
        },
    )
}
