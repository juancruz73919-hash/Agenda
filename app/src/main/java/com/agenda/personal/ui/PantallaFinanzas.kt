package com.agenda.personal.ui

import android.database.SQLException
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.agenda.personal.ControlAvisos
import com.agenda.personal.EstadoDeuda
import com.agenda.personal.Moneda
import com.agenda.personal.R
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.Totales
import com.agenda.personal.apartado
import com.agenda.personal.conAbonos
import com.agenda.personal.conAportes
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.CuentaDinero
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.datos.TipoMovimiento
import com.agenda.personal.deDeudas
import com.agenda.personal.delMes
import com.agenda.personal.diaCorto
import com.agenda.personal.formato
import com.agenda.personal.horaCorta
import com.agenda.personal.mesCorto
import com.agenda.personal.movimiento
import com.agenda.personal.pendiente
import com.agenda.personal.porPagar
import com.agenda.personal.proyectar
import com.agenda.personal.restanteCon
import com.agenda.personal.saldo
import com.agenda.personal.saldosPorCuenta
import com.agenda.personal.totales
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

enum class SeccionFinanzas(val nombre: Int) {
    RESUMEN(R.string.resumen),
    HISTORIAL(R.string.historial_finanzas),
    PLAN(R.string.plan),
    AHORRO(R.string.ahorro),
    DEUDAS(R.string.deudas),
    GRAFICAS(R.string.graficas),
}

/** Si solo muestra movimientos, así que sin ninguno no tiene nada que enseñar. */
private val SeccionFinanzas.soloHistorial: Boolean
    get() = this in listOf(SeccionFinanzas.RESUMEN, SeccionFinanzas.HISTORIAL, SeccionFinanzas.GRAFICAS)

/** Qué crea el botón + en esa sección. */
private val SeccionFinanzas.crear: Int
    get() = when (this) {
        SeccionFinanzas.AHORRO -> R.string.nueva_meta
        SeccionFinanzas.DEUDAS -> R.string.nueva_deuda
        else -> R.string.nuevo_movimiento
    }

private const val RECIENTES = 5

/**
 * El dinero: resumen, historial, plan, ahorro, deudas y gráficas y, encima, el formulario o las categorías
 * si se abren. [pedida] es la sección que pide abrir un aviso o una tarjeta de Inicio.
 */
@Composable
internal fun PantallaFinanzas(
    almacen: AlmacenFinanzas,
    avisos: ControlAvisos,
    pedida: SeccionFinanzas?,
    alLlegar: () -> Unit,
    pedirPermiso: () -> Unit,
    campana: @Composable () -> Unit,
) {
    val hoy = fechaActual()
    val movimientos = remember(almacen.version) { almacen.movimientos() }
    val categorias = remember(almacen.version) { almacen.categorias() }
    val presupuestos = remember(almacen.version) { almacen.presupuestos() }
    val pagos = remember(almacen.version) { almacen.pagosFijos() }
    val resueltos = remember(almacen.version) { almacen.cobrosResueltos() }
    val metas = remember(almacen.version) { almacen.metas().conAportes(almacen.aportes()) }
    val deudas = remember(almacen.version) { almacen.deudas().conAbonos(movimientos) }
    val separado = almacen.cuentasSeparadas
    val dinero = remember(almacen.version, separado) {
        val traslados = almacen.traslados()
        DineroSeparado(separado, almacen.cuentasDinero(), traslados, saldosPorCuenta(movimientos, traslados))
    }
    var seccion by rememberSaveable { mutableStateOf(SeccionFinanzas.RESUMEN) }
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es uno nuevo.
    var enLimite by rememberSaveable { mutableStateOf<Long?>(null) } // Por categoría; 0 es uno nuevo.
    var enPago by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es uno nuevo.
    var pagando by rememberSaveable { mutableStateOf<Long?>(null) }
    var omitiendo by remember { mutableStateOf<PagoFijo?>(null) }
    var lugares by rememberSaveable { mutableStateOf(emptyList<LugarFinanzas>()) } // El último se ve.
    var enCategorias by rememberSaveable { mutableStateOf(false) }
    var eligiendoMoneda by rememberSaveable { mutableStateOf(false) }
    var fallo by remember { mutableStateOf(false) }

    LaunchedEffect(pedida) {
        if (pedida != null) {
            seccion = pedida
            lugares = emptyList() // Lo que estuviera abierto taparía la sección.
            alLlegar()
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

    val irA = { lugar: LugarFinanzas -> lugares = lugares + lugar }
    /** Lo que es de una deuda se cambia desde ella, para que lo que falta siga cuadrando. */
    fun abrir(id: Long) {
        val deudaId = movimientos.find { it.id == id }?.deudaId
        if (deudaId == null) enFormulario = id else irA(LugarFinanzas.Deuda(deudaId))
    }

    AlLlegar(TipoHallazgo.MOVIMIENTO, TipoHallazgo.PAGO_FIJO, TipoHallazgo.META, TipoHallazgo.DEUDA) { pedido ->
        lugares = emptyList()
        pagando = null
        enPago = null
        enLimite = null
        enFormulario = null
        enCategorias = false
        when (pedido.tipo) {
            TipoHallazgo.PAGO_FIJO -> {
                seccion = SeccionFinanzas.PLAN
                enPago = pedido.id
            }
            TipoHallazgo.META -> {
                seccion = SeccionFinanzas.AHORRO
                irA(LugarFinanzas.Meta(pedido.id))
            }
            TipoHallazgo.DEUDA -> {
                seccion = SeccionFinanzas.DEUDAS
                irA(LugarFinanzas.Deuda(pedido.id))
            }
            else -> {
                seccion = SeccionFinanzas.HISTORIAL
                abrir(pedido.id)
            }
        }
    }

    val estados = rememberSaveableStateHolder()
    // Va antes que los lugares: también se abre desde una cuenta, y al cerrarlo se vuelve a ella.
    val formulario = enFormulario
    val porPagar = pagos.find { it.id == pagando }
    val restanteCon = { movimiento: Movimiento -> presupuestos.restanteCon(movimiento, movimientos) }
    if (formulario != null) {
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
            cuentas = dinero.elegibles,
            cuentaInicial = dinero.propuesta(movimientos),
        )
    } else if (lugares.isNotEmpty()) {
        PantallaDeLugar(
            lugar = lugares.last(),
            almacen = almacen,
            metas = metas,
            deudas = deudas,
            movimientos = movimientos,
            dinero = dinero,
            proyectar = { proyectar(hoy, movimientos, metas.apartado(), pagos, resueltos, deudas) },
            categorias = categorias,
            hoy = hoy,
            restanteCon = restanteCon,
            intentar = ::intentar,
            pedirPermiso = pedirPermiso,
            alIr = irA,
            alAbrir = ::abrir,
            alVolver = { lugares = lugares.dropLast(1) },
            alSalir = { lugares = emptyList() },
        )
    } else if (porPagar != null) {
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
            cuentas = dinero.elegibles,
            cuentaInicial = dinero.propuesta(movimientos),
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
            alCrear = {
                when (seccion) {
                    SeccionFinanzas.AHORRO -> irA(LugarFinanzas.EditarMeta())
                    SeccionFinanzas.DEUDAS -> irA(LugarFinanzas.EditarDeuda())
                    else -> enFormulario = 0
                }
            },
            alAbrirCategorias = { enCategorias = true },
            alAbrirMoneda = { eligiendoMoneda = true },
            alIr = irA,
            campana = campana,
        ) {
            if (movimientos.isEmpty() && seccion.soloHistorial) {
                Vacio(stringResource(R.string.sin_movimientos))
                return@Marco
            }
            // Conserva los filtros y el mes elegido al pasar de una sección a otra.
            estados.SaveableStateProvider(seccion) {
                when (seccion) {
                    SeccionFinanzas.RESUMEN -> Resumen(
                        movimientos = movimientos,
                        apartado = metas.apartado(),
                        deudas = deudas,
                        dinero = dinero,
                        moneda = almacen.moneda,
                        hoy = hoy,
                        alAbrir = ::abrir,
                        alIr = irA,
                        alVerDeudas = { seccion = SeccionFinanzas.DEUDAS },
                        alVerTodos = { seccion = SeccionFinanzas.HISTORIAL },
                    )
                    SeccionFinanzas.HISTORIAL ->
                        Historial(movimientos, categorias, dinero.elegibles, almacen.moneda, hoy, ::abrir)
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
                    SeccionFinanzas.AHORRO ->
                        SeccionAhorro(metas, movimientos.saldo(), almacen.moneda, hoy, irA)
                    SeccionFinanzas.DEUDAS -> SeccionDeudas(deudas, almacen.moneda, hoy, irA)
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
    alIr: (LugarFinanzas) -> Unit,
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
                                listOf(
                                    R.string.cuentas_separadas to LugarFinanzas.Cuentas,
                                    R.string.simulador_de_deudas to LugarFinanzas.Simulador,
                                ).forEach { (nombre, lugar) ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(nombre)) },
                                        onClick = {
                                            menuAbierto = false
                                            alIr(lugar)
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
                Secciones(SeccionFinanzas.entries.map { it.nombre }, seccion.ordinal) {
                    alElegirSeccion(SeccionFinanzas.entries[it])
                }
            }
        },
        floatingActionButton = {
            BotonMas(seccion.crear, alCrear)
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
    apartado: Long,
    deudas: List<EstadoDeuda>,
    dinero: DineroSeparado,
    moneda: Moneda,
    hoy: LocalDate,
    alAbrir: (Long) -> Unit,
    alIr: (LugarFinanzas) -> Unit,
    alVerDeudas: () -> Unit,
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
        SobreColor(MaterialTheme.colorScheme.primaryContainer) {
            Tarjeta {
                Saldos(movimientos.saldo(), apartado, moneda)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Cantidad(R.string.total_ingresos, moneda.formato(total.ingresos), Modifier.weight(1f))
                    Cantidad(R.string.total_gastos, moneda.formato(total.gastos), Modifier.weight(1f))
                }
                // Sin esto, los ingresos menos los gastos no darían el saldo.
                val prestado = movimientos.deDeudas()
                if (prestado != 0L) {
                    Cantidad(
                        R.string.prestamos,
                        (if (prestado > 0) "+" else "") + moneda.formato(prestado),
                        Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        if (dinero.separado) {
            Tarjeta {
                SaldosDeCuentas(dinero.cuentas, dinero.saldos, moneda, alIr)
                TextButton(onClick = { alIr(LugarFinanzas.Trasladar()) }, contentPadding = SIN_MARGEN) {
                    Text(stringResource(R.string.pasar_dinero))
                }
            }
        }
        if (deudas.any { it.pendiente }) {
            Tarjeta {
                SentidoDeuda.entries.forEach {
                    Renglon(stringResource(it.nombre), moneda.formato(deudas.porPagar(it)), alVerDeudas)
                }
            }
        }
        Tarjeta {
            Text(hoy.mesCorto(), style = MaterialTheme.typography.titleLarge)
            BarraPartida(
                delMes.ingresos, delMes.gastos, colorIngreso, colorGasto,
                Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
            TotalesDelMes(delMes, moneda)
            OutlinedButton(onClick = { alIr(LugarFinanzas.Proyeccion) }, Modifier.padding(top = 12.dp)) {
                Text(stringResource(R.string.ver_proyeccion))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TituloDeLista(stringResource(R.string.recientes), Modifier.weight(1f), PaddingValues(start = 4.dp))
            TextButton(onClick = alVerTodos) { Text(stringResource(R.string.ver_todos)) }
        }
        Surface(shape = formaTarjeta, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(vertical = 6.dp)) {
                movimientos.take(RECIENTES).forEach {
                    FilaMovimiento(it, moneda, dinero.elegibles, conDia = true, margen = 16.dp) { alAbrir(it.id) }
                }
            }
        }
    }
}

@Composable
internal fun Tarjeta(contenido: @Composable () -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = formaTarjeta,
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
        saldo?.let { R.string.saldo_total to it },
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

/** Un movimiento en una lista. La flecha, su color y el signo dicen si entró o salió dinero. Con [cuentas], dice en cuál. */
@Composable
internal fun FilaMovimiento(
    movimiento: Movimiento,
    moneda: Moneda,
    cuentas: List<CuentaDinero> = emptyList(),
    conDia: Boolean = false,
    margen: Dp = 4.dp,
    alTocar: () -> Unit,
) {
    val esIngreso = movimiento.tipo == TipoMovimiento.INGRESO
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = alTocar)
            .padding(horizontal = margen, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val color = if (esIngreso) colorIngreso else colorGasto
        Box(
            Modifier
                .size(38.dp)
                .background(color.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (esIngreso) R.drawable.ic_ingreso else R.drawable.ic_gasto),
                stringResource(if (esIngreso) R.string.ingreso else R.string.gasto),
                Modifier.size(20.dp),
                tint = color,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(movimiento.concepto, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val cuando = if (conDia) {
                val fecha = movimiento.fecha
                "${fecha.diaCorto().lowercase()} ${fecha.dayOfMonth} ${fecha.mesCorto().lowercase()}"
            } else {
                horaCorta(movimiento.minuto)
            }
            Text(
                listOfNotNull(
                    movimiento.categoria.nombre,
                    cuentas.find { it.id == movimiento.cuentaId }?.nombre,
                    cuando,
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            (if (esIngreso) "+" else "") + moneda.formato(movimiento.efecto),
            style = MaterialTheme.typography.titleMedium,
        )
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
