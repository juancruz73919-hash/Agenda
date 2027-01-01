package com.agenda.personal.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agenda.personal.Bloque
import com.agenda.personal.BloquePlan
import com.agenda.personal.BloqueReal
import com.agenda.personal.BorradorRegistro
import com.agenda.personal.Clave
import com.agenda.personal.ControlAvisos
import com.agenda.personal.ControlTemporizador
import com.agenda.personal.Elemento
import com.agenda.personal.Entrega
import com.agenda.personal.EstadoElemento
import com.agenda.personal.Hueco
import com.agenda.personal.Jornadas
import com.agenda.personal.LineaDelDia
import com.agenda.personal.R
import com.agenda.personal.ResumenPlan
import com.agenda.personal.TipoElemento
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.corregir
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenRegistros
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Comida
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.Sueno
import com.agenda.personal.datos.TiempoReal
import com.agenda.personal.datos.Tramo
import com.agenda.personal.duracionCorta
import com.agenda.personal.enEspanol
import com.agenda.personal.fechaCorta
import com.agenda.personal.guardar
import com.agenda.personal.inicial
import com.agenda.personal.inicioDeSemana
import com.agenda.personal.lapso
import com.agenda.personal.paso
import com.agenda.personal.propuesta
import com.agenda.personal.repartir
import com.agenda.personal.resumen
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private enum class SeccionDia(val nombre: Int) { LINEA(R.string.linea), COMPARAR(R.string.comparar) }

/** Lo planeado y lo que pasó de verdad en cada día. */
@Composable
fun PantallaDia(
    eventos: AlmacenEventos,
    almacen: AlmacenActividades,
    registros: AlmacenRegistros,
    entregas: (LocalDate) -> List<Entrega>,
    actividades: List<Actividad>,
    control: ControlTemporizador,
    avisos: ControlAvisos,
    anticipacionInicial: Int,
    pedirPermiso: () -> Unit,
    alIniciar: (Actividad, cuentaRegresiva: Boolean) -> Unit,
    alAbrirActividad: (Long) -> Unit,
    alAbrirProyecto: (Long) -> Unit,
    bienestar: AlmacenBienestar?,
    alAbrirBienestar: (LugarBienestar) -> Unit,
    campana: @Composable () -> Unit,
) {
    val ahora = horaActual()
    val hoy = ahora.toLocalDate()
    // Null es hoy, para pasar solo al día nuevo a medianoche.
    var diaElegido by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val dia = diaElegido ?: hoy
    var seccion by rememberSaveable { mutableStateOf(SeccionDia.LINEA) }
    var detalle by rememberSaveable { mutableStateOf<Pair<LocalDate, Clave>?>(null) }
    var borrador by rememberSaveable { mutableStateOf<BorradorRegistro?>(null) }
    var evento by rememberSaveable { mutableStateOf<Evento?>(null) }
    val desplazamiento = rememberScrollState(
        with(LocalDensity.current) { (ALTO_HORA * (ahora.hour - 2).coerceAtLeast(0)).roundToPx() },
    )

    val domingo = dia.inicioDeSemana()
    // También la víspera: lo que pasó de la medianoche se ve el domingo.
    val deEventos = remember(domingo, eventos.version) { eventos.entre(domingo.minusDays(1), domingo.plusDays(6)) }
    val sueltos = remember(domingo, registros.version, eventos.version) {
        registros.entre(domingo.minusDays(1), domingo.plusDays(6))
    }
    val deActividades = remember(almacen.version) { almacen.registros() }
    val activo = control.activo
    // Se busca por el despertar, que puede ser el domingo siguiente.
    val suenos = remember(domingo, bienestar?.version) {
        bienestar?.suenos(domingo.minusDays(1), domingo.plusDays(7)).orEmpty()
    }
    val comidas = remember(dia, bienestar?.version) { bienestar?.comidas(dia, dia).orEmpty() }
    val jornadas = remember(deEventos, sueltos, deActividades, actividades, activo, ahora, suenos) {
        Jornadas(deEventos, actividades, deActividades, sueltos, activo?.finalizar(control.ahora()), ahora, suenos)
    }

    fun mostrar(nuevo: LocalDate) {
        diaElegido = nuevo.takeIf { it != hoy }
    }

    AlLlegar(TipoHallazgo.REGISTRO) { pedido ->
        val fecha = pedido.dia ?: return@AlLlegar
        evento = null
        borrador = null
        mostrar(fecha)
        detalle = registros.entre(fecha, fecha).find { it.id == pedido.id }?.let { registro ->
            fecha to (registro.eventoId?.let { Clave(TipoElemento.EVENTO, it) } ?: Clave(TipoElemento.LIBRE, registro.id))
        }
    }

    evento?.let {
        EditorEvento(it, eventos, avisos, anticipacionInicial, pedirPermiso, alCambiar = { nuevo -> evento = nuevo })
        return
    }

    borrador?.let { actual ->
        val original = remember(actual.clave, actual.tiempoId, jornadas) {
            jornadas.elementos((detalle?.first ?: actual.dia))
                .find { it.clave == actual.clave }?.tiempos?.find { it.id == actual.tiempoId && it.id != 0L }
        }
        FormularioRegistro(
            borrador = actual,
            original = original,
            actividades = actividades,
            hoy = hoy,
            alCambiar = { borrador = it },
            alGuardar = { lapso, zona ->
                actual.guardar(lapso, zona, almacen, registros)
                if (actual.dia != detalle?.first) detalle = null
                mostrar(actual.dia)
                borrador = null
            },
            alCerrar = { borrador = null },
        )
        return
    }

    val elemento = detalle?.let { (fecha, clave) -> jornadas.elementos(fecha).find { it.clave == clave } }
    if (elemento != null) {
        DetalleElemento(
            elemento = elemento,
            alCorregir = { borrador = elemento.corregir(it) },
            alBorrar = {
                if (elemento.clave.tipo == TipoElemento.ACTIVIDAD) almacen.borrarSesion(it.id) else registros.borrar(it.id)
            },
            alCerrar = { detalle = null },
        ) {
            when (elemento.clave.tipo) {
                TipoElemento.EVENTO -> AccionesDeEvento(
                    evento = deEventos.first { it.id == elemento.clave.id },
                    elemento = elemento,
                    ahora = ahora,
                    alHacerAEsaHora = {
                        val zona = ZoneId.systemDefault()
                        val nuevo = elemento.nuevo(it)
                        nuevo.lapso(zona, null)?.let { lapso -> nuevo.guardar(lapso, zona, almacen, registros) }
                    },
                    alRegistrar = { borrador = elemento.nuevo(it) },
                    alOmitir = { eventos.marcarOmitido(elemento.clave.id, it) },
                    alAbrir = { evento = it },
                )
                TipoElemento.ACTIVIDAD -> {
                    val actividad = actividades.first { it.id == elemento.clave.id }
                    AccionesDeActividad(
                        elemento = elemento,
                        marca = deActividades[actividad.id]?.find { it.dia == elemento.dia }?.marca,
                        hoy = hoy,
                        alIniciar = { alIniciar(actividad, actividad.duracionMinutos != null) },
                        alRegistrar = {
                            borrador = elemento.nuevo(horasPropuestas(elemento.dia, ahora, actividad.duracionMinutos ?: 60))
                        },
                        alMarcar = { almacen.marcar(actividad.id, elemento.dia, it) },
                        alAbrir = { alAbrirActividad(actividad.id) },
                    )
                }
                // Lo suelto se corrige y se borra desde su registro; el sueño, en Bienestar.
                TipoElemento.LIBRE, TipoElemento.SUENO -> Unit
            }
        }
        return
    }

    val linea = remember(jornadas, dia) { jornadas.linea(dia) }
    val semana = remember(jornadas, domingo) {
        List(7) { domingo.plusDays(it.toLong()) }.associateWith { jornadas.elementos(it) }
    }
    val mover by rememberUpdatedState { sentido: Int -> mostrar(dia.plusDays(sentido.toLong())) }
    val abrir = { it: Elemento ->
        val sueno = it.tiempos.firstOrNull() as? Sueno
        if (sueno == null) {
            detalle = it.dia to it.clave
        } else {
            alAbrirBienestar(LugarBienestar(SeccionBienestar.SUENO, sueno.despertar))
        }
    }

    Scaffold(
        topBar = {
            Column(Modifier.statusBarsPadding()) {
                BarraDia(dia, alIrAHoy = { mostrar(hoy) }, alElegir = ::mostrar, campana)
                Semana(semana, dia, hoy, alElegir = ::mostrar)
                Secciones(seccion) { seccion = it }
            }
        },
        floatingActionButton = {
            if (dia <= hoy) {
                FloatingActionButton(
                    onClick = {
                        val (inicio, fin) = horasPropuestas(dia, ahora, 60)
                        borrador = BorradorRegistro(dia = dia, inicio = inicio, fin = fin)
                    },
                ) { Icon(painterResource(R.drawable.ic_mas), stringResource(R.string.agregar_hecho)) }
            } else {
                FloatingActionButton(onClick = { evento = Evento(fecha = dia, inicio = 480, fin = 540) }) {
                    Icon(painterResource(R.drawable.ic_mas), stringResource(R.string.nuevo_evento))
                }
            }
        },
    ) { margenes ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .alDeslizar { mover(it) },
        ) {
            when (seccion) {
                SeccionDia.LINEA -> LineaDeTiempo(
                    linea = linea,
                    entregas = entregas(dia),
                    comidas = comidas,
                    hoy = hoy,
                    minutoActual = (ahora.hour * 60 + ahora.minute).takeIf { dia == hoy },
                    desplazamiento = desplazamiento,
                    alAbrir = abrir,
                    alAbrirProyecto = alAbrirProyecto,
                    alAbrirComidas = { alAbrirBienestar(LugarBienestar(SeccionBienestar.COMIDAS, dia)) },
                    alTocarHueco = { hueco, minuto ->
                        val (inicio, fin) = hueco.propuesta(minuto)
                        if (hueco.pasado) {
                            borrador = BorradorRegistro(dia = dia, inicio = inicio, fin = fin)
                        } else {
                            evento = Evento(fecha = dia, inicio = inicio, fin = fin)
                        }
                    },
                )
                SeccionDia.COMPARAR -> Comparacion(linea.elementos, semana.values.flatten(), abrir)
            }
        }
    }
}

/** Las horas que se proponen al anotar algo: hoy, lo último que pasó; otro día, desde las 9am. */
private fun horasPropuestas(dia: LocalDate, ahora: LocalDateTime, minutos: Int): Pair<Int, Int> {
    val fin = if (dia == ahora.toLocalDate()) ahora.hour * 60 + ahora.minute else (540 + minutos).coerceAtMost(1439)
    return (fin - minutos).coerceAtLeast(0) to fin
}

private fun Elemento.nuevo(horas: Pair<Int, Int>) = BorradorRegistro(
    clave = clave,
    nombre = nombre,
    categoria = categoria,
    color = color,
    dia = dia,
    inicio = horas.first,
    fin = horas.second,
)

@Composable
private fun AccionesDeEvento(
    evento: Evento,
    elemento: Elemento,
    ahora: LocalDateTime,
    alHacerAEsaHora: (Pair<Int, Int>) -> Unit,
    alRegistrar: (Pair<Int, Int>) -> Unit,
    alOmitir: (Boolean) -> Unit,
    alAbrir: (Evento) -> Unit,
) {
    val medianoche = evento.fecha.atStartOfDay()
    val empezo = ahora >= if (evento.todoElDia) medianoche else medianoche.plusMinutes(evento.inicio.toLong())
    if (elemento.tiempos.isEmpty() && empezo) {
        val termino = ahora >= medianoche.plusMinutes(evento.fin.toLong())
        if (termino && !evento.todoElDia) {
            Button(onClick = { alHacerAEsaHora(evento.inicio to evento.fin) }) {
                Text(stringResource(R.string.se_hizo_a_esa_hora))
            }
        }
        OutlinedButton(
            onClick = {
                alRegistrar(
                    when {
                        evento.todoElDia -> horasPropuestas(evento.fecha, ahora, 60)
                        termino -> evento.inicio to evento.fin
                        else -> evento.inicio to ahora.hour * 60 + ahora.minute
                    },
                )
            },
        ) { Text(stringResource(R.string.registrar_horas)) }
        OutlinedButton(onClick = { alOmitir(!evento.omitido) }) {
            Text(stringResource(if (evento.omitido) R.string.volver_a_pendiente else R.string.no_lo_hice))
        }
    }
    OutlinedButton(onClick = { alAbrir(evento) }) { Text(stringResource(R.string.abrir_evento)) }
}

@Composable
private fun AccionesDeActividad(
    elemento: Elemento,
    marca: Marca?,
    hoy: LocalDate,
    alIniciar: () -> Unit,
    alRegistrar: () -> Unit,
    alMarcar: (Marca?) -> Unit,
    alAbrir: () -> Unit,
) {
    if (elemento.dia == hoy && elemento.estado != EstadoElemento.EN_CURSO) {
        Button(onClick = alIniciar) { Text(stringResource(R.string.iniciar)) }
    }
    if (elemento.dia <= hoy) {
        OutlinedButton(onClick = alRegistrar) { Text(stringResource(R.string.registrar_horas)) }
        if (marca == Marca.HECHO) {
            OutlinedButton(onClick = { alMarcar(null) }) { Text(stringResource(R.string.quitar_marca)) }
        } else if (elemento.estado != EstadoElemento.HECHO) {
            OutlinedButton(onClick = { alMarcar(Marca.HECHO) }) { Text(stringResource(R.string.marcar_como_hecha)) }
        }
    }
    OutlinedButton(onClick = alAbrir) { Text(stringResource(R.string.abrir_actividad)) }
}

@Composable
private fun BarraDia(
    dia: LocalDate,
    alIrAHoy: () -> Unit,
    alElegir: (LocalDate) -> Unit,
    campana: @Composable () -> Unit,
) {
    var eligiendo by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = alIrAHoy, contentPadding = PaddingValues(horizontal = 14.dp)) {
            Text(stringResource(R.string.hoy), color = MaterialTheme.colorScheme.onSurface)
        }
        Row(
            Modifier
                .padding(start = 4.dp)
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) { eligiendo = true }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(dia.fechaCorta(), style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Icon(painterResource(R.drawable.ic_desplegar), contentDescription = null)
        }
        campana()
    }
    if (eligiendo) ElegirFecha(dia, { eligiendo = false }, alElegir = alElegir)
}

/** Los siete días de la semana, cada uno con una raya tan larga como el tiempo registrado. */
@Composable
private fun Semana(
    dias: Map<LocalDate, List<Elemento>>,
    elegido: LocalDate,
    hoy: LocalDate,
    alElegir: (LocalDate) -> Unit,
) {
    val segundos = dias.mapValues { (_, elementos) -> elementos.sumOf { it.realSegundos } }
    val maximo = segundos.values.max().coerceAtLeast(1)
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { alElegir(elegido.minusDays(7)) }, Modifier.size(36.dp)) {
            Icon(painterResource(R.drawable.ic_anterior), stringResource(R.string.semana_anterior))
        }
        dias.keys.forEach { dia ->
            val total = segundos.getValue(dia)
            val descripcion = stringResource(R.string.dia_y_registrado, dia.enEspanol(), duracionCorta(total))
            val colores = MaterialTheme.colorScheme
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .selectable(dia == elegido, role = Role.Tab) { alElegir(dia) }
                    .clearAndSetSemantics {
                        contentDescription = descripcion
                        role = Role.Tab
                        selected = dia == elegido
                        onClick { alElegir(dia); true }
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    dia.dayOfWeek.inicial(),
                    fontSize = 10.sp,
                    color = if (dia == hoy) colores.primary else colores.onSurfaceVariant,
                )
                Box(
                    Modifier
                        .size(30.dp)
                        .background(if (dia == elegido) colores.primary else Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${dia.dayOfMonth}",
                        color = when (dia) {
                            elegido -> colores.onPrimary
                            hoy -> colores.primary
                            else -> colores.onSurface
                        },
                    )
                }
                Box(
                    Modifier
                        .padding(top = 3.dp)
                        .size(28.dp, 3.dp)
                        .background(colores.surfaceContainerHighest, CircleShape),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(total.toFloat() / maximo)
                            .background(colores.primary, CircleShape),
                    )
                }
            }
        }
        IconButton(onClick = { alElegir(elegido.plusDays(7)) }, Modifier.size(36.dp)) {
            Icon(painterResource(R.drawable.ic_siguiente), stringResource(R.string.semana_siguiente))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Secciones(elegida: SeccionDia, alElegir: (SeccionDia) -> Unit) {
    SecondaryTabRow(selectedTabIndex = elegida.ordinal) {
        SeccionDia.entries.forEach {
            Tab(it == elegida, { alElegir(it) }, text = { Text(stringResource(it.nombre)) })
        }
    }
}

/** Las 24 horas en dos columnas: a la izquierda lo planeado y a la derecha lo que se hizo. */
@Composable
private fun LineaDeTiempo(
    linea: LineaDelDia,
    entregas: List<Entrega>,
    comidas: List<Comida>,
    hoy: LocalDate,
    minutoActual: Int?,
    desplazamiento: ScrollState,
    alAbrir: (Elemento) -> Unit,
    alAbrirProyecto: (Long) -> Unit,
    alAbrirComidas: () -> Unit,
    alTocarHueco: (Hueco, Int) -> Unit,
) {
    val sinHora = linea.elementos.filter { it.programado == null && it.tiempos.isEmpty() }
    Column(Modifier.fillMaxSize()) {
        if (sinHora.isNotEmpty()) {
            Fichas(R.string.sin_hora_fija) {
                sinHora.forEach {
                    val hecho = it.estado == EstadoElemento.HECHO
                    Ficha(it.nombre, stringResource(it.estado.nombre), it.color, hecho) { alAbrir(it) }
                }
            }
        }
        if (entregas.isNotEmpty()) {
            Fichas(R.string.fechas_limite) {
                entregas.forEach {
                    val estado = when {
                        it.hecha -> stringResource(R.string.hecho)
                        it.limite.paso(hoy) -> stringResource(R.string.vencio_el, it.limite.fechaCorta())
                        else -> stringResource(R.string.estado_pendiente)
                    }
                    Ficha(it.nombre, estado, it.color, it.hecha) { alAbrirProyecto(it.proyectoId) }
                }
            }
        }
        Row(Modifier.padding(start = ANCHO_HORAS, top = 6.dp, bottom = 4.dp)) {
            listOf(R.string.planeado, R.string.realizado).forEach {
                Text(
                    stringResource(it),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier
                .weight(1f)
                .verticalScroll(desplazamiento)
                // Deja ver el final del día por encima del botón de agregar.
                .padding(bottom = 80.dp),
        ) {
            Horas()
            val raya = MaterialTheme.colorScheme.outlineVariant
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .height(ALTO_HORA * 24)
                    .drawBehind {
                        for (hora in 1..24) {
                            val y = ALTO_HORA.toPx() * hora
                            drawLine(raya, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        }
                        for (x in listOf(0f, size.width / 2)) {
                            drawLine(raya, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                        }
                    },
            ) {
                val columna = maxWidth / 2
                linea.huecos.forEach { BloqueHueco(it) { minuto -> alTocarHueco(it, minuto) } }
                Box(Modifier.size(columna, ALTO_HORA * 24)) {
                    Bloques(remember(linea) { repartir(linea.plan) }) { modifier, bloque ->
                        BloquePlaneado(bloque, modifier.clickable { alAbrir(bloque.tramo.elemento) })
                    }
                }
                Box(Modifier.offset(x = columna).size(columna, ALTO_HORA * 24)) {
                    Bloques(remember(linea) { repartir(linea.real) }) { modifier, bloque ->
                        BloqueRealizado(bloque, modifier.clickable { alAbrir(bloque.tramo.elemento) })
                    }
                }
                comidas.forEach { MarcaDeComida(it, Modifier.offset(x = columna).width(columna), alAbrirComidas) }
                if (minutoActual != null) LineaAhora(minutoActual)
            }
        }
    }
}

/** Lo que no ocupa un lugar en las horas, como una actividad flexible o una fecha límite. */
@Composable
private fun Fichas(titulo: Int, fichas: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(titulo),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        fichas()
    }
}

/** Rellena si ya se hizo; si no, solo el contorno. */
@Composable
private fun Ficha(nombre: String, estado: String, color: ColorEvento, hecho: Boolean, alTocar: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (hecho) color.fondo else Color.Transparent)
            .border(1.dp, if (hecho) color.fondo else color.borde, RoundedCornerShape(8.dp))
            .clickable(onClick = alTocar)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(nombre, style = MaterialTheme.typography.labelLarge, color = Color.White)
        Text(estado, fontSize = 11.sp, lineHeight = 13.sp, color = Color.White)
    }
}

@Composable
private fun <T : Tramo> Bloques(bloques: List<Bloque<T>>, contenido: @Composable (Modifier, Bloque<T>) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        bloques.forEach {
            val ancho = (maxWidth - 3.dp) / it.columnas
            contenido(
                Modifier
                    .offset(x = 2.dp + ancho * it.columna, y = altoDe(it.desde))
                    .size(ancho, altoDe(it.hasta - it.desde))
                    .padding(end = 1.dp, bottom = 1.dp)
                    .clip(formaBloque),
                it,
            )
        }
    }
}

/** Solo el contorno: todavía es una intención. */
@Composable
private fun BloquePlaneado(bloque: Bloque<BloquePlan>, modifier: Modifier) {
    val elemento = bloque.tramo.elemento
    TextoBloque(
        elemento = elemento,
        detalle = "${elemento.programado?.enHoras()} · ${stringResource(elemento.estado.nombre)}",
        minutos = bloque.hasta - bloque.desde,
        tachado = elemento.estado == EstadoElemento.OMITIDO,
        modifier = modifier
            .background(elemento.color.fondo.copy(alpha = 0.22f))
            .border(1.dp, elemento.color.borde, formaBloque),
    )
}

/** Relleno: eso pasó. */
@Composable
private fun BloqueRealizado(bloque: Bloque<BloqueReal>, modifier: Modifier) {
    val elemento = bloque.tramo.elemento
    val tiempo = bloque.tramo.tiempo
    val final = if (tiempo.id == 0L) stringResource(R.string.estado_en_curso) else duracionCorta(tiempo.actualDurationSeconds)
    TextoBloque(
        elemento = elemento,
        detalle = "${tiempo.enHoras()} · $final",
        minutos = bloque.hasta - bloque.desde,
        tachado = false,
        modifier = modifier.background(elemento.color.fondo),
    )
}

@Composable
private fun TextoBloque(elemento: Elemento, detalle: String, minutos: Int, tachado: Boolean, modifier: Modifier) {
    Column(modifier.padding(horizontal = 5.dp, vertical = if (minutos < 45) 2.dp else 4.dp)) {
        Text(
            elemento.nombre,
            Modifier.weight(1f, fill = false),
            style = estiloBloque,
            fontWeight = FontWeight.Bold,
            maxLines = if (minutos < 45) 1 else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis,
            textDecoration = if (tachado) TextDecoration.LineThrough else null,
        )
        if (minutos >= 45) {
            Text(
                detalle,
                style = estiloBloque,
                fontSize = 10.sp,
                maxLines = if (minutos >= 60) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (minutos >= 90 && elemento.categoria != null) {
            Text(stringResource(elemento.categoria.nombre), style = estiloBloque, fontSize = 10.sp, maxLines = 1)
        }
    }
}

/** De una comida solo se sabe la hora: es una marca y no un bloque, para no inventar cuánto duró. */
@Composable
private fun MarcaDeComida(comida: Comida, modifier: Modifier, alTocar: () -> Unit) {
    Box(
        modifier
            // Una de casi medianoche no se sale del día.
            .offset(y = altoDe(comida.minuto).coerceAtMost(ALTO_HORA * 24 - 20.dp))
            .height(20.dp)
            .padding(horizontal = 3.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Text(
            comida.nombre,
            Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(1.dp, MaterialTheme.colorScheme.background, CircleShape)
                .clickable(onClick = alTocar)
                .padding(horizontal = 8.dp, vertical = 2.dp),
            fontSize = 10.sp,
            lineHeight = 14.sp,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Un rato vacío. Al tocarlo se anota lo que se hizo o, si no ha llegado, se planea un evento. */
@Composable
private fun BloqueHueco(hueco: Hueco, alTocar: (Int) -> Unit) {
    val minutos = hueco.fin - hueco.inicio
    val texto = stringResource(if (hueco.pasado) R.string.sin_registros else R.string.libre, duracionCorta(minutos * 60L))
    val tocar by rememberUpdatedState(alTocar)
    Box(
        Modifier
            .offset(y = altoDe(hueco.inicio))
            .fillMaxWidth()
            .height(altoDe(minutos))
            .pointerInput(hueco.inicio) {
                detectTapGestures { tocar(hueco.inicio + (it.y / ALTO_HORA.toPx() * 60).toInt()) }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick { tocar(hueco.inicio); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (minutos >= 25) {
            Text(
                texto,
                Modifier
                    .background(MaterialTheme.colorScheme.background, CircleShape)
                    .padding(horizontal = 8.dp),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Planificación contra ejecución: los totales y cada elemento con sus dos horarios. */
@Composable
private fun Comparacion(delDia: List<Elemento>, deLaSemana: List<Elemento>, alAbrir: (Elemento) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Totales(R.string.del_dia, delDia.resumen())
        Totales(R.string.de_la_semana, deLaSemana.resumen())
        Text(
            stringResource(R.string.ayuda_comparar),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (delDia.isEmpty()) {
            Text(stringResource(R.string.dia_vacio), Modifier.padding(vertical = 16.dp))
        }
        delDia.forEach { Comparado(it) { alAbrir(it) } }
    }
}

@Composable
private fun Totales(titulo: Int, resumen: ResumenPlan) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(titulo), style = MaterialTheme.typography.titleSmall)
            Linea(R.string.planeado, duracionCorta(resumen.planeadoSegundos))
            Linea(R.string.realizado, duracionCorta(resumen.realSegundos))
            Linea(R.string.no_planeado, duracionCorta(resumen.fueraDelPlanSegundos))
            Linea(R.string.cumplidos, stringResource(R.string.cumplidos_de, resumen.cumplidos, resumen.planeados))
        }
    }
}

@Composable
private fun Comparado(elemento: Elemento, alAbrir: () -> Unit) {
    val sinDato = stringResource(R.string.sin_dato)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = alAbrir),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(elemento.color.borde, CircleShape))
                Text(
                    elemento.nombre,
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val categoria = elemento.categoria?.let { stringResource(it.nombre) }
                Text(
                    listOfNotNull(categoria, stringResource(elemento.estado.nombre)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            val estimado = elemento.estimadoSegundos?.let(::duracionCorta)
            val horario = elemento.programado?.enHoras()
                ?: stringResource(if (elemento.planeado) R.string.sin_hora_fija else R.string.fuera_del_plan)
            Linea(R.string.planeado, listOfNotNull(horario, estimado).joinToString(" · "))
            Linea(R.string.realizado, elemento.tiempos.enTexto() ?: sinDato)
            elemento.diferencia()?.let { Linea(R.string.diferencia, it) }
        }
    }
}

/** Por ejemplo "9 – 10am · 50 min" o, con varias sesiones, "9 – 10am, 4 – 5pm · 1 h 50 min". */
private fun List<TiempoReal>.enTexto(): String? =
    if (isEmpty()) null else "${joinToString { it.enHoras() }} · ${duracionCorta(sumOf { it.actualDurationSeconds })}"
