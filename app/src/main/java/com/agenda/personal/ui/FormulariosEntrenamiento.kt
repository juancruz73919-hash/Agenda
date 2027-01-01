package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.MINUTOS_MAXIMOS
import com.agenda.personal.R
import com.agenda.personal.XP_RECORD
import com.agenda.personal.XP_SERIE
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.Ejercicio
import com.agenda.personal.datos.Entrenamiento
import com.agenda.personal.datos.Habilidad
import com.agenda.personal.datos.Musculo
import com.agenda.personal.datos.Serie
import com.agenda.personal.datos.TipoEjercicio
import com.agenda.personal.datos.UnidadPeso
import com.agenda.personal.enEspanol
import com.agenda.personal.horaCorta
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private enum class DialogoEntrenamiento { FECHA, HORA, BORRAR }

/**
 * Para terminar el entrenamiento en curso, cambiar los datos de uno guardado o, si [entrenamiento] es
 * null, anotar uno que ya se hizo.
 */
@Composable
internal fun FormularioEntrenamiento(
    entrenamiento: Entrenamiento?,
    propuesta: Long?,
    actividades: List<Actividad>,
    habilidades: List<Habilidad>,
    alGuardar: (Entrenamiento) -> Unit,
    alBorrar: (Entrenamiento) -> Unit,
    alCerrar: () -> Unit,
) {
    val zona = entrenamiento?.zona ?: ZoneId.systemDefault()
    val original = remember(entrenamiento) {
        val inicio = entrenamiento?.inicio ?: Instant.now().minus(Duration.ofHours(1))
        inicio.atZone(zona).toLocalDateTime()
    }
    val minutoOriginal = original.hour * 60 + original.minute
    val porDefecto = stringResource(R.string.entrenamiento)
    var nombre by rememberSaveable { mutableStateOf(entrenamiento?.nombre ?: porDefecto) }
    var actividadId by rememberSaveable {
        mutableStateOf(if (entrenamiento == null) propuesta else entrenamiento.actividadId)
    }
    var dia by rememberSaveable { mutableStateOf(original.toLocalDate()) }
    var minuto by rememberSaveable { mutableIntStateOf(minutoOriginal) }
    val minutosOriginales = remember(entrenamiento) {
        when {
            entrenamiento == null -> 60L
            entrenamiento.enCurso -> Duration.between(entrenamiento.inicio, Instant.now()).toMinutes()
            else -> entrenamiento.segundos!! / 60
        }.coerceIn(1, 9_999)
    }
    var minutos by rememberSaveable { mutableStateOf("$minutosOriginales") }
    var notas by rememberSaveable { mutableStateOf(entrenamiento?.notas.orEmpty()) }
    var dialogo by rememberSaveable { mutableStateOf<DialogoEntrenamiento?>(null) }

    val escritos = minutos.toLongOrNull() ?: 0
    val minutosValidos = escritos in 1..MINUTOS_MAXIMOS
    // Lo que no se cambia conserva sus segundos.
    val inicio = if (entrenamiento != null && dia == original.toLocalDate() && minuto == minutoOriginal) {
        entrenamiento.inicio
    } else {
        dia.atStartOfDay().plusMinutes(minuto.toLong()).atZone(zona).toInstant()
    }
    val segundos = entrenamiento?.segundos?.takeIf { "$minutosOriginales" == minutos } ?: (escritos * 60)
    // Con un minuto de margen: uno recién empezado dura al menos uno.
    val enElFuturo = inicio.plusSeconds(segundos) > Instant.now().plusSeconds(60)

    PantallaFormulario(
        titulo = when {
            entrenamiento == null -> R.string.anotar_pasado
            entrenamiento.enCurso -> R.string.terminar_corto
            else -> R.string.editar_entrenamiento
        },
        valido = nombre.isNotBlank() && minutosValidos && !enElFuturo,
        alGuardar = {
            val base = entrenamiento ?: Entrenamiento(0, "", null, dia, zona, inicio)
            alGuardar(
                base.copy(
                    nombre = nombre.trim(),
                    actividadId = actividadId,
                    dia = dia,
                    inicio = inicio,
                    segundos = segundos,
                    notas = notas.trim(),
                ),
            )
        },
        alCerrar = alCerrar,
        alBorrar = { dialogo = DialogoEntrenamiento.BORRAR }.takeIf { entrenamiento != null },
    ) {
        CampoNombre(nombre) { nombre = it }
        TituloCampo(R.string.cuenta_para)
        if (actividades.isEmpty()) {
            Nota(stringResource(R.string.crear_actividad_gym))
        } else {
            Opciones(
                listOf(null to stringResource(R.string.ninguna_actividad)) + actividades.map { it.id to it.nombre },
                actividadId,
            ) { actividadId = it }
            val suben = habilidades.filter { actividadId in it.actividades }
            Nota(
                when {
                    actividadId == null -> stringResource(R.string.sin_actividad)
                    suben.isEmpty() -> stringResource(R.string.sin_habilidad)
                    else -> stringResource(
                        R.string.sube_habilidades,
                        suben.joinToString { "${it.icono} ${it.nombre}" },
                        XP_SERIE,
                        XP_RECORD,
                    )
                },
            )
        }
        Dato(R.string.fecha, dia.enEspanol()) { dialogo = DialogoEntrenamiento.FECHA }
        Dato(R.string.empieza, horaCorta(minuto)) { dialogo = DialogoEntrenamiento.HORA }
        Numero(
            valor = minutos,
            etiqueta = R.string.minutos_entrenados,
            ayuda = if (enElFuturo && minutosValidos) {
                stringResource(R.string.error_futuro)
            } else {
                stringResource(R.string.ayuda_minutos_entrenados, MINUTOS_MAXIMOS)
            },
            error = !minutosValidos || enElFuturo,
            digitos = 4,
        ) { minutos = it }
        OutlinedTextField(
            value = notas,
            onValueChange = { notas = it },
            label = { Text(stringResource(R.string.notas_opcionales)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    val cerrar = { dialogo = null }
    when (dialogo) {
        DialogoEntrenamiento.FECHA -> ElegirFecha(dia, cerrar, hasta = LocalDate.now()) { dia = it }
        DialogoEntrenamiento.HORA -> ElegirHora(R.string.empieza, minuto, cerrar) { minuto = it }
        DialogoEntrenamiento.BORRAR -> ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_entrenamiento),
            stringResource(R.string.borrar_entrenamiento_texto),
            { alBorrar(entrenamiento!!) },
            cerrar,
        )
        null -> Unit
    }
}

/** Fichas para elegir una sola. */
@Composable
private fun <T> Opciones(opciones: List<Pair<T, String>>, elegida: T, alElegir: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opciones.forEach { (valor, nombre) ->
            FilterChip(selected = valor == elegida, onClick = { alElegir(valor) }, label = { Text(nombre) })
        }
    }
}

@Composable
internal fun FormularioEjercicio(
    ejercicio: Ejercicio?,
    unidadInicial: UnidadPeso?,
    conSeries: Boolean,
    alGuardar: (Ejercicio) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(ejercicio?.nombre.orEmpty()) }
    var musculo by rememberSaveable { mutableStateOf(ejercicio?.musculo ?: Musculo.PECHO) }
    var tipo by rememberSaveable { mutableStateOf(ejercicio?.tipo ?: TipoEjercicio.PESO) }
    var unidad by rememberSaveable { mutableStateOf(ejercicio?.unidad ?: unidadInicial ?: UnidadPeso.KG) }
    var confirmando by rememberSaveable { mutableStateOf(false) }
    PantallaFormulario(
        titulo = if (ejercicio == null) R.string.nuevo_ejercicio else R.string.editar_ejercicio,
        valido = nombre.isNotBlank(),
        alGuardar = { alGuardar(Ejercicio(ejercicio?.id ?: 0, nombre.trim(), musculo, tipo, unidad)) },
        alCerrar = alCerrar,
        alBorrar = { confirmando = true }.takeIf { ejercicio != null },
    ) {
        CampoNombre(nombre) { nombre = it }
        TituloCampo(R.string.musculo)
        Opciones(Musculo.entries.map { it to stringResource(it.nombre) }, musculo) { musculo = it }
        TituloCampo(R.string.que_se_anota)
        if (conSeries) {
            Text(stringResource(tipo.nombre), style = MaterialTheme.typography.bodyLarge)
            Nota(stringResource(R.string.tipo_fijo))
        } else {
            Opciones(TipoEjercicio.entries.map { it to stringResource(it.nombre) }, tipo) { tipo = it }
        }
        if (tipo == TipoEjercicio.PESO) {
            TituloCampo(R.string.unidad_de_peso)
            Opciones(UnidadPeso.entries.map { it to it.simbolo }, unidad) { unidad = it }
        }
    }
    if (confirmando) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_ejercicio),
            stringResource(R.string.borrar_ejercicio_texto, ejercicio?.nombre.orEmpty()),
            alBorrar,
        ) { confirmando = false }
    }
}

@Composable
internal fun FormularioSerie(
    ejercicio: Ejercicio,
    serie: Serie,
    alGuardar: (Serie) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    val pesoOriginal = serie.pesoEscrito(ejercicio)
    var peso by rememberSaveable { mutableStateOf(pesoOriginal) }
    var cantidad by rememberSaveable { mutableStateOf("${serie.cantidad}") }
    val escrita = serieDe(ejercicio, peso, cantidad, serie.id)
    PantallaFormulario(
        titulo = R.string.editar_serie,
        valido = escrita != null,
        // Sin tocar el peso, conserva los gramos exactos aunque el ejercicio haya cambiado de unidad.
        alGuardar = { alGuardar(if (peso == pesoOriginal) escrita!!.copy(gramos = serie.gramos) else escrita!!) },
        alCerrar = alCerrar,
        alBorrar = alBorrar,
    ) {
        Text(ejercicio.nombre, style = MaterialTheme.typography.titleLarge)
        CamposSerie(ejercicio, peso, cantidad, { peso = it }, { cantidad = it }, Modifier.fillMaxWidth()) { }
    }
}

internal val Musculo.nombre: Int
    get() = when (this) {
        Musculo.PECHO -> R.string.musculo_pecho
        Musculo.ESPALDA -> R.string.musculo_espalda
        Musculo.PIERNAS -> R.string.musculo_piernas
        Musculo.HOMBROS -> R.string.musculo_hombros
        Musculo.BRAZOS -> R.string.musculo_brazos
        Musculo.ABDOMEN -> R.string.musculo_abdomen
        Musculo.OTRO -> R.string.musculo_otro
    }

private val TipoEjercicio.nombre: Int
    get() = when (this) {
        TipoEjercicio.PESO -> R.string.tipo_peso
        TipoEjercicio.REPETICIONES -> R.string.tipo_repeticiones
        TipoEjercicio.TIEMPO -> R.string.tipo_tiempo
    }
