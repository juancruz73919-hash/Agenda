package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.ControlDescanso
import com.agenda.personal.HistorialGym
import com.agenda.personal.R
import com.agenda.personal.SEGUNDOS_DESCANSO
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.Vez
import com.agenda.personal.aCantidad
import com.agenda.personal.aCentavos
import com.agenda.personal.centesimas
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenEntrenamientos
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.Ejercicio
import com.agenda.personal.datos.EjercicioHecho
import com.agenda.personal.datos.Entrenamiento
import com.agenda.personal.datos.Habilidad
import com.agenda.personal.datos.Serie
import com.agenda.personal.datos.TipoEjercicio
import com.agenda.personal.duracionCorta
import com.agenda.personal.enDecimal
import com.agenda.personal.enGramos
import com.agenda.personal.enTexto
import com.agenda.personal.fechaCorta
import com.agenda.personal.formato
import com.agenda.personal.formatoReloj
import com.agenda.personal.horaCorta
import com.agenda.personal.inicioDeSemana
import com.agenda.personal.limpiarCantidad
import com.agenda.personal.marcas
import com.agenda.personal.marcasEntre
import com.agenda.personal.sinTildes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Cuántos entrenamientos distintos se ofrecen para repetir. */
private const val PARA_REPETIR = 4

/** Dos toneladas: más es un error al escribir. */
private const val GRAMOS_MAXIMOS = 2_000_000

private const val CANTIDAD_MAXIMA = 9_999

private enum class SeccionGym(val nombre: Int) {
    ENTRENOS(R.string.entrenos),
    EJERCICIOS(R.string.ejercicios),
}

/** Lo que tapa la pantalla mientras está abierto. */
private enum class EncimaGym { ENTRENAMIENTO, EJERCICIO, SERIE, ELEGIR }

/** Lo que se ve en la tarjeta de Inicio. */
@Composable
internal fun ResumenEntrenamientos(entrenamientos: List<Entrenamiento>, hoy: LocalDate) {
    val enCurso = entrenamientos.find { it.enCurso }
    val ultimo = entrenamientos.firstOrNull { !it.enCurso }
    if (enCurso != null) Nota(stringResource(R.string.entrenamiento_en_marcha, enCurso.nombre))
    if (ultimo == null) {
        if (enCurso == null) Nota(stringResource(R.string.entrenamientos_vacio))
        return
    }
    val semana = entrenamientos.count { !it.enCurso && it.dia >= hoy.inicioDeSemana() }
    if (semana > 0) Nota(pluralStringResource(R.plurals.entrenamientos_semana, semana, semana))
    if (enCurso == null) Nota(stringResource(R.string.entrenamientos_ultimo, ultimo.nombre, ultimo.dia.fechaCorta()))
}

/** Los entrenamientos y los ejercicios o, si hay uno abierto, lo que tiene. */
@Composable
internal fun PantallaEntrenamientos(
    almacen: AlmacenEntrenamientos,
    entrenamientos: List<Entrenamiento>,
    ejercicios: List<Ejercicio>,
    historial: HistorialGym,
    actividades: List<Actividad>,
    habilidades: List<Habilidad>,
    descanso: ControlDescanso,
    pedirPermiso: () -> Unit,
    alCerrar: () -> Unit,
) {
    var seccion by rememberSaveable { mutableStateOf(SeccionGym.ENTRENOS) }
    var abierto by rememberSaveable { mutableStateOf<Long?>(null) }
    var ejercicioAbierto by rememberSaveable { mutableStateOf<Long?>(null) }
    var encima by rememberSaveable { mutableStateOf<EncimaGym?>(null) }
    var editado by rememberSaveable { mutableLongStateOf(0L) } // 0 es algo nuevo.
    var serieEditada by rememberSaveable { mutableLongStateOf(0L) }
    val cerrarEncima = { encima = null }
    fun editar(que: EncimaGym, id: Long = 0) {
        editado = id
        encima = que
    }

    AlLlegar(TipoHallazgo.EJERCICIO, TipoHallazgo.ENTRENAMIENTO) { pedido ->
        cerrarEncima()
        abierto = pedido.id.takeIf { pedido.tipo == TipoHallazgo.ENTRENAMIENTO }
        ejercicioAbierto = pedido.id.takeIf { pedido.tipo == TipoHallazgo.EJERCICIO }
    }

    val entrenamiento = entrenamientos.find { it.id == abierto }
    val ejercicio = ejercicios.find { it.id == ejercicioAbierto }
    val propuesta = remember(entrenamientos, actividades, habilidades) {
        actividadPropuesta(entrenamientos, actividades, habilidades)
    }

    fun empezar(nombre: String, suyos: List<Long> = emptyList()) {
        abierto = almacen.guardar(
            Entrenamiento(
                nombre = nombre,
                actividadId = propuesta,
                dia = LocalDate.now(),
                zona = ZoneId.systemDefault(),
                inicio = Instant.now().truncatedTo(ChronoUnit.MILLIS),
                ejercicios = suyos.map { EjercicioHecho(it) },
            ),
        )
        if (descanso.automatico) pedirPermiso() // Para que avise el descanso después de cada serie.
    }

    when (encima) {
        EncimaGym.ENTRENAMIENTO -> return FormularioEntrenamiento(
            entrenamiento = entrenamientos.find { it.id == editado },
            propuesta = propuesta,
            actividades = actividades,
            habilidades = habilidades,
            alGuardar = {
                abierto = almacen.guardar(it)
                descanso.cerrarDe(it.id)
                cerrarEncima()
            },
            alBorrar = {
                almacen.borrar(it)
                descanso.cerrarDe(it.id)
                abierto = null
                cerrarEncima()
            },
            alCerrar = cerrarEncima,
        )
        EncimaGym.EJERCICIO -> return FormularioEjercicio(
            ejercicio = ejercicios.find { it.id == editado },
            unidadInicial = ejercicios.lastOrNull { it.tipo == TipoEjercicio.PESO && historial.de(it.id).isNotEmpty() }?.unidad,
            conSeries = historial.de(editado).isNotEmpty(),
            alGuardar = {
                val id = almacen.guardar(it)
                // Creado desde un entrenamiento, entra en él.
                if (editado == 0L && entrenamiento != null) almacen.agregarEjercicio(entrenamiento.id, id)
                cerrarEncima()
            },
            alBorrar = {
                almacen.borrarEjercicio(editado)
                descanso.borrarEjercicio(editado)
                ejercicioAbierto = null
                cerrarEncima()
            },
            alCerrar = { encima = if (editado == 0L && entrenamiento != null) EncimaGym.ELEGIR else null },
        )
        EncimaGym.SERIE -> {
            val hecho = entrenamiento?.ejercicios?.find { uno -> uno.series.any { it.id == serieEditada } }
            val suyo = ejercicios.find { it.id == hecho?.ejercicioId }
            if (hecho != null && suyo != null) {
                return FormularioSerie(
                    ejercicio = suyo,
                    serie = hecho.series.first { it.id == serieEditada },
                    alGuardar = {
                        almacen.cambiarSerie(it)
                        cerrarEncima()
                    },
                    alBorrar = {
                        almacen.borrarSerie(serieEditada)
                        cerrarEncima()
                    },
                    alCerrar = cerrarEncima,
                )
            }
        }
        EncimaGym.ELEGIR -> if (entrenamiento != null) {
            val suyos = entrenamiento.ejercicios.map { it.ejercicioId }
            return ElegirEjercicio(
                ejercicios = ejercicios.filter { it.id !in suyos },
                historial = historial,
                alElegir = {
                    almacen.agregarEjercicio(entrenamiento.id, it)
                    cerrarEncima()
                },
                alCrear = { editar(EncimaGym.EJERCICIO) },
                alCerrar = cerrarEncima,
            )
        }
        null -> Unit
    }

    when {
        entrenamiento != null -> DetalleEntrenamiento(
            entrenamiento = entrenamiento,
            ejercicios = ejercicios,
            historial = historial,
            actividad = actividades.find { it.id == entrenamiento.actividadId },
            almacen = almacen,
            descanso = descanso,
            pedirPermiso = pedirPermiso,
            alEditar = { editar(EncimaGym.ENTRENAMIENTO, entrenamiento.id) },
            alAgregar = { encima = EncimaGym.ELEGIR },
            alEditarSerie = {
                serieEditada = it
                encima = EncimaGym.SERIE
            },
            alCerrar = { abierto = null },
        )
        ejercicio != null -> DetalleEjercicio(
            ejercicio = ejercicio,
            historial = historial,
            alEditar = { editar(EncimaGym.EJERCICIO, ejercicio.id) },
            alCerrar = { ejercicioAbierto = null },
        )
        else -> SubPantalla(
            titulo = R.string.entrenamientos,
            alCerrar = alCerrar,
            nombreCrear = R.string.nuevo_ejercicio,
            alCrear = { editar(EncimaGym.EJERCICIO) }.takeIf { seccion == SeccionGym.EJERCICIOS },
            debajoDelTitulo = {
                Secciones(SeccionGym.entries.map { it.nombre }, seccion.ordinal) { seccion = SeccionGym.entries[it] }
            },
        ) {
            when (seccion) {
                SeccionGym.ENTRENOS -> Entrenos(
                    entrenamientos = entrenamientos,
                    historial = historial,
                    alEmpezar = ::empezar,
                    alAnotar = { editar(EncimaGym.ENTRENAMIENTO) },
                    alAbrir = { abierto = it },
                )
                SeccionGym.EJERCICIOS -> ListaEjercicios(ejercicios, historial) { ejercicioAbierto = it }
            }
        }
    }
}

/** La del último entrenamiento o, si no hay, una de ejercicio, mejor si ya sube una habilidad. */
internal fun actividadPropuesta(
    entrenamientos: List<Entrenamiento>,
    actividades: List<Actividad>,
    habilidades: List<Habilidad>,
): Long? {
    if (entrenamientos.isNotEmpty()) return entrenamientos.first().actividadId
    val conHabilidad = habilidades.flatMap { it.actividades }.toSet()
    fun Actividad.esDeGym() = nombre.sinTildes().lowercase().let { "gym" in it || "gimnasio" in it || "pesas" in it }
    return actividades.filter { it.esDeGym() || it.categoria == CategoriaTiempo.EJERCICIO }
        .sortedWith(compareByDescending<Actividad> { it.esDeGym() }.thenByDescending { it.id in conHabilidad })
        .firstOrNull()?.id
}

@Composable
private fun Entrenos(
    entrenamientos: List<Entrenamiento>,
    historial: HistorialGym,
    alEmpezar: (String, List<Long>) -> Unit,
    alAnotar: () -> Unit,
    alAbrir: (Long) -> Unit,
) {
    val enCurso = entrenamientos.find { it.enCurso }
    val terminados = entrenamientos.filter { !it.enCurso }
    if (enCurso != null) {
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.entrenamiento_en_marcha, enCurso.nombre),
                    style = MaterialTheme.typography.titleMedium,
                )
                Nota("${enCurso.empezo()} · ${enCurso.contenido()}")
                Button(onClick = { alAbrir(enCurso.id) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.continuar_entrenamiento))
                }
            }
        }
    } else {
        val nombre = stringResource(R.string.entrenamiento)
        Button(onClick = { alEmpezar(nombre, emptyList()) }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.empezar_entrenamiento))
        }
        val repetibles = terminados.filter { it.ejercicios.isNotEmpty() }.distinctBy { it.nombre }.take(PARA_REPETIR)
        if (repetibles.isNotEmpty()) {
            Nota(stringResource(R.string.repetir_entrenamiento), Modifier.padding(start = 4.dp, top = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repetibles.forEach { uno ->
                    SuggestionChip(
                        onClick = { alEmpezar(uno.nombre, uno.ejercicios.map { it.ejercicioId }) },
                        label = { Text(uno.nombre) },
                    )
                }
            }
        }
    }
    TextButton(onClick = alAnotar) { Text(stringResource(R.string.anotar_pasado)) }
    if (terminados.isEmpty() && enCurso == null) {
        Text(
            stringResource(R.string.sin_entrenamientos),
            Modifier.padding(8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    terminados.forEach { uno ->
        TarjetaTocable({ alAbrir(uno.id) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(uno.nombre, style = MaterialTheme.typography.titleMedium)
                Nota("${uno.dia.fechaCorta()} · ${duracionCorta(uno.segundos ?: 0)}")
                Nota(uno.contenido())
                Records(historial, uno)
            }
        }
    }
}

@Composable
private fun Records(historial: HistorialGym, entrenamiento: Entrenamiento) {
    val records = historial.recordsPorEntrenamiento[entrenamiento.id] ?: return
    Text(
        pluralStringResource(R.plurals.numero_records, records, records),
        style = MaterialTheme.typography.bodySmall,
        color = colorMoneda,
    )
}

@Composable
private fun Entrenamiento.contenido(): String {
    val cuantos = ejercicios.size
    return pluralStringResource(R.plurals.numero_ejercicios, cuantos, cuantos) + " · " +
        pluralStringResource(R.plurals.numero_series, series, series)
}

@Composable
private fun Entrenamiento.empezo(): String =
    stringResource(R.string.empezo_a_las, horaCorta(inicio.atZone(zona).run { hour * 60 + minute }))

/** Las series de cada ejercicio, con un campo para anotar la siguiente. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetalleEntrenamiento(
    entrenamiento: Entrenamiento,
    ejercicios: List<Ejercicio>,
    historial: HistorialGym,
    actividad: Actividad?,
    almacen: AlmacenEntrenamientos,
    descanso: ControlDescanso,
    pedirPermiso: () -> Unit,
    alEditar: () -> Unit,
    alAgregar: () -> Unit,
    alEditarSerie: (Long) -> Unit,
    alCerrar: () -> Unit,
) {
    var porQuitar by rememberSaveable { mutableStateOf<Long?>(null) }
    var descansoDe by rememberSaveable { mutableStateOf<Long?>(null) } // El ejercicio al que se le cambia.
    val enCurso = entrenamiento.enCurso
    BackHandler(onBack = alCerrar)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(entrenamiento.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
                actions = {
                    if (enCurso) {
                        Button(onClick = alEditar, Modifier.padding(end = 8.dp)) {
                            Text(stringResource(R.string.terminar_corto))
                        }
                    } else {
                        IconButton(onClick = alEditar) {
                            Icon(painterResource(R.drawable.ic_editar), stringResource(R.string.editar))
                        }
                    }
                },
            )
        },
    ) { margenes ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (enCurso) {
                    Nota(entrenamiento.empezo())
                } else {
                    Nota("${entrenamiento.dia.fechaCorta()} · ${duracionCorta(entrenamiento.segundos ?: 0)}")
                    Records(historial, entrenamiento)
                    if (actividad != null) {
                        val xp = historial.experiencia(entrenamiento)
                        if (xp > 0) Nota("${actividad.nombre}: ${stringResource(R.string.xp_ganada, xp)}")
                        if (entrenamiento.sesionId == null) {
                            Nota(stringResource(R.string.tiempo_ya_registrado, actividad.nombre))
                        }
                    }
                    if (entrenamiento.notas.isNotEmpty()) Text(entrenamiento.notas)
                }
            }
            if (entrenamiento.ejercicios.isEmpty()) {
                Text(
                    stringResource(R.string.sin_ejercicios_aun),
                    Modifier.padding(4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            entrenamiento.ejercicios.forEach { hecho ->
                val ejercicio = ejercicios.find { it.id == hecho.ejercicioId } ?: return@forEach
                key(ejercicio.id) {
                    TarjetaEjercicio(
                        ejercicio = ejercicio,
                        series = hecho.series,
                        anterior = historial.anterior(ejercicio.id, entrenamiento),
                        records = historial.records,
                        // En uno que ya pasó no hay nada que esperar.
                        descanso = descanso.segundos(ejercicio.id).takeIf { enCurso },
                        alDescansar = {
                            descanso.empezar(entrenamiento.id, ejercicio.id)
                            pedirPermiso()
                        },
                        alCambiarDescanso = { descansoDe = ejercicio.id },
                        alAgregar = {
                            almacen.agregarSerie(entrenamiento.id, ejercicio.id, it)
                            if (enCurso && descanso.automatico) descanso.empezar(entrenamiento.id, ejercicio.id)
                        },
                        alEditarSerie = alEditarSerie,
                        alQuitar = {
                            if (hecho.series.isEmpty()) {
                                almacen.quitarEjercicio(entrenamiento.id, ejercicio.id)
                            } else {
                                porQuitar = ejercicio.id
                            }
                        },
                    )
                }
            }
            OutlinedButton(onClick = alAgregar, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.agregar_ejercicio))
            }
        }
    }
    ejercicios.find { it.id == descansoDe }?.let { ejercicio ->
        ElegirDescanso(
            ejercicio = ejercicio.nombre,
            inicial = descanso.segundos(ejercicio.id),
            automatico = descanso.automatico,
            alGuardar = { segundos, paraTodos, automatico ->
                descanso.configurar(ejercicio.id, segundos, paraTodos, automatico)
                if (automatico) pedirPermiso()
                descansoDe = null
            },
        ) { descansoDe = null }
    }
    ejercicios.find { it.id == porQuitar }?.let { ejercicio ->
        Confirmar(
            titulo = stringResource(R.string.confirmar_quitar_ejercicio, ejercicio.nombre),
            texto = stringResource(R.string.quitar_ejercicio_texto),
            boton = stringResource(R.string.quitar_ejercicio),
            alConfirmar = {
                almacen.quitarEjercicio(entrenamiento.id, ejercicio.id)
                porQuitar = null
            },
        ) { porQuitar = null }
    }
}

@Composable
private fun TarjetaEjercicio(
    ejercicio: Ejercicio,
    series: List<Serie>,
    anterior: Vez?,
    records: Set<Long>,
    descanso: Int?,
    alDescansar: () -> Unit,
    alCambiarDescanso: () -> Unit,
    alAgregar: (Serie) -> Unit,
    alEditarSerie: (Long) -> Unit,
    alQuitar: () -> Unit,
) {
    Tarjeta {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(ejercicio.nombre, style = MaterialTheme.typography.titleMedium)
                    Nota(
                        if (anterior == null) {
                            stringResource(R.string.primera_vez)
                        } else {
                            stringResource(
                                R.string.la_ultima_vez,
                                anterior.series.joinToString { it.enTexto(ejercicio) },
                            )
                        },
                    )
                }
                IconButton(onClick = alQuitar) {
                    Icon(
                        painterResource(R.drawable.ic_borrar),
                        stringResource(R.string.quitar_ejercicio_de, ejercicio.nombre),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            series.forEachIndexed { i, serie ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = stringResource(R.string.editar_serie)) { alEditarSerie(serie.id) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Nota(stringResource(R.string.serie_numero, i + 1), Modifier.width(72.dp))
                    Text(serie.enTexto(ejercicio), Modifier.weight(1f))
                    if (serie.id in records) {
                        val record = stringResource(R.string.record)
                        Text("🏆 $record", color = colorMoneda, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            // Propone lo mismo que la última vez en esa serie o, si no la hubo, lo de la serie anterior.
            val propuesta = anterior?.series?.getOrNull(series.size) ?: series.lastOrNull()
            key(series.size) { NuevaSerie(ejercicio, propuesta, alAgregar) }
            if (descanso != null) {
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = alDescansar) {
                        Icon(
                            painterResource(R.drawable.ic_temporizador),
                            contentDescription = null,
                            Modifier
                                .padding(end = 8.dp)
                                .size(18.dp),
                        )
                        Text(stringResource(R.string.descansar, formatoReloj(descanso.toLong())))
                    }
                    IconButton(onClick = alCambiarDescanso) {
                        Icon(
                            painterResource(R.drawable.ic_editar),
                            stringResource(R.string.cambiar_descanso_de, ejercicio.nombre),
                            Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Cuánto se descansa en el ejercicio y si el descanso empieza solo. */
@Composable
private fun ElegirDescanso(
    ejercicio: String,
    inicial: Int,
    automatico: Boolean,
    alGuardar: (segundos: Int, paraTodos: Boolean, automatico: Boolean) -> Unit,
    alCerrar: () -> Unit,
) {
    var segundos by rememberSaveable { mutableIntStateOf(inicial) }
    var paraTodos by rememberSaveable { mutableStateOf(false) }
    var solo by rememberSaveable { mutableStateOf(automatico) }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(stringResource(R.string.descanso_de, ejercicio)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Cantidad(R.string.descanso, segundos, SEGUNDOS_DESCANSO, formatoReloj(segundos.toLong())) {
                    segundos = it
                }
                Interruptor(R.string.descanso_para_todos, paraTodos) { paraTodos = it }
                Interruptor(R.string.descanso_automatico, solo) { solo = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { alGuardar(segundos, paraTodos, solo) }) { Text(stringResource(R.string.guardar)) }
        },
        dismissButton = {
            TextButton(onClick = alCerrar) { Text(stringResource(R.string.cancelar)) }
        },
    )
}

@Composable
private fun NuevaSerie(ejercicio: Ejercicio, propuesta: Serie?, alAgregar: (Serie) -> Unit) {
    var peso by rememberSaveable { mutableStateOf(propuesta?.pesoEscrito(ejercicio).orEmpty()) }
    var cantidad by rememberSaveable { mutableStateOf(propuesta?.cantidad?.toString().orEmpty()) }
    val serie = serieDe(ejercicio, peso, cantidad)
    Row(
        Modifier.padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CamposSerie(ejercicio, peso, cantidad, { peso = it }, { cantidad = it }, Modifier.weight(1f)) {
            serie?.let(alAgregar)
        }
        FilledTonalIconButton(onClick = { serie?.let(alAgregar) }, enabled = serie != null) {
            Icon(
                painterResource(R.drawable.ic_mas),
                stringResource(R.string.agregar_serie_de, ejercicio.nombre),
            )
        }
    }
}

/** El peso, si lleva, y las repeticiones o los segundos. */
@Composable
internal fun CamposSerie(
    ejercicio: Ejercicio,
    peso: String,
    cantidad: String,
    alCambiarPeso: (String) -> Unit,
    alCambiarCantidad: (String) -> Unit,
    modifier: Modifier,
    alTerminar: () -> Unit,
) {
    val descripcion = ejercicio.nombre
    if (ejercicio.tipo == TipoEjercicio.PESO) {
        OutlinedTextField(
            value = peso.replace('.', ','),
            onValueChange = { alCambiarPeso(limpiarCantidad(it, conDecimales = true).take(7)) },
            label = { Text(stringResource(R.string.peso_en, ejercicio.unidad.simbolo), maxLines = 1) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            modifier = modifier.semantics { contentDescription = descripcion },
        )
    }
    val etiqueta = if (ejercicio.tipo == TipoEjercicio.TIEMPO) R.string.segundos else R.string.repeticiones
    OutlinedTextField(
        value = cantidad,
        onValueChange = { alCambiarCantidad(it.filter(Char::isDigit).take(4)) },
        label = { Text(stringResource(etiqueta), maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { alTerminar() }),
        modifier = modifier.semantics { contentDescription = descripcion },
    )
}

/** El peso como se escribe en el campo, con punto. */
internal fun Serie.pesoEscrito(ejercicio: Ejercicio): String =
    aCantidad(ejercicio.unidad.centesimas(gramos)).let { if ('.' in it) it.trimEnd('0') else it }

/** La serie que se escribió, o null si le falta algo. */
internal fun serieDe(ejercicio: Ejercicio, peso: String, cantidad: String, id: Long = 0): Serie? {
    val veces = cantidad.toIntOrNull()?.takeIf { it in 1..CANTIDAD_MAXIMA } ?: return null
    if (ejercicio.tipo != TipoEjercicio.PESO) return Serie(id, 0, veces)
    val centesimas = aCentavos(peso)
    if (centesimas <= 0 || centesimas * ejercicio.unidad.gramos / 100 > GRAMOS_MAXIMOS) return null
    return Serie(id, ejercicio.unidad.enGramos(centesimas), veces)
}

@Composable
private fun ElegirEjercicio(
    ejercicios: List<Ejercicio>,
    historial: HistorialGym,
    alElegir: (Long) -> Unit,
    alCrear: () -> Unit,
    alCerrar: () -> Unit,
) {
    var texto by rememberSaveable { mutableStateOf("") }
    val busca = texto.trim().sinTildes().lowercase()
    val encontrados = ejercicios.filter { busca in it.nombre.sinTildes().lowercase() }
    SubPantalla(
        titulo = R.string.elegir_ejercicio,
        alCerrar = alCerrar,
        nombreCrear = R.string.nuevo_ejercicio,
        alCrear = alCrear,
        debajoDelTitulo = {
            OutlinedTextField(
                value = texto,
                onValueChange = { texto = it },
                label = { Text(stringResource(R.string.buscar_ejercicio)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            )
        },
    ) {
        if (encontrados.isEmpty()) {
            Text(
                stringResource(R.string.ningun_ejercicio),
                Modifier.padding(8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ListaEjercicios(encontrados, historial, alElegir)
    }
}

/** Los ejercicios por músculo, con la mejor marca de cada uno. */
@Composable
private fun ListaEjercicios(ejercicios: List<Ejercicio>, historial: HistorialGym, alTocar: (Long) -> Unit) {
    ejercicios.groupBy { it.musculo }.toSortedMap().forEach { (musculo, suyos) ->
        TituloDeLista(stringResource(musculo.nombre))
        suyos.sortedBy { it.nombre.sinTildes().lowercase() }.forEach { ejercicio ->
            TarjetaTocable({ alTocar(ejercicio.id) }) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(ejercicio.nombre)
                    val mejor = historial.de(ejercicio.id).flatMap { it.series }.mejor()
                    Nota(
                        if (mejor == null) {
                            stringResource(R.string.sin_series_aun)
                        } else {
                            stringResource(R.string.mejor_marca, mejor.enTexto(ejercicio))
                        },
                    )
                }
            }
        }
    }
}

/** La de más peso y, a igual peso, la de más repeticiones. */
private fun List<Serie>.mejor(): Serie? = maxWithOrNull(compareBy({ it.gramos }, { it.cantidad }))

/** Los récords, el progreso y cada vez que se hizo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetalleEjercicio(ejercicio: Ejercicio, historial: HistorialGym, alEditar: () -> Unit, alCerrar: () -> Unit) {
    val veces = historial.de(ejercicio.id)
    val marcas = historial.marcas(ejercicio.id)
    BackHandler(onBack = alCerrar)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(ejercicio.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (marcas == null) {
                Text(
                    stringResource(R.string.sin_series_aun),
                    Modifier.padding(8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            Tarjeta {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Titulo(R.string.records)
                    when (ejercicio.tipo) {
                        TipoEjercicio.PESO -> {
                            Marca(R.string.peso_maximo, ejercicio.unidad.formato(marcas.gramos))
                            Marca(R.string.maxima_estimada, ejercicio.unidad.formato(marcas.maxima))
                            Nota(stringResource(R.string.ayuda_maxima))
                        }
                        TipoEjercicio.REPETICIONES -> Marca(R.string.mas_repeticiones, "${marcas.cantidad}")
                        TipoEjercicio.TIEMPO -> Marca(R.string.mas_tiempo, formatoReloj(marcas.cantidad.toLong()))
                    }
                }
            }
            Tarjeta { Progreso(ejercicio, veces) }
            TituloDeLista(stringResource(R.string.historial_ejercicio))
            veces.reversed().forEach { vez ->
                Tarjeta {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${vez.entrenamiento.dia.fechaCorta()} · ${vez.entrenamiento.nombre}")
                        Nota(
                            vez.series.joinToString {
                                it.enTexto(ejercicio) + if (it.id in historial.records) " 🏆" else ""
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Marca(nombre: Int, valor: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(nombre), Modifier.weight(1f))
        Text(valor, style = MaterialTheme.typography.titleLarge)
    }
}

/** El mayor peso de cada día, o las repeticiones o el tiempo si no lleva. */
@Composable
private fun Progreso(ejercicio: Ejercicio, veces: List<Vez>) {
    val puntos = remember(ejercicio, veces) {
        veces.groupBy { it.entrenamiento.dia }.map { (dia, suyas) ->
            val marcas = suyas.flatMap { it.series }.marcas()!!
            // En centésimas, para que las marcas del eje sean redondas en la unidad del ejercicio.
            dia to if (ejercicio.tipo == TipoEjercicio.PESO) {
                ejercicio.unidad.centesimas(marcas.gramos)
            } else {
                marcas.cantidad * 100L
            }
        }.sortedBy { it.first }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Titulo(R.string.progreso_ejercicio)
        if (puntos.size < 2) {
            Nota(stringResource(R.string.falta_otra_vez))
            return@Column
        }
        Nota(stringResource(R.string.ayuda_progreso))
        LineaDePuntos(puntos, marcasEntre(puntos.minOf { it.second }, puntos.maxOf { it.second })) {
            when (ejercicio.tipo) {
                TipoEjercicio.PESO -> "${enDecimal(it)} ${ejercicio.unidad.simbolo}"
                TipoEjercicio.REPETICIONES -> enDecimal(it)
                TipoEjercicio.TIEMPO -> "${enDecimal(it)} s"
            }
        }
    }
}
