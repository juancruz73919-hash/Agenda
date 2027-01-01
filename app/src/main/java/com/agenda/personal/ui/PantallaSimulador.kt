package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.agenda.personal.Cuota
import com.agenda.personal.MAX_CUOTAS
import com.agenda.personal.Moneda
import com.agenda.personal.R
import com.agenda.personal.Simulacion
import com.agenda.personal.aCentavos
import com.agenda.personal.cuotaPara
import com.agenda.personal.formato
import com.agenda.personal.interesMensual
import com.agenda.personal.limpiarCantidad
import com.agenda.personal.mesCorto
import com.agenda.personal.simularCuota
import java.time.LocalDate

private const val MAX_PORCENTAJE = 1000.0

/** Cuántas cuotas más se muestran cada vez. */
private const val CUOTAS_POR_VEZ = 12

/** Cuándo se termina de pagar una deuda con interés. Solo calcula: no guarda nada ni toca el saldo. */
@Composable
internal fun PantallaSimulador(moneda: Moneda, hoy: LocalDate, alCerrar: () -> Unit) {
    var debe by rememberSaveable { mutableStateOf("") }
    var interes by rememberSaveable { mutableStateOf("") }
    var anual by rememberSaveable { mutableStateOf(false) }
    var conCuota by rememberSaveable { mutableStateOf(true) }
    var cuota by rememberSaveable { mutableStateOf("") }
    var meses by rememberSaveable { mutableStateOf("") }

    val centavos = aCentavos(debe)
    val porcentaje = aCentavos(interes) / 100.0
    val plazo = meses.toIntOrNull() ?: 0
    val simulacion = remember(moneda, centavos, porcentaje, anual, conCuota, cuota, plazo) {
        val unidad = if (moneda.decimales) 1L else 100L
        val mensual = interesMensual(porcentaje, anual)
        when {
            centavos == 0L || porcentaje > MAX_PORCENTAJE -> null
            conCuota -> aCentavos(cuota).takeIf { it > 0 }?.let { simularCuota(centavos, mensual, it, unidad) }
            plazo in 1..MAX_CUOTAS -> {
                simularCuota(centavos, mensual, cuotaPara(centavos, mensual, plazo, unidad), unidad)
            }
            else -> null
        }
    }

    SubPantalla(R.string.simulador_de_deudas, alCerrar) {
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CampoCantidad(R.string.cuanto_debes, debe, moneda, null) { debe = it }
                OutlinedTextField(
                    value = interes,
                    onValueChange = { interes = limpiarCantidad(it, conDecimales = true) },
                    label = { Text(stringResource(R.string.interes)) },
                    suffix = { Text("%") },
                    singleLine = true,
                    isError = porcentaje > MAX_PORCENTAJE,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                DosOpciones(R.string.interes_mensual, R.string.interes_anual, !anual) { anual = !it }
                Ayuda(R.string.ayuda_interes)
                DosOpciones(R.string.se_la_cuota, R.string.se_el_plazo, conCuota) { conCuota = it }
                if (conCuota) {
                    CampoCantidad(R.string.cuota_mensual, cuota, moneda, null) { cuota = it }
                } else {
                    OutlinedTextField(
                        value = meses,
                        onValueChange = { meses = it.filter(Char::isDigit).take(3) },
                        label = { Text(stringResource(R.string.en_cuantos_meses)) },
                        singleLine = true,
                        isError = meses.isNotEmpty() && plazo !in 1..MAX_CUOTAS,
                        supportingText = { Text(stringResource(R.string.maximo_meses, MAX_CUOTAS)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        when (simulacion) {
            null -> Nota(stringResource(R.string.simulador_incompleto), Modifier.padding(8.dp))
            is Simulacion.NuncaTermina -> Tarjeta {
                Alerta(stringResource(R.string.nunca_termina, moneda.formato(simulacion.interes)))
            }
            Simulacion.TardaDemasiado -> Tarjeta {
                Alerta(stringResource(R.string.tarda_demasiado, MAX_CUOTAS / 12))
            }
            is Simulacion.Termina -> Resultado(simulacion, conCuota, centavos, moneda, hoy)
        }
        Nota(stringResource(R.string.ayuda_simulador), Modifier.padding(8.dp))
    }
}

@Composable
private fun Resultado(
    simulacion: Simulacion.Termina,
    conCuota: Boolean,
    centavos: Long,
    moneda: Moneda,
    hoy: LocalDate,
) {
    val cuotas = simulacion.cuotas
    val fin = hoy.plusMonths(cuotas.size.toLong()).mesCorto()
    SobreColor(MaterialTheme.colorScheme.primaryContainer) {
        Tarjeta {
            Text(stringResource(if (conCuota) R.string.terminas_de_pagar else R.string.pagarias_al_mes))
            Text(
                if (conCuota) fin else moneda.formato(cuotas.first().cuota),
                style = MaterialTheme.typography.displaySmall,
            )
            val numero = pluralStringResource(R.plurals.numero_de_cuotas, cuotas.size, cuotas.size)
            Text(if (conCuota) "$numero · ${duracion(cuotas.size)}" else stringResource(R.string.cuotas_hasta, numero, fin))
        }
    }
    Tarjeta {
        Renglon(stringResource(R.string.cuanto_debes), moneda.formato(centavos))
        Renglon(stringResource(R.string.intereses), "+" + moneda.formato(simulacion.intereses))
        Renglon(stringResource(R.string.total_a_pagar), moneda.formato(simulacion.total))
        if (cuotas.size > 1 && cuotas.last().cuota != cuotas.first().cuota) {
            Renglon(stringResource(R.string.ultima_cuota), moneda.formato(cuotas.last().cuota))
        }
    }
    CuotasMesAMes(cuotas, moneda, hoy)
}

@Composable
private fun CuotasMesAMes(cuotas: List<Cuota>, moneda: Moneda, hoy: LocalDate) {
    var visibles by rememberSaveable { mutableStateOf(0) }
    Tarjeta {
        cuotas.take(visibles).forEach {
            Renglon("${it.numero}. ${hoy.plusMonths(it.numero.toLong()).mesCorto()}", moneda.formato(it.cuota))
            Nota(
                stringResource(
                    R.string.detalle_de_cuota,
                    moneda.formato(it.interes), moneda.formato(it.abono), moneda.formato(it.resta),
                ),
                Modifier.padding(bottom = 6.dp),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (visibles < cuotas.size) {
            TextButton(onClick = { visibles += CUOTAS_POR_VEZ }, contentPadding = SIN_MARGEN) {
                Text(stringResource(if (visibles == 0) R.string.ver_cuotas else R.string.ver_mas_cuotas))
            }
        } else {
            TextButton(onClick = { visibles = 0 }, contentPadding = SIN_MARGEN) {
                Text(stringResource(R.string.ocultar_cuotas))
            }
        }
    }
}

/** Por ejemplo "8 meses", "2 años" o "2 años y 3 meses". */
@Composable
private fun duracion(meses: Int): String {
    val anos = (meses / 12).takeIf { it > 0 }?.let { pluralStringResource(R.plurals.anos, it, it) }
    val resto = (meses % 12).takeIf { it > 0 }?.let { pluralStringResource(R.plurals.meses, it, it) }
    return if (anos != null && resto != null) stringResource(R.string.y, anos, resto) else anos ?: resto.orEmpty()
}
