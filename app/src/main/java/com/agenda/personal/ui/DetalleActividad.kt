package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.EstadoDia
import com.agenda.personal.Nivel
import com.agenda.personal.R
import com.agenda.personal.Ritmo
import com.agenda.personal.Trayectoria
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.TimerSession
import com.agenda.personal.diasDeLaSemana
import com.agenda.personal.duracionCorta
import com.agenda.personal.enEspanol
import com.agenda.personal.inicial
import com.agenda.personal.mesCorto
import com.agenda.personal.rachas
import com.agenda.personal.rangoCorto
import com.agenda.personal.trayectoria
import java.time.Instant
import java.time.LocalDate

/** Rachas, cumplimiento y un calendario donde se corrige cualquier día pasado. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetalleActividad(
    actividad: Actividad,
    registros: List<ActivityLog>,
    nivel: Nivel,
    hoy: LocalDate,
    enMarcha: Boolean,
    ritmo: Ritmo,
    alIniciar: (cuentaRegresiva: Boolean) -> Unit,
    alEnfocar: (Ritmo) -> Unit,
    alMarcar: (LocalDate, Marca?) -> Unit,
    alBorrarSesion: (Long) -> Unit,
    alEditar: () -> Unit,
    notas: @Composable () -> Unit,
    alCerrar: () -> Unit,
) {
    val rachas = remember(actividad, registros, hoy) { actividad.rachas(registros, hoy) }
    var mes by rememberSaveable { mutableStateOf(hoy.withDayOfMonth(1)) }
    var elegido by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var eligiendoRitmo by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = alCerrar)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(actividad.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
                actions = {
                    IconButton(onClick = alEditar) {
                        Icon(painterResource(R.drawable.ic_editar), stringResource(R.string.editar))
                    }
                },
            )
        },
    ) { margenes ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!enMarcha) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val minutos = actividad.duracionMinutos
                    if (minutos != null) {
                        Button(onClick = { alIniciar(true) }) {
                            Text(stringResource(R.string.iniciar_cuenta, "$minutos"))
                        }
                        OutlinedButton(onClick = { alIniciar(false) }) {
                            Text(stringResource(R.string.cronometro))
                        }
                    } else {
                        Button(onClick = { alIniciar(false) }) { Text(stringResource(R.string.iniciar)) }
                    }
                    OutlinedButton(onClick = { eligiendoRitmo = true }) {
                        Text(stringResource(R.string.enfoque))
                    }
                }
            }
            notas()
            Tarjeta { AvanceNivel(stringResource(R.string.nivel, nivel.numero), nivel, actividad.color.borde) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Cifra(R.string.racha_actual, enDias(rachas.currentStreak), Modifier.weight(1f))
                Cifra(R.string.mejor_racha, enDias(rachas.bestStreak), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Cifra(R.string.esta_semana, rachas.weeklyCompletionRate.enTexto(), Modifier.weight(1f))
                Cifra(R.string.este_mes, rachas.monthlyCompletionRate.enTexto(), Modifier.weight(1f))
            }
            Mes(
                mes = mes,
                hoy = hoy,
                estados = rachas.dias,
                colorHecho = actividad.color.fondo,
                alMover = { mes = mes.plusMonths(it) },
                alElegir = { elegido = it },
            )
            Evolucion(remember(actividad, registros, hoy) { actividad.trayectoria(registros, rachas, hoy) })
        }
    }

    if (eligiendoRitmo) {
        ElegirRitmo(
            inicial = ritmo,
            minimoMinutos = actividad.reglaDe(hoy).minimoSegundos / 60,
            alEmpezar = {
                eligiendoRitmo = false
                alEnfocar(it)
            },
            alCerrar = { eligiendoRitmo = false },
        )
    }

    elegido?.let { dia ->
        val registro = registros.find { it.dia == dia } ?: ActivityLog(dia)
        EditarDia(
            registro = registro,
            hechoPorSesion = registro.cumplidoPorSesion(actividad.reglaDe(dia)),
            alMarcar = { alMarcar(dia, it) },
            alBorrarSesion = alBorrarSesion,
            alCerrar = { elegido = null },
        )
    }
}

/** El tiempo acumulado y cómo ha cambiado. Lo marcado a mano no tiene tiempo, pero sí cumplimiento. */
@Composable
private fun Evolucion(trayectoria: Trayectoria) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Cifra(R.string.tiempo_total, enTiempo(trayectoria.segundos), Modifier.weight(1f))
        Cifra(R.string.sesiones_registradas, "${trayectoria.sesiones}", Modifier.weight(1f))
        Cifra(
            R.string.duracion_promedio,
            if (trayectoria.sesiones == 0) stringResource(R.string.sin_datos) else enTiempo(trayectoria.promedio),
            Modifier.weight(1f),
        )
    }
    if (trayectoria.semanas.any { it.second > 0 }) {
        Tarjeta {
            Titulo(R.string.tiempo_por_semana)
            ColumnasDeTiempo(
                trayectoria.semanas.map { (domingo, segundos) ->
                    val nombre = "${domingo.dayOfMonth}/${domingo.monthValue}"
                    Triple(nombre, stringResource(R.string.semana_del, domingo.corta()), segundos)
                },
            )
        }
    }
    if (trayectoria.meses.any { it.second.total > 0 }) {
        Tarjeta {
            Titulo(R.string.cumplimiento_por_mes)
            ColumnasDeCumplimiento(
                trayectoria.meses.map { (mes, tasa) ->
                    val nombre = mes.atDay(1).mesCorto()
                    Triple(nombre.substringBefore(' '), nombre, tasa)
                },
            )
        }
    }
}

@Composable
private fun enDias(cantidad: Int) = pluralStringResource(R.plurals.dias_racha, cantidad, cantidad)

@Composable
internal fun Cifra(titulo: Int, valor: String, modifier: Modifier) {
    Surface(
        modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                stringResource(titulo),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(valor, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Mes(
    mes: LocalDate,
    hoy: LocalDate,
    estados: Map<LocalDate, EstadoDia>,
    colorHecho: Color,
    alMover: (Long) -> Unit,
    alElegir: (LocalDate) -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(mes.mesCorto(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { alMover(-1) }) {
                Icon(painterResource(R.drawable.ic_anterior), stringResource(R.string.anterior))
            }
            IconButton(onClick = { alMover(1) }, enabled = mes.plusMonths(1) <= hoy) {
                Icon(painterResource(R.drawable.ic_siguiente), stringResource(R.string.siguiente))
            }
        }
        Row {
            diasDeLaSemana.forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        it.inicial(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // Los huecos antes del día 1 alinean cada fecha con su columna.
        val huecos = diasDeLaSemana.indexOf(mes.dayOfWeek)
        val fechas = List(huecos) { null } + List(mes.lengthOfMonth()) { mes.plusDays(it.toLong()) }
        fechas.chunked(7).forEach { semana ->
            Row {
                semana.forEach { dia ->
                    if (dia == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        Dia(dia, hoy, estados[dia], colorHecho, Modifier.weight(1f)) { alElegir(dia) }
                    }
                }
                if (semana.size < 7) Spacer(Modifier.weight(7f - semana.size))
            }
        }
        Row(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            listOf(EstadoDia.HECHO, EstadoDia.DESCANSO, EstadoDia.PERDONADO, EstadoDia.FALLO).forEach {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).marca(it, colorHecho))
                    Text(
                        stringResource(it.nombre()!!),
                        Modifier.padding(start = 5.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Dia(
    dia: LocalDate,
    hoy: LocalDate,
    estado: EstadoDia?,
    colorHecho: Color,
    modifier: Modifier,
    alTocar: () -> Unit,
) {
    val descripcion = dia.enEspanol()
    val nombreEstado = estado?.nombre()?.let { stringResource(it) }
    Box(
        modifier
            .height(46.dp)
            .clip(CircleShape)
            .clickable(enabled = dia <= hoy, onClick = alTocar)
            .semantics {
                contentDescription = descripcion
                if (nombreEstado != null) stateDescription = nombreEstado
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(36.dp).marca(estado, colorHecho), contentAlignment = Alignment.Center) {
            Text(
                "${dia.dayOfMonth}",
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    estado == EstadoDia.HECHO -> Color.White
                    dia == hoy -> MaterialTheme.colorScheme.primary
                    dia > hoy -> MaterialTheme.colorScheme.outline
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}

/** Cómo se dibuja cada estado: relleno, gris o solo el borde. Los demás días quedan limpios. */
@Composable
private fun Modifier.marca(estado: EstadoDia?, colorHecho: Color): Modifier = when (estado) {
    EstadoDia.HECHO -> background(colorHecho, CircleShape)
    EstadoDia.DESCANSO -> background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
    EstadoDia.PERDONADO -> border(1.5.dp, colorRacha, CircleShape)
    EstadoDia.FALLO -> border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
    else -> this
}

private fun EstadoDia.nombre(): Int? = when (this) {
    EstadoDia.HECHO -> R.string.hecho
    EstadoDia.DESCANSO -> R.string.descanso
    EstadoDia.PERDONADO -> R.string.perdonado
    EstadoDia.FALLO -> R.string.fallo
    EstadoDia.PENDIENTE, EstadoDia.LIBRE -> null
}

@Composable
private fun EditarDia(
    registro: ActivityLog,
    hechoPorSesion: Boolean,
    alMarcar: (Marca?) -> Unit,
    alBorrarSesion: (Long) -> Unit,
    alCerrar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(registro.dia.enEspanol(), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (hechoPorSesion) {
                    Text(stringResource(R.string.hecho_por_sesion), Modifier.padding(bottom = 8.dp))
                } else {
                    Opcion(stringResource(R.string.hecho), registro.marca == Marca.HECHO) { alMarcar(Marca.HECHO) }
                    Opcion(stringResource(R.string.descanso), registro.marca == Marca.DESCANSO) { alMarcar(Marca.DESCANSO) }
                    Opcion(stringResource(R.string.sin_marcar), registro.marca == null) { alMarcar(null) }
                }
                if (registro.sesiones.isNotEmpty()) {
                    Text(
                        stringResource(R.string.sesiones, duracionCorta(registro.totalSegundos)),
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    registro.sesiones.forEach { Sesion(it) { alBorrarSesion(it.id) } }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = alCerrar) { Text(stringResource(R.string.aceptar)) }
        },
    )
}

@Composable
internal fun Opcion(texto: String, elegida: Boolean, alElegir: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(elegida, role = Role.RadioButton, onClick = alElegir)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = elegida, onClick = null)
        Text(texto)
    }
}

@Composable
private fun Sesion(sesion: TimerSession, alBorrar: () -> Unit) {
    // Con la zona guardada, la sesión muestra las horas que marcaba el reloj donde se hizo.
    fun minuto(instante: Instant) =
        instante.atZone(sesion.zona).toLocalTime().let { it.hour * 60 + it.minute }
    val duracion = duracionCorta(sesion.actualDurationSeconds)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${rangoCorto(minuto(sesion.startTime), minuto(sesion.endTime))} · $duracion",
            Modifier.weight(1f),
        )
        IconButton(onClick = alBorrar) {
            Icon(
                painterResource(R.drawable.ic_borrar),
                stringResource(R.string.borrar_sesion, duracion),
            )
        }
    }
}
