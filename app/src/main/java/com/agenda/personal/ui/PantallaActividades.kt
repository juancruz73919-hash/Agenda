package com.agenda.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.agenda.personal.CompletionRate
import com.agenda.personal.ControlAvisos
import com.agenda.personal.Nivel
import com.agenda.personal.R
import com.agenda.personal.Ritmo
import com.agenda.personal.StreakStats
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.Marca
import com.agenda.personal.duracionCorta
import com.agenda.personal.rachas
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay

/** Lo que muestra una tarjeta: la actividad, lo registrado hoy y sus rachas. */
private class Resumen(
    val actividad: Actividad,
    val registroHoy: ActivityLog,
    val rachas: StreakStats,
    val nivel: Nivel,
    hoy: LocalDate,
) {
    private val regla = actividad.reglaDe(hoy)
    val tocaHoy = hoy.dayOfWeek in regla.dias
    val hecha = registroHoy.completado(regla)
    val hechaPorSesion = registroHoy.cumplidoPorSesion(regla)
}

/** Las actividades y, encima, el detalle o el formulario cuando están abiertos. */
@Composable
fun PantallaActividades(
    almacen: AlmacenActividades,
    avisos: ControlAvisos,
    actividades: List<Actividad>,
    niveles: Map<Long, Nivel>,
    enMarcha: Long?,
    abierta: Long?,
    alAbrir: (Long?) -> Unit,
    ritmo: Ritmo,
    alIniciar: (Actividad, cuentaRegresiva: Boolean) -> Unit,
    alEnfocar: (Actividad, Ritmo) -> Unit,
    alBorrar: (Long) -> Unit,
    pedirPermiso: () -> Unit,
    notas: @Composable (actividadId: Long) -> Unit,
    campana: @Composable () -> Unit,
) {
    val hoy = fechaActual()
    val registros = remember(almacen.version) { almacen.registros() }
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es una nueva.

    val detalle = actividades.find { it.id == abierta }
    val formulario = enFormulario
    if (formulario != null) {
        FormularioActividad(
            actividad = actividades.find { it.id == formulario },
            hoy = hoy,
            alGuardar = {
                avisos.cambiar { almacen.guardar(it) }
                pedirPermiso()
                enFormulario = null
            },
            alBorrar = {
                avisos.cambiar { alBorrar(formulario) }
                enFormulario = null
                alAbrir(null)
            },
            alCerrar = { enFormulario = null },
        )
    } else if (detalle != null) {
        DetalleActividad(
            actividad = detalle,
            registros = registros[detalle.id].orEmpty(),
            nivel = niveles.getValue(detalle.id),
            hoy = hoy,
            enMarcha = detalle.id == enMarcha,
            ritmo = ritmo,
            alIniciar = { alIniciar(detalle, it) },
            alEnfocar = { alEnfocar(detalle, it) },
            alMarcar = { dia, marca -> almacen.marcar(detalle.id, dia, marca) },
            alBorrarSesion = almacen::borrarSesion,
            alEditar = { enFormulario = detalle.id },
            notas = { notas(detalle.id) },
            alCerrar = { alAbrir(null) },
        )
    } else {
        val resumenes = remember(actividades, registros, niveles, hoy) {
            actividades.map { actividad ->
                val suyos = registros[actividad.id].orEmpty()
                val deHoy = suyos.find { it.dia == hoy } ?: ActivityLog(hoy)
                Resumen(actividad, deHoy, actividad.rachas(suyos, hoy), niveles.getValue(actividad.id), hoy)
            }
        }
        Lista(
            resumenes = resumenes,
            enMarcha = enMarcha,
            alIniciar = { alIniciar(it, it.duracionMinutos != null) },
            alAlternar = {
                // Lo que cuenta por una sesión no se desmarca de un toque: se revisa en el detalle.
                if (it.hechaPorSesion) {
                    alAbrir(it.actividad.id)
                } else {
                    almacen.marcar(it.actividad.id, hoy, if (it.hecha) null else Marca.HECHO)
                }
            },
            alAbrir = alAbrir,
            alCrear = { enFormulario = 0 },
            campana = campana,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Lista(
    resumenes: List<Resumen>,
    enMarcha: Long?,
    alIniciar: (Actividad) -> Unit,
    alAlternar: (Resumen) -> Unit,
    alAbrir: (Long) -> Unit,
    alCrear: () -> Unit,
    campana: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.actividades)) },
                actions = { campana() },
            )
        },
        floatingActionButton = {
            BotonMas(R.string.nueva_actividad, alCrear)
        },
    ) { margenes ->
        if (resumenes.isEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(margenes)
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.sin_actividades),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }
        val (paraHoy, otras) = resumenes.partition { it.tocaHoy }
        LazyColumn(
            Modifier.padding(margenes),
            // Deja ver la última tarjeta por encima del botón de crear.
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val tarjeta: @Composable (Resumen) -> Unit = {
                Tarjeta(
                    resumen = it,
                    enMarcha = it.actividad.id == enMarcha,
                    alIniciar = { alIniciar(it.actividad) },
                    alAlternar = { alAlternar(it) },
                    alAbrir = { alAbrir(it.actividad.id) },
                )
            }
            if (paraHoy.isNotEmpty()) {
                item(key = "avance") { AvanceDeHoy(paraHoy.count { it.hecha }, paraHoy.size) }
            }
            seccion(R.string.para_hoy, paraHoy, tarjeta)
            seccion(R.string.otros_dias, otras, tarjeta)
        }
    }
}

/** Cuánto se lleva cumplido de lo que toca hoy. */
@Composable
private fun AvanceDeHoy(hechas: Int, total: Int) {
    SobreColor(MaterialTheme.colorScheme.primaryContainer) {
        Tarjeta {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Aro(hechas.toFloat() / total, 72.dp) {
                    Text("${hechas * 100 / total} %", style = MaterialTheme.typography.titleSmall)
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Text(
                        stringResource(R.string.cumplidos_de, hechas, total),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Nota(stringResource(R.string.cumplidas_hoy))
                }
            }
        }
    }
}

private fun LazyListScope.seccion(
    titulo: Int,
    resumenes: List<Resumen>,
    tarjeta: @Composable (Resumen) -> Unit,
) {
    if (resumenes.isEmpty()) return
    item(key = "titulo-$titulo") {
        TituloDeLista(stringResource(titulo))
    }
    items(resumenes, key = { it.actividad.id }) { tarjeta(it) }
}

@Composable
private fun Tarjeta(
    resumen: Resumen,
    enMarcha: Boolean,
    alIniciar: () -> Unit,
    alAlternar: () -> Unit,
    alAbrir: () -> Unit,
) {
    val actividad = resumen.actividad
    Surface(
        shape = formaTarjeta,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(formaTarjeta)
            .clickable(onClick = alAbrir),
    ) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Casilla(actividad, resumen.hecha, alAlternar)
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        actividad.nombre,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.nivel, resumen.nivel.numero),
                        Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                LineaRacha(resumen.rachas)
                val estado = when {
                    resumen.registroHoy.totalSegundos > 0 ->
                        stringResource(R.string.hoy_total, duracionCorta(resumen.registroHoy.totalSegundos))
                    resumen.registroHoy.marca == Marca.DESCANSO -> stringResource(R.string.hoy_descanso)
                    else -> null
                }
                if (estado != null) {
                    Text(
                        estado,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // La que está en marcha se maneja desde la barra de abajo.
            if (!enMarcha) {
                FilledTonalIconButton(onClick = alIniciar, Modifier.padding(end = 6.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_iniciar),
                        stringResource(R.string.iniciar_actividad, actividad.nombre),
                    )
                }
            }
        }
    }
}

/** La llama con la racha y, al lado, el cumplimiento del mes, que sigue ahí si la racha se corta. */
@Composable
private fun LineaRacha(rachas: StreakStats) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val color = if (rachas.currentStreak > 0) colorRacha else MaterialTheme.colorScheme.outline
        Icon(
            painterResource(R.drawable.ic_racha),
            stringResource(R.string.racha),
            Modifier.size(16.dp),
            tint = color,
        )
        Text(
            "${rachas.currentStreak}",
            Modifier.padding(start = 3.dp, end = 12.dp),
            style = MaterialTheme.typography.labelLarge,
            color = color,
        )
        Text(
            stringResource(R.string.del_mes, rachas.monthlyCompletionRate.enTexto()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Casilla(actividad: Actividad, hecha: Boolean, alAlternar: () -> Unit) {
    val nombre = stringResource(R.string.marcar_hecha, actividad.nombre)
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = alAlternar)
            .semantics {
                contentDescription = nombre
                toggleableState = ToggleableState(hecha)
            }
            .padding(10.dp)
            .background(if (hecha) actividad.color.fondo else Color.Transparent, CircleShape)
            .border(2.dp, if (hecha) actividad.color.fondo else actividad.color.borde, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (hecha) {
            Icon(
                painterResource(R.drawable.ic_hecho),
                contentDescription = null,
                Modifier.size(18.dp),
                tint = Color.White,
            )
        }
    }
}

/** Por ejemplo "22 de 25 días · 88 %". */
@Composable
internal fun CompletionRate.enTexto(): String =
    porcentaje?.let { pluralStringResource(R.plurals.cumplimiento, total, hechos, total, it) }
        ?: stringResource(R.string.sin_datos)

/** La fecha de hoy, al día aunque la app siga abierta a medianoche o cambie la zona horaria. */
@Composable
internal fun fechaActual(): LocalDate = horaActual().toLocalDate()

/** La hora local, que avanza sola cada medio minuto. */
@Composable
internal fun horaActual(): LocalDateTime {
    var ahora by remember { mutableStateOf(LocalDateTime.now()) }
    LifecycleResumeEffect(Unit) {
        ahora = LocalDateTime.now()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            ahora = LocalDateTime.now()
        }
    }
    return ahora
}
