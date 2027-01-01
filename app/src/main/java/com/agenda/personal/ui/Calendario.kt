package com.agenda.personal.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agenda.personal.Bloque
import com.agenda.personal.ClaseDelDia
import com.agenda.personal.R
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.MINUTOS_DEL_DIA
import com.agenda.personal.datos.MarcaClase
import com.agenda.personal.datos.Tramo
import com.agenda.personal.diaCorto
import com.agenda.personal.horaCorta
import com.agenda.personal.rangoCorto
import com.agenda.personal.repartir
import java.time.LocalDate
import java.time.LocalDateTime

val ALTO_HORA = 56.dp
internal val ANCHO_HORAS = 44.dp
internal val formaBloque = RoundedCornerShape(7.dp)
private val colorAhora = Color(0xFFF0705A)

internal val estiloBloque = TextStyle(
    fontFamily = letraTextos,
    color = Color.White,
    fontSize = 11.sp,
    lineHeight = 13.sp,
    lineBreak = LineBreak.Paragraph,
    hyphens = Hyphens.Auto,
    localeList = LocaleList("es"),
)

internal fun altoDe(minutos: Int): Dp = ALTO_HORA * (minutos / 60f)

/** Horas a la izquierda, días arriba y un bloque de color por evento o clase. */
@Composable
fun Calendario(
    dias: List<LocalDate>,
    eventos: List<Evento>,
    clases: List<ClaseDelDia>,
    ahora: LocalDateTime,
    desplazamiento: ScrollState,
    alTocarHueco: (LocalDate, Int) -> Unit,
    alTocarEvento: (Evento) -> Unit,
    alTocarClase: (ClaseDelDia) -> Unit,
) {
    val porDia = remember(eventos) { eventos.groupBy { it.fecha } }
    val clasesPorDia = remember(clases) { clases.groupBy { it.fecha } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = ANCHO_HORAS, top = 4.dp, bottom = 6.dp)) {
            dias.forEach { CabeceraDia(it, esHoy = it == ahora.toLocalDate(), Modifier.weight(1f)) }
        }
        if (eventos.any { it.todoElDia }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextoHora(stringResource(R.string.todo_el_dia))
                dias.forEach { dia ->
                    Column(
                        Modifier
                            .weight(1f)
                            .align(Alignment.Top)
                            .padding(horizontal = 1.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        porDia[dia].orEmpty().filter { it.todoElDia }.forEach {
                            BloqueTodoElDia(it) { alTocarEvento(it) }
                        }
                    }
                }
            }
        }
        HorizontalDivider(
            Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(desplazamiento)
                // Deja ver el final del día por encima del botón de crear.
                .padding(bottom = 80.dp),
        ) {
            Horas()
            val linea = MaterialTheme.colorScheme.outlineVariant
            val deHoy = MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
            val columnaDeHoy = dias.indexOf(ahora.toLocalDate()).takeIf { dias.size > 1 } ?: -1
            Row(
                Modifier
                    .weight(1f)
                    .height(ALTO_HORA * 24)
                    .drawBehind {
                        if (columnaDeHoy >= 0) {
                            val ancho = size.width / dias.size
                            drawRect(deHoy, Offset(ancho * columnaDeHoy, 0f), Size(ancho, size.height))
                        }
                        for (hora in 1..24) {
                            val y = ALTO_HORA.toPx() * hora
                            drawLine(linea, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        }
                        for (columna in dias.indices) {
                            val x = size.width * columna / dias.size
                            drawLine(linea, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                        }
                    },
            ) {
                dias.forEach { dia ->
                    ColumnaDia(
                        tramos = porDia[dia].orEmpty().filterNot { it.todoElDia } + clasesPorDia[dia].orEmpty(),
                        minutoActual = (ahora.hour * 60 + ahora.minute)
                            .takeIf { dia == ahora.toLocalDate() },
                        alTocarHueco = { alTocarHueco(dia, it) },
                        alTocarEvento = alTocarEvento,
                        alTocarClase = alTocarClase,
                        modifier = Modifier.weight(1f),
                        clave = dia,
                    )
                }
            }
        }
    }
}

@Composable
private fun CabeceraDia(dia: LocalDate, esHoy: Boolean, modifier: Modifier) {
    val colores = MaterialTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = dia.diaCorto(),
            color = if (esHoy) colores.primary else colores.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
        )
        Box(
            Modifier
                .size(36.dp)
                .background(if (esHoy) colores.primary else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = dia.dayOfMonth.toString(),
                color = if (esHoy) colores.onPrimary else colores.onSurface,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
            )
        }
    }
}

@Composable
private fun TextoHora(texto: String, modifier: Modifier = Modifier) {
    Text(
        text = texto,
        modifier = modifier
            .width(ANCHO_HORAS)
            .padding(end = 6.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        textAlign = TextAlign.End,
    )
}

@Composable
internal fun Horas() {
    Box(Modifier.size(ANCHO_HORAS, ALTO_HORA * 24)) {
        for (hora in 1..23) {
            val doce = if (hora % 12 == 0) 12 else hora % 12
            TextoHora(
                texto = "$doce ${if (hora < 12) "AM" else "PM"}",
                modifier = Modifier.offset(y = ALTO_HORA * hora - 6.dp),
            )
        }
    }
}

@Composable
private fun ColumnaDia(
    tramos: List<Tramo>,
    minutoActual: Int?,
    alTocarHueco: (Int) -> Unit,
    alTocarEvento: (Evento) -> Unit,
    alTocarClase: (ClaseDelDia) -> Unit,
    modifier: Modifier,
    clave: LocalDate,
) {
    val bloques = remember(tramos) { repartir(tramos) }
    BoxWithConstraints(
        modifier
            .height(ALTO_HORA * 24)
            .pointerInput(clave) {
                detectTapGestures { punto ->
                    val minuto = (punto.y / ALTO_HORA.toPx() * 60).toInt()
                    alTocarHueco(minuto.coerceIn(0, MINUTOS_DEL_DIA - 1))
                }
            },
    ) {
        val ancho = maxWidth - 3.dp
        bloques.forEach { bloque ->
            val anchoBloque = ancho / bloque.columnas
            val modifierBloque = Modifier
                .offset(x = 2.dp + anchoBloque * bloque.columna, y = altoDe(bloque.desde))
                .size(anchoBloque, altoDe(bloque.hasta - bloque.desde))
                .padding(end = 1.dp, bottom = 1.dp)
            when (val tramo = bloque.tramo) {
                is Evento -> BloqueDeColor(
                    bloque, anchoBloque, tramo.titulo, tramo.color.fondo, modifierBloque,
                ) { alTocarEvento(tramo) }
                is ClaseDelDia -> BloqueDeColor(
                    bloque,
                    anchoBloque,
                    tramo.materia.nombre,
                    // Apagado si no se fue: sigue ahí para poder corregirlo.
                    tramo.materia.color.fondo.copy(alpha = if (tramo.marca == null) 1f else 0.35f),
                    modifierBloque,
                    lugar = when (tramo.marca) {
                        null -> tramo.clase.salon
                        MarcaClase.FALTE -> stringResource(R.string.falte)
                        MarcaClase.NO_HUBO -> stringResource(R.string.no_hubo_clase)
                    },
                    tachado = tramo.marca == MarcaClase.NO_HUBO,
                ) { alTocarClase(tramo) }
            }
        }
        if (minutoActual != null) {
            LineaAhora(minutoActual)
        }
    }
}

/** La raya de la hora actual, dentro de una columna de 24 horas. */
@Composable
internal fun LineaAhora(minuto: Int) {
    Box(
        Modifier
            .offset(y = altoDe(minuto) - 1.dp)
            .fillMaxWidth()
            .height(2.dp)
            .background(colorAhora),
    )
    Box(
        Modifier
            .offset(x = (-4).dp, y = altoDe(minuto) - 5.dp)
            .size(10.dp)
            .background(colorAhora, CircleShape),
    )
}

/** El [lugar], si lo hay, va antes que las horas: es lo que no se sabe de memoria. */
@Composable
private fun BloqueDeColor(
    bloque: Bloque<Tramo>,
    ancho: Dp,
    titulo: String,
    fondo: Color,
    modifier: Modifier,
    lugar: String = "",
    tachado: Boolean = false,
    alTocar: () -> Unit,
) {
    val tramo = bloque.tramo
    val duracion = bloque.hasta - bloque.desde
    // Sin espacio para el rango completo se muestra solo el inicio, y si tampoco cabe, nada.
    val horas = when {
        duracion < 45 || ancho < 36.dp -> null
        duracion < 90 && ancho < 70.dp -> horaCorta(tramo.inicio)
        else -> rangoCorto(tramo.inicio, tramo.fin)
    }
    Column(
        modifier
            .clip(formaBloque)
            .background(fondo)
            .clickable(onClick = alTocar)
            .padding(
                horizontal = if (ancho < 36.dp) 2.dp else 4.dp,
                vertical = if (duracion < 45) 2.dp else 4.dp,
            ),
    ) {
        Text(
            text = titulo,
            modifier = Modifier.weight(1f, fill = false),
            style = estiloBloque,
            fontWeight = FontWeight.Bold,
            maxLines = if (duracion < 45) 1 else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis,
            textDecoration = if (tachado) TextDecoration.LineThrough else null,
        )
        if (lugar.isNotEmpty() && duracion >= 45) {
            Text(
                text = lugar,
                style = estiloBloque,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = if (duracion >= 90) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (horas != null) {
            Text(
                text = horas,
                style = estiloBloque,
                fontSize = 10.sp,
                maxLines = if (duracion >= 90) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BloqueTodoElDia(evento: Evento, alTocar: () -> Unit) {
    Text(
        text = evento.titulo,
        modifier = Modifier
            .fillMaxWidth()
            .clip(formaBloque)
            .background(evento.color.fondo)
            .clickable(onClick = alTocar)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        style = estiloBloque,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
