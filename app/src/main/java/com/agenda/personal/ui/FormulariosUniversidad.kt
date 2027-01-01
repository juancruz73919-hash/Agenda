package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.aCantidad
import com.agenda.personal.aCentavos
import com.agenda.personal.centesimas
import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Escala
import com.agenda.personal.datos.Evaluacion
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.MINUTOS_DEL_DIA
import com.agenda.personal.datos.Materia
import com.agenda.personal.datos.TipoEvaluacion
import com.agenda.personal.enEspanol
import com.agenda.personal.horaCorta
import com.agenda.personal.limpiarCantidad
import java.time.LocalDate

/** Las escalas más comunes. La nota para aprobar es una propuesta y se puede cambiar. */
private val escalas = listOf(Escala(500, 300), Escala(1000, 600), Escala(2000, 1000), Escala(10_000, 6000))

private enum class DialogoEvaluacion { FECHA, INICIO, FIN, BORRAR }

internal val TipoEvaluacion.nombre: Int
    get() = when (this) {
        TipoEvaluacion.PARCIAL -> R.string.tipo_parcial
        TipoEvaluacion.ENTREGA -> R.string.tipo_entrega
        TipoEvaluacion.QUIZ -> R.string.tipo_quiz
        TipoEvaluacion.OTRO -> R.string.tipo_otro
    }

/** Pantalla para crear una materia, o cambiarla si [materia] no es null. */
@Composable
internal fun FormularioMateria(
    materia: Materia?,
    periodoInicial: Int,
    alGuardar: (Materia) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(materia?.nombre.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(materia?.color ?: ColorEvento.AZUL) }
    var creditos by rememberSaveable { mutableStateOf("${materia?.creditos ?: 3}") }
    var faltas by rememberSaveable { mutableStateOf(materia?.faltasPermitidas?.toString().orEmpty()) }
    var anio by rememberSaveable { mutableStateOf("${periodoInicial / 10}") }
    var numero by rememberSaveable { mutableStateOf(periodoInicial % 10) }
    var confirmarBorrado by remember { mutableStateOf(false) }
    val anioValido = anio.length == 4 && anio.toInt() >= 1900

    PantallaFormulario(
        titulo = if (materia == null) R.string.nueva_materia else R.string.editar_materia,
        valido = nombre.isNotBlank() && creditos.isNotEmpty() && anioValido,
        alGuardar = {
            alGuardar(
                Materia(
                    id = materia?.id ?: 0,
                    nombre = nombre.trim(),
                    color = color,
                    creditos = creditos.toInt(),
                    periodo = anio.toInt() * 10 + numero,
                    faltasPermitidas = faltas.toIntOrNull(),
                ),
            )
        },
        alCerrar = alCerrar,
        alBorrar = { confirmarBorrado = true }.takeIf { materia != null },
    ) {
        OutlinedTextField(
            value = nombre,
            onValueChange = { nombre = it },
            label = { Text(stringResource(R.string.nombre)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Colores(color) { color = it }
        Numero(creditos, R.string.creditos_materia, stringResource(R.string.ayuda_creditos), digitos = 2) {
            creditos = it
        }
        Numero(faltas, R.string.faltas_permitidas, stringResource(R.string.ayuda_faltas_permitidas), digitos = 2) {
            faltas = it
        }
        Numero(anio, R.string.anio, "", error = !anioValido, digitos = 4) { anio = it }
        TituloCampo(R.string.periodo_del_anio)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..4).forEach {
                FilterChip(selected = it == numero, onClick = { numero = it }, label = { Text("$it") })
            }
        }
    }
    if (confirmarBorrado) {
        ConfirmarBorrado(R.string.confirmar_borrar_materia, materia?.nombre.orEmpty(), alBorrar) {
            confirmarBorrado = false
        }
    }
}

/**
 * Pantalla para crear una evaluación, o cambiarla si [evaluacion] no es null.
 * [disponible] es el porcentaje que las demás dejan libre, en centésimas.
 */
@Composable
internal fun FormularioEvaluacion(
    evaluacion: Evaluacion?,
    materia: Materia,
    escala: Escala,
    disponible: Int,
    hoy: LocalDate,
    alGuardar: (Evaluacion) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(evaluacion?.nombre.orEmpty()) }
    var tipo by rememberSaveable { mutableStateOf(evaluacion?.tipo ?: TipoEvaluacion.PARCIAL) }
    var porcentaje by rememberSaveable {
        mutableStateOf(evaluacion?.porcentaje?.takeIf { it > 0 }?.let { aCantidad(it.toLong()) }.orEmpty())
    }
    var nota by rememberSaveable {
        mutableStateOf(evaluacion?.nota?.let { aCantidad(it.toLong()) }.orEmpty())
    }
    // Apagar la fecha no olvida la que había, por si se vuelve a encender.
    var conFecha by rememberSaveable { mutableStateOf(evaluacion?.evento != null) }
    var evento by rememberSaveable { mutableStateOf(evaluacion?.evento) }
    var dialogo by remember { mutableStateOf<DialogoEvaluacion?>(null) }

    val pesa = aCentavos(porcentaje)
    val saco = if (nota.isEmpty()) null else aCentavos(nota)
    val pesaValido = pesa <= disponible
    val notaValida = saco == null || saco <= escala.maxima
    val fecha = evento.takeIf { conFecha }
    val horasValidas = fecha == null || fecha.todoElDia || fecha.fin > fecha.inicio
    val nombreDelTipo = stringResource(tipo.nombre)

    PantallaFormulario(
        titulo = if (evaluacion == null) R.string.nueva_evaluacion else R.string.editar_evaluacion,
        valido = pesaValido && notaValida && horasValidas,
        alGuardar = {
            alGuardar(
                Evaluacion(
                    id = evaluacion?.id ?: 0,
                    materiaId = materia.id,
                    nombre = nombre.trim().ifEmpty { nombreDelTipo },
                    tipo = tipo,
                    porcentaje = pesa.toInt(),
                    nota = saco?.toInt(),
                    evento = fecha,
                ),
            )
        },
        alCerrar = alCerrar,
        alBorrar = { dialogo = DialogoEvaluacion.BORRAR }.takeIf { evaluacion != null },
    ) {
        Text(materia.nombre, style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TipoEvaluacion.entries.forEach {
                FilterChip(selected = it == tipo, onClick = { tipo = it }, label = { Text(stringResource(it.nombre)) })
            }
        }
        OutlinedTextField(
            value = nombre,
            onValueChange = { nombre = it },
            label = { Text(stringResource(R.string.nombre_opcional)) },
            placeholder = { Text(nombreDelTipo) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        CampoDecimal(
            porcentaje,
            R.string.porcentaje_materia,
            stringResource(R.string.queda_por_repartir, centesimas(disponible, conDecimal = false)),
            error = !pesaValido,
        ) { porcentaje = it }
        CampoDecimal(
            nota,
            R.string.nota_obtenida,
            stringResource(R.string.ayuda_nota, centesimas(escala.maxima, conDecimal = false)),
            error = !notaValida,
        ) { nota = it }
        Interruptor(R.string.poner_fecha, conFecha) {
            conFecha = it
            if (evento == null) {
                evento = Evento(
                    fecha = hoy,
                    inicio = 8 * 60,
                    fin = 10 * 60,
                    todoElDia = tipo == TipoEvaluacion.ENTREGA,
                    alarma = Alarma(MINUTOS_DEL_DIA),
                    categoria = CategoriaTiempo.ESTUDIO,
                )
            }
        }
        if (fecha != null) {
            Dato(R.string.fecha, fecha.fecha.enEspanol()) { dialogo = DialogoEvaluacion.FECHA }
            Interruptor(R.string.todo_el_dia, fecha.todoElDia) { evento = fecha.copy(todoElDia = it) }
            if (!fecha.todoElDia) {
                Dato(R.string.empieza, horaCorta(fecha.inicio)) { dialogo = DialogoEvaluacion.INICIO }
                Dato(R.string.termina, horaCorta(fecha.fin)) { dialogo = DialogoEvaluacion.FIN }
                if (!horasValidas) {
                    Text(
                        stringResource(R.string.error_horas),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            AlarmaDeEvento(fecha, MINUTOS_DEL_DIA) { evento = fecha.copy(alarma = it) }
        }
    }

    val cerrar = { dialogo = null }
    if (dialogo == DialogoEvaluacion.BORRAR) {
        ConfirmarBorrado(R.string.confirmar_borrar_evaluacion, evaluacion?.nombre.orEmpty(), alBorrar, cerrar)
    }
    if (fecha != null) {
        when (dialogo) {
            DialogoEvaluacion.FECHA -> ElegirFecha(fecha.fecha, cerrar) { evento = fecha.copy(fecha = it) }
            DialogoEvaluacion.INICIO -> ElegirHora(R.string.empieza, fecha.inicio, cerrar) { inicio ->
                // Como en los eventos: al mover el inicio se conserva la duración.
                val duracion = (fecha.fin - fecha.inicio).coerceAtLeast(15)
                evento = fecha.copy(inicio = inicio, fin = (inicio + duracion).coerceAtMost(MINUTOS_DEL_DIA))
            }
            DialogoEvaluacion.FIN -> ElegirHora(R.string.termina, fecha.fin, cerrar) { fin ->
                evento = fecha.copy(fin = if (fin == 0) MINUTOS_DEL_DIA else fin)
            }
            else -> Unit
        }
    }
}

/** Con qué notas califica la universidad y con cuánto se aprueba. */
@Composable
internal fun FormularioEscala(escala: Escala, alGuardar: (Escala) -> Unit, alCerrar: () -> Unit) {
    var maxima by rememberSaveable { mutableStateOf(escala.maxima) }
    var aprueba by rememberSaveable { mutableStateOf(aCantidad(escala.aprueba.toLong())) }
    val minimo = aCentavos(aprueba)
    val valida = minimo in 1..maxima
    PantallaFormulario(
        titulo = R.string.escala_notas,
        valido = valida,
        alGuardar = { alGuardar(Escala(maxima, minimo.toInt())) },
        alCerrar = alCerrar,
    ) {
        TituloCampo(R.string.nota_maxima)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            escalas.forEach {
                FilterChip(
                    selected = it.maxima == maxima,
                    onClick = {
                        maxima = it.maxima
                        aprueba = aCantidad(it.aprueba.toLong())
                    },
                    label = { Text(centesimas(it.maxima, conDecimal = false)) },
                )
            }
        }
        CampoDecimal(aprueba, R.string.nota_para_aprobar, "", error = !valida) { aprueba = it }
        Ayuda(R.string.ayuda_escala)
    }
}

/** Un número con hasta dos decimales. [valor] usa punto, pero se ve con coma. */
@Composable
internal fun CampoDecimal(valor: String, etiqueta: Int, ayuda: String, error: Boolean, alCambiar: (String) -> Unit) {
    OutlinedTextField(
        value = valor.replace('.', ','),
        onValueChange = { alCambiar(limpiarCantidad(it, conDecimales = true)) },
        label = { Text(stringResource(etiqueta)) },
        supportingText = { Text(ayuda) },
        isError = error,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ConfirmarBorrado(pregunta: Int, nombre: String, alBorrar: () -> Unit, alCerrar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(stringResource(pregunta)) },
        text = { Text(nombre) },
        confirmButton = { TextButton(onClick = alBorrar) { Text(stringResource(R.string.borrar)) } },
        dismissButton = { TextButton(onClick = alCerrar) { Text(stringResource(R.string.cancelar)) } },
    )
}
