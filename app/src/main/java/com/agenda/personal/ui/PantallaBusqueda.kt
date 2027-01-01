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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.Buscador
import com.agenda.personal.Grupo
import com.agenda.personal.Hallazgo
import com.agenda.personal.Pedido
import com.agenda.personal.R
import com.agenda.personal.coincidencias
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.palabrasDe
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Con menos letras casi todo coincide. */
private const val LETRAS_PARA_BUSCAR = 2

/** Los resultados que se ven de cada módulo sin pedir más. */
private const val POR_GRUPO = 4

/** Busca en todos los módulos a la vez. Lo [buscado] la vez anterior sigue ahí, seleccionado. */
@Composable
internal fun PantallaBusqueda(
    buscador: Buscador,
    bloqueo: Bloqueo,
    hoy: LocalDate,
    buscado: String,
    alBuscar: (String) -> Unit,
    alAbrir: (Pedido) -> Unit,
    alCerrar: () -> Unit,
) {
    val cerrado = bloqueo.cerrado
    if (bloqueo.activo && !cerrado) OcultarEnCapturas()
    // Al cerrarse el bloqueo, lo que se había leído se descarta de una vez.
    var todo by remember(cerrado) { mutableStateOf<List<Grupo>?>(null) }
    LaunchedEffect(cerrado) { todo = withContext(Dispatchers.IO) { buscador.leer(conProtegidos = !cerrado) } }

    val palabras = remember(buscado) { palabrasDe(buscado) }
    val suficiente = palabras.sumOf { it.length } >= LETRAS_PARA_BUSCAR
    val leido = todo
    val grupos = remember(leido, palabras, hoy) {
        if (leido == null || !suficiente) emptyList() else buscador.buscar(buscado, leido, hoy)
    }
    var ampliados by rememberSaveable(buscado) { mutableStateOf(emptyList<String>()) }
    val lugar = rememberLazyListState()
    // Lo que mejor coincide queda a la vista aunque se hubiera bajado, pero no al girar el celular.
    var ultimo by rememberSaveable { mutableStateOf(buscado) }
    LaunchedEffect(buscado) {
        if (buscado != ultimo) lugar.scrollToItem(0)
        ultimo = buscado
    }

    BackHandler(onBack = alCerrar)
    Scaffold(topBar = { Campo(buscado, alBuscar, alCerrar) }) { margenes ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .imePadding(),
            state = lugar,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (cerrado) item(key = "bloqueo") { Desbloquear(bloqueo) }
            if (!suficiente) {
                item(key = "ayuda") { Aviso(stringResource(R.string.ayuda_busqueda)) }
            } else if (leido != null && grupos.isEmpty()) {
                item(key = "vacio") { Aviso(stringResource(R.string.busqueda_vacia, buscado.trim())) }
            }
            grupos.forEach { grupo ->
                val clave = grupo.modulo?.name.orEmpty()
                val ampliado = clave in ampliados
                item(key = "grupo $clave") { TituloDeGrupo(grupo) }
                // Sin clave: una tarea y su proyecto abren lo mismo.
                items(if (ampliado) grupo.hallazgos else grupo.hallazgos.take(POR_GRUPO)) {
                    Resultado(it, palabras) { alAbrir(it.pedido) }
                }
                if (!ampliado && grupo.hallazgos.size > POR_GRUPO) {
                    item(key = "mas $clave") {
                        TextButton(onClick = { ampliados = ampliados + clave }) {
                            Text(stringResource(R.string.ver_los_resultados, grupo.hallazgos.size))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Campo(buscado: String, alBuscar: (String) -> Unit, alCerrar: () -> Unit) {
    // Seleccionado, para que escribir algo nuevo lo reemplace.
    var valor by remember { mutableStateOf(TextFieldValue(buscado, TextRange(0, buscado.length))) }
    val foco = remember { FocusRequester() }
    val teclado = LocalFocusManager.current
    LaunchedEffect(Unit) { foco.requestFocus() }
    fun cambiar(nuevo: TextFieldValue) {
        valor = nuevo
        if (nuevo.text != buscado) alBuscar(nuevo.text)
    }
    OutlinedTextField(
        value = valor,
        onValueChange = ::cambiar,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
            .focusRequester(foco),
        placeholder = { Text(stringResource(R.string.buscar_en_todo)) },
        leadingIcon = {
            IconButton(onClick = alCerrar) {
                Icon(painterResource(R.drawable.ic_anterior), stringResource(R.string.cerrar))
            }
        },
        trailingIcon = {
            if (valor.text.isNotEmpty()) {
                IconButton(
                    onClick = {
                        cambiar(TextFieldValue())
                        foco.requestFocus()
                    },
                ) { Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.borrar_busqueda)) }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { teclado.clearFocus() }),
    )
}

@Composable
private fun Desbloquear(bloqueo: Bloqueo) {
    var error by remember { mutableStateOf<String?>(null) }
    val confirmar = recordarConfirmacion(
        bloqueo,
        stringResource(R.string.confirmar_identidad),
        alFallar = { error = it },
        alConfirmar = bloqueo::abrir,
    )
    Tarjeta {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.ic_bloqueo), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Nota(stringResource(R.string.busqueda_protegida))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            TextButton(onClick = confirmar) { Text(stringResource(R.string.desbloquear)) }
        }
    }
}

@Composable
private fun Aviso(texto: String) =
    Text(texto, Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun TituloDeGrupo(grupo: Grupo) {
    Row(
        Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painterResource(grupo.modulo?.icono ?: R.drawable.ic_inicio),
            contentDescription = null,
            Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(grupo.modulo?.titulo ?: R.string.modulos),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Resultado(hallazgo: Hallazgo, palabras: List<String>, alTocar: () -> Unit) {
    Surface(
        onClick = alTocar,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(resaltado(hallazgo.titulo, palabras), maxLines = 2, overflow = TextOverflow.Ellipsis)
                listOfNotNull(hallazgo.detalle, hallazgo.fragmento(palabras)).filter { it.isNotEmpty() }.forEach {
                    Text(
                        resaltado(it, palabras),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            hallazgo.fecha?.let { Nota(it.corta()) }
        }
    }
}

@Composable
private fun resaltado(texto: String, palabras: List<String>): AnnotatedString {
    val estilo = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    return buildAnnotatedString {
        append(texto)
        coincidencias(texto, palabras).forEach { addStyle(estilo, it.first, it.last + 1) }
    }
}
