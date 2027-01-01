package com.agenda.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.ClaseDelDia
import com.agenda.personal.ControlTemporizador
import com.agenda.personal.Elemento
import com.agenda.personal.Entrega
import com.agenda.personal.Horario
import com.agenda.personal.Jornadas
import com.agenda.personal.R
import com.agenda.personal.ResumenDeHoy
import com.agenda.personal.TipoElemento
import com.agenda.personal.apartado
import com.agenda.personal.conAbonos
import com.agenda.personal.conAportes
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.AlmacenRegistros
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.delMes
import com.agenda.personal.duracionCorta
import com.agenda.personal.formato
import com.agenda.personal.porFecha
import com.agenda.personal.porPagar
import com.agenda.personal.rangoCorto
import com.agenda.personal.resumen
import com.agenda.personal.saldo
import com.agenda.personal.totales
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

private const val FILAS_DEL_DESTACADO = 4
private const val DIAS_PROXIMO_EVENTO = 60L

/** El próximo evento o clase, o lo que está pasando ahora. */
@Composable
internal fun ResumenCalendario(almacen: AlmacenEventos, horario: Horario) {
    val ahora = horaActual()
    val hoy = ahora.toLocalDate()
    val eventos = remember(almacen.version, hoy) { almacen.entre(hoy, hoy.plusDays(DIAS_PROXIMO_EVENTO)) }
    val evento = eventos.proximo(ahora)
    val clase = remember(horario, ahora) { horario.proxima(ahora) }
    if (clase != null && (evento == null || clase.empiezaAntesQue(evento))) {
        Nota("${clase.nombre}: ${clase.cuando(hoy)}")
        return
    }
    if (evento == null) {
        Nota(stringResource(R.string.sin_eventos_proximos))
        return
    }
    val horas = if (evento.todoElDia) stringResource(R.string.todo_el_dia) else rangoCorto(evento.inicio, evento.fin)
    Nota("${evento.titulo}: ${cuantoFalta(evento.fecha, hoy).lowercase()}, ${horas.lowercase()}")
}

private fun ClaseDelDia.empiezaAntesQue(evento: Evento) =
    fecha < evento.fecha || (fecha == evento.fecha && !evento.todoElDia && inicio < evento.inicio)

/** Por ejemplo "mañana, 8 – 10am". */
@Composable
internal fun ClaseDelDia.cuando(hoy: LocalDate): String =
    "${cuantoFalta(fecha, hoy).lowercase()}, ${rangoCorto(inicio, fin)}"

internal fun List<Evento>.proximo(ahora: LocalDateTime): Evento? = firstOrNull {
    !it.omitido && it.fecha.atStartOfDay().plusMinutes(if (it.todoElDia) 1440L else it.fin.toLong()) > ahora
}

/** Lo que hay para hoy, igual que en Mi día y en su widget. */
@Composable
internal fun recordarHoy(
    eventos: AlmacenEventos,
    almacen: AlmacenActividades,
    registros: AlmacenRegistros,
    actividades: List<Actividad>,
    control: ControlTemporizador,
    horario: Horario,
): Pair<List<Elemento>, ResumenDeHoy> {
    val ahora = horaActual()
    val hoy = ahora.toLocalDate()
    val deEventos = remember(hoy, eventos.version) { eventos.entre(hoy, hoy) }
    val sueltos = remember(hoy, registros.version, eventos.version) { registros.entre(hoy, hoy) }
    val deActividades = remember(almacen.version) { almacen.registros() }
    val activo = control.activo
    return remember(deEventos, sueltos, deActividades, actividades, activo, ahora, horario) {
        val enMarcha = activo?.finalizar(control.ahora())
        val jornadas = Jornadas(deEventos, actividades, deActividades, sueltos, enMarcha, ahora, horario = horario)
        jornadas.elementos(hoy) to ResumenDeHoy(jornadas.conClases(hoy), ahora)
    }
}

/** Cuánto se cumplió y, si está [destacado], lo que falta. */
@Composable
internal fun ResumenMiDia(
    elementos: List<Elemento>,
    resumen: ResumenDeHoy,
    entregas: List<Entrega>,
    destacado: Boolean,
) {
    val plan = elementos.resumen()
    val porEntregar = entregas.filter { !it.hecha }
    val clases = resumen.enOrden.count { it.clave.tipo == TipoElemento.CLASE }
    if (plan.planeados == 0 && porEntregar.isEmpty() && clases == 0) {
        Nota(stringResource(R.string.widget_dia_vacio))
        return
    }
    if (plan.planeados > 0) {
        Nota(
            "${stringResource(R.string.cumplidos)}: " +
                stringResource(R.string.cumplidos_de, plan.cumplidos, plan.planeados),
        )
    }
    if (!destacado) {
        if (clases > 0) Nota(pluralStringResource(R.plurals.clases_hoy, clases, clases))
        if (porEntregar.isNotEmpty()) Nota("${stringResource(R.string.fechas_limite)}: ${porEntregar.size}")
        return
    }
    val filas = resumen.faltan.map { Fila(it.nombre, it.cuando(resumen), it.color) } +
        porEntregar.map { Fila(it.nombre, stringResource(R.string.fechas_limite), it.color) }
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        filas.take(FILAS_DEL_DESTACADO).forEach { FilaDeInicio(it.nombre, it.detalle, it.color) }
        val sobran = filas.size - FILAS_DEL_DESTACADO
        if (sobran > 0) Nota(stringResource(R.string.widget_y_mas, sobran))
    }
}

private class Fila(val nombre: String, val detalle: String, val color: ColorEvento)

/** Una línea de un módulo destacado. */
@Composable
internal fun FilaDeInicio(nombre: String, detalle: String, color: ColorEvento) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(10.dp)
                .background(color.borde.visible, CircleShape),
        )
        Text(
            nombre,
            Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
        Nota(detalle)
    }
}

@Composable
private fun Elemento.cuando(resumen: ResumenDeHoy): String {
    val horas = programado
    return when {
        resumen.esAhora(this) -> stringResource(R.string.widget_ahora)
        horas != null -> rangoCorto(horas.inicio, horas.fin)
        clave.tipo == TipoElemento.EVENTO -> stringResource(R.string.todo_el_dia)
        else -> estimadoSegundos?.let(::duracionCorta) ?: stringResource(R.string.sin_hora_fija)
    }
}

@Composable
internal fun ResumenActividades(actividades: List<Actividad>, resumen: ResumenDeHoy, enMarcha: Actividad?) {
    val faltan = resumen.faltan.count { it.clave.tipo == TipoElemento.ACTIVIDAD }
    Nota(
        when {
            enMarcha != null -> stringResource(R.string.actividad_en_marcha, enMarcha.nombre)
            actividades.isEmpty() -> stringResource(R.string.actividades_vacio)
            faltan == 0 -> stringResource(R.string.actividades_al_dia)
            else -> pluralStringResource(R.plurals.te_faltan, faltan, faltan)
        },
    )
}

/** Quien la use debe comprobar antes el bloqueo: muestra dinero. */
@Composable
internal fun ResumenFinanzas(almacen: AlmacenFinanzas, hoy: LocalDate) {
    val movimientos = remember(almacen.version) { almacen.movimientos() }
    if (movimientos.isEmpty()) {
        Nota(stringResource(R.string.finanzas_vacio))
        return
    }
    val apartado = remember(almacen.version) { almacen.metas().conAportes(almacen.aportes()).apartado() }
    val saldo = almacen.moneda.formato(movimientos.saldo() - apartado)
    val gastos = almacen.moneda.formato(movimientos.delMes(YearMonth.from(hoy)).totales().gastos)
    Nota("${stringResource(R.string.saldo_disponible)}: $saldo")
    Nota(stringResource(R.string.gastado_este_mes, gastos))
}

/** Lo apartado y la meta que está más cerca de completarse. También muestra dinero. */
@Composable
internal fun ResumenAhorro(almacen: AlmacenFinanzas) {
    val metas = remember(almacen.version) { almacen.metas().conAportes(almacen.aportes()).filterNot { it.comprada } }
    if (metas.isEmpty()) {
        Nota(stringResource(R.string.ahorro_vacio))
        return
    }
    Nota("${stringResource(R.string.apartado_en_metas)}: ${almacen.moneda.formato(metas.apartado())}")
    val primera = metas.maxBy { it.parte }
    val falta = if (primera.alcanzada) {
        stringResource(R.string.meta_alcanzada)
    } else {
        stringResource(R.string.faltan, almacen.moneda.formato(primera.falta)).lowercase()
    }
    Nota("${primera.meta.nombre}: $falta")
    Barra(primera.parte, colorSaldo)
}

/** Cuánto te deben, cuánto debes y lo próximo que se paga. También muestra dinero. */
@Composable
internal fun ResumenDeudas(almacen: AlmacenFinanzas, hoy: LocalDate) {
    val deudas = remember(almacen.version) {
        almacen.deudas().conAbonos(almacen.movimientos()).filter { it.pendiente }.porFecha()
    }
    if (deudas.isEmpty()) {
        Nota(stringResource(R.string.deudas_vacio))
        return
    }
    SentidoDeuda.entries.forEach { sentido ->
        val total = deudas.porPagar(sentido)
        if (total > 0) Nota("${stringResource(sentido.nombre)}: ${almacen.moneda.formato(total)}")
    }
    val proxima = deudas.first().deuda
    proxima.vence?.let { Nota("${proxima.persona}: ${cuandoVence(it, hoy).lowercase()}") }
}
