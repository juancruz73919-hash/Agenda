package com.agenda.personal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.agenda.personal.ControlAvisos
import com.agenda.personal.Horario
import com.agenda.personal.R
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Rutina
import com.agenda.personal.inicioDeSemana
import com.agenda.personal.mesCorto
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay

enum class Vista(val dias: Int, val nombre: Int) {
    SEMANA(7, R.string.vista_semana),
    TRES_DIAS(3, R.string.vista_tres_dias),
    DIA(1, R.string.vista_dia);

    /** Primer día que se muestra cuando la vista contiene [dia]. */
    fun primerDia(dia: LocalDate): LocalDate = if (this == SEMANA) dia.inicioDeSemana() else dia
}

@Composable
fun PantallaAgenda(
    almacen: AlmacenEventos,
    avisos: ControlAvisos,
    anticipacionInicial: Int,
    pedirPermiso: () -> Unit,
    rutinas: List<Rutina>,
    alInsertarRutina: (Rutina, LocalDate) -> Unit,
    horario: Horario,
    alAbrirClase: (Long, LocalDate) -> Unit,
    campana: @Composable () -> Unit,
    franja: @Composable () -> Unit = {},
) {
    var ahora by remember { mutableStateOf(LocalDateTime.now()) }
    val hoy = ahora.toLocalDate()
    var dia by rememberSaveable { mutableStateOf(hoy) }
    var vista by rememberSaveable { mutableStateOf(Vista.SEMANA) }
    var borrador by rememberSaveable { mutableStateOf<Evento?>(null) }

    AlLlegar(TipoHallazgo.EVENTO) { pedido ->
        almacen.conId(pedido.id)?.let {
            dia = it.fecha
            borrador = it
        }
    }

    // Mueve la línea de la hora actual y, si se estaba viendo hoy, pasa al día nuevo a medianoche.
    fun actualizarHora() {
        val nueva = LocalDateTime.now()
        if (dia == ahora.toLocalDate()) dia = nueva.toLocalDate()
        ahora = nueva
    }
    LifecycleResumeEffect(Unit) {
        actualizarHora()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            actualizarHora()
        }
    }

    val primero = vista.primerDia(dia)
    // Son pocas filas y hay un índice por fecha, así que se leen sin salir del hilo principal.
    val eventos = remember(primero, vista, almacen.version) {
        almacen.entre(primero, primero.plusDays(vista.dias - 1L))
    }

    val dias = List(vista.dias) { primero.plusDays(it.toLong()) }
    val clases = remember(primero, vista, horario) { dias.flatMap(horario::en) }

    val horaInicial = with(LocalDensity.current) { (ALTO_HORA * 5.75f).roundToPx() }
    val desplazamiento = rememberScrollState(horaInicial)

    val enEdicion = borrador
    if (enEdicion != null) {
        EditorEvento(
            evento = enEdicion,
            almacen = almacen,
            avisos = avisos,
            anticipacionInicial = anticipacionInicial,
            pedirPermiso = pedirPermiso,
            alCambiar = { borrador = it },
            alGuardar = { dia = enEdicion.fecha },
            alPrincipio = {
                if (enEdicion.id == 0L && rutinas.isNotEmpty()) {
                    ElegirRutina(rutinas) {
                        dia = enEdicion.fecha
                        borrador = null
                        alInsertarRutina(it, enEdicion.fecha)
                    }
                }
            },
        )
        return
    }

    fun nuevo(fecha: LocalDate, hora: Int) {
        val inicio = hora.coerceIn(0, 23) * 60
        borrador = Evento(fecha = fecha, inicio = inicio, fin = inicio + 60)
    }
    val mover by rememberUpdatedState { sentido: Int ->
        dia = dia.plusDays(sentido * vista.dias.toLong())
    }

    Scaffold(
        topBar = {
            Column {
                Barra(
                    dia = dia,
                    vista = vista,
                    alIrAHoy = { dia = hoy },
                    alMover = { mover(it) },
                    alElegirVista = { vista = it },
                    campana = campana,
                )
                franja()
            }
        },
        floatingActionButton = {
            BotonMas(R.string.nuevo_evento) {
                    val visibles = primero..primero.plusDays(vista.dias - 1L)
                    if (hoy in visibles) nuevo(hoy, ahora.hour + 1) else nuevo(dia, 8)
                }
        },
    ) { margenes ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .alDeslizar { mover(it) },
        ) {
            Calendario(
                dias = dias,
                eventos = eventos,
                clases = clases,
                ahora = ahora,
                desplazamiento = desplazamiento,
                alTocarHueco = { fecha, minuto -> nuevo(fecha, minuto / 60) },
                alTocarEvento = { borrador = it },
                alTocarClase = { alAbrirClase(it.clase.id, it.fecha) },
            )
        }
    }
}

/** Avisa con -1 al deslizar hacia la derecha, para ver lo anterior, y con 1 hacia la izquierda. */
internal fun Modifier.alDeslizar(mover: (Int) -> Unit): Modifier = pointerInput(Unit) {
    var arrastre = 0f
    detectHorizontalDragGestures(
        onDragStart = { arrastre = 0f },
        onDragEnd = {
            if (arrastre > 56.dp.toPx()) mover(-1)
            if (arrastre < -56.dp.toPx()) mover(1)
        },
    ) { _, cantidad -> arrastre += cantidad }
}

@Composable
private fun Barra(
    dia: LocalDate,
    vista: Vista,
    alIrAHoy: () -> Unit,
    alMover: (Int) -> Unit,
    alElegirVista: (Vista) -> Unit,
    campana: @Composable () -> Unit,
) {
    var menuAbierto by remember { mutableStateOf(false) }
    val borde = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = alIrAHoy,
            border = borde,
            contentPadding = PaddingValues(horizontal = 14.dp),
        ) { Text(stringResource(R.string.hoy), color = MaterialTheme.colorScheme.onSurface) }
        IconButton(onClick = { alMover(-1) }, modifier = Modifier.size(36.dp)) {
            Icon(painterResource(R.drawable.ic_anterior), stringResource(R.string.anterior))
        }
        IconButton(onClick = { alMover(1) }, modifier = Modifier.size(36.dp)) {
            Icon(painterResource(R.drawable.ic_siguiente), stringResource(R.string.siguiente))
        }
        Text(
            text = dia.mesCorto(),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        campana()
        Box {
            OutlinedButton(
                onClick = { menuAbierto = true },
                border = borde,
                contentPadding = PaddingValues(start = 14.dp, end = 8.dp),
            ) {
                Text(stringResource(vista.nombre), color = MaterialTheme.colorScheme.onSurface)
                Icon(
                    painterResource(R.drawable.ic_desplegar),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(expanded = menuAbierto, onDismissRequest = { menuAbierto = false }) {
                Vista.entries.forEach { opcion ->
                    DropdownMenuItem(
                        text = { Text(stringResource(opcion.nombre)) },
                        onClick = {
                            menuAbierto = false
                            alElegirVista(opcion)
                        },
                    )
                }
            }
        }
    }
}
