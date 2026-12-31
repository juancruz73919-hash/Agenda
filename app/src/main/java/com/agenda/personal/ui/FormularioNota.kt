package com.agenda.personal.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.agenda.personal.Formato
import com.agenda.personal.R
import com.agenda.personal.Seleccion
import com.agenda.personal.con
import com.agenda.personal.datos.Adjunto
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.ArchivoMuyGrande
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.datos.Nota
import com.agenda.personal.insertar
import com.agenda.personal.marcaDeImagen
import com.agenda.personal.sinImagen
import com.agenda.personal.sinTildes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Más largo, Android podría cerrar la app al guardar lo que se está escribiendo. */
private const val MAXIMO = 100_000

/** Pantalla para escribir una nota nueva, o cambiarla si [nota] no es null. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormularioNota(
    almacen: AlmacenConocimiento,
    bloqueo: Bloqueo,
    nota: Nota?,
    coleccionInicial: Long?,
    alGuardar: (Nota) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    val original = remember(nota) { nota ?: Nota(titulo = "", coleccionId = coleccionInicial) }
    var titulo by rememberSaveable { mutableStateOf(original.titulo) }
    var cuerpo by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(original.cuerpo)) }
    var coleccionId by rememberSaveable { mutableStateOf(original.coleccionId) }
    var etiquetas by rememberSaveable { mutableStateOf(original.etiquetas.joinToString(", ")) }
    var adjuntos by rememberSaveable { mutableStateOf(original.adjuntos) }
    var creandoColeccion by rememberSaveable { mutableStateOf(false) }
    var copiando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var confirmarBorrado by remember { mutableStateOf(false) }
    var confirmarSalida by remember { mutableStateOf(false) }
    val colecciones = remember(almacen.version) { almacen.colecciones() }

    if (creandoColeccion) {
        FormularioColeccion(
            coleccion = null,
            colecciones = colecciones,
            alGuardar = {
                coleccionId = almacen.guardarColeccion(it)
                creandoColeccion = false
            },
            alBorrar = {},
            alCerrar = { creandoColeccion = false },
        )
        return
    }

    val actual = original.copy(
        titulo = titulo.trim(),
        cuerpo = cuerpo.text,
        coleccionId = coleccionId,
        etiquetas = etiquetasDe(etiquetas),
        adjuntos = adjuntos,
    )

    fun salir() {
        // Lo que se copió para esta nota y no se va a guardar.
        almacen.adjuntos.borrar(adjuntos - original.adjuntos.toSet())
        alCerrar()
    }

    fun intentarSalir() {
        if (actual == original) salir() else confirmarSalida = true
    }

    fun cambiarCuerpo(nuevo: TextFieldValue) {
        val cabe = nuevo.text.length <= MAXIMO || nuevo.text.length <= cuerpo.text.length
        error = if (cabe) null else R.string.nota_muy_larga
        if (cabe) cuerpo = nuevo
    }

    fun transformar(cambio: Seleccion.() -> Seleccion) {
        val nueva = Seleccion(cuerpo.text, cuerpo.selection.min, cuerpo.selection.max).cambio()
        cambiarCuerpo(TextFieldValue(nueva.texto, TextRange(nueva.inicio, nueva.fin)))
    }

    val alcance = rememberCoroutineScope()
    fun adjuntar(origen: Uri?) {
        if (origen == null) return // Volvió sin elegir nada.
        alcance.launch {
            copiando = true
            error = null
            try {
                val nuevo = withContext(Dispatchers.IO) { almacen.adjuntos.copiar(origen) }
                adjuntos = adjuntos + nuevo
                if (nuevo.esImagen) transformar { insertar(marcaDeImagen(nuevo.nombre, nuevo.archivo)) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: ArchivoMuyGrande) {
                error = R.string.archivo_muy_grande
            } catch (_: Exception) { // El archivo es de otra app, que puede fallar de cualquier forma.
                error = R.string.error_archivo
            } finally {
                copiando = false
            }
        }
    }
    val elegirImagen = rememberLauncherForActivityResult(PickVisualMedia(), ::adjuntar)
    val elegirArchivo = rememberLauncherForActivityResult(OpenDocument(), ::adjuntar)
    fun elegir(abrir: () -> Unit) {
        bloqueo.esperarRegreso()
        try {
            abrir()
        } catch (_: ActivityNotFoundException) {
            error = R.string.error_archivo
        }
    }

    BackHandler(onBack = ::intentarSalir)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (nota == null) R.string.nueva_nota else R.string.editar_nota)) },
                navigationIcon = {
                    IconButton(onClick = ::intentarSalir) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
                actions = {
                    if (nota != null) {
                        IconButton(onClick = { confirmarBorrado = true }) {
                            Icon(painterResource(R.drawable.ic_borrar), stringResource(R.string.borrar))
                        }
                    }
                    Button(
                        onClick = { alGuardar(actual) },
                        enabled = titulo.isNotBlank() && !copiando,
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(stringResource(R.string.guardar)) }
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
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = titulo,
                    onValueChange = { titulo = it.take(200) },
                    label = { Text(stringResource(R.string.titulo)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                CampoColeccion(
                    nombre = colecciones.find { it.id == coleccionId }?.nombre,
                    opciones = colecciones.map { it.id to it.nombre },
                    alElegir = { coleccionId = it },
                    alCrear = { creandoColeccion = true },
                )
                CampoEtiquetas(etiquetas, remember(almacen.version) { almacen.etiquetas() }) { etiquetas = it }
                OutlinedTextField(
                    value = cuerpo,
                    onValueChange = ::cambiarCuerpo,
                    label = { Text(stringResource(R.string.texto_nota)) },
                    minLines = 8,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (adjuntos.isNotEmpty()) {
                    Titulo(R.string.adjuntos)
                    adjuntos.forEach { adjunto ->
                        FilaAdjunto(adjunto) {
                            // Si ya estaba en la nota, el archivo se borra solo al guardar.
                            if (adjunto !in original.adjuntos) almacen.adjuntos.borrar(listOf(adjunto))
                            adjuntos = adjuntos - adjunto
                            if (adjunto.esImagen) {
                                cambiarCuerpo(TextFieldValue(sinImagen(cuerpo.text, adjunto.archivo)))
                            }
                        }
                    }
                }
            }
            if (copiando) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let {
                Text(
                    stringResource(it),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            // Fija encima del teclado, para tenerla a mano también en una nota larga.
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
            ) {
                TextButton(
                    onClick = { elegir { elegirImagen.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) } },
                    enabled = !copiando,
                ) { Text(stringResource(R.string.agregar_imagen)) }
                TextButton(onClick = { elegir { elegirArchivo.launch(arrayOf("*/*")) } }, enabled = !copiando) {
                    Text(stringResource(R.string.agregar_archivo))
                }
                Formato.entries.forEach { formato ->
                    TextButton(onClick = { transformar { con(formato) } }) { Text(stringResource(formato.nombre)) }
                }
            }
        }
    }

    if (confirmarBorrado) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_nota),
            stringResource(R.string.borrar_nota_texto, original.titulo),
            {
                almacen.adjuntos.borrar(adjuntos - original.adjuntos.toSet())
                alBorrar()
            },
        ) { confirmarBorrado = false }
    }
    if (confirmarSalida) {
        AlertDialog(
            onDismissRequest = { confirmarSalida = false },
            title = { Text(stringResource(R.string.descartar_cambios)) },
            text = { Text(stringResource(R.string.descartar_texto)) },
            confirmButton = { TextButton(onClick = ::salir) { Text(stringResource(R.string.descartar)) } },
            dismissButton = {
                TextButton(onClick = { confirmarSalida = false }) { Text(stringResource(R.string.seguir_editando)) }
            },
        )
    }
}

/** Separa lo escrito en etiquetas, sin repetir la misma con otras mayúsculas o sin tildes. */
internal fun etiquetasDe(texto: String): List<String> = texto.split(',')
    .map { it.trim().trimStart('#').trim().take(30).trim() }
    .filter { it.isNotEmpty() }
    .distinctBy { it.sinTildes() }

@Composable
private fun CampoColeccion(
    nombre: String?,
    opciones: List<Pair<Long, String>>,
    alElegir: (Long?) -> Unit,
    alCrear: () -> Unit,
) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        Dato(R.string.coleccion, nombre ?: stringResource(R.string.sin_coleccion)) { abierto = true }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            (listOf(null to stringResource(R.string.sin_coleccion)) + opciones).forEach { (id, opcion) ->
                DropdownMenuItem(
                    text = { Text(opcion) },
                    onClick = {
                        abierto = false
                        alElegir(id)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.nueva_coleccion), color = MaterialTheme.colorScheme.primary) },
                onClick = {
                    abierto = false
                    alCrear()
                },
            )
        }
    }
}

/** Un campo de texto y, debajo, las etiquetas que ya se usan y sirven para completar lo escrito. */
@Composable
private fun CampoEtiquetas(texto: String, usadas: List<String>, alCambiar: (String) -> Unit) {
    OutlinedTextField(
        value = texto,
        onValueChange = alCambiar,
        label = { Text(stringResource(R.string.etiquetas)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    val anteriores = texto.substringBeforeLast(',', "")
    val ultima = texto.substringAfterLast(',').trim().trimStart('#').sinTildes()
    val puestas = etiquetasDe(texto).map { it.sinTildes() }
    val sugeridas = usadas.filter { it.sinTildes().let { una -> una.startsWith(ultima) && una !in puestas } }.take(8)
    if (sugeridas.isNotEmpty()) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            sugeridas.forEach {
                SuggestionChip(
                    onClick = { alCambiar((etiquetasDe(anteriores) + it).joinToString(", ") + ", ") },
                    label = { Text("#$it") },
                )
            }
        }
    }
}

@Composable
private fun FilaAdjunto(adjunto: Adjunto, alQuitar: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${adjunto.nombre} · ${enTamano(adjunto.bytes)}", Modifier.weight(1f))
        IconButton(onClick = alQuitar) {
            Icon(
                painterResource(R.drawable.ic_borrar),
                stringResource(R.string.quitar_adjunto, adjunto.nombre),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val Formato.nombre: Int
    get() = when (this) {
        Formato.TITULO -> R.string.formato_titulo
        Formato.SUBTITULO -> R.string.formato_subtitulo
        Formato.LISTA -> R.string.formato_lista
        Formato.NEGRITA -> R.string.formato_negrita
        Formato.ENLACE -> R.string.formato_enlace
        Formato.CODIGO -> R.string.formato_codigo
    }
