package com.agenda.personal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.EstadoPresupuesto
import com.agenda.personal.Moneda
import com.agenda.personal.R
import com.agenda.personal.datos.Frecuencia
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.Presupuesto
import com.agenda.personal.estados
import com.agenda.personal.formato
import com.agenda.personal.mesCorto
import com.agenda.personal.pendiente
import com.agenda.personal.sinRegistrar
import java.time.LocalDate
import java.time.YearMonth

/** Con cuántos días de anticipación se ofrece registrar un cobro que es del mes siguiente. */
private const val DIAS_PARA_REGISTRAR = 7L

/** Los límites del mes y los pagos fijos, con lo que falta por pagar. */
@Composable
internal fun Plan(
    presupuestos: List<Presupuesto>,
    pagos: List<PagoFijo>,
    resueltos: Map<Long, Set<LocalDate>>,
    movimientos: List<Movimiento>,
    moneda: Moneda,
    hoy: LocalDate,
    alAbrirLimite: (Long) -> Unit,
    alAbrirPago: (Long) -> Unit,
    alPagar: (PagoFijo) -> Unit,
    alOmitir: (PagoFijo) -> Unit,
) {
    val estados = remember(presupuestos, movimientos, hoy) {
        presupuestos.estados(movimientos, YearMonth.from(hoy))
    }
    val finDeMes = YearMonth.from(hoy).atEndOfMonth()
    val cobros = remember(pagos, resueltos) {
        pagos.map { it to it.pendiente(resueltos[it.id].orEmpty()) }.sortedBy { it.second }
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(PaddingValues(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 88.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Tarjeta {
            Titulo(R.string.limites)
            if (estados.isEmpty()) {
                Nota(stringResource(R.string.sin_limites), Modifier.padding(top = 8.dp))
            } else {
                Nota(hoy.mesCorto())
                estados.forEach { Limite(it, moneda) { alAbrirLimite(it.categoria.id) } }
            }
            TextButton(onClick = { alAbrirLimite(0) }, contentPadding = SIN_MARGEN) {
                Text(stringResource(R.string.nuevo_limite))
            }
        }
        Tarjeta {
            Titulo(R.string.pagos_fijos)
            if (cobros.isEmpty()) {
                Nota(stringResource(R.string.sin_pagos_fijos), Modifier.padding(top = 8.dp))
            } else {
                val falta = pagos.sumOf { it.centavos * it.sinRegistrar(resueltos[it.id].orEmpty(), finDeMes) }
                Nota(
                    if (falta == 0L) {
                        stringResource(R.string.nada_por_pagar)
                    } else {
                        stringResource(R.string.falta_pagar, moneda.formato(falta))
                    },
                )
                cobros.forEachIndexed { i, (pago, cobro) ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Pago(
                        pago = pago,
                        cobro = cobro,
                        atrasados = pago.sinRegistrar(resueltos[pago.id].orEmpty(), hoy),
                        moneda = moneda,
                        hoy = hoy,
                        sePuedeRegistrar = cobro <= maxOf(finDeMes, hoy.plusDays(DIAS_PARA_REGISTRAR)),
                        alAbrir = { alAbrirPago(pago.id) },
                        alPagar = { alPagar(pago) },
                        alOmitir = { alOmitir(pago) },
                    )
                }
            }
            TextButton(onClick = { alAbrirPago(0) }, contentPadding = SIN_MARGEN) {
                Text(stringResource(R.string.nuevo_pago_fijo))
            }
        }
    }
}

@Composable
private fun Limite(estado: EstadoPresupuesto, moneda: Moneda, alTocar: () -> Unit) {
    val color = when {
        estado.pasado -> MaterialTheme.colorScheme.error
        estado.casi -> colorRacha
        else -> colorSaldo
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = alTocar)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(estado.categoria.nombre, Modifier.weight(1f))
            Text(
                if (estado.pasado) {
                    stringResource(R.string.te_pasaste, moneda.formato(-estado.restante))
                } else {
                    stringResource(R.string.te_quedan, moneda.formato(estado.restante))
                },
                color = if (estado.pasado || estado.casi) color else MaterialTheme.colorScheme.onSurface,
            )
        }
        Barra(estado.parte.coerceAtMost(1f), color)
        Nota(
            stringResource(
                R.string.gastado_de, moneda.formato(estado.gastado), moneda.formato(estado.limite),
            ),
        )
    }
}

@Composable
private fun Pago(
    pago: PagoFijo,
    cobro: LocalDate,
    atrasados: Int,
    moneda: Moneda,
    hoy: LocalDate,
    sePuedeRegistrar: Boolean,
    alAbrir: () -> Unit,
    alPagar: () -> Unit,
    alOmitir: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = alAbrir)
            .padding(top = 10.dp, bottom = if (sePuedeRegistrar) 0.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(pago.nombre, Modifier.weight(1f))
            Text(moneda.formato(pago.centavos))
        }
        Nota("${stringResource(pago.frecuencia.nombre)} · ${pago.categoria.nombre}")
        val varios = if (atrasados > 1) {
            " · " + pluralStringResource(R.plurals.cobros_sin_registrar, atrasados, atrasados)
        } else {
            ""
        }
        Text(
            cuandoSeCobra(cobro, hoy) + varios,
            style = MaterialTheme.typography.bodySmall,
            color = when {
                cobro < hoy -> MaterialTheme.colorScheme.error
                cobro <= hoy.plusDays(1) -> colorRacha
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        if (sePuedeRegistrar) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = alPagar, contentPadding = SIN_MARGEN) {
                    Text(stringResource(R.string.registrar_pago))
                }
                TextButton(onClick = alOmitir) { Text(stringResource(R.string.omitir)) }
            }
        }
    }
}

/** Para que el texto del botón quede alineado con el resto de la fila. */
internal val SIN_MARGEN = PaddingValues(end = 12.dp)

/** Por ejemplo "Se cobra mañana", "Se cobra el 5 ene 2027" o "Venció el 5 ene 2027". */
@Composable
internal fun cuandoSeCobra(cobro: LocalDate, hoy: LocalDate): String = when {
    cobro < hoy -> stringResource(R.string.vencio_el, cobro.corta())
    cobro == hoy -> stringResource(R.string.se_cobra_hoy)
    cobro == hoy.plusDays(1) -> stringResource(R.string.se_cobra_manana)
    else -> stringResource(R.string.se_cobra_el, cobro.corta())
}

internal val Frecuencia.nombre: Int
    get() = when (this) {
        Frecuencia.SEMANAL -> R.string.semanal
        Frecuencia.MENSUAL -> R.string.mensual
        Frecuencia.BIMESTRAL -> R.string.bimestral
        Frecuencia.TRIMESTRAL -> R.string.trimestral
        Frecuencia.ANUAL -> R.string.anual
    }
