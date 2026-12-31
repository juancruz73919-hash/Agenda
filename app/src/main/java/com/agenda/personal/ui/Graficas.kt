package com.agenda.personal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agenda.personal.Moneda
import com.agenda.personal.R
import com.agenda.personal.Totales
import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.delMes
import com.agenda.personal.formato
import com.agenda.personal.formatoCorto
import com.agenda.personal.gastosPorCategoria
import com.agenda.personal.marcasDeEje
import com.agenda.personal.mesCorto
import com.agenda.personal.porMes
import com.agenda.personal.saldo
import com.agenda.personal.saldoPorDia
import com.agenda.personal.totales
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

/** Cuántos meses muestran las gráficas que comparan en el tiempo. */
private const val MESES = 6

/** Hueco entre las cantidades del eje y los datos. */
private val SEPARACION_EJE = 8.dp

/** Las gráficas del mes elegido y de los meses que terminan en él. */
@Composable
internal fun Graficas(movimientos: List<Movimiento>, moneda: Moneda, hoy: LocalDate) {
    val actual = YearMonth.from(hoy)
    var elegido by rememberSaveable { mutableStateOf(actual) }
    val mes = minOf(elegido, actual)
    val primero = remember(movimientos) { YearMonth.from(movimientos.minOf { it.fecha }) }

    val delMes = remember(movimientos, mes) { movimientos.delMes(mes) }
    val meses = remember(movimientos, mes) { movimientos.porMes(mes, MESES) }
    val gastos = remember(delMes) { delMes.gastosPorCategoria() }
    val saldos = remember(movimientos, mes, hoy) {
        movimientos.saldoPorDia(mes.minusMonths(MESES - 1L).atDay(1), minOf(hoy, mes.atEndOfMonth()))
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Navegador(
            titulo = mes.atDay(1).mesCorto(),
            hayAnterior = mes > primero,
            haySiguiente = mes < actual,
            alMover = { elegido = mes.plusMonths(it) },
        )
        Tarjeta { TotalesDelMes(delMes.totales(), moneda, saldo = movimientos.saldo()) }
        Tarjeta {
            Titulo(R.string.gastos_por_categoria)
            if (gastos.isEmpty()) {
                Text(
                    stringResource(R.string.sin_gastos_mes),
                    Modifier.padding(top = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                BarrasPorCategoria(gastos, moneda)
            }
        }
        Tarjeta {
            Titulo(R.string.ingresos_y_gastos)
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Leyenda(R.string.ingresos, colorIngreso)
                Leyenda(R.string.gastos, colorGasto)
            }
            ColumnasPorMes(meses, moneda)
            TablaPorMes(meses, moneda)
        }
        if (saldos.isNotEmpty()) {
            Tarjeta {
                Titulo(R.string.evolucion_saldo)
                LineaDeSaldo(saldos, moneda)
            }
        }
    }
}

/** El periodo que se mira, con flechas para cambiarlo. */
@Composable
internal fun Navegador(titulo: String, hayAnterior: Boolean, haySiguiente: Boolean, alMover: (Long) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            titulo,
            Modifier
                .weight(1f)
                .padding(start = 4.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        IconButton(onClick = { alMover(-1) }, enabled = hayAnterior) {
            Icon(painterResource(R.drawable.ic_anterior), stringResource(R.string.anterior))
        }
        IconButton(onClick = { alMover(1) }, enabled = haySiguiente) {
            Icon(painterResource(R.drawable.ic_siguiente), stringResource(R.string.siguiente))
        }
    }
}

@Composable
internal fun Titulo(texto: Int) =
    Text(stringResource(texto), style = MaterialTheme.typography.titleMedium)

@Composable
internal fun Leyenda(nombre: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(
            stringResource(nombre),
            Modifier.padding(start = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Una barra por categoría, todas del mismo color: el nombre las distingue, haya las que haya. */
@Composable
private fun BarrasPorCategoria(gastos: List<Pair<Categoria, Long>>, moneda: Moneda) {
    val total = gastos.sumOf { it.second }
    val mayor = gastos.first().second
    gastos.forEach { (categoria, centavos) ->
        BarraConDato(
            nombre = categoria.nombre,
            dato = stringResource(R.string.monto_y_parte, moneda.formato(centavos), parteDe(centavos, total)),
            barras = listOf(centavos.toFloat() / mayor to colorGasto),
        )
    }
}

/** El porcentaje de [total] que es [parte], por ejemplo "40 %". */
internal fun parteDe(parte: Long, total: Long): String =
    (parte * 100.0 / total).let { if (it < 1) "<1 %" else "${it.roundToInt()} %" }

/** Un nombre con su cantidad y, debajo, sus barras: el largo, de 0 a 1, y el color de cada una. */
@Composable
internal fun BarraConDato(nombre: String, dato: String, barras: List<Pair<Float, Color>>) {
    Column(Modifier.padding(top = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(nombre, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(dato, style = MaterialTheme.typography.bodyMedium)
        }
        barras.filter { it.first > 0f }.forEachIndexed { i, (largo, color) ->
            Box(
                Modifier
                    .padding(top = if (i == 0) 4.dp else 2.dp)
                    .fillMaxWidth(largo.coerceIn(0.01f, 1f))
                    .height(8.dp)
                    .background(color, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
            )
        }
    }
}

/** El área donde se dibujan los datos y cómo pasar una cantidad a su altura. */
private class Zona(val area: Rect, private val minimo: Long, private val maximo: Long) {
    fun y(centavos: Long): Float =
        area.bottom - (centavos - minimo).toFloat() / (maximo - minimo) * area.height
}

/** Dibuja las líneas y cantidades del eje y devuelve la zona que queda para los datos. */
private fun DrawScope.eje(
    marcas: List<Long>,
    textos: List<TextLayoutResult>,
    abajo: Float,
    linea: Color,
    cero: Color,
): Zona {
    val izquierda = textos.maxOf { it.size.width } + SEPARACION_EJE.toPx()
    val arriba = textos.first().size.height / 2f
    val zona = Zona(Rect(izquierda, arriba, size.width, size.height - abajo), marcas.first(), marcas.last())
    marcas.zip(textos).forEach { (marca, texto) ->
        val y = zona.y(marca)
        drawLine(if (marca == 0L) cero else linea, Offset(izquierda, y), Offset(size.width, y), 1.dp.toPx())
        drawText(texto, topLeft = Offset(izquierda - SEPARACION_EJE.toPx() - texto.size.width, y - texto.size.height / 2f))
    }
    return zona
}

@Composable
private fun ColumnasPorMes(meses: List<Pair<YearMonth, Totales>>, moneda: Moneda) {
    // Las cantidades exactas se leen en la tabla de debajo.
    Columnas(
        grupos = meses.map { (mes, totales) ->
            Grupo(
                mes.atDay(1).mesCorto().substringBefore(' '),
                listOf(totales.ingresos to colorIngreso, totales.gastos to colorGasto),
            )
        },
        marcas = marcasDeEje(0, meses.maxOf { maxOf(it.second.ingresos, it.second.gastos) }),
        formato = moneda::formatoCorto,
        descripcion = stringResource(R.string.ingresos_y_gastos),
    )
}

/** Las columnas de un punto del eje, una al lado de la otra. El [nombre] puede ir vacío. */
internal class Grupo(val nombre: String, val valores: List<Pair<Long, Color>>)

/** Columnas desde cero. Con [alTocar], avisa qué grupo se tocó; [tocado] queda señalado. */
@Composable
internal fun Columnas(
    grupos: List<Grupo>,
    marcas: List<Long>,
    formato: (Long) -> String,
    descripcion: String,
    tocado: Int? = null,
    alTocar: ((Int) -> Unit)? = null,
) {
    val medidor = rememberTextMeasurer()
    val estilo = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val linea = MaterialTheme.colorScheme.surfaceContainerHighest
    val cero = MaterialTheme.colorScheme.outline
    val textos = marcas.map { medidor.measure(formato(it), estilo) }
    val izquierda = textos.maxOf { it.size.width } + with(LocalDensity.current) { SEPARACION_EJE.toPx() }
    val avisar by rememberUpdatedState(alTocar)
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .height(180.dp)
            .semantics { contentDescription = descripcion }
            .then(
                if (alTocar == null) {
                    Modifier
                } else {
                    Modifier.pointerInput(grupos.size, izquierda) {
                        detectTapGestures {
                            val parte = (it.x - izquierda) / (size.width - izquierda)
                            avisar?.invoke((parte * grupos.size).toInt().coerceIn(grupos.indices))
                        }
                    }
                },
            ),
    ) {
        val nombres = grupos.map { medidor.measure(it.nombre, estilo) }
        val zona = eje(marcas, textos, nombres.maxOf { it.size.height } + 6.dp.toPx(), linea, cero)
        val franja = zona.area.width / grupos.size
        val separacion = 2.dp.toPx()
        grupos.forEachIndexed { i, grupo ->
            val inicio = zona.area.left + franja * i
            val centro = inicio + franja / 2
            if (i == tocado) drawRect(linea, Offset(inicio, zona.area.top), Size(franja, zona.area.height))
            val cuantas = grupo.valores.size
            val ancho = minOf(16.dp.toPx(), franja * 0.7f / cuantas)
            val primera = centro - (ancho * cuantas + separacion * (cuantas - 1)) / 2
            grupo.valores.forEachIndexed { n, (valor, color) ->
                columna(primera + (ancho + separacion) * n, ancho, zona, valor, color)
            }
            val nombre = nombres[i]
            drawText(nombre, topLeft = Offset(centro - nombre.size.width / 2f, size.height - nombre.size.height))
        }
    }
}

/** Una columna apoyada en el cero, con solo la punta redondeada. */
private fun DrawScope.columna(x: Float, ancho: Float, zona: Zona, centavos: Long, color: Color) {
    if (centavos == 0L) return
    val base = zona.y(0)
    // Lo muy pequeño al lado de otros meses se dibuja igual, para que no parezca que no hubo nada.
    val punta = minOf(zona.y(centavos), base - 2.dp.toPx())
    val radio = CornerRadius(minOf(4.dp.toPx(), base - punta))
    val forma = RoundRect(Rect(x, punta, x + ancho, base), topLeft = radio, topRight = radio)
    drawPath(Path().apply { addRoundRect(forma) }, color)
}

@Composable
internal fun FilaDeTabla(celdas: List<String>, color: Color, anchoPrimera: Float = 0.8f) {
    Row(Modifier.padding(vertical = 6.dp)) {
        celdas.forEachIndexed { i, celda ->
            Text(
                celda,
                Modifier.weight(if (i == 0) anchoPrimera else 1f),
                style = MaterialTheme.typography.bodySmall,
                color = color,
                textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
            )
        }
    }
}

/** El resumen mensual: las cantidades exactas de cada mes, del más reciente al más antiguo. */
@Composable
private fun TablaPorMes(meses: List<Pair<YearMonth, Totales>>, moneda: Moneda) {
    Column(Modifier.padding(top = 12.dp)) {
        val titulos = listOf(R.string.mes, R.string.ingresos, R.string.gastos, R.string.diferencia)
        FilaDeTabla(titulos.map { stringResource(it) }, MaterialTheme.colorScheme.onSurfaceVariant)
        meses.reversed().forEach { (mes, totales) ->
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHighest)
            val cantidades = listOf(totales.ingresos, totales.gastos, totales.diferencia)
            FilaDeTabla(
                listOf(mes.atDay(1).mesCorto()) + cantidades.map { moneda.formato(it) },
                MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * Lo que vale algo en ciertas fechas, unido por una línea. Los días sin dato no se dibujan. Las
 * [marcas] no tienen que empezar en cero. Al tocar o arrastrar se lee el punto más cercano; si no, el último.
 */
@Composable
internal fun LineaDePuntos(puntos: List<Pair<LocalDate, Long>>, marcas: List<Long>, formato: (Long) -> String) {
    val medidor = rememberTextMeasurer()
    val estilo = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val linea = MaterialTheme.colorScheme.surfaceContainerHighest
    val guia = MaterialTheme.colorScheme.outline
    val fondo = MaterialTheme.colorScheme.surfaceContainer
    var tocado by remember(puntos) { mutableStateOf<Int?>(null) }
    val marcado = tocado ?: puntos.lastIndex
    val textos = remember(marcas, formato, estilo) { marcas.map { medidor.measure(formato(it), estilo) } }
    val margen = with(LocalDensity.current) { SEPARACION_EJE.toPx() }
    val izquierda = textos.maxOf { it.size.width } + margen
    val primero = puntos.first().first
    val dias = (puntos.last().first.toEpochDay() - primero.toEpochDay()).coerceAtLeast(1)
    // Un solo punto va a la derecha, donde queda siempre el último.
    fun parte(i: Int) =
        if (puntos.size == 1) 1f else (puntos[i].first.toEpochDay() - primero.toEpochDay()).toFloat() / dias
    fun leer(x: Float, ancho: Int) {
        val donde = (x - izquierda) / (ancho - izquierda)
        tocado = puntos.indices.minBy { kotlin.math.abs(parte(it) - donde) }
    }
    val lecturas = puntos.map { (dia, valor) -> stringResource(R.string.saldo_del_dia, dia.corta(), formato(valor)) }
    Text(
        lecturas[marcado],
        Modifier.padding(top = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, end = 6.dp)
            .height(180.dp)
            // Quien no ve la gráfica oye todos sus valores.
            .semantics { contentDescription = lecturas.joinToString(". ") }
            .pointerInput(puntos, izquierda) {
                detectHorizontalDragGestures(onDragStart = { leer(it.x, size.width) }) { cambio, _ ->
                    cambio.consume()
                    leer(cambio.position.x, size.width)
                }
            }
            .pointerInput(puntos, izquierda) { detectTapGestures { leer(it.x, size.width) } },
    ) {
        val inicio = medidor.measure(primero.corta(), estilo)
        val fin = medidor.measure(puntos.last().first.corta(), estilo)
        val zona = eje(marcas, textos, inicio.size.height + 6.dp.toPx(), linea, linea)
        fun donde(i: Int) = Offset(zona.area.left + zona.area.width * parte(i), zona.y(puntos[i].second))
        val trazo = Path().apply {
            donde(0).let { moveTo(it.x, it.y) }
            for (i in 1..puntos.lastIndex) donde(i).let { lineTo(it.x, it.y) }
        }
        drawPath(trazo, colorSaldo, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val punto = donde(marcado)
        if (tocado != null) {
            drawLine(guia, Offset(punto.x, zona.area.top), Offset(punto.x, zona.area.bottom), 1.dp.toPx())
        }
        // Con muchos, los puntos taparían la línea: solo queda el que se lee.
        puntos.indices.filter { it == marcado || puntos.size <= 31 }.forEach {
            drawCircle(fondo, (if (it == marcado) 6 else 5).dp.toPx(), donde(it))
            drawCircle(colorSaldo, (if (it == marcado) 5 else 3).dp.toPx(), donde(it))
        }
        val y = size.height - fin.size.height
        drawText(fin, topLeft = Offset(size.width - fin.size.width, y))
        if (puntos.size > 1 && inicio.size.width + fin.size.width + margen < zona.area.width) {
            drawText(inicio, topLeft = Offset(zona.area.left, y))
        }
    }
}

/** El saldo de cada día. Al tocar o arrastrar se lee el de ese día; si no, el último. */
@Composable
private fun LineaDeSaldo(saldos: List<Pair<LocalDate, Long>>, moneda: Moneda) {
    val medidor = rememberTextMeasurer()
    val estilo = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val linea = MaterialTheme.colorScheme.surfaceContainerHighest
    val cero = MaterialTheme.colorScheme.outline
    val fondo = MaterialTheme.colorScheme.surfaceContainer
    var tocado by remember(saldos) { mutableStateOf<Int?>(null) }
    val marcado = tocado ?: saldos.lastIndex
    val marcas = remember(saldos) { marcasDeEje(saldos.minOf { it.second }, saldos.maxOf { it.second }) }
    val textos = remember(marcas, moneda, estilo) {
        marcas.map { medidor.measure(moneda.formatoCorto(it), estilo) }
    }
    val margen = with(LocalDensity.current) { SEPARACION_EJE.toPx() }
    fun leer(x: Float, ancho: Int) {
        val izquierda = textos.maxOf { it.size.width } + margen
        val parte = (x - izquierda) / (ancho - izquierda)
        tocado = (parte * saldos.lastIndex).roundToInt().coerceIn(saldos.indices)
    }
    val lectura = saldos[marcado].let { (dia, saldo) ->
        stringResource(R.string.saldo_del_dia, dia.corta(), moneda.formato(saldo))
    }
    Text(
        lectura,
        Modifier.padding(top = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .height(180.dp)
            .semantics { contentDescription = lectura }
            .pointerInput(saldos, textos) {
                detectHorizontalDragGestures(onDragStart = { leer(it.x, size.width) }) { cambio, _ ->
                    cambio.consume()
                    leer(cambio.position.x, size.width)
                }
            }
            .pointerInput(saldos, textos) { detectTapGestures { leer(it.x, size.width) } },
    ) {
        val primera = medidor.measure(saldos.first().first.corta(), estilo)
        val ultima = medidor.measure(saldos.last().first.corta(), estilo)
        val zona = eje(marcas, textos, primera.size.height + 6.dp.toPx(), linea, cero)
        val paso = zona.area.width / saldos.lastIndex.coerceAtLeast(1)
        fun x(i: Int) = if (saldos.size == 1) zona.area.right else zona.area.left + paso * i

        // En escalones: el saldo cambia de golpe el día del movimiento, no poco a poco.
        val trazo = Path().apply {
            moveTo(x(0), zona.y(saldos[0].second))
            for (i in 1..saldos.lastIndex) {
                lineTo(x(i), zona.y(saldos[i - 1].second))
                lineTo(x(i), zona.y(saldos[i].second))
            }
        }
        val relleno = Path().apply {
            addPath(trazo)
            lineTo(x(saldos.lastIndex), zona.y(0))
            lineTo(x(0), zona.y(0))
            close()
        }
        drawPath(relleno, colorSaldo.copy(alpha = 0.1f))
        drawPath(trazo, colorSaldo, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val punto = Offset(x(marcado), zona.y(saldos[marcado].second))
        if (tocado != null) {
            drawLine(cero, Offset(punto.x, zona.area.top), Offset(punto.x, zona.area.bottom), 1.dp.toPx())
        }
        drawCircle(fondo, 6.dp.toPx(), punto)
        drawCircle(colorSaldo, 4.dp.toPx(), punto)

        val y = size.height - ultima.size.height
        drawText(ultima, topLeft = Offset(size.width - ultima.size.width, y))
        if (saldos.size > 1) drawText(primera, topLeft = Offset(zona.area.left, y))
    }
}
