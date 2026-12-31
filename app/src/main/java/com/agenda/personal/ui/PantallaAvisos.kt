package com.agenda.personal.ui

import android.app.NotificationManager
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.agenda.personal.ControlAvisos
import com.agenda.personal.R
import com.agenda.personal.conAbonos
import com.agenda.personal.cuando
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.Ajustes
import com.agenda.personal.datos.AjustesAvisos
import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenAvisos
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.AlmacenCuentas
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.Aviso
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Cuenta
import com.agenda.personal.datos.Deuda
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.datos.TipoRecordatorio
import com.agenda.personal.diasDeLaSemana
import com.agenda.personal.enEspanol
import com.agenda.personal.estados
import com.agenda.personal.horaCorta
import com.agenda.personal.icono
import com.agenda.personal.inicial
import com.agenda.personal.pendiente
import com.agenda.personal.rangoCorto
import java.time.LocalDate
import java.time.LocalDateTime

private enum class Seccion(val nombre: Int) {
    HISTORIAL(R.string.historial),
    ALARMAS(R.string.alarmas),
    AJUSTES(R.string.ajustes),
}

/** La campana de las barras de arriba, con el número de notificaciones sin leer. */
@Composable
fun Campana(historial: AlmacenAvisos, alTocar: () -> Unit) {
    val sinLeer = remember(historial.version) { historial.todos().count { !it.leido } }
    val descripcion = if (sinLeer == 0) {
        stringResource(R.string.notificaciones)
    } else {
        pluralStringResource(R.plurals.sin_leer, sinLeer, sinLeer)
    }
    IconButton(
        onClick = alTocar,
        modifier = Modifier
            .size(40.dp)
            .semantics { contentDescription = descripcion },
    ) {
        BadgedBox(badge = { if (sinLeer > 0) Badge { Text("$sinLeer") } }) {
            Icon(painterResource(R.drawable.ic_campana), contentDescription = null)
        }
    }
}

/** El historial de notificaciones, todas las alarmas y sus ajustes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaAvisos(
    eventos: AlmacenEventos,
    almacen: AlmacenActividades,
    actividades: List<Actividad>,
    finanzas: AlmacenFinanzas,
    avisos: ControlAvisos,
    historial: AlmacenAvisos,
    ajustes: AjustesAvisos,
    ocultarMontos: Boolean,
    bienestar: AlmacenBienestar,
    cuentas: AlmacenCuentas,
    alAbrirRecordatorios: () -> Unit,
    pedirPermiso: () -> Unit,
    alCerrar: () -> Unit,
) {
    var seccion by rememberSaveable { mutableStateOf(Seccion.HISTORIAL) }
    val recibidos = remember(historial.version) { historial.todos() }
    var confirmarBorrado by remember { mutableStateOf(false) }
    BackHandler(onBack = alCerrar)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.notificaciones)) },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
                actions = {
                    if (seccion == Seccion.HISTORIAL && recibidos.isNotEmpty()) {
                        IconButton(onClick = { confirmarBorrado = true }) {
                            Icon(
                                painterResource(R.drawable.ic_borrar),
                                stringResource(R.string.borrar_historial),
                            )
                        }
                    }
                },
            )
        },
    ) { margenes ->
        Column(Modifier.padding(margenes)) {
            PrimaryTabRow(selectedTabIndex = seccion.ordinal) {
                Seccion.entries.forEach {
                    Tab(
                        selected = it == seccion,
                        onClick = { seccion = it },
                        text = { Text(stringResource(it.nombre)) },
                    )
                }
            }
            if (ajustes.actuales.activas) AvisoDeBloqueo()
            when (seccion) {
                Seccion.HISTORIAL -> {
                    // Verlas es leerlas, también si llega una con el historial abierto.
                    LaunchedEffect(recibidos) { historial.marcarLeidos() }
                    Historial(if (ocultarMontos) recibidos.map { it.sinMonto() } else recibidos)
                }
                Seccion.ALARMAS -> {
                    Alarmas(
                        eventos, almacen, actividades, finanzas, bienestar, cuentas, avisos, pedirPermiso,
                        alAbrirRecordatorios,
                    )
                }
                Seccion.AJUSTES -> SeccionAjustes(ajustes.actuales) { nuevos ->
                    avisos.cambiar { ajustes.guardar(nuevos) }
                }
            }
        }
    }

    if (confirmarBorrado) {
        AlertDialog(
            onDismissRequest = { confirmarBorrado = false },
            title = { Text(stringResource(R.string.confirmar_borrar_historial)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        historial.borrarTodos()
                        confirmarBorrado = false
                    },
                ) { Text(stringResource(R.string.borrar)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmarBorrado = false }) {
                    Text(stringResource(R.string.cancelar))
                }
            },
        )
    }
}

/** Si Android no deja mostrar notificaciones, lo dice y lleva a donde se permiten. */
@Composable
private fun AvisoDeBloqueo() {
    val contexto = LocalContext.current
    fun permitidas() =
        contexto.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    var bloqueadas by remember { mutableStateOf(!permitidas()) }
    LifecycleResumeEffect(Unit) {
        bloqueadas = !permitidas()
        onPauseOrDispose { }
    }
    if (!bloqueadas) return
    Surface(
        Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.notificaciones_bloqueadas),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = {
                    contexto.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, contexto.packageName),
                    )
                },
            ) { Text(stringResource(R.string.permitir)) }
        }
    }
}

@Composable
private fun Vacio(texto: Int) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(texto),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Historial(recibidos: List<Aviso>) {
    if (recibidos.isEmpty()) {
        Vacio(R.string.sin_avisos)
        return
    }
    val hoy = LocalDate.now()
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
        items(recibidos) { aviso ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(
                    painterResource(aviso.tipo.icono()),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(Modifier.weight(1f)) {
                    Text(aviso.titulo, style = MaterialTheme.typography.titleMedium)
                    Text(aviso.texto, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${diaRelativo(aviso.momento.toLocalDate(), hoy)}, ${aviso.momento.hora()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun diaRelativo(dia: LocalDate, hoy: LocalDate): String = when (dia) {
    hoy -> stringResource(R.string.hoy)
    hoy.plusDays(1) -> stringResource(R.string.manana)
    else -> dia.enEspanol()
}

private fun LocalDateTime.hora() = horaCorta(hour * 60 + minute)

/** Todas las alarmas juntas: se encienden, se cambian o se quitan sin abrir cada evento. */
@Composable
private fun Alarmas(
    eventos: AlmacenEventos,
    almacen: AlmacenActividades,
    actividades: List<Actividad>,
    finanzas: AlmacenFinanzas,
    bienestar: AlmacenBienestar,
    cuentas: AlmacenCuentas,
    avisos: ControlAvisos,
    pedirPermiso: () -> Unit,
    alAbrirRecordatorios: () -> Unit,
) {
    val hoy = LocalDate.now()
    var cambios by remember { mutableIntStateOf(0) }
    val deEventos = remember(cambios, hoy) { eventos.conAlarma(hoy) }
    val deActividades = actividades.filter { it.alarma != null }
    val dePagos = remember(finanzas.version) { finanzas.pagosFijos().filter { it.alarma != null } }
    val resueltos = remember(finanzas.version) { finanzas.cobrosResueltos() }
    // Sin fecha no hay cuándo avisar, y de lo que ya se pagó no hace falta.
    val deDeudas = remember(finanzas.version) {
        finanzas.deudas().filter { it.alarma != null && it.vence != null }
            .conAbonos(finanzas.movimientos()).filter { it.pendiente }.map { it.deuda }
    }
    val deBienestar = remember(bienestar.version) { bienestar.configurados() }
    val deCuentas = remember(cuentas.version, hoy) { cuentas.todas().estados(hoy).proximas }
    var cuenta by remember { mutableStateOf<Cuenta?>(null) }
    var evento by remember { mutableStateOf<Evento?>(null) }
    var pago by remember { mutableStateOf<PagoFijo?>(null) }
    var deuda by remember { mutableStateOf<Deuda?>(null) }
    var actividad by remember { mutableStateOf<Actividad?>(null) }

    fun guardar(cambiado: Evento) {
        avisos.cambiar { eventos.guardar(cambiado) }
        cambios++
        if (cambiado.alarma?.activa == true) pedirPermiso()
    }
    fun guardar(cambiada: Actividad) {
        avisos.cambiar { almacen.guardar(cambiada) }
        if (cambiada.alarma?.activa == true) pedirPermiso()
    }

    fun guardar(cambiado: PagoFijo) {
        avisos.cambiar { finanzas.guardarPagoFijo(cambiado) }
        if (cambiado.alarma?.activa == true) pedirPermiso()
    }

    fun guardar(cambiada: Cuenta) {
        avisos.cambiar { cuentas.guardar(cambiada) }
        if (cambiada.avisar) pedirPermiso()
    }

    fun guardar(cambiada: Deuda) {
        avisos.cambiar { finanzas.guardarDeuda(cambiada) }
        if (cambiada.alarma?.activa == true) pedirPermiso()
    }

    if (listOf(deCuentas, deEventos, deActividades, dePagos, deDeudas, deBienestar).all { it.isEmpty() }) {
        Vacio(R.string.sin_alarmas)
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (deEventos.isNotEmpty()) item { TituloDeSeccion(R.string.proximos_eventos) }
        items(deEventos, key = { "evento-${it.id}" }) {
            val alarma = it.alarma!!
            val dia = diaRelativo(it.fecha, hoy)
            FilaAlarma(
                nombre = it.titulo,
                detalle = if (it.todoElDia) dia else "$dia, ${horaCorta(it.inicio)}",
                aviso = textoAnticipacion(alarma.minutos),
                color = it.color,
                activa = alarma.activa,
                alAlternar = { activa -> guardar(it.copy(alarma = alarma.copy(activa = activa))) },
                alTocar = { evento = it },
                alQuitar = { guardar(it.copy(alarma = null)) },
            )
        }
        if (deCuentas.isNotEmpty()) item { TituloDeSeccion(R.string.cuentas) }
        items(deCuentas, key = { "cuenta-${it.cuenta.id}" }) { estado ->
            val suya = estado.cuenta
            val dias = suya.diasDeAviso.sortedDescending().map { textoDiasAntes(it) }.joinToString(", ")
            FilaAlarma(
                nombre = suya.titulo,
                detalle = estado.cuando(),
                aviso = "$dias, ${horaCorta(suya.minutoDeAviso)}",
                color = suya.color,
                activa = suya.avisar,
                alAlternar = { guardar(suya.copy(avisar = it)) },
                alTocar = { cuenta = suya },
                alQuitar = null, // Se apaga: los días se cambian en la cuenta regresiva.
            )
        }
        if (deActividades.isNotEmpty()) item { TituloDeSeccion(R.string.actividades) }
        items(deActividades, key = { "actividad-${it.id}" }) {
            val alarma = it.alarma!!
            FilaAlarma(
                nombre = it.nombre,
                detalle = diasDeLaSemana.filter { dia -> dia in it.reglaActual.dias }
                    .joinToString(" ") { dia -> dia.inicial() },
                aviso = horaCorta(alarma.minutos),
                color = it.color,
                activa = alarma.activa,
                alAlternar = { activa -> guardar(it.copy(alarma = alarma.copy(activa = activa))) },
                alTocar = { actividad = it },
                alQuitar = { guardar(it.copy(alarma = null)) },
            )
        }
        if (dePagos.isNotEmpty()) item { TituloDeSeccion(R.string.pagos_fijos) }
        items(dePagos, key = { "pago-${it.id}" }) {
            val alarma = it.alarma!!
            FilaAlarma(
                nombre = it.nombre,
                detalle = cuandoSeCobra(it.pendiente(resueltos[it.id].orEmpty()), hoy),
                aviso = "${textoDiasAntes(it.diasAntes)}, ${horaCorta(alarma.minutos)}",
                color = ColorEvento.VERDE,
                activa = alarma.activa,
                alAlternar = { activa -> guardar(it.copy(alarma = alarma.copy(activa = activa))) },
                alTocar = { pago = it },
                alQuitar = { guardar(it.copy(alarma = null)) },
            )
        }
        if (deDeudas.isNotEmpty()) item { TituloDeSeccion(R.string.deudas) }
        items(deDeudas, key = { "deuda-${it.id}" }) {
            val alarma = it.alarma!!
            val titulo = if (it.sentido == SentidoDeuda.ME_DEBEN) R.string.cobrar_a else R.string.pagar_a
            FilaAlarma(
                nombre = stringResource(titulo, it.persona),
                detalle = cuandoVence(it.vence!!, hoy),
                aviso = "${textoDiasAntes(it.diasAntes)}, ${horaCorta(alarma.minutos)}",
                color = ColorEvento.VERDE,
                activa = alarma.activa,
                alAlternar = { activa -> guardar(it.copy(alarma = alarma.copy(activa = activa))) },
                alTocar = { deuda = it },
                alQuitar = { guardar(it.copy(alarma = null)) },
            )
        }
        if (deBienestar.isNotEmpty()) item { TituloDeSeccion(R.string.bienestar) }
        items(deBienestar, key = { "bienestar-${it.tipo}" }) {
            FilaAlarma(
                nombre = stringResource(it.tipo.nombre),
                detalle = diasDeLaSemana.filter { dia -> dia in it.dias }.joinToString(" ") { dia -> dia.inicial() },
                aviso = if (it.tipo == TipoRecordatorio.AGUA) rangoCorto(it.desde, it.hasta) else horaCorta(it.desde),
                color = ColorEvento.LAVANDA,
                activa = it.activo,
                alAlternar = { activo ->
                    avisos.cambiar { bienestar.guardar(it.copy(activo = activo)) }
                    if (activo) pedirPermiso()
                },
                alTocar = alAbrirRecordatorios,
                alQuitar = null, // Se apaga: siempre están en Bienestar.
            )
        }
    }

    evento?.let {
        ElegirAnticipacion(it.alarma!!.minutos, { evento = null }) { minutos ->
            guardar(it.copy(alarma = Alarma(minutos)))
        }
    }
    cuenta?.let {
        ElegirHora(R.string.hora_aviso, it.minutoDeAviso, { cuenta = null }) { minutos ->
            guardar(it.copy(minutoDeAviso = minutos, avisar = true))
        }
    }
    actividad?.let {
        ElegirHora(R.string.hora_recordatorio, it.alarma!!.minutos, { actividad = null }) { minutos ->
            guardar(it.copy(alarma = Alarma(minutos)))
        }
    }
    deuda?.let {
        ElegirHora(R.string.hora_aviso, it.alarma!!.minutos, { deuda = null }) { minutos ->
            guardar(it.copy(alarma = Alarma(minutos)))
        }
    }
    pago?.let {
        ElegirHora(R.string.hora_aviso, it.alarma!!.minutos, { pago = null }) { minutos ->
            guardar(it.copy(alarma = Alarma(minutos)))
        }
    }
}

@Composable
private fun TituloDeSeccion(texto: Int) {
    Text(
        stringResource(texto),
        Modifier.padding(start = 4.dp, top = 8.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun FilaAlarma(
    nombre: String,
    detalle: String,
    aviso: String,
    color: ColorEvento,
    activa: Boolean,
    alAlternar: (Boolean) -> Unit,
    alTocar: () -> Unit,
    alQuitar: (() -> Unit)?,
) {
    val descripcion = stringResource(R.string.alarma_de, nombre)
    Surface(
        onClick = alTocar,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(12.dp).background(color.fondo, CircleShape))
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    nombre,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    detalle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    aviso,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (activa) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                )
            }
            Switch(
                checked = activa,
                onCheckedChange = alAlternar,
                modifier = Modifier.semantics { contentDescription = descripcion },
            )
            if (alQuitar != null) {
                IconButton(onClick = alQuitar) {
                    Icon(
                        painterResource(R.drawable.ic_borrar),
                        stringResource(R.string.quitar_alarma_de, nombre),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SeccionAjustes(ajustes: Ajustes, alCambiar: (Ajustes) -> Unit) {
    var eligiendoAnticipacion by remember { mutableStateOf(false) }
    var eligiendoHora by remember { mutableStateOf(false) }
    var eligiendoHoraSemanal by remember { mutableStateOf(false) }
    val pendientes = ajustes.pendientes
    val semanal = ajustes.semanal
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Interruptor(R.string.recibir_notificaciones, ajustes.activas) {
            alCambiar(ajustes.copy(activas = it))
        }
        Ayuda(R.string.ayuda_recibir)
        if (ajustes.activas) {
            Dato(R.string.anticipacion_inicial, textoAnticipacion(ajustes.anticipacion)) {
                eligiendoAnticipacion = true
            }
            Interruptor(R.string.avisar_pendientes, pendientes.activa) {
                alCambiar(ajustes.copy(pendientes = pendientes.copy(activa = it)))
            }
            Ayuda(R.string.ayuda_pendientes)
            if (pendientes.activa) {
                Dato(R.string.hora_resumen, horaCorta(pendientes.minutos)) { eligiendoHora = true }
            }
            Interruptor(R.string.avisar_semanal, semanal.activa) {
                alCambiar(ajustes.copy(semanal = semanal.copy(activa = it)))
            }
            Ayuda(R.string.ayuda_semanal)
            if (semanal.activa) {
                Dato(R.string.hora_semanal, horaCorta(semanal.minutos)) { eligiendoHoraSemanal = true }
            }
        }
    }
    if (eligiendoAnticipacion) {
        ElegirAnticipacion(ajustes.anticipacion, { eligiendoAnticipacion = false }) {
            alCambiar(ajustes.copy(anticipacion = it))
        }
    }
    if (eligiendoHora) {
        ElegirHora(R.string.hora_resumen, pendientes.minutos, { eligiendoHora = false }) {
            alCambiar(ajustes.copy(pendientes = pendientes.copy(minutos = it)))
        }
    }
    if (eligiendoHoraSemanal) {
        ElegirHora(R.string.hora_semanal, semanal.minutos, { eligiendoHoraSemanal = false }) {
            alCambiar(ajustes.copy(semanal = semanal.copy(minutos = it)))
        }
    }
}
