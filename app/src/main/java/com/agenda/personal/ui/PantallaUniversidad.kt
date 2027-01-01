package com.agenda.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.ControlAvisos
import com.agenda.personal.EstadoMateria
import com.agenda.personal.FechaEvaluacion
import com.agenda.personal.Horario
import com.agenda.personal.R
import com.agenda.personal.Situacion
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.centesimas
import com.agenda.personal.datos.AlmacenHorario
import com.agenda.personal.datos.AlmacenUniversidad
import com.agenda.personal.datos.Escala
import com.agenda.personal.datos.Evaluacion
import com.agenda.personal.datos.Evento
import com.agenda.personal.diasDeLaSemana
import com.agenda.personal.fechaCorta
import com.agenda.personal.nombreDelPeriodo
import com.agenda.personal.periodo
import com.agenda.personal.promedio
import com.agenda.personal.proximas
import com.agenda.personal.rangoCorto
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private const val MAX_PROXIMAS = 5

@Composable
private fun recordarMaterias(almacen: AlmacenUniversidad): List<EstadoMateria> = remember(almacen.version) {
    val evaluaciones = almacen.evaluaciones().groupBy { it.materiaId }
    val escala = almacen.escala()
    almacen.materias().map { EstadoMateria(it, evaluaciones[it.id].orEmpty(), escala) }
}

/** El periodo más nuevo que no sea futuro o, si todos lo son, el primero de ellos. */
private fun List<EstadoMateria>.periodoInicial(hoy: LocalDate): Int {
    val periodos = map { it.materia.periodo }
    return periodos.filter { it <= hoy.periodo() }.maxOrNull() ?: periodos.minOrNull() ?: hoy.periodo()
}

/** Lo que dice la tarjeta de Inicio: el promedio, la próxima clase y la próxima fecha. */
@Composable
internal fun ResumenUniversidad(almacen: AlmacenUniversidad, horario: Horario, hoy: LocalDate) {
    val materias = recordarMaterias(almacen)
    if (materias.isEmpty()) {
        Nota(stringResource(R.string.universidad_vacio))
        return
    }
    val periodo = materias.periodoInicial(hoy)
    val promedio = materias.filter { it.materia.periodo == periodo }.promedio()
    Nota(stringResource(R.string.promedio_de, nombreDelPeriodo(periodo), promedio.enTexto()))
    ProximaClase(horario, hoy)
    materias.proximas(hoy).firstOrNull()?.let {
        Nota("${it.evaluacion.nombre} · ${it.materia.nombre}: ${cuantoFalta(it.evento.fecha, hoy).lowercase()}")
    }
}

@Composable
private fun ProximaClase(horario: Horario, hoy: LocalDate) {
    val ahora = horaActual()
    remember(horario, ahora) { horario.proxima(ahora) }?.let { Nota("${it.nombre}: ${it.cuando(hoy)}") }
}

/** Las materias de un periodo, su promedio y las fechas que vienen. */
@Composable
internal fun PantallaUniversidad(
    almacen: AlmacenUniversidad,
    horario: Horario,
    almacenHorario: AlmacenHorario,
    alAbrirClase: (Long, LocalDate) -> Unit,
    avisos: ControlAvisos,
    hoy: LocalDate,
    pedirPermiso: () -> Unit,
    alCerrar: () -> Unit,
    resumenEstudio: @Composable (materiaId: Long) -> Unit,
    estudio: @Composable (materiaId: Long, alCerrar: () -> Unit) -> Unit,
) {
    val materias = recordarMaterias(almacen)
    val escala = remember(almacen.version) { almacen.escala() }
    var elegido by rememberSaveable { mutableStateOf<Int?>(null) }
    var abierta by rememberSaveable { mutableStateOf<Long?>(null) }
    var creando by rememberSaveable { mutableStateOf(false) }
    var enEscala by rememberSaveable { mutableStateOf(false) }
    var enHorario by rememberSaveable { mutableStateOf(false) }
    var llegadas by rememberSaveable { mutableStateOf(0) }

    AlLlegar(TipoHallazgo.MATERIA) { pedido ->
        abierta = pedido.id
        enHorario = false
        llegadas++ // Cierra lo que estuviera abierto dentro de la materia.
        elegido = materias.find { it.materia.id == pedido.id }?.materia?.periodo // Para que al cerrarla se vea en su semestre.
    }

    val periodos = materias.map { it.materia.periodo }.distinct().sorted()
    val periodo = elegido?.takeIf { it in periodos } ?: materias.periodoInicial(hoy)

    if (creando) {
        FormularioMateria(
            materia = null,
            periodoInicial = periodo,
            alGuardar = {
                almacen.guardarMateria(it)
                elegido = it.periodo
                creando = false
            },
            alBorrar = {},
            alCerrar = { creando = false },
        )
        return
    }
    if (enEscala) {
        FormularioEscala(
            escala = escala,
            alGuardar = {
                almacen.cambiarEscala(it)
                enEscala = false
            },
            alCerrar = { enEscala = false },
        )
        return
    }
    val detalle = materias.find { it.materia.id == abierta }
    if (detalle != null) {
        key(llegadas) {
            DetalleMateria(
                detalle, almacen, horario, almacenHorario, alAbrirClase, avisos, hoy, pedirPermiso, resumenEstudio, estudio,
            ) { abierta = null }
        }
        return
    }
    if (enHorario) {
        val suyas = materias.map { it.materia }.filter { it.periodo == periodo }
        PantallaHorario(horario, almacenHorario, suyas, periodo) { enHorario = false }
        return
    }

    SubPantalla(R.string.universidad, alCerrar, R.string.nueva_materia, { creando = true }) {
        if (materias.isEmpty()) {
            Text(
                stringResource(R.string.sin_materias),
                Modifier.padding(20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val posicion = periodos.indexOf(periodo)
            Navegador(nombreDelPeriodo(periodo), posicion > 0, posicion < periodos.lastIndex) {
                elegido = periodos[posicion + it.toInt()]
            }
            val suyas = materias.filter { it.materia.periodo == periodo }
            Tarjeta {
                Dato(R.string.promedio_periodo, suyas.promedio())
                if (periodos.size > 1) Dato(R.string.promedio_acumulado, materias.promedio())
                Nota(stringResource(R.string.ayuda_promedio), Modifier.padding(top = 4.dp))
            }
            TarjetaTocable({ enHorario = true }) {
                Text(stringResource(R.string.horario), style = MaterialTheme.typography.titleMedium)
                if (suyas.any { estado -> horario.clases.any { it.materiaId == estado.materia.id } }) {
                    ProximaClase(horario, hoy)
                } else {
                    Nota(stringResource(R.string.horario_vacio))
                }
            }
            val proximas = materias.proximas(hoy)
            if (proximas.isNotEmpty()) {
                Encabezado(R.string.proximas_fechas)
                Tarjeta {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        proximas.take(MAX_PROXIMAS).forEach { Proxima(it, hoy) { abierta = it.materia.id } }
                    }
                }
            }
            Encabezado(R.string.materias)
            suyas.forEach { TarjetaTocable({ abierta = it.materia.id }) { ResumenMateria(it) } }
        }
        TarjetaTocable({ enEscala = true }) {
            Text(stringResource(R.string.escala_notas), style = MaterialTheme.typography.titleSmall)
            Nota(escala.enTexto())
        }
    }
}

@Composable
private fun Encabezado(texto: Int) = TituloDeLista(stringResource(texto))

@Composable
private fun Dato(etiqueta: Int, promedio: Int?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(etiqueta), Modifier.weight(1f))
        Text(promedio.enTexto(), style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun Proxima(entrega: FechaEvaluacion, hoy: LocalDate, alTocar: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = alTocar)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(10.dp).background(entrega.materia.color.borde, CircleShape))
        Column(Modifier.weight(1f)) {
            Text("${entrega.evaluacion.nombre} · ${entrega.materia.nombre}")
            Nota(entrega.evento.cuando())
        }
        Text(
            cuantoFalta(entrega.evento.fecha, hoy),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun ResumenMateria(estado: EstadoMateria) {
    val materia = estado.materia
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(materia.nombre, style = MaterialTheme.typography.titleMedium)
                Nota(pluralStringResource(R.plurals.creditos, materia.creditos, materia.creditos))
            }
            Text(estado.promedio.enTexto(), style = MaterialTheme.typography.headlineSmall)
        }
        AvanceMateria(estado)
    }
}

/** Cuánto se ha calificado y qué falta para aprobar. */
@Composable
private fun AvanceMateria(estado: EstadoMateria) {
    Barra(estado.evaluado / 10_000f, estado.materia.color.borde)
    Nota(stringResource(R.string.evaluado, centesimas(estado.evaluado, conDecimal = false)))
    Text(estado.situacion.enTexto(estado.escala), style = MaterialTheme.typography.bodyMedium)
}

/** Una materia con todo lo que se califica en ella. */
@Composable
private fun DetalleMateria(
    estado: EstadoMateria,
    almacen: AlmacenUniversidad,
    horario: Horario,
    almacenHorario: AlmacenHorario,
    alAbrirClase: (Long, LocalDate) -> Unit,
    avisos: ControlAvisos,
    hoy: LocalDate,
    pedirPermiso: () -> Unit,
    resumenEstudio: @Composable (materiaId: Long) -> Unit,
    estudio: @Composable (materiaId: Long, alCerrar: () -> Unit) -> Unit,
    alCerrar: () -> Unit,
) {
    val materia = estado.materia
    var editando by rememberSaveable { mutableStateOf(false) }
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es una nueva.
    var estudiando by rememberSaveable { mutableStateOf(false) }
    var enClases by rememberSaveable { mutableStateOf(false) }

    if (editando) {
        FormularioMateria(
            materia = materia,
            periodoInicial = materia.periodo,
            alGuardar = {
                avisos.cambiar { almacen.guardarMateria(it) }
                editando = false
            },
            alBorrar = {
                avisos.cambiar { almacen.borrarMateria(materia.id) }
                alCerrar()
            },
            alCerrar = { editando = false },
        )
        return
    }
    val formulario = enFormulario
    if (formulario != null) {
        FormularioEvaluacion(
            evaluacion = estado.evaluaciones.find { it.id == formulario },
            materia = materia,
            escala = estado.escala,
            disponible = estado.disponible(salvo = formulario),
            hoy = hoy,
            alGuardar = {
                avisos.cambiar { almacen.guardarEvaluacion(it) }
                if (it.evento?.alarma?.activa == true) pedirPermiso()
                enFormulario = null
            },
            alBorrar = {
                avisos.cambiar { almacen.borrarEvaluacion(formulario) }
                enFormulario = null
            },
            alCerrar = { enFormulario = null },
        )
        return
    }

    if (enClases) {
        PantallaAsistencia(materia, horario, almacenHorario, hoy, alAbrirClase) { enClases = false }
        return
    }
    if (estudiando) {
        estudio(materia.id) { estudiando = false }
        return
    }

    SubPantalla(R.string.materia, alCerrar, R.string.nueva_evaluacion, { enFormulario = 0 }) {
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(materia.nombre, style = MaterialTheme.typography.titleLarge)
                        val creditos = pluralStringResource(R.plurals.creditos, materia.creditos, materia.creditos)
                        Nota("${nombreDelPeriodo(materia.periodo)} · $creditos")
                    }
                    Text(estado.promedio.enTexto(), style = MaterialTheme.typography.headlineMedium)
                    IconButton(onClick = { editando = true }) {
                        Icon(
                            painterResource(R.drawable.ic_editar),
                            stringResource(R.string.editar_materia),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                AvanceMateria(estado)
            }
        }
        TarjetaTocable({ enClases = true }) {
            Text(stringResource(R.string.clases_y_faltas), style = MaterialTheme.typography.titleMedium)
            val suyas = horario.clases.filter { it.materiaId == materia.id }.sortedBy { diasDeLaSemana.indexOf(it.dia) }
            if (suyas.isEmpty()) {
                Nota(stringResource(R.string.horario_vacio))
            } else {
                suyas.forEach { Nota("${it.dia.enEspanol()}, ${it.horasYSalon()}") }
                TextoAsistencia(remember(horario, materia) { horario.asistencia(materia) })
            }
        }
        val sinRepartir = estado.disponible(salvo = 0)
        if (estado.evaluaciones.isEmpty()) {
            Text(
                stringResource(R.string.sin_evaluaciones),
                Modifier.padding(20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (sinRepartir > 0 && !estado.terminada) {
            Nota(
                stringResource(R.string.sin_repartir, centesimas(sinRepartir, conDecimal = false)),
                Modifier.padding(horizontal = 4.dp),
            )
        }
        estado.evaluaciones.forEach { evaluacion ->
            TarjetaTocable({ enFormulario = evaluacion.id }) { FilaEvaluacion(evaluacion, hoy) }
        }
        TarjetaTocable({ estudiando = true }) {
            Text(stringResource(R.string.estudio), style = MaterialTheme.typography.titleMedium)
            resumenEstudio(materia.id)
        }
    }
}

@Composable
private fun FilaEvaluacion(evaluacion: Evaluacion, hoy: LocalDate) {
    val evento = evaluacion.evento
    val nota = evaluacion.nota
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(evaluacion.nombre, style = MaterialTheme.typography.titleMedium)
            val porcentaje = if (evaluacion.porcentaje == 0) {
                stringResource(R.string.sin_porcentaje)
            } else {
                "${centesimas(evaluacion.porcentaje, conDecimal = false)} %"
            }
            Nota("${stringResource(evaluacion.tipo.nombre)} · $porcentaje")
            if (evento != null) Nota(evento.cuando())
        }
        if (nota != null) {
            Text(centesimas(nota), style = MaterialTheme.typography.titleLarge)
        } else {
            Text(
                when {
                    evento == null -> stringResource(R.string.sin_nota)
                    evento.fecha < hoy -> stringResource(R.string.falta_nota)
                    else -> cuantoFalta(evento.fecha, hoy)
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** Por ejemplo "Jue 31 Dic 2026, 8 – 10am". */
private fun Evento.cuando(): String =
    fecha.fechaCorta() + if (todoElDia) "" else ", ${rangoCorto(inicio, fin)}"

@Composable
internal fun cuantoFalta(fecha: LocalDate, hoy: LocalDate): String =
    when (val dias = ChronoUnit.DAYS.between(hoy, fecha).toInt()) {
        0 -> stringResource(R.string.hoy)
        1 -> stringResource(R.string.manana)
        else -> pluralStringResource(R.plurals.en_dias, dias, dias)
    }

@Composable
private fun Int?.enTexto(): String = if (this == null) stringResource(R.string.sin_promedio) else centesimas(this)

@Composable
private fun Escala.enTexto(): String =
    stringResource(R.string.escala_resumen, centesimas(maxima, conDecimal = false), centesimas(aprueba))

@Composable
private fun Situacion.enTexto(escala: Escala): String = when (this) {
    Situacion.SinNotas -> stringResource(R.string.materia_sin_notas, centesimas(escala.aprueba))
    Situacion.Aprobada -> stringResource(R.string.materia_aprobada)
    Situacion.Perdida -> stringResource(R.string.materia_perdida)
    Situacion.Asegurada -> stringResource(R.string.materia_asegurada)
    Situacion.NoAlcanza -> stringResource(R.string.materia_no_alcanza, centesimas(escala.aprueba))
    is Situacion.Necesita ->
        stringResource(R.string.materia_necesita, centesimas(nota), centesimas(porcentaje, conDecimal = false))
}
