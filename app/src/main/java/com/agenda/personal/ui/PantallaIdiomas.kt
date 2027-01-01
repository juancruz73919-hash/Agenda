package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.aprendida
import com.agenda.personal.datos.AlmacenIdiomas
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Idioma
import com.agenda.personal.datos.Tarjeta
import com.agenda.personal.datos.Tema
import com.agenda.personal.esRespuesta
import com.agenda.personal.sinTildes

/** Lo que se ve de los idiomas en Inicio. */
@Composable
internal fun ResumenIdiomas(almacen: AlmacenIdiomas) {
    val idioma = Idioma.INGLES
    val tarjetas = remember(almacen.version) { almacen.tarjetas(idioma) }
    Nota(
        if (tarjetas.isEmpty()) {
            stringResource(R.string.idiomas_vacio)
        } else {
            pluralStringResource(
                R.plurals.idiomas_resumen,
                tarjetas.size,
                stringResource(idioma.nombre),
                tarjetas.size,
                tarjetas.count { it.aprendida },
            )
        },
    )
}

private enum class SeccionIdiomas(val nombre: Int) {
    TARJETAS(R.string.tarjetas),
    TEMAS(R.string.temas),
    PRACTICAR(R.string.practicar),
}

/** Las tres partes de un idioma. Por ahora solo hay uno, así que no hace falta elegirlo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PantallaIdiomas(almacen: AlmacenIdiomas, alCerrar: () -> Unit) {
    val idioma = Idioma.INGLES
    var seccion by rememberSaveable { mutableStateOf(SeccionIdiomas.TARJETAS) }
    var tarjetaEnFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es una nueva.
    var temaEnFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es uno nuevo.
    var temaAbierto by rememberSaveable { mutableStateOf<Long?>(null) }
    // Aquí, para que al volver de un formulario todo siga igual.
    var volteadas by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var busqueda by rememberSaveable { mutableStateOf("") }
    val desplazamiento = rememberLazyGridState()
    val tarjetas = remember(almacen.version) { almacen.tarjetas(idioma) }
    val visibles = remember(tarjetas, busqueda) {
        val buscado = busqueda.trim().sinTildes()
        tarjetas.filter { buscado in it.palabra.sinTildes() || buscado in it.significado.sinTildes() }
    }
    val temas = remember(almacen.version) { almacen.temas(idioma) }
    val tema = temas.find { it.id == temaAbierto }

    AlLlegar(TipoHallazgo.TARJETA, TipoHallazgo.TEMA) { pedido ->
        if (pedido.tipo == TipoHallazgo.TEMA) {
            seccion = SeccionIdiomas.TEMAS
            temaAbierto = pedido.id
        } else {
            // Queda sola y volteada, con su significado.
            seccion = SeccionIdiomas.TARJETAS
            busqueda = tarjetas.find { it.id == pedido.id }?.palabra.orEmpty()
            volteadas = volteadas + pedido.id
        }
    }

    tarjetaEnFormulario?.let { id ->
        FormularioTarjeta(
            tarjeta = tarjetas.find { it.id == id },
            otras = tarjetas.filter { it.id != id },
            alGuardar = {
                almacen.guardar(it)
                tarjetaEnFormulario = null
            },
            alBorrar = {
                almacen.borrarTarjeta(id)
                tarjetaEnFormulario = null
            },
            alCerrar = { tarjetaEnFormulario = null },
        )
        return
    }
    temaEnFormulario?.let { id ->
        FormularioTema(
            tema = temas.find { it.id == id },
            alGuardar = {
                temaAbierto = almacen.guardar(it)
                temaEnFormulario = null
            },
            alBorrar = {
                almacen.borrarTema(id)
                temaEnFormulario = null
                temaAbierto = null
            },
            alCerrar = { temaEnFormulario = null },
        )
        return
    }
    if (tema != null) {
        DetalleTema(tema, alEditar = { temaEnFormulario = tema.id }, alCerrar = { temaAbierto = null })
        return
    }

    BackHandler(onBack = alCerrar)
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(stringResource(R.string.idiomas))
                            Nota(stringResource(idioma.nombre))
                        }
                    },
                    navigationIcon = { BotonCerrar(alCerrar) },
                )
                SecondaryTabRow(selectedTabIndex = seccion.ordinal) {
                    SeccionIdiomas.entries.forEach {
                        Tab(it == seccion, { seccion = it }, text = { Text(stringResource(it.nombre)) })
                    }
                }
            }
        },
        floatingActionButton = {
            when (seccion) {
                SeccionIdiomas.TARJETAS -> BotonCrear(R.string.nueva_tarjeta) { tarjetaEnFormulario = 0 }
                SeccionIdiomas.TEMAS -> BotonCrear(R.string.nuevo_tema) { temaEnFormulario = 0 }
                SeccionIdiomas.PRACTICAR -> Unit
            }
        },
    ) { margenes ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .imePadding(),
        ) {
            when (seccion) {
                SeccionIdiomas.TARJETAS -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    state = desplazamiento,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "buscar", span = { GridItemSpan(maxLineSpan) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            CampoTexto(R.string.buscar_palabra, busqueda) { busqueda = it }
                            Nota(
                                stringResource(
                                    when {
                                        tarjetas.isEmpty() -> R.string.sin_tarjetas
                                        visibles.isEmpty() -> R.string.sin_palabras
                                        else -> R.string.tocar_para_voltear
                                    },
                                ),
                                Modifier.padding(4.dp),
                            )
                        }
                    }
                    items(visibles, key = { it.id }) { tarjeta ->
                        val volteada = tarjeta.id in volteadas
                        TarjetaQueGira(
                            tarjeta = tarjeta,
                            volteada = volteada,
                            alVoltear = {
                                volteadas = if (volteada) volteadas - tarjeta.id else volteadas + tarjeta.id
                            },
                            alEditar = { tarjetaEnFormulario = tarjeta.id },
                        )
                    }
                }
                SeccionIdiomas.TEMAS -> ListaDeTemas(temas) { temaAbierto = it }
                SeccionIdiomas.PRACTICAR -> Practica(almacen, tarjetas)
            }
        }
    }
}

@Composable
private fun BotonCerrar(alCerrar: () -> Unit) = IconButton(onClick = alCerrar) {
    Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
}

@Composable
private fun BotonCrear(nombre: Int, alTocar: () -> Unit) = FloatingActionButton(onClick = alTocar) {
    Icon(painterResource(R.drawable.ic_mas), stringResource(nombre))
}

/** Por delante, la palabra; al tocarla gira y muestra el significado, con el lápiz para cambiarla. */
@Composable
private fun TarjetaQueGira(tarjeta: Tarjeta, volteada: Boolean, alVoltear: () -> Unit, alEditar: () -> Unit) {
    val giro by animateFloatAsState(if (volteada) 180f else 0f)
    val porDetras = giro > 90f
    Surface(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .graphicsLayer {
                rotationY = giro
                cameraDistance = 12f * density
            },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.run { if (porDetras) secondaryContainer else surfaceContainer },
    ) {
        Box(
            Modifier
                .clickable(onClickLabel = stringResource(R.string.voltear)) { alVoltear() }
                // Por detrás todo quedaría en espejo.
                .graphicsLayer { rotationY = if (porDetras) 180f else 0f },
        ) {
            Text(
                if (porDetras) tarjeta.significado else tarjeta.palabra,
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 12.dp, vertical = if (porDetras) 28.dp else 12.dp),
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis,
                maxLines = 3,
                style = MaterialTheme.typography.run { if (porDetras) bodyMedium else headlineSmall },
                color = MaterialTheme.colorScheme.run { if (porDetras) onSecondaryContainer else onSurface },
            )
            if (porDetras) {
                IconButton(onClick = alEditar, Modifier.align(Alignment.BottomEnd)) {
                    Icon(
                        painterResource(R.drawable.ic_editar),
                        stringResource(R.string.editar_tarjeta_de, tarjeta.palabra),
                        Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            } else if (tarjeta.aprendida) {
                Icon(
                    painterResource(R.drawable.ic_hecho),
                    stringResource(R.string.aprendida),
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(18.dp),
                    tint = ColorEvento.VERDE.borde,
                )
            }
        }
    }
}

@Composable
private fun ListaDeTemas(temas: List<Tema>, alAbrir: (Long) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (temas.isEmpty()) {
            Text(
                stringResource(R.string.sin_temas),
                Modifier.padding(8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        temas.forEach { tema ->
            TarjetaTocable({ alAbrir(tema.id) }) {
                Text(tema.titulo, style = MaterialTheme.typography.titleMedium)
                val muestra = listOf(tema.descripcion, tema.reglas, tema.ejemplo1, tema.ejemplo2)
                    .firstOrNull { it.isNotEmpty() }
                if (muestra != null) {
                    Text(
                        muestra,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetalleTema(tema: Tema, alEditar: () -> Unit, alCerrar: () -> Unit) {
    BackHandler(onBack = alCerrar)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tema.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BotonCerrar(alCerrar) },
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
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val partes = listOf(
                R.string.descripcion to tema.descripcion,
                R.string.reglas_gramaticales to tema.reglas,
                R.string.ejemplo_1 to tema.ejemplo1,
                R.string.ejemplo_2 to tema.ejemplo2,
            ).filter { (_, texto) -> texto.isNotEmpty() }
            if (partes.isEmpty()) Nota(stringResource(R.string.tema_sin_contenido), Modifier.padding(8.dp))
            partes.forEach { (titulo, texto) ->
                Tarjeta {
                    Text(
                        stringResource(titulo),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(texto, Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun FormularioTarjeta(
    tarjeta: Tarjeta?,
    otras: List<Tarjeta>,
    alGuardar: (Tarjeta) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var palabra by rememberSaveable { mutableStateOf(tarjeta?.palabra.orEmpty()) }
    var significado by rememberSaveable { mutableStateOf(tarjeta?.significado.orEmpty()) }
    var confirmarBorrado by remember { mutableStateOf(false) }
    val repetida = otras.any { it.palabra.equals(palabra.trim(), ignoreCase = true) }
    PantallaFormulario(
        titulo = if (tarjeta == null) R.string.nueva_tarjeta else R.string.editar_tarjeta,
        valido = esRespuesta(palabra) && esRespuesta(significado) && !repetida,
        alGuardar = {
            val nueva = tarjeta ?: Tarjeta(palabra = "", significado = "")
            alGuardar(nueva.copy(palabra = palabra.trim(), significado = significado.trim()))
        },
        alCerrar = alCerrar,
        alBorrar = { confirmarBorrado = true }.takeIf { tarjeta != null },
    ) {
        CampoTexto(R.string.palabra_en_ingles, palabra) { palabra = it }
        if (repetida) {
            Text(
                stringResource(R.string.tarjeta_repetida),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        CampoTexto(R.string.significado_en_espanol, significado) { significado = it }
        Ayuda(R.string.ayuda_significado)
    }
    if (confirmarBorrado) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_tarjeta),
            stringResource(R.string.borrar_tarjeta_texto, tarjeta?.palabra.orEmpty()),
            alBorrar,
        ) { confirmarBorrado = false }
    }
}

@Composable
private fun FormularioTema(tema: Tema?, alGuardar: (Tema) -> Unit, alBorrar: () -> Unit, alCerrar: () -> Unit) {
    var titulo by rememberSaveable { mutableStateOf(tema?.titulo.orEmpty()) }
    var descripcion by rememberSaveable { mutableStateOf(tema?.descripcion.orEmpty()) }
    var reglas by rememberSaveable { mutableStateOf(tema?.reglas.orEmpty()) }
    var ejemplo1 by rememberSaveable { mutableStateOf(tema?.ejemplo1.orEmpty()) }
    var ejemplo2 by rememberSaveable { mutableStateOf(tema?.ejemplo2.orEmpty()) }
    var confirmarBorrado by remember { mutableStateOf(false) }
    PantallaFormulario(
        titulo = if (tema == null) R.string.nuevo_tema else R.string.editar_tema,
        valido = titulo.isNotBlank(),
        alGuardar = {
            alGuardar(
                Tema(tema?.id ?: 0, titulo.trim(), descripcion.trim(), reglas.trim(), ejemplo1.trim(), ejemplo2.trim()),
            )
        },
        alCerrar = alCerrar,
        alBorrar = { confirmarBorrado = true }.takeIf { tema != null },
    ) {
        CampoTexto(R.string.tema, titulo) { titulo = it }
        CampoLargo(R.string.descripcion, descripcion, 2) { descripcion = it }
        CampoLargo(R.string.reglas_gramaticales, reglas, 4) { reglas = it }
        CampoLargo(R.string.ejemplo_1, ejemplo1, 1) { ejemplo1 = it }
        CampoLargo(R.string.ejemplo_2, ejemplo2, 1) { ejemplo2 = it }
    }
    if (confirmarBorrado) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_tema),
            stringResource(R.string.borrar_tema_texto, tema?.titulo.orEmpty()),
            alBorrar,
        ) { confirmarBorrado = false }
    }
}

@Composable
internal fun CampoLargo(etiqueta: Int, texto: String, lineas: Int, alCambiar: (String) -> Unit) = OutlinedTextField(
    value = texto,
    onValueChange = alCambiar,
    label = { Text(stringResource(etiqueta)) },
    minLines = lineas,
    modifier = Modifier.fillMaxWidth(),
)
