package com.agenda.personal.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.aCantidad
import com.agenda.personal.aCentavos
import com.agenda.personal.aMl
import com.agenda.personal.datos.Agua
import com.agenda.personal.datos.AjustesBienestar
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.Animo
import com.agenda.personal.datos.ArchivoMuyGrande
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.datos.CALIDAD_MAXIMA
import com.agenda.personal.datos.Comida
import com.agenda.personal.datos.ComidaFrecuente
import com.agenda.personal.datos.Medicion
import com.agenda.personal.datos.Medida
import com.agenda.personal.datos.Sueno
import com.agenda.personal.datos.TipoComida
import com.agenda.personal.datos.UnidadAgua
import com.agenda.personal.duracionCorta
import com.agenda.personal.enEspanol
import com.agenda.personal.enUnidad
import com.agenda.personal.horaCorta
import com.agenda.personal.suenoDe
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Más de esto de una vez es un error al escribir. */
private const val MAXIMO_ML = 5_000

private const val MAXIMO_NOMBRE = 200

/** 999,99 kg o cm. */
private const val MAXIMO_MEDIDA = 99_999

/** Lo que puede valer, en centésimas. La altura se pide en centímetros: 1,70 sería un error. */
private val Medida.limites: IntRange
    get() = if (this == Medida.ALTURA) 5_000..25_000 else 1..MAXIMO_MEDIDA

private enum class DialogoBienestar { FECHA, HORA, OTRA_HORA, BORRAR }

private fun LocalDateTime.minutoDelDia() = hour * 60 + minute

private fun ahoraEnMinutos() = LocalTime.now().let { it.hour * 60 + it.minute }

private fun yaPaso(dia: LocalDate, minuto: Int) =
    dia.atStartOfDay().plusMinutes(minuto.toLong()) <= LocalDateTime.now()

@Composable
private fun Error(texto: Int) = Text(
    stringResource(texto),
    color = MaterialTheme.colorScheme.error,
    style = MaterialTheme.typography.bodySmall,
)

@Composable
internal fun CampoTexto(valor: String, etiqueta: Int, lineas: Int = 1, maximo: Int = 2_000, alCambiar: (String) -> Unit) {
    OutlinedTextField(
        value = valor,
        onValueChange = { alCambiar(it.take(maximo)) },
        label = { Text(stringResource(etiqueta)) },
        singleLine = lineas == 1,
        minLines = lineas,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ConfirmarBorradoDeRegistro(alBorrar: () -> Unit, alCerrar: () -> Unit) = ConfirmarBorrado(
    stringResource(R.string.confirmar_borrar_registro), stringResource(R.string.no_se_deshace), alBorrar, alCerrar,
)

@Composable
internal fun FormularioSueno(
    sueno: Sueno?,
    diaInicial: LocalDate,
    hoy: LocalDate,
    seCruza: (Sueno) -> Boolean,
    alGuardar: (Sueno) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var dia by rememberSaveable { mutableStateOf(sueno?.despertar ?: diaInicial) }
    var acostarse by rememberSaveable { mutableStateOf(sueno?.inicioLocal?.minutoDelDia() ?: (22 * 60 + 30)) }
    var levantarse by rememberSaveable {
        val habitual = 6 * 60 + 30
        val inicial = if (diaInicial == hoy) minOf(habitual, ahoraEnMinutos()) else habitual
        mutableStateOf(sueno?.finLocal?.minutoDelDia() ?: inicial)
    }
    var calidad by rememberSaveable { mutableStateOf(sueno?.calidad) }
    var notas by rememberSaveable { mutableStateOf(sueno?.notas.orEmpty()) }
    var dialogo by remember { mutableStateOf<DialogoBienestar?>(null) }

    val zona = sueno?.zona ?: ZoneId.systemDefault()
    val nuevo = suenoDe(dia, acostarse, levantarse, zona)?.let { (inicio, fin) ->
        Sueno(sueno?.id ?: 0, zona, inicio, fin, calidad, notas.trim())
    }
    val cruzado = remember(nuevo?.startTime, nuevo?.endTime) { nuevo != null && seCruza(nuevo) }
    val error = when {
        nuevo == null -> R.string.error_duracion
        nuevo.endTime > Instant.now() -> R.string.error_futuro
        cruzado -> R.string.error_sueno_cruzado
        else -> null
    }
    PantallaFormulario(
        titulo = if (sueno == null) R.string.registrar_sueno else R.string.editar_sueno,
        valido = error == null,
        alGuardar = { nuevo?.let(alGuardar) },
        alCerrar = alCerrar,
        alBorrar = { dialogo = DialogoBienestar.BORRAR }.takeIf { sueno != null },
    ) {
        Dato(R.string.dia_despertar, dia.enEspanol()) { dialogo = DialogoBienestar.FECHA }
        Dato(R.string.hora_acostarse, horaCorta(acostarse)) { dialogo = DialogoBienestar.HORA }
        Dato(R.string.hora_despertar, horaCorta(levantarse)) { dialogo = DialogoBienestar.OTRA_HORA }
        if (error != null) {
            Error(error)
        } else if (nuevo != null) {
            Nota(stringResource(R.string.dura, duracionCorta(nuevo.actualDurationSeconds)))
        }
        TituloCampo(R.string.calidad_opcional)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (CALIDAD_MAXIMA downTo 1).forEach {
                FilterChip(
                    selected = it == calidad,
                    onClick = { calidad = if (it == calidad) null else it },
                    label = { Text(stringResource(nombreDeCalidad(it))) },
                )
            }
        }
        CampoTexto(notas, R.string.notas_opcionales, lineas = 2) { notas = it }
    }
    val cerrar = { dialogo = null }
    when (dialogo) {
        DialogoBienestar.FECHA -> ElegirFecha(dia, cerrar, hasta = hoy) { dia = it }
        DialogoBienestar.HORA -> ElegirHora(R.string.hora_acostarse, acostarse, cerrar) { acostarse = it }
        DialogoBienestar.OTRA_HORA -> ElegirHora(R.string.hora_despertar, levantarse, cerrar) { levantarse = it }
        DialogoBienestar.BORRAR -> ConfirmarBorradoDeRegistro(alBorrar, cerrar)
        null -> Unit
    }
}

internal val UnidadAgua.nombre: Int
    get() = when (this) {
        UnidadAgua.ML -> R.string.unidad_ml
        UnidadAgua.VASOS -> R.string.unidad_vasos
        UnidadAgua.ONZAS -> R.string.unidad_onzas
    }

@Composable
internal fun FormularioAgua(
    agua: Agua?,
    ajustes: AjustesBienestar,
    diaInicial: LocalDate,
    hoy: LocalDate,
    alGuardar: (Agua) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    val inicial = agua?.let { aCantidad(ajustes.enUnidad(it.ml)) }.orEmpty()
    var cantidad by rememberSaveable { mutableStateOf(inicial) }
    var dia by rememberSaveable { mutableStateOf(agua?.dia ?: diaInicial) }
    var minuto by rememberSaveable {
        mutableStateOf(agua?.minuto ?: if (diaInicial == hoy) ahoraEnMinutos() else 12 * 60)
    }
    var dialogo by remember { mutableStateOf<DialogoBienestar?>(null) }
    // Lo que no se tocó conserva sus mililitros exactos, aunque se vea redondeado.
    val ml = if (agua != null && cantidad == inicial) agua.ml else ajustes.aMl(aCentavos(cantidad).coerceAtMost(1_000_000))
    val cantidadValida = ml in 1..MAXIMO_ML
    val horaValida = yaPaso(dia, minuto)
    PantallaFormulario(
        titulo = if (agua == null) R.string.registrar_agua else R.string.editar_agua,
        valido = cantidadValida && horaValida,
        alGuardar = { alGuardar(Agua(agua?.id ?: 0, dia, minuto, ml)) },
        alCerrar = alCerrar,
        alBorrar = { dialogo = DialogoBienestar.BORRAR }.takeIf { agua != null },
    ) {
        CampoDecimal(
            cantidad,
            R.string.cantidad,
            stringResource(ajustes.unidad.nombre),
            error = cantidad.isNotEmpty() && !cantidadValida,
        ) { cantidad = it }
        if (ml > MAXIMO_ML) Error(R.string.error_mucha_agua)
        Dato(R.string.fecha, dia.enEspanol()) { dialogo = DialogoBienestar.FECHA }
        Dato(R.string.hora, horaCorta(minuto)) { dialogo = DialogoBienestar.HORA }
        if (!horaValida) Error(R.string.error_futuro)
    }
    val cerrar = { dialogo = null }
    when (dialogo) {
        DialogoBienestar.FECHA -> ElegirFecha(dia, cerrar, hasta = hoy) { dia = it }
        DialogoBienestar.BORRAR -> ConfirmarBorradoDeRegistro(alBorrar, cerrar)
        null -> Unit
        else -> ElegirHora(R.string.hora, minuto, cerrar) { minuto = it }
    }
}

/** El tipo que toca a esa hora, para no tener que elegirlo casi nunca. */
private fun tipoHabitual(minuto: Int): TipoComida = when (minuto / 60) {
    in 4..10 -> TipoComida.DESAYUNO
    in 11..14 -> TipoComida.ALMUERZO
    in 18..23 -> TipoComida.CENA
    else -> TipoComida.MERIENDA
}

@Composable
internal fun FormularioComida(
    comida: Comida?,
    almacen: AlmacenBienestar,
    bloqueo: Bloqueo,
    diaInicial: LocalDate,
    hoy: LocalDate,
    alGuardar: (Comida) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    val fotos = almacen.fotos
    val alimentos = recordarIngredientes(comida?.ingredientes.orEmpty())
    var esFrecuente by rememberSaveable { mutableStateOf(false) }
    var dia by rememberSaveable { mutableStateOf(comida?.dia ?: diaInicial) }
    var minuto by rememberSaveable {
        mutableStateOf(comida?.minuto ?: if (diaInicial == hoy) ahoraEnMinutos() else 12 * 60)
    }
    var tipo by rememberSaveable { mutableStateOf(comida?.tipo ?: tipoHabitual(minuto)) }
    var nombre by rememberSaveable { mutableStateOf(comida?.nombre.orEmpty()) }
    var descripcion by rememberSaveable { mutableStateOf(comida?.descripcion.orEmpty()) }
    var notas by rememberSaveable { mutableStateOf(comida?.notas.orEmpty()) }
    val originales = comida?.fotos.orEmpty()
    var suyas by rememberSaveable { mutableStateOf(originales) }
    var copiando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var dialogo by remember { mutableStateOf<DialogoBienestar?>(null) }
    val nombreDelTipo = stringResource(tipo.nombre)
    val horaValida = yaPaso(dia, minuto)

    val alcance = rememberCoroutineScope()
    val elegirFoto = rememberLauncherForActivityResult(PickVisualMedia()) { origen: Uri? ->
        if (origen == null) return@rememberLauncherForActivityResult // Volvió sin elegir nada.
        alcance.launch {
            copiando = true
            error = null
            try {
                suyas = suyas + withContext(Dispatchers.IO) { fotos.copiar(origen) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: ArchivoMuyGrande) {
                error = R.string.archivo_muy_grande
            } catch (_: Exception) { // La foto es de otra app, que puede fallar de cualquier forma.
                error = R.string.error_archivo
            } finally {
                copiando = false
            }
        }
    }

    /** Lo que se copió y no se va a guardar. */
    fun descartarNuevas() = fotos.borrar(suyas - originales.toSet())

    if (editarIngredientes(alimentos, almacen)) return

    PantallaFormulario(
        titulo = if (comida == null) R.string.registrar_comida else R.string.editar_comida,
        valido = horaValida && !copiando,
        alGuardar = {
            val suNombre = nombre.trim()
                .ifEmpty { alimentos.lista.joinToString { it.nombre }.take(MAXIMO_NOMBRE) }
                .ifEmpty { nombreDelTipo }
            if (esFrecuente && alimentos.lista.isNotEmpty()) {
                almacen.guardar(ComidaFrecuente(nombre = suNombre, tipo = tipo, ingredientes = alimentos.lista))
            }
            alGuardar(
                Comida(
                    id = comida?.id ?: 0,
                    dia = dia,
                    minuto = minuto,
                    tipo = tipo,
                    nombre = suNombre,
                    descripcion = descripcion.trim(),
                    notas = notas.trim(),
                    fotos = suyas,
                    ingredientes = alimentos.lista,
                ),
            )
        },
        alCerrar = {
            descartarNuevas()
            alCerrar()
        },
        alBorrar = { dialogo = DialogoBienestar.BORRAR }.takeIf { comida != null },
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TipoComida.entries.forEach {
                FilterChip(selected = it == tipo, onClick = { tipo = it }, label = { Text(stringResource(it.nombre)) })
            }
        }
        CampoTexto(nombre, R.string.que_comiste, maximo = MAXIMO_NOMBRE) { nombre = it }
        ListaDeIngredientes(alimentos.lista, { alimentos.abierto = it }, { alimentos.abierto = NUEVO })
        if (alimentos.lista.isNotEmpty()) Interruptor(R.string.guardar_como_frecuente, esFrecuente) { esFrecuente = it }
        Dato(R.string.fecha, dia.enEspanol()) { dialogo = DialogoBienestar.FECHA }
        Dato(R.string.hora, horaCorta(minuto)) { dialogo = DialogoBienestar.HORA }
        if (!horaValida) Error(R.string.error_futuro)
        CampoTexto(descripcion, R.string.descripcion_opcional, lineas = 2) { descripcion = it }
        CampoTexto(notas, R.string.notas_opcionales, lineas = 2) { notas = it }
        val contexto = LocalContext.current
        suyas.forEach { foto ->
            val archivo = fotos.archivo(foto)
            ImagenAdjunta(archivo, foto.nombre) {
                if (!contexto.abrirConOtraApp(archivo, foto.tipo)) error = R.string.error_abrir
            }
            TextButton(
                onClick = {
                    // Si ya estaba en la comida, el archivo se borra solo al guardar.
                    if (foto !in originales) fotos.borrar(listOf(foto))
                    suyas = suyas - foto
                },
            ) { Text(stringResource(R.string.quitar_foto)) }
        }
        if (copiando) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Error(it) }
        OutlinedButton(
            onClick = {
                bloqueo.esperarRegreso()
                try {
                    elegirFoto.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                } catch (_: ActivityNotFoundException) {
                    error = R.string.error_archivo
                }
            },
            enabled = !copiando,
        ) { Text(stringResource(R.string.agregar_foto)) }
    }
    val cerrar = { dialogo = null }
    when (dialogo) {
        DialogoBienestar.FECHA -> ElegirFecha(dia, cerrar, hasta = hoy) { dia = it }
        DialogoBienestar.BORRAR -> ConfirmarBorradoDeRegistro({ descartarNuevas(); alBorrar() }, cerrar)
        null -> Unit
        else -> ElegirHora(R.string.hora, minuto, cerrar) { minuto = it }
    }
}

/** Hay un ánimo por día: al elegir otra fecha se muestra el que ya tenga. */
@Composable
internal fun FormularioAnimo(
    animoDe: (LocalDate) -> Animo?,
    escala: List<String>,
    diaInicial: LocalDate,
    hoy: LocalDate,
    alGuardar: (Animo) -> Unit,
    alBorrar: (LocalDate) -> Unit,
    alCerrar: () -> Unit,
) {
    var dia by rememberSaveable { mutableStateOf(diaInicial) }
    val guardado = remember(dia) { animoDe(dia) }
    var valor by rememberSaveable { mutableStateOf(guardado?.valor) }
    var notas by rememberSaveable { mutableStateOf(guardado?.notas.orEmpty()) }
    var dialogo by remember { mutableStateOf<DialogoBienestar?>(null) }
    PantallaFormulario(
        titulo = R.string.registrar_animo,
        valido = valor != null,
        alGuardar = { valor?.let { alGuardar(Animo(dia, it, notas.trim())) } },
        alCerrar = alCerrar,
        alBorrar = { dialogo = DialogoBienestar.BORRAR }.takeIf { guardado != null },
    ) {
        Dato(R.string.fecha, dia.enEspanol()) { dialogo = DialogoBienestar.FECHA }
        TituloCampo(R.string.como_te_sentiste)
        OpcionesDeAnimo(escala, valor) { valor = it }
        CampoTexto(notas, R.string.notas_opcionales, lineas = 3) { notas = it }
    }
    val cerrar = { dialogo = null }
    when (dialogo) {
        DialogoBienestar.FECHA -> ElegirFecha(dia, cerrar, hasta = hoy) { nuevo ->
            dia = nuevo
            animoDe(nuevo)?.let {
                valor = it.valor
                notas = it.notas
            }
        }
        DialogoBienestar.BORRAR -> ConfirmarBorradoDeRegistro({ alBorrar(dia) }, cerrar)
        else -> Unit
    }
}

@Composable
internal fun FormularioMedicion(
    medicion: Medicion?,
    hoy: LocalDate,
    alGuardar: (Medicion) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var dia by rememberSaveable { mutableStateOf(medicion?.dia ?: hoy) }
    // Uno por cada medida, en su orden; vacío si no se midió.
    var textos by rememberSaveable {
        mutableStateOf(Medida.entries.map { medida -> medicion?.valores?.get(medida)?.let { aCantidad(it.toLong()) }.orEmpty() })
    }
    var notas by rememberSaveable { mutableStateOf(medicion?.notas.orEmpty()) }
    var dialogo by remember { mutableStateOf<DialogoBienestar?>(null) }
    val valores = Medida.entries.zip(textos).filter { it.second.isNotEmpty() }.associate { (m, texto) -> m to aCentavos(texto) }
    val valido = valores.isNotEmpty() && valores.all { (medida, valor) -> valor in medida.limites }
    PantallaFormulario(
        titulo = if (medicion == null) R.string.registrar_medidas else R.string.editar_medidas,
        valido = valido,
        alGuardar = {
            alGuardar(Medicion(medicion?.id ?: 0, dia, valores.mapValues { it.value.toInt() }, notas.trim()))
        },
        alCerrar = alCerrar,
        alBorrar = { dialogo = DialogoBienestar.BORRAR }.takeIf { medicion != null },
    ) {
        Ayuda(R.string.ayuda_medidas)
        Dato(R.string.fecha, dia.enEspanol()) { dialogo = DialogoBienestar.FECHA }
        Medida.entries.forEachIndexed { i, medida ->
            val valor = valores[medida]
            val error = valor != null && valor !in medida.limites
            val ayuda = if (error && medida == Medida.ALTURA) stringResource(R.string.error_altura) else medida.unidad
            CampoDecimal(textos[i], medida.nombre, ayuda, error) { nuevo ->
                textos = textos.mapIndexed { n, texto -> if (n == i) nuevo else texto }
            }
        }
        CampoTexto(notas, R.string.notas_opcionales, lineas = 2) { notas = it }
    }
    val cerrar = { dialogo = null }
    when (dialogo) {
        DialogoBienestar.FECHA -> ElegirFecha(dia, cerrar, hasta = hoy) { dia = it }
        DialogoBienestar.BORRAR -> ConfirmarBorradoDeRegistro(alBorrar, cerrar)
        else -> Unit
    }
}

/** La unidad, el tamaño del vaso y el objetivo del día. */
@Composable
internal fun FormularioObjetivo(ajustes: AjustesBienestar, alGuardar: (AjustesBienestar) -> Unit, alCerrar: () -> Unit) {
    var unidad by rememberSaveable { mutableStateOf(ajustes.unidad) }
    var vaso by rememberSaveable { mutableStateOf("${ajustes.vasoMl}") }
    var objetivo by rememberSaveable { mutableStateOf("${ajustes.objetivoMl}") }
    val vasoValido = (vaso.toIntOrNull() ?: 0) in 50..1_000
    val objetivoValido = (objetivo.toIntOrNull() ?: 0) in 100..9_999
    PantallaFormulario(
        titulo = R.string.objetivo_agua,
        valido = vasoValido && objetivoValido,
        alGuardar = { alGuardar(ajustes.copy(unidad = unidad, vasoMl = vaso.toInt(), objetivoMl = objetivo.toInt())) },
        alCerrar = alCerrar,
    ) {
        TituloCampo(R.string.unidad_agua)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UnidadAgua.entries.forEach {
                FilterChip(selected = it == unidad, onClick = { unidad = it }, label = { Text(stringResource(it.nombre)) })
            }
        }
        Numero(vaso, R.string.tamano_vaso, stringResource(R.string.ayuda_vaso), !vasoValido, digitos = 4) { vaso = it }
        Numero(objetivo, R.string.objetivo_diario, stringResource(R.string.ayuda_objetivo), !objetivoValido, digitos = 4) {
            objetivo = it
        }
    }
}

private val escalasDeAnimo = listOf(
    listOf("Mal", "Neutral", "Bien"),
    listOf("Muy mal", "Mal", "Neutral", "Bien", "Muy bien"),
    listOf("Pésimo", "Muy mal", "Mal", "Neutral", "Bien", "Muy bien", "Excelente"),
)

@Composable
internal fun FormularioEscalaAnimo(escala: List<String>, alGuardar: (List<String>) -> Unit, alCerrar: () -> Unit) {
    var nombres by rememberSaveable { mutableStateOf(escala) }
    val limpios = nombres.map { it.trim() }
    PantallaFormulario(
        titulo = R.string.escala_animo,
        valido = limpios.none { it.isEmpty() } && limpios.distinctBy { it.lowercase() }.size == limpios.size,
        alGuardar = { alGuardar(limpios) },
        alCerrar = alCerrar,
    ) {
        TituloCampo(R.string.cuantas_opciones)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            escalasDeAnimo.forEach {
                FilterChip(
                    selected = it.size == nombres.size,
                    onClick = { if (it.size != nombres.size) nombres = if (it.size == escala.size) escala else it },
                    label = { Text("${it.size}") },
                )
            }
        }
        nombres.indices.reversed().forEach { i ->
            OutlinedTextField(
                value = nombres[i],
                onValueChange = { nuevo ->
                    nombres = nombres.mapIndexed { n, nombre -> if (n == i) nuevo.replace("\n", " ").take(14) else nombre }
                },
                label = {
                    Text(stringResource(R.string.opcion_animo, nombres.size - i))
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Ayuda(R.string.ayuda_escala_animo)
    }
}
