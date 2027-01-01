package com.agenda.personal.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.agenda.personal.R

/** La forma de todas las tarjetas. */
internal val formaTarjeta = RoundedCornerShape(20.dp)

/** Con la letra del celular más grande que esto, lo que va lado a lado pasa a ir uno debajo del otro. */
internal const val LETRA_GRANDE = 1.2f

/** Cuánto cubre el blanco del texto secundario encima de un bloque de color. */
internal const val SUAVE_SOBRE_COLOR = 0.9f

/** Si lo que se dibuja va encima de un bloque de color, donde las marcas de colores no se verían. */
private val LocalSobreColor = staticCompositionLocalOf { false }

/** Lo de adentro va sobre [fondo], un color oscuro e intenso: textos, iconos y barras pasan a blanco. */
@Composable
internal fun SobreColor(fondo: Color, contenido: @Composable () -> Unit) {
    val colores = MaterialTheme.colorScheme.copy(
        primary = Color.White,
        onPrimary = fondo,
        onPrimaryContainer = Color.White, // Si el fondo es ese contenedor, Surface usa este para el texto.
        onSurface = Color.White,
        onSurfaceVariant = Color.White.copy(alpha = SUAVE_SOBRE_COLOR),
        surfaceContainer = fondo,
        outlineVariant = Color.White.copy(alpha = 0.26f),
    )
    MaterialTheme(colorScheme = colores) {
        CompositionLocalProvider(
            LocalSobreColor provides true,
            LocalContentColor provides Color.White,
            content = contenido,
        )
    }
}

/** Una marca de este color o, encima de un bloque de color, blanca. */
internal val Color.visible: Color
    @Composable get() = if (LocalSobreColor.current) Color.White else this

/** El botón redondeado de crear, abajo a la derecha. */
@Composable
internal fun BotonMas(nombre: Int, alTocar: () -> Unit) {
    FloatingActionButton(
        onClick = alTocar,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) { Icon(painterResource(R.drawable.ic_mas), stringResource(nombre)) }
}

/** El nombre de un grupo de tarjetas o de filas. */
@Composable
internal fun TituloDeLista(
    texto: String,
    modifier: Modifier = Modifier,
    margen: PaddingValues = PaddingValues(start = 4.dp, top = 12.dp, bottom = 2.dp),
) {
    Text(
        texto,
        modifier
            .padding(margen)
            .semantics { heading() },
        style = MaterialTheme.typography.titleMedium.copy(fontFamily = letraTitulos),
    )
}

/** Un icono blanco en un cuadro de su color, como un bloque del calendario. Sin [color], uno neutro. */
@Composable
internal fun IconoEnBloque(icono: Int, color: Color?, lado: Dp = 40.dp) {
    Box(
        Modifier
            .size(lado)
            .background(color ?: MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(lado * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icono),
            contentDescription = null,
            Modifier.size(lado * 0.55f),
            tint = if (color == null) MaterialTheme.colorScheme.onSurface else Color.White,
        )
    }
}

/**
 * Las secciones de una pantalla, con la elegida rellena. Si son más de cuatro, o la letra es grande,
 * no caben a lo ancho: se deslizan, y la elegida siempre queda a la vista.
 */
@Composable
internal fun Secciones(nombres: List<Int>, elegida: Int, alElegir: (Int) -> Unit) {
    val seDeslizan = nombres.size > 4 || LocalDensity.current.fontScale > LETRA_GRANDE
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (seDeslizan) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        nombres.forEachIndexed { lugar, nombre ->
            val esta = lugar == elegida
            val colores = MaterialTheme.colorScheme
            val fondo by animateColorAsState(if (esta) colores.primaryContainer else Color.Transparent)
            val alaVista = remember { BringIntoViewRequester() }
            if (seDeslizan) LaunchedEffect(esta) { if (esta) alaVista.bringIntoView() }
            Box(
                Modifier
                    .then(if (seDeslizan) Modifier else Modifier.weight(1f))
                    .bringIntoViewRequester(alaVista)
                    .clip(CircleShape)
                    .background(fondo)
                    .selectable(esta, role = Role.Tab) { alElegir(lugar) }
                    .heightIn(min = 40.dp)
                    .padding(horizontal = if (seDeslizan) 16.dp else 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(nombre),
                    color = if (esta) colores.onPrimaryContainer else colores.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** Un aro que se llena con [fraccion], de 0 a 1, y algo en el centro. */
@Composable
internal fun Aro(fraccion: Float, lado: Dp, centro: @Composable () -> Unit) {
    val lleno = MaterialTheme.colorScheme.primary
    val resto = MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.size(lado), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(lado)) {
            val grueso = 8.dp.toPx()
            val trazo = Stroke(grueso, cap = StrokeCap.Round)
            val medida = Size(size.width - grueso, size.height - grueso)
            val esquina = Offset(grueso / 2, grueso / 2)
            drawArc(resto, 0f, 360f, false, esquina, medida, style = trazo)
            if (fraccion > 0) drawArc(lleno, -90f, 360f * fraccion.coerceAtMost(1f), false, esquina, medida, style = trazo)
        }
        centro()
    }
}

/** Dos cantidades en una sola barra, cada una tan larga como su parte del total. */
@Composable
internal fun BarraPartida(una: Long, otra: Long, colorUna: Color, colorOtra: Color, modifier: Modifier = Modifier) {
    if (una <= 0 && otra <= 0) return
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(una to colorUna, otra to colorOtra).filter { it.first > 0 }.forEach { (cantidad, color) ->
            Box(
                Modifier
                    .weight((cantidad.toFloat() / (una + otra)).coerceAtLeast(0.02f))
                    .height(10.dp)
                    .background(color, CircleShape),
            )
        }
    }
}
