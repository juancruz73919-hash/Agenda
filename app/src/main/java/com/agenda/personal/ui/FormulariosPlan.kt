package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.Moneda
import com.agenda.personal.R
import com.agenda.personal.aCantidad
import com.agenda.personal.aCentavos
import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.Frecuencia
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.Presupuesto
import com.agenda.personal.en
import com.agenda.personal.enEspanol
import com.agenda.personal.horaCorta
import java.time.LocalDate
import java.time.LocalDateTime

private val opcionesDiasAntes = listOf(0, 1, 2, 3, 7)

/** A qué hora se propone avisar de un cobro o de una deuda. */
internal const val HORA_INICIAL = 9 * 60

/** Pone el límite mensual de una de las [libres], o cambia el de [presupuesto] si no es null. */
@Composable
internal fun FormularioPresupuesto(
    presupuesto: Presupuesto?,
    libres: List<Categoria>,
    moneda: Moneda,
    alGuardar: (Presupuesto) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var categoriaId by rememberSaveable { mutableStateOf(presupuesto?.categoria?.id) }
    var cantidad by rememberSaveable { mutableStateOf(presupuesto?.let { aCantidad(it.centavos) }.orEmpty()) }
    val categoria = presupuesto?.categoria ?: libres.find { it.id == categoriaId }
    val centavos = aCentavos(cantidad)
    PantallaFormulario(
        titulo = if (presupuesto == null) R.string.nuevo_limite else R.string.editar_limite,
        valido = categoria != null && centavos > 0,
        alGuardar = { alGuardar(Presupuesto(categoria!!, centavos)) },
        alCerrar = alCerrar,
        alBorrar = alBorrar.takeIf { presupuesto != null },
    ) {
        TituloCampo(R.string.categoria)
        if (presupuesto != null) {
            Text(presupuesto.categoria.nombre)
        } else if (libres.isEmpty()) {
            Text(stringResource(R.string.todas_con_limite))
        } else {
            ElegirCategoria(libres, categoria) { categoriaId = it.id }
        }
        CampoCantidad(R.string.limite_mensual, cantidad, moneda, presupuesto?.centavos) { cantidad = it }
        Ayuda(R.string.ayuda_limite)
    }
}

/**
 * Crea un pago fijo o cambia [pago] si no es null. [pendiente] es su próximo cobro, que es la fecha que
 * se muestra y se puede mover.
 */
@Composable
internal fun FormularioPagoFijo(
    pago: PagoFijo?,
    pendiente: LocalDate,
    categorias: List<Categoria>,
    moneda: Moneda,
    alGuardar: (PagoFijo) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(pago?.nombre.orEmpty()) }
    var cantidad by rememberSaveable { mutableStateOf(pago?.let { aCantidad(it.centavos) }.orEmpty()) }
    var categoriaId by rememberSaveable { mutableStateOf(pago?.categoria?.id) }
    var frecuencia by rememberSaveable { mutableStateOf(pago?.frecuencia ?: Frecuencia.MENSUAL) }
    var fecha by rememberSaveable { mutableStateOf(pendiente) }
    var avisa by rememberSaveable { mutableStateOf(pago == null || pago.alarma?.activa == true) }
    var diasAntes by rememberSaveable { mutableStateOf(pago?.diasAntes ?: 1) }
    var minuto by rememberSaveable { mutableStateOf(pago?.alarma?.minutos ?: HORA_INICIAL) }
    var eligiendoFecha by rememberSaveable { mutableStateOf(false) }
    var borrando by rememberSaveable { mutableStateOf(false) }
    val categoria = categorias.find { it.id == categoriaId }
    val centavos = aCentavos(cantidad)
    // Sin tocar la fecha ni la frecuencia se conserva el primer cobro: si es un día 31, moverlo al 28
    // de febrero que se ve aquí cambiaría también los meses siguientes.
    val mismoCalendario = pago != null && fecha == pendiente && frecuencia == pago.frecuencia

    PantallaFormulario(
        titulo = if (pago == null) R.string.nuevo_pago_fijo else R.string.editar_pago_fijo,
        valido = nombre.isNotBlank() && centavos > 0 && categoria != null,
        alGuardar = {
            alGuardar(
                PagoFijo(
                    id = pago?.id ?: 0,
                    nombre = nombre.trim(),
                    centavos = centavos,
                    categoria = categoria!!,
                    frecuencia = frecuencia,
                    desde = if (mismoCalendario) pago.desde else fecha,
                    diasAntes = diasAntes,
                    alarma = if (avisa) Alarma(minuto) else pago?.alarma?.copy(activa = false),
                ),
            )
        },
        alCerrar = alCerrar,
        alBorrar = { borrando = true }.takeIf { pago != null },
    ) {
        OutlinedTextField(
            value = nombre,
            onValueChange = { nombre = it },
            label = { Text(stringResource(R.string.nombre)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        CampoCantidad(R.string.cantidad, cantidad, moneda, pago?.centavos) { cantidad = it }
        Ayuda(R.string.ayuda_cantidad_pago)
        TituloCampo(R.string.categoria)
        ElegirCategoria(categorias, categoria) { categoriaId = it.id }
        TituloCampo(R.string.se_cobra_cada)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Frecuencia.entries.forEach {
                FilterChip(
                    selected = it == frecuencia,
                    onClick = { frecuencia = it },
                    label = { Text(stringResource(it.nombre)) },
                )
            }
        }
        Dato(R.string.proximo_cobro, fecha.enEspanol()) { eligiendoFecha = true }
        AvisoPrevio(
            etiqueta = R.string.avisar_antes,
            avisa = avisa,
            diasAntes = diasAntes,
            minuto = minuto,
            dia = fecha,
            siYaPaso = R.string.aviso_cobro_pasado,
            alAvisar = { avisa = it },
            alElegirDias = { diasAntes = it },
            alElegirHora = { minuto = it },
        )
    }

    if (eligiendoFecha) ElegirFecha(fecha, { eligiendoFecha = false }) { fecha = it }
    if (borrando) {
        AlertDialog(
            onDismissRequest = { borrando = false },
            title = { Text(stringResource(R.string.confirmar_borrar_pago)) },
            text = { Text(stringResource(R.string.pago_conserva_gastos)) },
            confirmButton = {
                TextButton(onClick = alBorrar) { Text(stringResource(R.string.borrar)) }
            },
            dismissButton = {
                TextButton(onClick = { borrando = false }) { Text(stringResource(R.string.cancelar)) }
            },
        )
    }
}

/** Si avisar de algo que se paga ese [dia], cuántos días antes y a qué hora. */
@Composable
internal fun AvisoPrevio(
    etiqueta: Int,
    avisa: Boolean,
    diasAntes: Int,
    minuto: Int,
    dia: LocalDate,
    siYaPaso: Int,
    alAvisar: (Boolean) -> Unit,
    alElegirDias: (Int) -> Unit,
    alElegirHora: (Int) -> Unit,
) {
    var eligiendoHora by rememberSaveable { mutableStateOf(false) }
    Interruptor(etiqueta, avisa, alAvisar)
    if (avisa) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            opcionesDiasAntes.forEach {
                FilterChip(
                    selected = it == diasAntes,
                    onClick = { alElegirDias(it) },
                    label = { Text(textoDiasAntes(it)) },
                )
            }
        }
        Dato(R.string.hora_aviso, horaCorta(minuto)) { eligiendoHora = true }
        if (Alarma(minuto).en(dia.minusDays(diasAntes.toLong())) <= LocalDateTime.now()) Ayuda(siYaPaso)
    }
    if (eligiendoHora) ElegirHora(R.string.hora_aviso, minuto, { eligiendoHora = false }, alElegirHora)
}

/** Por ejemplo "El mismo día" o "3 días antes". */
@Composable
internal fun textoDiasAntes(dias: Int): String =
    if (dias == 0) {
        stringResource(R.string.el_mismo_dia)
    } else {
        stringResource(R.string.antes, pluralStringResource(R.plurals.dias_racha, dias, dias))
    }

@Composable
private fun ElegirCategoria(categorias: List<Categoria>, elegida: Categoria?, alElegir: (Categoria) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        categorias.forEach {
            FilterChip(selected = it == elegida, onClick = { alElegir(it) }, label = { Text(it.nombre) })
        }
    }
}
