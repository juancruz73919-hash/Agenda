package com.agenda.personal.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.agenda.personal.AjustesInicio
import com.agenda.personal.R
import kotlin.math.roundToInt

private val ALTO_FILA = 56.dp

/** Cuánto baja o sube la lista en cada cuadro mientras se arrastra junto a un borde. */
private val PASO_DE_BORDE = 6.dp

/** Ordenar, ocultar y destacar los módulos. Cada cambio se guarda al momento. */
@Composable
internal fun PersonalizarInicio(ajustes: AjustesInicio, alCerrar: () -> Unit) {
    val desplazamiento = rememberScrollState()
    val densidad = LocalDensity.current
    val arrastre = remember(ajustes, desplazamiento, densidad) {
        with(densidad) { Arrastre(ajustes, desplazamiento, ALTO_FILA.toPx(), PASO_DE_BORDE.toPx()) }
    }
    LaunchedEffect(arrastre, arrastre.modulo) { if (arrastre.modulo != null) arrastre.seguirEnLosBordes() }
    SubPantalla(R.string.personalizar_inicio, alCerrar, desplazamiento = desplazamiento) {
        Ayuda(R.string.ayuda_inicio)
        Column(Modifier.onGloballyPositioned { arrastre.comienzo = it.positionInParent().y }) {
            ajustes.orden.modulos.forEach { modulo -> key(modulo) { FilaModulo(modulo, ajustes, arrastre) } }
        }
        TextButton(onClick = ajustes::restablecer) { Text(stringResource(R.string.restablecer_inicio)) }
    }
}

/** La fila que se está moviendo. Todas miden [alto], así que su lugar sale de cuánto se ha desplazado. */
private class Arrastre(
    private val ajustes: AjustesInicio,
    private val desplazamiento: ScrollState,
    private val alto: Float,
    private val paso: Float,
) {
    var modulo: Modulo? by mutableStateOf(null)
        private set

    /** Lo que se ve corrida la fila desde el lugar que ya ocupa en la lista. */
    var desfase by mutableFloatStateOf(0f)
        private set

    /** Dónde empieza la lista dentro de lo que se desplaza. */
    var comienzo = 0f

    fun empezar(elegido: Modulo) {
        modulo = elegido
        desfase = 0f
    }

    fun terminar() {
        modulo = null
        desfase = 0f
    }

    fun mover(distancia: Float) {
        val movido = modulo ?: return
        desfase += distancia
        val lugares = ajustes.orden.modulos
        val lugar = lugares.indexOf(movido)
        val saltos = (desfase / alto).roundToInt().coerceIn(-lugar, lugares.lastIndex - lugar)
        if (saltos != 0) {
            ajustes.guardar(ajustes.orden.mover(movido, lugar + saltos))
            desfase -= saltos * alto
        }
    }

    /** Desplaza la lista mientras la fila esté junto a un borde, para llegar a lo que no cabe en la pantalla. */
    suspend fun seguirEnLosBordes() {
        while (true) {
            withFrameNanos { }
            val movido = modulo ?: return
            val arriba = comienzo + ajustes.orden.modulos.indexOf(movido) * alto + desfase
            val seVeDesde = desplazamiento.value
            val seVeHasta = seVeDesde + desplazamiento.viewportSize
            val avance = when {
                arriba < seVeDesde + alto / 2 -> -paso
                arriba + alto > seVeHasta - alto / 2 -> paso
                else -> continue
            }
            // El dedo sigue quieto en la pantalla: la fila avanza lo mismo que la lista.
            mover(desplazamiento.scrollBy(avance))
        }
    }
}

@Composable
private fun FilaModulo(modulo: Modulo, ajustes: AjustesInicio, arrastre: Arrastre) {
    val orden = ajustes.orden
    val nombre = stringResource(modulo.titulo)
    val visible = modulo !in orden.ocultos
    val destacado = modulo == orden.destacado
    val moviendose = arrastre.modulo == modulo
    val mover = stringResource(R.string.mover_modulo, nombre)
    val subir = stringResource(R.string.subir)
    val bajar = stringResource(R.string.bajar)
    fun saltar(lugares: Int): Boolean {
        val lugar = ajustes.orden.modulos.indexOf(modulo) + lugares
        if (lugar !in ajustes.orden.modulos.indices) return false
        ajustes.guardar(ajustes.orden.mover(modulo, lugar))
        return true
    }
    Surface(
        Modifier
            .fillMaxWidth()
            .height(ALTO_FILA)
            .zIndex(if (moviendose) 1f else 0f)
            .graphicsLayer { translationY = if (arrastre.modulo == modulo) arrastre.desfase else 0f },
        shape = RoundedCornerShape(12.dp),
        color = if (moviendose) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .pointerInput(arrastre) {
                        detectVerticalDragGestures(
                            onDragStart = { arrastre.empezar(modulo) },
                            onDragEnd = arrastre::terminar,
                            onDragCancel = arrastre::terminar,
                        ) { cambio, distancia ->
                            cambio.consume()
                            arrastre.mover(distancia)
                        }
                    }
                    .semantics {
                        contentDescription = mover
                        customActions = listOf(
                            CustomAccessibilityAction(subir) { saltar(-1) },
                            CustomAccessibilityAction(bajar) { saltar(1) },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_arrastrar),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier
                    .weight(1f)
                    .alpha(if (visible) 1f else 0.5f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(modulo.icono), null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    nombre,
                    Modifier.padding(horizontal = 12.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconToggleButton(destacado, { ajustes.guardar(ajustes.orden.alternarDestacado(modulo)) }) {
                Icon(
                    painterResource(if (destacado) R.drawable.ic_favorita else R.drawable.ic_favorita_borde),
                    stringResource(R.string.destacar_modulo, nombre),
                    tint = if (destacado) colorRacha else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconToggleButton(visible, { ajustes.guardar(ajustes.orden.mostrar(modulo, it)) }) {
                Icon(
                    painterResource(if (visible) R.drawable.ic_visible else R.drawable.ic_oculto),
                    stringResource(R.string.mostrar_modulo, nombre),
                    tint = if (visible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
