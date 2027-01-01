package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.ControlDescanso
import com.agenda.personal.ControlTemporizador
import com.agenda.personal.DESCANSO_OLVIDADO
import com.agenda.personal.Descanso
import com.agenda.personal.Enfoque
import com.agenda.personal.R
import com.agenda.personal.Temporizador
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.formatoReloj
import java.time.Duration
import kotlinx.coroutines.delay

/** El mini reproductor: qué está en marcha, cuánto va y los botones para pausar y terminar. */
@Composable
fun BarraTemporizador(
    actividad: Actividad,
    temporizador: Temporizador,
    control: ControlTemporizador,
    alTerminar: () -> Unit,
) {
    var ahora by remember(temporizador) { mutableStateOf(control.ahora()) }
    // Solo refresca la pantalla: el tiempo se calcula con las horas guardadas.
    LaunchedEffect(temporizador) {
        while (temporizador.corriendo) {
            ahora = control.ahora()
            if (temporizador.vencido(ahora)) control.recuperar()
            delay(1000 - temporizador.transcurrido(ahora).toMillis() % 1000)
        }
    }
    val objetivo = temporizador.objetivo
    val visible = temporizador.visible(ahora)
    val bloque = control.enfoque
    Barra(
        nombre = actividad.nombre,
        color = actividad.color,
        detalle = when {
            bloque != null -> stringResource(
                if (temporizador.corriendo) R.string.bloque_de else R.string.bloque_en_pausa,
                bloque.posicion,
                bloque.ritmo.bloques,
            )
            temporizador.corriendo -> null
            else -> stringResource(R.string.en_pausa)
        },
        segundos = if (objetivo != null) visible.segundosQueFaltan() else visible.seconds,
        avance = objetivo?.let { 1f - visible.toMillis().toFloat() / it.toMillis() },
    ) {
        if (temporizador.corriendo) {
            Boton(R.drawable.ic_pausar, R.string.pausar, control::pausar)
        } else {
            Boton(R.drawable.ic_iniciar, R.string.reanudar, control::reanudar)
        }
        Boton(R.drawable.ic_terminar, R.string.terminar, alTerminar)
    }
}

/** El descanso del modo enfoque. Al terminar se queda esperando a que la persona empiece el bloque. */
@Composable
fun BarraDescanso(actividad: Actividad, enfoque: Enfoque, control: ControlTemporizador) {
    var ahora by remember(enfoque) { mutableStateOf(control.ahora()) }
    LaunchedEffect(enfoque) {
        while (!enfoque.avisado) {
            ahora = control.ahora()
            val resto = enfoque.restante(ahora).toMillis()
            if (resto == 0L) control.recuperar()
            delay((resto - 1).mod(1000L) + 1)
        }
    }
    val restante = enfoque.restante(ahora)
    val siguiente = enfoque.siguienteBloque()
    Barra(
        nombre = actividad.nombre,
        color = actividad.color,
        detalle = stringResource(
            if (restante > Duration.ZERO) R.string.descanso_sigue else R.string.sigue_bloque,
            siguiente.posicion,
            siguiente.ritmo.bloques,
        ),
        segundos = restante.segundosQueFaltan(),
        avance = 1f - restante.toMillis() / (enfoque.minutosDescanso * 60_000f),
    ) {
        Boton(R.drawable.ic_iniciar, R.string.empezar_bloque, control::empezarBloque)
        Boton(R.drawable.ic_terminar, R.string.terminar_enfoque) { control.finalizar() }
    }
}

/** El descanso entre series. Al terminar se queda un rato, por si no se vio el aviso. */
@Composable
fun BarraDescansoSeries(ejercicio: String, descanso: Descanso, control: ControlDescanso) {
    var ahora by remember(descanso) { mutableStateOf(control.ahora()) }
    LaunchedEffect(descanso) {
        while (!descanso.avisado) {
            ahora = control.ahora()
            val resto = descanso.restante(ahora).toMillis()
            if (resto == 0L) control.recuperar()
            delay((resto - 1).mod(1000L) + 1)
        }
        delay(Duration.between(control.ahora(), descanso.termina + DESCANSO_OLVIDADO).toMillis())
        control.recuperar()
    }
    val restante = if (descanso.avisado) Duration.ZERO else descanso.restante(ahora)
    Barra(
        nombre = ejercicio,
        color = ColorEvento.ROJO,
        detalle = stringResource(
            if (descanso.avisado) R.string.descanso_series_terminado else R.string.descanso_entre_series,
        ),
        segundos = restante.segundosQueFaltan(),
        avance = 1f - restante.toMillis().toFloat() / descanso.total.toMillis(),
    ) {
        if (descanso.avisado) {
            Boton(R.drawable.ic_cerrar, R.string.cerrar_descanso, control::cerrar)
        } else {
            TextButton(onClick = control::alargar) { Text(stringResource(R.string.mas_segundos)) }
            Boton(R.drawable.ic_siguiente, R.string.saltar_descanso, control::cerrar)
        }
    }
}

/** Redondea hacia arriba, para llegar a 0:00 justo al terminar. */
private fun Duration.segundosQueFaltan(): Long = (toMillis() + 999) / 1000

@Composable
private fun Boton(icono: Int, nombre: Int, alTocar: () -> Unit) {
    IconButton(onClick = alTocar) { Icon(painterResource(icono), stringResource(nombre)) }
}

/** [avance] va de 0 a 1, o es null si no hay un final. */
@Composable
private fun Barra(
    nombre: String,
    color: ColorEvento,
    detalle: String?,
    segundos: Long,
    avance: Float?,
    botones: @Composable () -> Unit,
) {
    SobreColor(color.fondo) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            shape = formaTarjeta,
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column {
                Row(
                    Modifier.padding(start = 18.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            nombre,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (detalle != null) {
                            Text(
                                detalle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        formatoReloj(segundos),
                        // Cifras del mismo ancho, para que el texto no tiemble cada segundo.
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                    )
                    Row { botones() }
                }
                if (avance != null) {
                    LinearProgressIndicator(
                        progress = { avance },
                        modifier = Modifier.fillMaxWidth(),
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                        drawStopIndicator = { },
                    )
                }
            }
        }
    }
}
