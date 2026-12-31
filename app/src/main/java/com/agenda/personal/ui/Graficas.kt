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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                mes.atDay(1).mesCorto(),
                Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            IconButton(onClick = { elegido = mes.minusMonths(1) }, enabled = mes > primero) {
                Icon(painterResource(R.drawable.ic_anterior), stringResource(R.string.anterior))
            }
            IconButton(onClick = { elegido = mes.plusMonths(1) }, enabled = mes < actual) {
                Icon(painterResource(R.drawable.ic_siguiente), stringResource(R.string.siguiente))
            }
        }
        Tarjeta { TotalesDelMes(delMes.totales(), moneda, saldo = movimientos.totales().diferencia) }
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

@Composable
private fun Titulo(texto: Int) =
    Text(stringResource(texto), style = MaterialTheme.typography.titleMedium)

@Composable
private fun Leyenda(nombre: Int, color: Color) {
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
        Column(Modifier.padding(top = 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(categoria.nombre, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                val parte = (centavos * 100.0 / total).let { if (it < 1) "<1 %" else "${it.roundToInt()} %" }
                Text(
                    stringResource(R.string.monto_y_parte, moneda.formato(centavos), parte),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Box(
                Modifier
                    .padding(top = 4.dp)
                    .fillMaxWidth((centavos.toFloat() / mayor).coerceAtLeast(0.01f))
                    .height(8.dp)
                    .background(colorGasto, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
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
    val medidor = rememberTextMeasurer()
    val estilo = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val linea = MaterialTheme.colorScheme.surfaceContainerHighest
    val cero = MaterialTheme.colorScheme.outline
    val marcas = marcasDeEje(0, meses.maxOf { maxOf(it.second.ingresos, it.second.gastos) })
    // Las cantidades exactas se leen en la tabla de debajo.
    val descripcion = stringResource(R.string.ingresos_y_gastos)
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .height(180.dp)
            .semantics { contentDescription = descripcion },
    ) {
        val nombres = meses.map { medidor.measure(it.first.atDay(1).mesCorto().substringBefore(' '), estilo) }
        val zona = eje(
            marcas, marcas.map { medidor.measure(moneda.formatoCorto(it), estilo) },
            nombres.first().size.height + 6.dp.toPx(), linea, cero,
        )
        val franja = zona.area.width / meses.size
        val separacion = 2.dp.toPx()
        val ancho = minOf(16.dp.toPx(), franja * 0.35f)
        meses.forEachIndexed { i, (_, totales) ->
            val centro = zona.area.left + franja * (i + 0.5f)
            columna(centro - separacion / 2 - ancho, ancho, zona, totales.ingresos, colorIngreso)
            columna(centro + separacion / 2, ancho, zona, totales.gastos, colorGasto)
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

/** El resumen mensual: las cantidades exactas de cada mes, del más reciente al más antiguo. */
@Composable
private fun TablaPorMes(meses: List<Pair<YearMonth, Totales>>, moneda: Moneda) {
    @Composable
    fun fila(celdas: List<String>, color: Color) = Row(Modifier.padding(vertical = 6.dp)) {
        celdas.forEachIndexed { i, celda ->
            Text(
                celda,
                Modifier.weight(if (i == 0) 0.8f else 1f),
                style = MaterialTheme.typography.bodySmall,
                color = color,
                textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
            )
        }
    }
    Column(Modifier.padding(top = 12.dp)) {
        val titulos = listOf(R.string.mes, R.string.ingresos, R.string.gastos, R.string.diferencia)
        fila(titulos.map { stringResource(it) }, MaterialTheme.colorScheme.onSurfaceVariant)
        meses.reversed().forEach { (mes, totales) ->
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHighest)
            val cantidades = listOf(totales.ingresos, totales.gastos, totales.diferencia)
            fila(
                listOf(mes.atDay(1).mesCorto()) + cantidades.map { moneda.formato(it) },
                MaterialTheme.colorScheme.onSurface,
            )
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
