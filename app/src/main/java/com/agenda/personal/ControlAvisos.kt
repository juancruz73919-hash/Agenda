package com.agenda.personal

import android.content.res.Resources
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AjustesAvisos
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenAvisos
import com.agenda.personal.datos.AlmacenCuentas
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.Aviso
import com.agenda.personal.datos.ClaveAviso
import com.agenda.personal.datos.Cuenta
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.Recordatorio
import com.agenda.personal.datos.SEPARADOR_MONTO
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.datos.TipoAviso
import com.agenda.personal.datos.TipoRecordatorio
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Lo que hace el sistema por los avisos: despertar la app a una hora y mostrar la notificación. */
interface SistemaAvisos {
    fun programar(cuando: Instant)
    fun cancelar()
    fun mostrar(aviso: Aviso)
}

/**
 * Decide qué avisar y cuándo. Solo hay una alarma del sistema, la del próximo aviso: al sonar se
 * muestra lo que venció y se programa el siguiente. Se usa siempre desde el hilo principal.
 *
 * Todo se compara en hora local, que es como la persona la escribió: una alarma de las 7am suena a
 * las 7am de donde esté el celular.
 */
class ControlAvisos(
    private val eventos: AlmacenEventos,
    private val actividades: AlmacenActividades,
    private val finanzas: AlmacenFinanzas,
    private val historial: AlmacenAvisos,
    private val ajustes: AjustesAvisos,
    private val sistema: SistemaAvisos,
    private val recursos: Resources,
    private val enMarcha: () -> Long?,
    private val ocultarMontos: () -> Boolean = { false },
    private val reloj: () -> Instant = Instant::now,
    private val zona: () -> ZoneId = ZoneId::systemDefault,
    private val bienestar: RecordatoriosBienestar? = null,
    private val cuentas: AlmacenCuentas? = null,
    /** El resumen de la semana que empieza ese domingo. */
    private val resumenSemanal: ((domingo: LocalDate) -> ResumenSemanal)? = null,
) {
    /**
     * Muestra lo que venció desde la última revisión y programa lo siguiente. Se puede llamar las
     * veces que haga falta: al sonar la alarma, al abrir la app, tras reiniciar o cambiar la hora.
     */
    fun revisar() {
        val ahora = ahora()
        val desde = ajustes.revisado ?: ahora
        if (ajustes.actuales.activas) {
            vencidos(desde, ahora).sortedBy { it.momento }.forEach {
                if (historial.agregar(it)) sistema.mostrar(if (ocultarMontos()) it.sinMonto() else it)
            }
        }
        ajustes.revisado = ahora
        programar(ahora)
    }

    /**
     * Hace un [cambio] en eventos, actividades, pagos fijos, deudas, cuentas regresivas, recordatorios o ajustes
     * y reprograma. Lo que ya había pasado antes del cambio no avisa: poner a las 8pm una alarma de las 7am
     * empieza a contar mañana.
     */
    fun <T> cambiar(cambio: () -> T): T {
        revisar()
        val resultado = cambio()
        val ahora = ahora()
        ajustes.revisado = ahora
        programar(ahora)
        return resultado
    }

    /** Marca la actividad como hecha desde su notificación, si todavía existe. */
    fun marcarHecha(actividadId: Long, dia: LocalDate) {
        if (actividades.todas().any { it.id == actividadId }) {
            actividades.marcar(actividadId, dia, Marca.HECHO)
        }
    }

    private fun ahora(): LocalDateTime = LocalDateTime.ofInstant(reloj(), zona())

    /** Los avisos entre [desde] y [ahora] que aún sirven, por si el celular estuvo apagado. */
    private fun vencidos(desde: LocalDateTime, ahora: LocalDateTime): List<Aviso> {
        val hoy = ahora.toLocalDate()
        fun vencio(momento: LocalDateTime?) = momento != null && momento > desde && momento <= ahora

        val deEventos = eventos.conAlarma(hoy)
            .filter { vencio(it.momentoDelAviso()) && ahora < it.termina() }
            .map { Aviso(TipoAviso.EVENTO, it.id, it.momentoDelAviso()!!, it.titulo, cuando(it, hoy)) }

        val registros = actividades.registros()
        val pendientes = actividades.todas().filter {
            it.pendiente(hoy, registros[it.id].orEmpty()) && it.id != enMarcha()
        }
        val deActividades = pendientes.filter { vencio(it.momentoDelAviso(hoy)) }.map {
            val racha = it.rachas(registros[it.id].orEmpty(), hoy).currentStreak
            Aviso(TipoAviso.ACTIVIDAD, it.id, it.momentoDelAviso(hoy)!!, it.nombre, teToca(racha))
        }

        val resumen = ajustes.actuales.pendientes
        val deResumen = if (resumen.activa && pendientes.isNotEmpty() && vencio(resumen.en(hoy))) {
            listOf(resumenDe(pendientes, resumen.en(hoy)))
        } else {
            emptyList()
        }

        // Desde hoy: avisar de un cobro que ya pasó no sirve. Se ve como vencido en Finanzas.
        val deCobros = cobrosPorAvisar(hoy).flatMap { (pago, cobros) ->
            cobros.takeWhile { it.second <= ahora }.filter { vencio(it.second) }.map { (cobro, momento) ->
                Aviso(TipoAviso.PAGO, pago.id, momento, pago.nombre, seCobra(pago, cobro, hoy))
            }
        }
        val deDeudas = deudasPorAvisar().filter { vencio(it.second) }.map { (estado, momento) ->
            Aviso(TipoAviso.DEUDA, estado.deuda.id, momento, tituloDe(estado), sePaga(estado, hoy))
        }
        // Del agua se avisa una vez aunque se hayan pasado varias horas con el celular apagado.
        val deBienestar = bienestar?.activos().orEmpty().mapNotNull { recordatorio ->
            recordatorio.momentos(hoy).lastOrNull(::vencio)
                ?.takeUnless { bienestar?.cumplido(recordatorio.tipo, hoy) == true }
                ?.let { recordar(recordatorio.tipo, it) }
        }
        // Si se pasaron varios avisos de una cuenta solo sale el último, que dice lo que falta hoy.
        val deCuentas = cuentas?.todas().orEmpty().mapNotNull { cuenta ->
            cuenta.momentosDeAviso(hoy)
                .lastOrNull { (dia, momento) -> vencio(momento) && cuenta.empieza(dia).let { it == null || ahora < it } }
                ?.let { (dia, momento) -> Aviso(TipoAviso.CUENTA, cuenta.id, momento, cuenta.titulo, falta(cuenta, dia, hoy)) }
        }
        // Si el celular estuvo apagado el domingo, el resumen sirve igual los días siguientes.
        val domingo = hoy.inicioDeSemana()
        val deSemana = ajustes.actuales.semanal.takeIf { it.activa }?.en(domingo)?.takeIf(::vencio)
            ?.let { momento -> resumenSemanal?.invoke(domingo.minusWeeks(1))?.takeIf { it.hayAlgo }?.let { momento to it } }
            ?.let { (momento, semana) ->
                val titulo = recursos.getString(R.string.semana_titulo)
                Aviso(TipoAviso.SEMANA, 0, momento, titulo, semana.enTexto(recursos))
            }
        return deEventos + deActividades + deResumen + deCobros + deDeudas + deBienestar + deCuentas +
            listOfNotNull(deSemana)
    }

    /** Los pagos con aviso y sus cobros sin resolver desde [hoy], cada uno con el momento de avisar. */
    private fun cobrosPorAvisar(hoy: LocalDate): List<Pair<PagoFijo, Sequence<Pair<LocalDate, LocalDateTime>>>> {
        val resueltos = finanzas.cobrosResueltos()
        return finanzas.pagosFijos().filter { it.alarma?.activa == true }.map { pago ->
            pago to pago.cobrosDesde(hoy)
                .filter { it !in resueltos[pago.id].orEmpty() }
                .map { it to pago.momentoDelAviso(it)!! }
        }
    }

    /** Las deudas con aviso que siguen pendientes, cada una con el momento de avisar. */
    private fun deudasPorAvisar(): List<Pair<EstadoDeuda, LocalDateTime>> {
        val conAviso = finanzas.deudas().filter { it.momentoDelAviso() != null }
        if (conAviso.isEmpty()) return emptyList()
        return conAviso.conAbonos(finanzas.movimientos()).filter { it.pendiente }
            .map { it to it.deuda.momentoDelAviso()!! }
    }

    private fun programar(ahora: LocalDateTime) {
        val proximo = if (ajustes.actuales.activas) proximo(ahora) else null
        if (proximo == null) sistema.cancelar() else sistema.programar(proximo.instante(zona(), reloj()))
    }

    private fun proximo(ahora: LocalDateTime): LocalDateTime? {
        val hoy = ahora.toLocalDate()
        // Al viajar al oeste una hora puede volver a pasar. Lo ya avisado no se programa otra vez.
        val avisados = historial.todos().mapTo(HashSet()) { it.clave }
        fun falta(tipo: TipoAviso, origen: Long, momento: LocalDateTime) =
            momento > ahora && ClaveAviso(tipo, origen, momento) !in avisados

        val deEventos = eventos.conAlarma(hoy).mapNotNull { evento ->
            evento.momentoDelAviso()?.takeIf { falta(TipoAviso.EVENTO, evento.id, it) }
        }
        val lista = actividades.todas()
        // En ocho días cabe cualquier combinación de días, aunque la hora de hoy ya haya pasado.
        val dias = List(8) { hoy.plusDays(it.toLong()) }
        val deActividades = lista.mapNotNull { actividad ->
            dias.firstNotNullOfOrNull { dia ->
                actividad.momentoDelAviso(dia)?.takeIf { falta(TipoAviso.ACTIVIDAD, actividad.id, it) }
            }
        }
        val resumen = ajustes.actuales.pendientes.takeIf { it.activa && lista.isNotEmpty() }
        val deResumen = resumen?.let {
            dias.map(it::en).firstOrNull { momento -> falta(TipoAviso.PENDIENTES, 0, momento) }
        }
        val deCobros = cobrosPorAvisar(hoy).map { (pago, cobros) ->
            cobros.map { it.second }.first { falta(TipoAviso.PAGO, pago.id, it) }
        }
        val deBienestar = bienestar?.activos().orEmpty().mapNotNull { recordatorio ->
            dias.firstNotNullOfOrNull { dia ->
                recordatorio.momentos(dia).firstOrNull { falta(TipoAviso.BIENESTAR, recordatorio.tipo.codigo, it) }
            }
        }
        val deDeudas = deudasPorAvisar()
            .mapNotNull { (estado, momento) -> momento.takeIf { falta(TipoAviso.DEUDA, estado.deuda.id, it) } }
        val deCuentas = cuentas?.todas().orEmpty().mapNotNull { cuenta ->
            cuenta.momentosDeAviso(hoy).map { it.second }.firstOrNull { falta(TipoAviso.CUENTA, cuenta.id, it) }
        }
        val deSemana = ajustes.actuales.semanal.takeIf { it.activa && resumenSemanal != null }?.let { semanal ->
            dias.filter { it.dayOfWeek == DayOfWeek.SUNDAY }.map(semanal::en)
                .firstOrNull { falta(TipoAviso.SEMANA, 0, it) }
        }
        return (
            deEventos + deActividades + listOfNotNull(deResumen, deSemana) + deCobros + deDeudas + deBienestar +
                deCuentas
            ).minOrNull()
    }

    private fun Recordatorio.momentos(dia: LocalDate) = minutos(dia).map { dia.atStartOfDay().plusMinutes(it.toLong()) }

    private fun recordar(tipo: TipoRecordatorio, momento: LocalDateTime): Aviso {
        val (titulo, texto) = when (tipo) {
            TipoRecordatorio.AGUA -> R.string.recordar_agua to R.string.recordar_agua_texto
            TipoRecordatorio.SUENO -> R.string.recordar_sueno to R.string.recordar_sueno_texto
            TipoRecordatorio.EJERCICIO -> R.string.recordar_ejercicio to R.string.recordar_ejercicio_texto
            TipoRecordatorio.DESAYUNO -> R.string.recordar_desayuno to R.string.recordar_comida_texto
            TipoRecordatorio.ALMUERZO -> R.string.recordar_almuerzo to R.string.recordar_comida_texto
            TipoRecordatorio.CENA -> R.string.recordar_cena to R.string.recordar_comida_texto
        }
        return Aviso(TipoAviso.BIENESTAR, tipo.codigo, momento, recursos.getString(titulo), recursos.getString(texto))
    }

    private fun nombreDe(dia: LocalDate, hoy: LocalDate): String = when (dia) {
        hoy -> recursos.getString(R.string.hoy)
        hoy.plusDays(1) -> recursos.getString(R.string.manana)
        else -> dia.enEspanol()
    }

    private fun seCobra(pago: PagoFijo, cobro: LocalDate, hoy: LocalDate): String {
        val dia = when (cobro) {
            hoy -> recursos.getString(R.string.se_cobra_hoy)
            hoy.plusDays(1) -> recursos.getString(R.string.se_cobra_manana)
            else -> recursos.getString(R.string.se_cobra_el, cobro.enEspanol().lowercase())
        }
        return "${finanzas.moneda.formato(pago.centavos)}$SEPARADOR_MONTO$dia"
    }

    private fun falta(cuenta: Cuenta, dia: LocalDate, hoy: LocalDate): String {
        val estado = EstadoCuenta(cuenta, dia, hoy)
        val hora = cuenta.minuto?.let { ", ${horaCorta(it)}" }.orEmpty()
        return when (estado.faltan) {
            0 -> recursos.getString(R.string.cuenta_es_hoy) + hora
            1 -> recursos.getString(R.string.cuenta_es_manana) + hora
            else -> recursos.getString(R.string.cuenta_faltan, recursos.cuantoFalta(estado.faltan), estado.cuando())
        }
    }

    private fun tituloDe(estado: EstadoDeuda): String {
        val texto = if (estado.deuda.sentido == SentidoDeuda.ME_DEBEN) R.string.cobrar_a else R.string.pagar_a
        return recursos.getString(texto, estado.deuda.persona)
    }

    private fun sePaga(estado: EstadoDeuda, hoy: LocalDate): String {
        val vence = estado.deuda.vence!!
        val dia = when {
            vence == hoy -> recursos.getString(R.string.vence_hoy)
            vence == hoy.plusDays(1) -> recursos.getString(R.string.vence_manana)
            vence < hoy -> recursos.getString(R.string.vencio_el, vence.enEspanol().lowercase())
            else -> recursos.getString(R.string.vence_el, vence.enEspanol().lowercase())
        }
        return "${finanzas.moneda.formato(estado.resta)}$SEPARADOR_MONTO$dia"
    }

    private fun cuando(evento: Evento, hoy: LocalDate): String {
        val dia = nombreDe(evento.fecha, hoy)
        val horas = if (evento.todoElDia) {
            recursos.getString(R.string.todo_el_dia).lowercase()
        } else {
            rangoCorto(evento.inicio, evento.fin)
        }
        return "$dia, $horas"
    }

    private fun teToca(racha: Int): String =
        if (racha == 0) {
            recursos.getString(R.string.hoy_te_toca)
        } else {
            val dias = recursos.getQuantityString(R.plurals.dias_racha, racha, racha)
            recursos.getString(R.string.hoy_te_toca_racha, dias)
        }

    private fun resumenDe(pendientes: List<Actividad>, momento: LocalDateTime) = Aviso(
        tipo = TipoAviso.PENDIENTES,
        origen = 0,
        momento = momento,
        titulo = recursos.getQuantityString(R.plurals.te_faltan, pendientes.size, pendientes.size),
        texto = pendientes.joinToString { it.nombre },
    )
}
