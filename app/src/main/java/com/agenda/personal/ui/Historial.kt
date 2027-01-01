package com.agenda.personal.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.Filtro
import com.agenda.personal.Moneda
import com.agenda.personal.R
import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.CuentaDinero
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.TipoMovimiento
import com.agenda.personal.enEspanol
import com.agenda.personal.filtrar
import com.agenda.personal.formato
import com.agenda.personal.mesCorto
import com.agenda.personal.saldo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private enum class Periodo(val nombre: Int) {
    TODO(R.string.todas_las_fechas),
    ESTE_MES(R.string.este_mes),
    MES_PASADO(R.string.mes_pasado),
    ESTE_ANO(R.string.este_ano),
    ELEGIDO(R.string.elegir_fechas),
}

/** Todos los movimientos por día, con búsqueda y filtros. */
@Composable
internal fun Historial(
    movimientos: List<Movimiento>,
    categorias: List<Categoria>,
    cuentas: List<CuentaDinero>,
    moneda: Moneda,
    hoy: LocalDate,
    alAbrir: (Long) -> Unit,
) {
    var texto by rememberSaveable { mutableStateOf("") }
    var tipo by rememberSaveable { mutableStateOf<TipoMovimiento?>(null) }
    var categoriaId by rememberSaveable { mutableStateOf<Long?>(null) }
    var cuentaId by rememberSaveable { mutableStateOf<Long?>(null) }
    var periodo by rememberSaveable { mutableStateOf(Periodo.TODO) }
    var desdeElegido by rememberSaveable { mutableStateOf(hoy) }
    var hastaElegido by rememberSaveable { mutableStateOf(hoy) }
    var eligiendoFechas by rememberSaveable { mutableStateOf(false) }

    val inicioDeMes = hoy.withDayOfMonth(1)
    val (desde, hasta) = when (periodo) {
        Periodo.TODO -> null to null
        Periodo.ESTE_MES -> inicioDeMes to null
        Periodo.MES_PASADO -> inicioDeMes.minusMonths(1) to inicioDeMes.minusDays(1)
        Periodo.ESTE_ANO -> hoy.withDayOfYear(1) to null
        Periodo.ELEGIDO -> desdeElegido to hastaElegido
    }
    // Una categoría borrada desde que se eligió deja de filtrar.
    val categoria = categorias.find { it.id == categoriaId }
    val cuenta = cuentas.find { it.id == cuentaId }
    val filtro = Filtro(texto, tipo, categoria?.id, cuenta?.id, desde, hasta)
    val encontrados = remember(movimientos, filtro) { movimientos.filtrar(filtro) }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = texto,
            onValueChange = { texto = it },
            placeholder = { Text(stringResource(R.string.buscar)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 12.dp),
        )
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FiltroConMenu(
                texto = if (periodo == Periodo.ELEGIDO) {
                    "${desdeElegido.corta()} – ${hastaElegido.corta()}"
                } else {
                    stringResource(periodo.nombre)
                },
                activo = periodo != Periodo.TODO,
                opciones = Periodo.entries.map { it to stringResource(it.nombre) },
            ) { if (it == Periodo.ELEGIDO) eligiendoFechas = true else periodo = it }
            FiltroConMenu(
                texto = categoria?.nombre ?: stringResource(R.string.todas_las_categorias),
                activo = categoria != null,
                opciones = listOf(null to stringResource(R.string.todas_las_categorias)) +
                    categorias.filter { tipo == null || it.tipo == tipo }.map { it to it.nombre },
            ) { categoriaId = it?.id }
            if (cuentas.isNotEmpty()) {
                FiltroConMenu(
                    texto = cuenta?.nombre ?: stringResource(R.string.todas_las_cuentas),
                    activo = cuenta != null,
                    opciones = listOf(null to stringResource(R.string.todas_las_cuentas)) + cuentas.map { it to it.nombre },
                ) { cuentaId = it?.id }
            }
            listOf(TipoMovimiento.INGRESO to R.string.ingresos, TipoMovimiento.GASTO to R.string.gastos)
                .forEach { (opcion, nombre) ->
                    FilterChip(
                        selected = tipo == opcion,
                        onClick = {
                            tipo = if (tipo == opcion) null else opcion
                            // Una categoría del otro tipo dejaría siempre la lista vacía.
                            if (tipo != null && categoria?.tipo != tipo) categoriaId = null
                        },
                        label = { Text(stringResource(nombre)) },
                    )
                }
        }
        if (encontrados.isEmpty()) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.sin_resultados),
                    Modifier.padding(start = 32.dp, end = 32.dp, top = 48.dp, bottom = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = {
                        texto = ""
                        tipo = null
                        categoriaId = null
                        cuentaId = null
                        periodo = Periodo.TODO
                    },
                ) { Text(stringResource(R.string.quitar_filtros)) }
            }
        } else {
            Lista(encontrados, cuentas, moneda, alAbrir)
        }
    }

    if (eligiendoFechas) {
        ElegirRango(hoy, { eligiendoFechas = false }) { primero, ultimo ->
            desdeElegido = primero
            hastaElegido = ultimo
            periodo = Periodo.ELEGIDO
        }
    }
}

@Composable
private fun Lista(
    movimientos: List<Movimiento>,
    cuentas: List<CuentaDinero>,
    moneda: Moneda,
    alAbrir: (Long) -> Unit,
) {
    val porDia = remember(movimientos) { movimientos.groupBy { it.fecha } }
    val neto = remember(movimientos) { movimientos.saldo() }
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 88.dp)) {
        item(key = "cuenta") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val color = MaterialTheme.colorScheme.onSurfaceVariant
                val cuantos = movimientos.size
                Text(pluralStringResource(R.plurals.movimientos_encontrados, cuantos, cuantos), color = color)
                Text("${stringResource(R.string.diferencia)}: ${moneda.formato(neto)}", color = color)
            }
        }
        porDia.forEach { (dia, suyos) ->
            item(key = "dia-$dia") {
                Column(Modifier.padding(top = 12.dp)) {
                    Text(
                        dia.enEspanol(),
                        Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            items(suyos, key = { it.id }) { FilaMovimiento(it, moneda, cuentas) { alAbrir(it.id) } }
        }
    }
}

@Composable
internal fun <T> FiltroConMenu(
    texto: String,
    activo: Boolean,
    opciones: List<Pair<T, String>>,
    alElegir: (T) -> Unit,
) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = activo,
            onClick = { abierto = true },
            label = { Text(texto) },
            trailingIcon = { Icon(painterResource(R.drawable.ic_desplegar), contentDescription = null) },
        )
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            opciones.forEach { (opcion, nombre) ->
                DropdownMenuItem(
                    text = { Text(nombre) },
                    onClick = {
                        abierto = false
                        alElegir(opcion)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ElegirRango(hoy: LocalDate, alCerrar: () -> Unit, alElegir: (LocalDate, LocalDate) -> Unit) {
    val estado = rememberDateRangePickerState(selectableDates = remember(hoy) { fechasHasta(hoy) })
    fun fecha(milisegundos: Long) = Instant.ofEpochMilli(milisegundos).atZone(ZoneOffset.UTC).toLocalDate()
    DatePickerDialog(
        onDismissRequest = alCerrar,
        confirmButton = {
            TextButton(
                onClick = {
                    val primero = fecha(estado.selectedStartDateMillis!!)
                    // Con un solo día elegido, el rango es ese día.
                    alElegir(primero, estado.selectedEndDateMillis?.let(::fecha) ?: primero)
                    alCerrar()
                },
                enabled = estado.selectedStartDateMillis != null,
            ) { Text(stringResource(R.string.aceptar)) }
        },
        dismissButton = {
            TextButton(onClick = alCerrar) { Text(stringResource(R.string.cancelar)) }
        },
    ) { DateRangePicker(estado, Modifier.weight(1f)) }
}

/** Por ejemplo "5 ene 2026". */
internal fun LocalDate.corta(): String = "$dayOfMonth ${mesCorto().lowercase()}"
