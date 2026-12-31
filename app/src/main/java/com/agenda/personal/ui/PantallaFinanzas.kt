package com.agenda.personal.ui

import android.database.SQLException
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.ControlAvisos
import com.agenda.personal.Moneda
import com.agenda.personal.R
import com.agenda.personal.Totales
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.TipoMovimiento
import com.agenda.personal.delMes
import com.agenda.personal.diaCorto
import com.agenda.personal.formato
import com.agenda.personal.horaCorta
import com.agenda.personal.mesCorto
import com.agenda.personal.movimiento
import com.agenda.personal.pendiente
import com.agenda.personal.restanteCon
import com.agenda.personal.totales
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

private enum class SeccionFinanzas(val nombre: Int) {
    RESUMEN(R.string.resumen),
    HISTORIAL(R.string.historial_finanzas),
    PLAN(R.string.plan),
    GRAFICAS(R.string.graficas),
}

private const val RECIENTES = 5

/**
 * El dinero: resumen, historial, plan y gráficas y, encima, el formulario o las categorías si se abren.
 * [verPlan] pide abrir el plan, al tocar el aviso de un cobro.
 */
@Composable
fun PantallaFinanzas(
    almacen: AlmacenFinanzas,
    avisos: ControlAvisos,
    verPlan: Boolean,
    alVerPlan: () -> Unit,
    pedirPermiso: () -> Unit,
    campana: @Composable () -> Unit,
) {
    val hoy = fechaActual()
    val movimientos = remember(almacen.version) { almacen.movimientos() }
    val categorias = remember(almacen.version) { almacen.categorias() }
    val presupuestos = remember(almacen.version) { almacen.presupuestos() }
    val pagos = remember(almacen.version) { almacen.pagosFijos() }
    val resueltos = remember(almacen.version) { almacen.cobrosResueltos() }
    var seccion by rememberSaveable { mutableStateOf(SeccionFinanzas.RESUMEN) }
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es uno nuevo.
    var enLimite by rememberSaveable { mutableStateOf<Long?>(null) } // Por categoría; 0 es uno nuevo.
    var enPago by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es uno nuevo.
    var pagando by rememberSaveable { mutableStateOf<Long?>(null) }
    var omitiendo by remember { mutableStateOf<PagoFijo?>(null) }
    var enCategorias by rememberSaveable { mutableStateOf(false) }
    var eligiendoMoneda by rememberSaveable { mutableStateOf(false) }
    var fallo by remember { mutableStateOf(false) }

    LaunchedEffect(verPlan) {
        if (verPlan) {
            seccion = SeccionFinanzas.PLAN
            alVerPlan()
        }
    }

    /** Hace un cambio y dice si se guardó; si no, avisa y deja la pantalla como estaba. */
    fun intentar(cambio: () -> Unit): Boolean = try {
        // Pagar, omitir o borrar un gasto cambia de qué cobros hay que avisar.
        avisos.cambiar(cambio)
        true
    } catch (_: SQLException) {
        fallo = true
        false
    }

    val estados = rememberSaveableStateHolder()
    val formulario = enFormulario
    val porPagar = pagos.find { it.id == pagando }
    val restanteCon = { movimiento: Movimiento -> presupuestos.restanteCon(movimiento, movimientos) }
    if (porPagar != null) {
        val cobro = porPagar.pendiente(resueltos[porPagar.id].orEmpty())
        FormularioMovimiento(
            movimiento = remember { porPagar.movimiento(cobro, LocalDateTime.now()) },
            categorias = categorias,
            moneda = almacen.moneda,
            hoy = hoy,
            restanteCon = restanteCon,
            alGuardar = { if (intentar { almacen.pagar(porPagar.id, cobro, it) }) pagando = null },
            alBorrar = { },
            alCrearCategoria = { nueva -> intentar { almacen.guardarCategoria(nueva) } },
            alCerrar = { pagando = null },
        )
    } else if (enPago != null) {
        val pago = pagos.find { it.id == enPago }
        FormularioPagoFijo(
            pago = pago,
            pendiente = pago?.pendiente(resueltos[pago.id].orEmpty()) ?: hoy,
            categorias = categorias.filter { it.tipo == TipoMovimiento.GASTO },
            moneda = almacen.moneda,
            alGuardar = {
                if (intentar { almacen.guardarPagoFijo(it) }) {
                    enPago = null
                    if (it.alarma?.activa == true) pedirPermiso()
                }
            },
            alBorrar = { if (intentar { almacen.borrarPagoFijo(pago!!.id) }) enPago = null },
            alCerrar = { enPago = null },
        )
    } else if (enLimite != null) {
        val conLimite = presupuestos.map { it.categoria.id }
        FormularioPresupuesto(
            presupuesto = presupuestos.find { it.categoria.id == enLimite },
            libres = categorias.filter { it.tipo == TipoMovimiento.GASTO && it.id !in conLimite },
            moneda = almacen.moneda,
            alGuardar = { if (intentar { almacen.guardarPresupuesto(it) }) enLimite = null },
            alBorrar = { if (intentar { almacen.borrarPresupuesto(enLimite!!) }) enLimite = null },
            alCerrar = { enLimite = null },
        )
    } else if (formulario != null) {
        FormularioMovimiento(
            movimiento = movimientos.find { it.id == formulario },
            categorias = categorias,
            moneda = almacen.moneda,
            hoy = hoy,
            restanteCon = restanteCon,
            alGuardar = { if (intentar { almacen.guardar(it) }) enFormulario = null },
            alBorrar = { if (intentar { almacen.borrar(formulario) }) enFormulario = null },
            alCrearCategoria = { nueva -> intentar { almacen.guardarCategoria(nueva) } },
            alCerrar = { enFormulario = null },
        )
    } else if (enCategorias) {
        PantallaCategorias(
            categorias = categorias,
            alGuardar = { intentar { almacen.guardarCategoria(it) } },
            alBorrar = { intentar { almacen.borrarCategoria(it) } },
            alCerrar = { enCategorias = false },
        )
    } else {
        Marco(
            seccion = seccion,
            alElegirSeccion = { seccion = it },
            alCrear = { enFormulario = 0 },
            alAbrirCategorias = { enCategorias = true },
            alAbrirMoneda = { eligiendoMoneda = true },
            campana = campana,
        ) {
            if (movimientos.isEmpty() && seccion != SeccionFinanzas.PLAN) {
                Vacio(stringResource(R.string.sin_movimientos))
                return@Marco
            }
            // Conserva los filtros y el mes elegido al pasar de una sección a otra.
            estados.SaveableStateProvider(seccion) {
                when (seccion) {
                    SeccionFinanzas.RESUMEN -> Resumen(
                        movimientos = movimientos,
                        moneda = almacen.moneda,
                        hoy = hoy,
                        alAbrir = { enFormulario = it },
                        alVerTodos = { seccion = SeccionFinanzas.HISTORIAL },
                    )
                    SeccionFinanzas.HISTORIAL ->
                        Historial(movimientos, categorias, almacen.moneda, hoy) { enFormulario = it }
                    SeccionFinanzas.PLAN -> Plan(
                        presupuestos = presupuestos,
                        pagos = pagos,
                        resueltos = resueltos,
                        movimientos = movimientos,
                        moneda = almacen.moneda,
                        hoy = hoy,
                        alAbrirLimite = { enLimite = it },
                        alAbrirPago = { enPago = it },
                        alPagar = { pagando = it.id },
                        alOmitir = { omitiendo = it },
                    )
                    SeccionFinanzas.GRAFICAS -> Graficas(movimientos, almacen.moneda, hoy)
                }
            }
        }
    }

    omitiendo?.let { pago ->
        val cobro = pago.pendiente(resueltos[pago.id].orEmpty())
        AlertDialog(
            onDismissRequest = { omitiendo = null },
            title = { Text(stringResource(R.string.confirmar_omitir, pago.nombre)) },
            text = { Text(stringResource(R.string.ayuda_omitir, cobro.corta())) },
            confirmButton = {
                TextButton(
                    onClick = {
                        intentar { almacen.omitir(pago.id, cobro) }
                        omitiendo = null
                    },
                ) { Text(stringResource(R.string.omitir_cobro)) }
            },
            dismissButton = {
                TextButton(onClick = { omitiendo = null }) { Text(stringResource(R.string.cancelar)) }
            },
        )
    }
    if (eligiendoMoneda) {
        ElegirMoneda(almacen.moneda, { almacen.moneda = it }) { eligiendoMoneda = false }
    }
    if (fallo) {
        AlertDialog(
            onDismissRequest = { fallo = false },
            text = { Text(stringResource(R.string.error_guardar)) },
            confirmButton = {
                TextButton(onClick = { fallo = false }) { Text(stringResource(R.string.aceptar)) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Marco(
    seccion: SeccionFinanzas,
    alElegirSeccion: (SeccionFinanzas) -> Unit,
    alCrear: () -> Unit,
    alAbrirCategorias: () -> Unit,
    alAbrirMoneda: () -> Unit,
    campana: @Composable () -> Unit,
    contenido: @Composable () -> Unit,
) {
    var menuAbierto by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.finanzas)) },
                    actions = {
                        campana()
                        Box {
                            IconButton(onClick = { menuAbierto = true }) {
                                Icon(
                                    painterResource(R.drawable.ic_opciones),
                                    stringResource(R.string.mas_opciones),
                                )
                            }
                            DropdownMenu(menuAbierto, onDismissRequest = { menuAbierto = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.categorias)) },
                                    onClick = {
                                        menuAbierto = false
                                        alAbrirCategorias()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.moneda)) },
                                    onClick = {
                                        menuAbierto = false
                                        alAbrirMoneda()
                                    },
                                )
                            }
                        }
                    },
                )
                SecondaryTabRow(selectedTabIndex = seccion.ordinal) {
                    SeccionFinanzas.entries.forEach {
                        Tab(
                            selected = it == seccion,
                            onClick = { alElegirSeccion(it) },
                            text = { Text(stringResource(it.nombre)) },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = alCrear) {
                Icon(painterResource(R.drawable.ic_mas), stringResource(R.string.nuevo_movimiento))
            }
        },
    ) { margenes -> Box(Modifier.padding(margenes)) { contenido() } }
}

@Composable
internal fun Vacio(texto: String) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            texto,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Resumen(
    movimientos: List<Movimiento>,
    moneda: Moneda,
    hoy: LocalDate,
    alAbrir: (Long) -> Unit,
    alVerTodos: () -> Unit,
) {
    val total = remember(movimientos) { movimientos.totales() }
    val delMes = remember(movimientos, hoy) { movimientos.delMes(YearMonth.from(hoy)).totales() }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(PaddingValues(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 88.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Tarjeta {
            Text(
                stringResource(R.string.saldo_disponible),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(moneda.formato(total.diferencia), style = MaterialTheme.typography.displaySmall)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Cantidad(R.string.total_ingresos, moneda.formato(total.ingresos), Modifier.weight(1f))
                Cantidad(R.string.total_gastos, moneda.formato(total.gastos), Modifier.weight(1f))
            }
        }
        Tarjeta {
            Text(hoy.mesCorto(), style = MaterialTheme.typography.titleMedium)
            TotalesDelMes(delMes, moneda)
        }
        Row(
            Modifier.padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.recientes),
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = alVerTodos) { Text(stringResource(R.string.ver_todos)) }
        }
        Column {
            movimientos.take(RECIENTES).forEach { FilaMovimiento(it, moneda, conDia = true) { alAbrir(it.id) } }
        }
    }
}

@Composable
internal fun Tarjeta(contenido: @Composable () -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(16.dp)) { contenido() }
    }
}

/**
 * Ingresado, gastado y la diferencia de un mes, uno debajo del otro para que quepan.
 * Con [saldo], añade el que hay ahora.
 */
@Composable
internal fun TotalesDelMes(totales: Totales, moneda: Moneda, saldo: Long? = null) {
    listOfNotNull(
        R.string.ingresos to totales.ingresos,
        R.string.gastos to totales.gastos,
        R.string.diferencia to totales.diferencia,
        saldo?.let { R.string.saldo_disponible to it },
    ).forEach { (nombre, centavos) ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(nombre), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(moneda.formato(centavos), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Cantidad(titulo: Int, valor: String, modifier: Modifier) {
    Column(modifier) {
        Text(
            stringResource(titulo),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(valor, style = MaterialTheme.typography.titleMedium)
    }
}

/** Un movimiento en una lista. La flecha, su color y el signo dicen si entró o salió dinero. */
@Composable
internal fun FilaMovimiento(
    movimiento: Movimiento,
    moneda: Moneda,
    conDia: Boolean = false,
    alTocar: () -> Unit,
) {
    val esIngreso = movimiento.tipo == TipoMovimiento.INGRESO
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = alTocar)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painterResource(if (esIngreso) R.drawable.ic_ingreso else R.drawable.ic_gasto),
            stringResource(if (esIngreso) R.string.ingreso else R.string.gasto),
            Modifier.size(22.dp),
            tint = if (esIngreso) colorIngreso else colorGasto,
        )
        Column(Modifier.weight(1f)) {
            Text(movimiento.concepto, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val cuando = if (conDia) {
                val fecha = movimiento.fecha
                "${fecha.diaCorto().lowercase()} ${fecha.dayOfMonth} ${fecha.mesCorto().lowercase()}"
            } else {
                horaCorta(movimiento.minuto)
            }
            Text(
                "${movimiento.categoria.nombre} · $cuando",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text((if (esIngreso) "+" else "") + moneda.formato(movimiento.efecto))
    }
}

@Composable
private fun ElegirMoneda(actual: Moneda, alElegir: (Moneda) -> Unit, alCerrar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(stringResource(R.string.moneda)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.ayuda_moneda), Modifier.padding(bottom = 8.dp))
                Moneda.entries.forEach {
                    Opcion("${it.nombre} (${it.simbolo})", it == actual) { alElegir(it) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = alCerrar) { Text(stringResource(R.string.aceptar)) }
        },
    )
}
