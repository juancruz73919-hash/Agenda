package com.agenda.personal.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.agenda.personal.BloqueNota
import com.agenda.personal.R
import com.agenda.personal.bloquesDe
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.Adjunto
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.AlmacenEstudio
import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.TipoVinculo
import com.agenda.personal.datos.Vinculo
import com.agenda.personal.fechaCorta
import com.agenda.personal.partesDe
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Una nota para leer, con sus archivos y todo lo que se relaciona con ella. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetalleNota(
    almacen: AlmacenConocimiento,
    estudio: AlmacenEstudio,
    notaId: Long,
    actividades: List<Actividad>,
    proyectos: List<Proyecto>,
    alAbrir: (Long) -> Unit,
    alRelacionar: () -> Unit,
    alEditar: () -> Unit,
    alCerrar: () -> Unit,
) {
    val nota = remember(notaId, almacen.version) { almacen.nota(notaId) } ?: return
    val coleccion = remember(nota) { almacen.colecciones().find { it.id == nota.coleccionId } }
    val relacionadas = remember(notaId, almacen.version) { almacen.vinculadas(Vinculo(TipoVinculo.NOTA, notaId)) }
    val destinos = remember(notaId, almacen.version) { almacen.destinosDe(notaId) }
    val bloques = remember(nota.cuerpo) { bloquesDe(nota.cuerpo) }
    var eligiendoDestinos by rememberSaveable(notaId) { mutableStateOf(false) }
    var creandoFichas by rememberSaveable(notaId) { mutableStateOf(false) }
    val fichas = remember(notaId, estudio.version) { estudio.fichas().count { it.notaId == notaId } }
    var error by remember(notaId) { mutableStateOf(false) }
    val contexto = LocalContext.current

    if (eligiendoDestinos) {
        ElegirDestinos(
            actividades = actividades,
            proyectos = proyectos,
            elegidos = destinos,
            alCambiar = { destino, unir -> almacen.vincular(notaId, destino, unir) },
            alCerrar = { eligiendoDestinos = false },
        )
        return
    }

    if (creandoFichas) {
        FichasDeNota(estudio, nota, mazoInicial = null) { creandoFichas = false }
        return
    }

    fun abrir(adjunto: Adjunto) {
        error = !contexto.abrirConOtraApp(almacen.adjuntos.archivo(adjunto), adjunto.tipo)
    }

    BackHandler(onBack = alCerrar)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
                actions = {
                    IconButton(onClick = { almacen.marcarFavorita(notaId, !nota.favorita) }) {
                        Icon(
                            painterResource(if (nota.favorita) R.drawable.ic_favorita else R.drawable.ic_favorita_borde),
                            stringResource(if (nota.favorita) R.string.quitar_favorita else R.string.marcar_favorita),
                            tint = if (nota.favorita) colorRacha else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = alEditar) {
                        Icon(painterResource(R.drawable.ic_editar), stringResource(R.string.editar))
                    }
                },
            )
        },
    ) { margenes ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(margenes),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SelectionContainer { Text(nota.titulo, style = MaterialTheme.typography.headlineMedium) }
                    ColeccionYEtiquetas(coleccion, nota.etiquetas)
                    val dia = Instant.ofEpochMilli(nota.editada).atZone(ZoneId.systemDefault()).toLocalDate()
                    Nota(stringResource(R.string.editada_el, dia.fechaCorta()))
                }
            }
            items(bloques) { bloque ->
                if (bloque is BloqueNota.Imagen) {
                    val adjunto = nota.adjuntos.find { it.archivo == bloque.archivo }
                    if (adjunto == null) {
                        Nota(stringResource(R.string.archivo_perdido, bloque.nombre))
                    } else {
                        ImagenAdjunta(almacen.adjuntos.archivo(adjunto), bloque.nombre) { abrir(adjunto) }
                    }
                } else {
                    SelectionContainer { TextoDe(bloque) }
                }
            }
            // Las imágenes que se ven en el texto no se repiten aquí.
            val enElTexto = bloques.filterIsInstance<BloqueNota.Imagen>().map { it.archivo }
            val sueltos = nota.adjuntos.filter { it.archivo !in enElTexto }
            if (sueltos.isNotEmpty()) {
                item {
                    Tarjeta {
                        Titulo(R.string.adjuntos)
                        sueltos.forEach { adjunto ->
                            if (almacen.adjuntos.archivo(adjunto).exists()) {
                                EnlaceANota("${adjunto.nombre} · ${enTamano(adjunto.bytes)}") { abrir(adjunto) }
                            } else {
                                Nota(stringResource(R.string.archivo_perdido, adjunto.nombre))
                            }
                        }
                    }
                }
            }
            if (error) {
                item { Text(stringResource(R.string.error_abrir), color = MaterialTheme.colorScheme.error) }
            }
            item {
                Tarjeta {
                    Titulo(R.string.estudio)
                    Nota(
                        if (fichas == 0) {
                            stringResource(R.string.nota_sin_fichas)
                        } else {
                            pluralStringResource(R.plurals.cantidad_fichas, fichas, fichas)
                        },
                    )
                    TextButton(onClick = { creandoFichas = true }) { Text(stringResource(R.string.crear_fichas)) }
                }
            }
            item {
                Tarjeta {
                    Titulo(R.string.notas_relacionadas)
                    if (relacionadas.isEmpty()) Nota(stringResource(R.string.sin_notas_relacionadas))
                    relacionadas.forEach { EnlaceANota(it.titulo) { alAbrir(it.id) } }
                    TextButton(onClick = alRelacionar) { Text(stringResource(R.string.relacionar_notas)) }
                }
            }
            item {
                Tarjeta {
                    Titulo(R.string.actividades_y_proyectos)
                    val nombres = actividades.filter { Vinculo(TipoVinculo.ACTIVIDAD, it.id) in destinos }.map { it.nombre } +
                        proyectos.filter { Vinculo(TipoVinculo.PROYECTO, it.id) in destinos }.map { it.nombre }
                    if (nombres.isEmpty()) Nota(stringResource(R.string.nota_sin_destinos))
                    nombres.forEach { Text(it, Modifier.padding(vertical = 6.dp)) }
                    TextButton(onClick = { eligiendoDestinos = true }) {
                        Text(stringResource(R.string.vincular_destinos))
                    }
                }
            }
        }
    }
}

/** Un texto con el formato de las notas, sin sus imágenes. */
@Composable
internal fun TextoConFormato(texto: String, modifier: Modifier = Modifier) {
    val bloques = remember(texto) { bloquesDe(texto) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) { bloques.forEach { TextoDe(it) } }
}

@Composable
private fun TextoDe(bloque: BloqueNota) {
    when (bloque) {
        is BloqueNota.Titulo -> Text(
            conEstilo(bloque.texto),
            Modifier.padding(top = 6.dp),
            style = when (bloque.nivel) {
                1 -> MaterialTheme.typography.headlineSmall
                2 -> MaterialTheme.typography.titleLarge
                else -> MaterialTheme.typography.titleMedium
            },
        )
        is BloqueNota.Parrafo -> Text(conEstilo(bloque.texto))
        is BloqueNota.Punto -> Row(
            Modifier.padding(start = 8.dp + 16.dp * bloque.nivel),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(bloque.marca, color = MaterialTheme.colorScheme.primary)
            Text(conEstilo(bloque.texto))
        }
        // Las líneas largas no se parten: se desliza hacia un lado.
        is BloqueNota.Codigo -> Text(
            bloque.texto,
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(8.dp))
                .horizontalScroll(rememberScrollState())
                .padding(12.dp),
            fontFamily = FontFamily.Monospace,
            softWrap = false,
            style = MaterialTheme.typography.bodyMedium,
        )
        is BloqueNota.Imagen -> Unit // Se dibuja aparte.
    }
}

@Composable
private fun conEstilo(texto: String): AnnotatedString {
    val colorEnlace = MaterialTheme.colorScheme.primary
    val fondoCodigo = MaterialTheme.colorScheme.surfaceContainerHighest
    return remember(texto) { textoConEstilo(texto, colorEnlace, fondoCodigo) }
}

private fun textoConEstilo(texto: String, colorEnlace: Color, fondoCodigo: Color) = buildAnnotatedString {
    partesDe(texto).forEach { parte ->
        val estilo = SpanStyle(
            fontWeight = FontWeight.Bold.takeIf { parte.negrita },
            fontStyle = FontStyle.Italic.takeIf { parte.cursiva },
            fontFamily = FontFamily.Monospace.takeIf { parte.codigo },
            background = if (parte.codigo) fondoCodigo else Color.Unspecified,
        )
        withStyle(estilo) {
            val enlace = parte.enlace
            if (enlace == null) {
                append(parte.texto)
            } else {
                val subrayado = SpanStyle(color = colorEnlace, textDecoration = TextDecoration.Underline)
                withLink(LinkAnnotation.Url(enlace, TextLinkStyles(subrayado))) { append(parte.texto) }
            }
        }
    }
}

/** La imagen se lee aparte para no trabar la pantalla. Tocarla la abre completa. */
@Composable
internal fun ImagenAdjunta(archivo: File, nombre: String, alTocar: () -> Unit) {
    val leida by produceState<Result<ImageBitmap>?>(null, archivo) {
        value = withContext(Dispatchers.IO) { runCatching { leerImagen(archivo) } }
    }
    val resultado = leida ?: return Nota(nombre)
    val imagen = resultado.getOrNull()
    when {
        imagen != null -> Image(
            imagen,
            contentDescription = nombre,
            Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = alTocar),
            contentScale = ContentScale.Fit,
        )
        archivo.exists() -> EnlaceANota(nombre, alTocar) // Un formato que Android no sabe dibujar.
        else -> Nota(stringResource(R.string.archivo_perdido, nombre))
    }
}

/** La reduce al leerla: una foto entera ocuparía decenas de MB de memoria. */
private fun leerImagen(archivo: File): ImageBitmap {
    fun reduccion(ancho: Int, alto: Int) = (maxOf(ancho, alto) / LADO_MAXIMO).coerceAtLeast(1)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(archivo)) { decodificador, datos, _ ->
            decodificador.setTargetSampleSize(reduccion(datos.size.width, datos.size.height))
        }.asImageBitmap()
    }
    // Android 8 no endereza las fotos tomadas de lado.
    val opciones = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(archivo.path, opciones)
    opciones.inSampleSize = reduccion(opciones.outWidth, opciones.outHeight)
    opciones.inJustDecodeBounds = false
    return BitmapFactory.decodeFile(archivo.path, opciones).asImageBitmap()
}

private const val LADO_MAXIMO = 1200

/** Devuelve false si ninguna app sabe abrirlo o si el archivo ya no está. */
internal fun Context.abrirConOtraApp(archivo: File, tipo: String): Boolean {
    if (!archivo.exists()) return false
    val direccion = FileProvider.getUriForFile(this, "$packageName.adjuntos", archivo)
    val pedido = Intent(Intent.ACTION_VIEW)
        .setDataAndType(direccion, tipo)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return try {
        startActivity(pedido)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

/** Por ejemplo "340 KB" o "2,5 MB". */
internal fun enTamano(bytes: Long): String {
    val kb = (bytes + 1023) / 1024
    if (kb < 1024) return "$kb KB"
    val decimas = bytes * 10 / (1024 * 1024)
    return if (decimas % 10 == 0L) "${decimas / 10} MB" else "${decimas / 10},${decimas % 10} MB"
}

/** Marca con qué actividades y proyectos va la nota. Cada toque se guarda. */
@Composable
private fun ElegirDestinos(
    actividades: List<Actividad>,
    proyectos: List<Proyecto>,
    elegidos: Set<Vinculo>,
    alCambiar: (Vinculo, Boolean) -> Unit,
    alCerrar: () -> Unit,
) {
    SubPantalla(R.string.actividades_y_proyectos, alCerrar) {
        if (actividades.isEmpty() && proyectos.isEmpty()) Nota(stringResource(R.string.sin_destinos))
        listOf(
            R.string.actividades to actividades.map { Vinculo(TipoVinculo.ACTIVIDAD, it.id) to it.nombre },
            R.string.proyectos to proyectos.map { Vinculo(TipoVinculo.PROYECTO, it.id) to it.nombre },
        ).forEach { (titulo, opciones) ->
            if (opciones.isNotEmpty()) {
                Tarjeta {
                    Titulo(titulo)
                    opciones.forEach { (destino, nombre) ->
                        FilaMarcable(nombre, "", destino in elegidos) { alCambiar(destino, it) }
                    }
                }
            }
        }
    }
}
