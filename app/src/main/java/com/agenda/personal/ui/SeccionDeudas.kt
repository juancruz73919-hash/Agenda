package com.agenda.personal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.EstadoDeuda
import com.agenda.personal.Moneda
import com.agenda.personal.R
import com.agenda.personal.aCantidad
import com.agenda.personal.aCentavos
import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.CuentaDinero
import com.agenda.personal.datos.Deuda
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.enEspanol
import com.agenda.personal.fechaCorta
import com.agenda.personal.formato
import com.agenda.personal.porFecha
import com.agenda.personal.porPagar
import java.time.LocalDate
import java.util.UUID

/** Quién le debe a la persona y a quién le debe ella; al final, lo que ya se pagó. */
@Composable
internal fun SeccionDeudas(
    deudas: List<EstadoDeuda>,
    moneda: Moneda,
    hoy: LocalDate,
    alIr: (LugarFinanzas) -> Unit,
) {
    if (deudas.isEmpty()) {
        Column {
            AbrirSimulador(alIr, Modifier.padding(start = 16.dp, top = 8.dp))
            Vacio(stringResource(R.string.sin_deudas))
        }
        return
    }
    val (pendientes, terminadas) = deudas.partition { it.pendiente }
    Lista {
        SentidoDeuda.entries.forEach { sentido ->
            val suyas = pendientes.filter { it.deuda.sentido == sentido }.porFecha()
            Tarjeta {
                Text(stringResource(sentido.nombre), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(moneda.formato(suyas.porPagar(sentido)), style = MaterialTheme.typography.headlineMedium)
                suyas.forEach { estado ->
                    HorizontalDivider(
                        Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    FilaDeuda(estado, moneda, hoy, { alIr(LugarFinanzas.Deuda(estado.deuda.id)) }) {
                        alIr(LugarFinanzas.Abonar(estado.deuda.id))
                    }
                }
            }
        }
        AbrirSimulador(alIr, Modifier.padding(start = 4.dp))
        if (terminadas.isNotEmpty()) {
            Tarjeta {
                Titulo(R.string.deudas_terminadas)
                terminadas.forEach {
                    Renglon(it.deuda.persona, moneda.formato(it.deuda.centavos)) {
                        alIr(LugarFinanzas.Deuda(it.deuda.id))
                    }
                }
            }
        }
    }
}

@Composable
private fun AbrirSimulador(alIr: (LugarFinanzas) -> Unit, modifier: Modifier) {
    OutlinedButton(onClick = { alIr(LugarFinanzas.Simulador) }, modifier) {
        Text(stringResource(R.string.simular_deuda))
    }
}

@Composable
private fun FilaDeuda(
    estado: EstadoDeuda,
    moneda: Moneda,
    hoy: LocalDate,
    alAbrir: () -> Unit,
    alAbonar: () -> Unit,
) {
    val deuda = estado.deuda
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = alAbrir)
            .padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(deuda.persona, Modifier.weight(1f))
            Text(moneda.formato(estado.resta))
        }
        if (deuda.concepto.isNotEmpty()) Nota(deuda.concepto)
        deuda.vence?.let { Vencimiento(it, hoy) }
        if (estado.abonado > 0) AvanceDeuda(estado, moneda)
        TextButton(onClick = alAbonar, contentPadding = SIN_MARGEN) {
            Text(stringResource(R.string.registrar_abono))
        }
    }
}

@Composable
private fun AvanceDeuda(estado: EstadoDeuda, moneda: Moneda) {
    Barra(estado.parte, colorSaldo)
    Nota(stringResource(R.string.pagado_de, moneda.formato(estado.abonado), moneda.formato(estado.deuda.centavos)))
}

@Composable
private fun Vencimiento(dia: LocalDate, hoy: LocalDate) {
    Text(
        cuandoVence(dia, hoy),
        style = MaterialTheme.typography.bodySmall,
        color = when {
            dia < hoy -> MaterialTheme.colorScheme.error
            dia <= hoy.plusDays(1) -> colorRacha
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

/** Por ejemplo "Vence mañana", "Vence el 5 ene 2027" o "Venció el 5 ene 2027". */
@Composable
internal fun cuandoVence(dia: LocalDate, hoy: LocalDate): String = when {
    dia < hoy -> stringResource(R.string.vencio_el, dia.corta())
    dia == hoy -> stringResource(R.string.vence_hoy)
    dia == hoy.plusDays(1) -> stringResource(R.string.vence_manana)
    else -> stringResource(R.string.vence_el, dia.corta())
}

/** Una deuda con sus abonos. */
@Composable
internal fun DetalleDeuda(
    estado: EstadoDeuda,
    moneda: Moneda,
    hoy: LocalDate,
    alIr: (LugarFinanzas) -> Unit,
    alCambiar: (Deuda) -> Unit,
    alCerrar: () -> Unit,
) {
    val deuda = estado.deuda
    var terminando by rememberSaveable { mutableStateOf(false) }
    SubPantalla(deuda.sentido.nombre, alCerrar) {
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(deuda.persona, style = MaterialTheme.typography.titleLarge)
                if (deuda.concepto.isNotEmpty()) Text(deuda.concepto)
                Text(
                    when {
                        estado.resta == 0L -> stringResource(R.string.deuda_pagada)
                        deuda.cerrada -> stringResource(R.string.deuda_cerrada, moneda.formato(estado.resta))
                        else -> stringResource(R.string.faltan, moneda.formato(estado.resta))
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (estado.resta == 0L) colorIngreso else MaterialTheme.colorScheme.onSurface,
                )
                AvanceDeuda(estado, moneda)
                Nota(stringResource(R.string.desde_el, deuda.fecha.corta()))
                if (estado.pendiente) deuda.vence?.let { Vencimiento(it, hoy) }
                if (!deuda.enSaldo) Nota(stringResource(R.string.no_cambio_el_saldo))
                if (estado.pendiente) {
                    Button(onClick = { alIr(LugarFinanzas.Abonar(deuda.id)) }, Modifier.padding(top = 6.dp)) {
                        Text(stringResource(R.string.registrar_abono))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { alIr(LugarFinanzas.EditarDeuda(deuda.id)) },
                        contentPadding = SIN_MARGEN,
                    ) { Text(stringResource(R.string.editar_deuda)) }
                    if (deuda.cerrada) {
                        TextButton(onClick = { alCambiar(deuda.copy(cerrada = false)) }) {
                            Text(stringResource(R.string.reabrir))
                        }
                    } else if (estado.pendiente) {
                        TextButton(onClick = { terminando = true }) { Text(stringResource(R.string.dar_por_terminada)) }
                    }
                }
            }
        }
        if (estado.abonos.isNotEmpty()) {
            Tarjeta {
                Titulo(R.string.abonos)
                estado.abonos.forEach { abono ->
                    Renglon(abono.fecha.fechaCorta(), moneda.formato(abono.centavos)) {
                        alIr(LugarFinanzas.Abonar(deuda.id, abono.id))
                    }
                }
            }
        }
    }
    if (terminando) {
        Confirmar(
            R.string.confirmar_terminar, R.string.ayuda_terminar, R.string.dar_por_terminada, { terminando = false },
        ) {
            terminando = false
            alCambiar(deuda.copy(cerrada = true))
        }
    }
}

/** Crea una deuda o cambia la de [estado] si no es null. */
@Composable
internal fun FormularioDeuda(
    estado: EstadoDeuda?,
    cuentas: List<CuentaDinero>,
    cuentaInicial: Long?,
    moneda: Moneda,
    hoy: LocalDate,
    alGuardar: (Deuda) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    val deuda = estado?.deuda
    val abonado = estado?.abonado ?: 0
    var sentido by rememberSaveable { mutableStateOf(deuda?.sentido ?: SentidoDeuda.ME_DEBEN) }
    var persona by rememberSaveable { mutableStateOf(deuda?.persona.orEmpty()) }
    var cantidad by rememberSaveable { mutableStateOf(deuda?.let { aCantidad(it.centavos) }.orEmpty()) }
    var concepto by rememberSaveable { mutableStateOf(deuda?.concepto.orEmpty()) }
    var fecha by rememberSaveable { mutableStateOf(deuda?.fecha ?: hoy) }
    var enSaldo by rememberSaveable { mutableStateOf(deuda?.enSaldo ?: true) }
    var cuentaId by rememberSaveable {
        mutableStateOf(if (deuda?.enSaldo == true) deuda.cuentaId else cuentaInicial)
    }
    var conVence by rememberSaveable { mutableStateOf(deuda == null || deuda.vence != null) }
    var vence by rememberSaveable { mutableStateOf(deuda?.vence ?: hoy.plusMonths(1)) }
    var avisa by rememberSaveable { mutableStateOf(deuda == null || deuda.alarma?.activa == true) }
    var diasAntes by rememberSaveable { mutableStateOf(deuda?.diasAntes ?: 1) }
    var minuto by rememberSaveable { mutableStateOf(deuda?.alarma?.minutos ?: HORA_INICIAL) }
    var eligiendoFecha by rememberSaveable { mutableStateOf(false) }
    var eligiendoVence by rememberSaveable { mutableStateOf(false) }
    var borrando by rememberSaveable { mutableStateOf(false) }
    val centavos = aCentavos(cantidad)
    val meDeben = sentido == SentidoDeuda.ME_DEBEN
    PantallaFormulario(
        titulo = if (deuda == null) R.string.nueva_deuda else R.string.editar_deuda,
        valido = persona.isNotBlank() && centavos > 0 && centavos >= abonado,
        alGuardar = {
            alGuardar(
                Deuda(
                    id = deuda?.id ?: 0,
                    sentido = sentido,
                    persona = persona.trim(),
                    concepto = concepto.trim(),
                    centavos = centavos,
                    fecha = fecha,
                    enSaldo = enSaldo,
                    cuentaId = cuentaId,
                    vence = vence.takeIf { conVence },
                    diasAntes = diasAntes,
                    // Sin fecha no hay de qué avisar.
                    alarma = if (conVence && avisa) Alarma(minuto) else deuda?.alarma?.copy(activa = false),
                    cerrada = deuda?.cerrada == true,
                ),
            )
        },
        alCerrar = alCerrar,
        alBorrar = { borrando = true }.takeIf { deuda != null },
    ) {
        if (deuda == null) {
            DosOpciones(R.string.me_deben, R.string.yo_debo, meDeben) {
                sentido = if (it) SentidoDeuda.ME_DEBEN else SentidoDeuda.DEBO
            }
        }
        CampoTexto(if (meDeben) R.string.quien_te_debe else R.string.a_quien_le_debes, persona) { persona = it }
        CampoCantidad(R.string.cantidad, cantidad, moneda, deuda?.centavos) { cantidad = it }
        if (centavos in 1 until abonado) {
            Alerta(stringResource(R.string.menos_de_lo_abonado, moneda.formato(abonado)))
        }
        CampoTexto(R.string.concepto_opcional, concepto) { concepto = it }
        Dato(if (meDeben) R.string.fecha_prestaste else R.string.fecha_te_prestaron, fecha.fechaCorta()) {
            eligiendoFecha = true
        }
        Interruptor(if (meDeben) R.string.restar_del_saldo else R.string.sumar_al_saldo, enSaldo) { enSaldo = it }
        Ayuda(if (meDeben) R.string.ayuda_restar_del_saldo else R.string.ayuda_sumar_al_saldo)
        if (enSaldo && cuentas.isNotEmpty()) {
            ElegirCuenta(R.string.cuenta_de_dinero, cuentas, cuentaId) { cuentaId = it }
        }
        Interruptor(R.string.tiene_fecha_pago, conVence) { conVence = it }
        if (conVence) {
            Dato(R.string.fecha_pago, vence.enEspanol()) { eligiendoVence = true }
            AvisoPrevio(
                etiqueta = R.string.avisar_antes_pago,
                avisa = avisa,
                diasAntes = diasAntes,
                minuto = minuto,
                dia = vence,
                siYaPaso = R.string.aviso_deuda_pasado,
                alAvisar = { avisa = it },
                alElegirDias = { diasAntes = it },
                alElegirHora = { minuto = it },
            )
        }
    }
    // El préstamo es un movimiento, y no se registran los de días que no han llegado.
    if (eligiendoFecha) ElegirFecha(fecha, { eligiendoFecha = false }, hasta = hoy) { fecha = it }
    if (eligiendoVence) ElegirFecha(vence, { eligiendoVence = false }) { vence = it }
    if (borrando) {
        Confirmar(
            R.string.confirmar_borrar_deuda, R.string.deuda_borra_movimientos, R.string.borrar,
            { borrando = false }, alBorrar,
        )
    }
}

/** Registra un pago de la deuda o cambia [abono] si no es null. Propone todo lo que falta. */
@Composable
internal fun FormularioAbono(
    estado: EstadoDeuda,
    abono: Movimiento?,
    cuentas: List<CuentaDinero>,
    cuentaInicial: Long?,
    moneda: Moneda,
    hoy: LocalDate,
    alGuardar: (operacion: String, centavos: Long, fecha: LocalDate, cuentaId: Long?) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    val operacion = rememberSaveable { abono?.operacion ?: UUID.randomUUID().toString() }
    var cuentaId by rememberSaveable { mutableStateOf(if (abono == null) cuentaInicial else abono.cuentaId) }
    val maximo = estado.resta + (abono?.centavos ?: 0)
    var cantidad by rememberSaveable { mutableStateOf(aCantidad(abono?.centavos ?: maximo)) }
    var fecha by rememberSaveable { mutableStateOf(abono?.fecha ?: hoy) }
    var eligiendoFecha by rememberSaveable { mutableStateOf(false) }
    val centavos = aCentavos(cantidad)
    val meDeben = estado.deuda.sentido == SentidoDeuda.ME_DEBEN
    PantallaFormulario(
        titulo = if (abono == null) R.string.registrar_abono else R.string.editar_abono,
        valido = centavos in 1..maximo,
        alGuardar = { alGuardar(operacion, centavos, fecha, cuentaId) },
        alCerrar = alCerrar,
        alBorrar = alBorrar.takeIf { abono != null },
    ) {
        Text(stringResource(if (meDeben) R.string.te_paga else R.string.le_pagas, estado.deuda.persona))
        CampoCantidad(R.string.cantidad, cantidad, moneda, abono?.centavos ?: maximo) { cantidad = it }
        if (centavos > maximo) {
            Alerta(stringResource(R.string.abona_de_mas, moneda.formato(maximo)))
        } else {
            Nota(stringResource(R.string.quedarian, moneda.formato(maximo - centavos)))
        }
        if (cuentas.isNotEmpty()) ElegirCuenta(R.string.cuenta_de_dinero, cuentas, cuentaId) { cuentaId = it }
        Dato(R.string.fecha, fecha.enEspanol()) { eligiendoFecha = true }
        Ayuda(if (meDeben) R.string.ayuda_te_paga else R.string.ayuda_le_pagas)
    }
    if (eligiendoFecha) ElegirFecha(fecha, { eligiendoFecha = false }, hasta = hoy) { fecha = it }
}

@Composable
internal fun CampoTexto(etiqueta: Int, texto: String, alCambiar: (String) -> Unit) {
    OutlinedTextField(
        value = texto,
        onValueChange = alCambiar,
        label = { Text(stringResource(etiqueta)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Dos botones unidos: [enPrimera] dice cuál está elegido. */
@Composable
internal fun DosOpciones(primera: Int, segunda: Int, enPrimera: Boolean, alElegir: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(primera to true, segunda to false).forEachIndexed { i, (nombre, valor) ->
            SegmentedButton(
                selected = enPrimera == valor,
                onClick = { alElegir(valor) },
                shape = SegmentedButtonDefaults.itemShape(i, 2),
            ) { Text(stringResource(nombre)) }
        }
    }
}

internal val SentidoDeuda.nombre: Int
    get() = if (this == SentidoDeuda.ME_DEBEN) R.string.te_deben else R.string.debes
