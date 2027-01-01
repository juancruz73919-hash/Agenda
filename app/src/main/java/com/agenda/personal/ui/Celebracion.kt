package com.agenda.personal.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.datos.ColorEvento
import java.io.Serializable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/** Un nivel recién alcanzado, para celebrarlo. Sin [color], el de la paleta. [rango] es el que se estrena. */
data class Ascenso(
    val icono: String,
    val nombre: String,
    val nivel: Int,
    val color: ColorEvento? = null,
    val rango: String? = null,
) : Serializable

private const val RAYOS = 12
private const val CHISPAS = 36

/** Tapa toda la pantalla con los niveles que se acaban de alcanzar, hasta tocar Continuar. */
@Composable
internal fun Celebracion(ascensos: List<Ascenso>, conSonido: Boolean, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    DisposableEffect(ascensos) {
        val sonido = if (conSonido) sonarSubida(contexto) else null
        onDispose { sonido?.release() }
    }
    val entrada = remember(ascensos) { Animatable(0f) }
    val explosion = remember(ascensos) { Animatable(0f) }
    val giro = remember(ascensos) { Animatable(0f) }
    LaunchedEffect(ascensos) {
        launch { entrada.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
        launch { explosion.animateTo(1f, tween(1_400)) }
        // Termina: una animación eterna gastaría batería si se deja abierta.
        launch { giro.animateTo(90f, tween(8_000, easing = LinearEasing)) }
    }
    BackHandler(onBack = alCerrar)
    val principal = ascensos.first()
    val color = principal.color?.borde ?: MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.97f))
            .pointerInput(Unit) { detectTapGestures { } } // Lo de atrás no se puede tocar.
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(280.dp)) {
                    rayos(color, giro.value, entrada.value.coerceIn(0f, 1f))
                    chispas(color, explosion.value)
                }
                Box(
                    Modifier.graphicsLayer {
                        scaleX = entrada.value
                        scaleY = entrada.value
                    },
                ) { Emblema(principal.icono, color, 128.dp) }
            }
            Text(
                stringResource(R.string.subiste_de_nivel),
                Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            ascensos.forEach {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.nivel_de, it.nombre, it.nivel),
                        style = MaterialTheme.typography.titleLarge,
                        color = it.color?.borde ?: MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                    if (it.rango != null) {
                        Text(
                            stringResource(R.string.nuevo_rango, it.rango),
                            style = MaterialTheme.typography.titleMedium,
                            color = colorMoneda,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            Button(onClick = alCerrar, Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.continuar)) }
        }
    }
}

private fun DrawScope.rayos(color: Color, giro: Float, fuerza: Float) {
    val brocha = Brush.radialGradient(listOf(color.copy(alpha = 0.35f * fuerza), Color.Transparent))
    val paso = 360f / RAYOS
    repeat(RAYOS) { drawArc(brocha, it * paso + giro, paso / 2, useCenter = true) }
}

/** Salen del centro hacia todos lados y se apagan al llegar. */
private fun DrawScope.chispas(color: Color, avance: Float) {
    if (avance == 0f || avance == 1f) return
    repeat(CHISPAS) {
        val angulo = 2 * PI * it / CHISPAS
        val alcance = size.minDimension / 2 * (0.65f + 0.35f * (it * 7 % 10) / 10f)
        val punto = center + Offset(cos(angulo).toFloat(), sin(angulo).toFloat()) * (alcance * avance)
        val tono = if (it % 2 == 0) color else colorMoneda
        val lado = (3 + it % 3).dp.toPx()
        drawRect(tono.copy(alpha = 1 - avance), punto - Offset(lado / 2, lado / 2), Size(lado, lado))
    }
}

/** Con el volumen de los sonidos del sistema: en silencio no suena, y no interrumpe la música. */
private fun sonarSubida(contexto: Context): SoundPool {
    val atributos = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    return SoundPool.Builder().setAudioAttributes(atributos).build().apply {
        setOnLoadCompleteListener { sonidos, id, estado -> if (estado == 0) sonidos.play(id, 1f, 1f, 1, 0, 1f) }
        load(contexto, R.raw.subir_nivel, 1)
    }
}
