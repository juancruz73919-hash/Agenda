package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import com.agenda.personal.Moneda
import com.agenda.personal.R
import com.agenda.personal.aCantidad
import com.agenda.personal.aCentavos
import com.agenda.personal.datos.CuentaDinero
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.Traslado
import com.agenda.personal.enEspanol
import com.agenda.personal.fechaCorta
import com.agenda.personal.formato
import com.agenda.personal.repite
import java.time.LocalDate
import java.util.UUID

/** Cuántos movimientos se ven en una cuenta; los demás están en el historial. */
private const val MOVIMIENTOS_DE_CUENTA = 20

/** Las cuentas con su saldo y, si hay algo fuera de ellas, lo que no tiene cuenta. */
@Composable
internal fun SaldosDeCuentas(
    cuentas: List<CuentaDinero>,
    saldos: Map<Long?, Long>,
    moneda: Moneda,
    alIr: (LugarFinanzas) -> Unit,
) {
    cuentas.forEach {
        Renglon(it.nombre, moneda.formato(saldos[it.id] ?: 0)) { alIr(LugarFinanzas.Cuenta(it.id)) }
    }
    val sinCuenta = saldos[null] ?: 0
    if (sinCuenta != 0L) Renglon(stringResource(R.string.sin_cuenta), moneda.formato(sinCuenta))
}

/** Enciende o apaga las cuentas y, encendidas, las muestra. */
@Composable
internal fun PantallaCuentasDinero(
    separadas: Boolean,
    cuentas: List<CuentaDinero>,
    saldos: Map<Long?, Long>,
    moneda: Moneda,
    alSeparar: (Boolean) -> Unit,
    alIr: (LugarFinanzas) -> Unit,
    alCerrar: () -> Unit,
) {
    SubPantalla(R.string.cuentas_separadas, alCerrar) {
        Tarjeta {
            Interruptor(R.string.separar_mi_dinero, separadas, alSeparar)
            Ayuda(if (separadas) R.string.ayuda_cuentas_encendidas else R.string.ayuda_cuentas_apagadas)
        }
        if (separadas) {
            Tarjeta {
                SaldosDeCuentas(cuentas, saldos, moneda, alIr)
                Renglon(stringResource(R.string.saldo_total), moneda.formato(saldos.values.sum()))
                if ((saldos[null] ?: 0) != 0L) Ayuda(R.string.ayuda_sin_cuenta)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { alIr(LugarFinanzas.Trasladar()) },
                        enabled = cuentas.isNotEmpty(),
                        contentPadding = SIN_MARGEN,
                    ) { Text(stringResource(R.string.pasar_dinero)) }
                    TextButton(onClick = { alIr(LugarFinanzas.EditarCuenta()) }) {
                        Text(stringResource(R.string.agregar_cuenta))
                    }
                }
            }
        }
    }
}

/** Una cuenta con lo que ha pasado por ella. */
@Composable
internal fun DetalleCuentaDinero(
    cuenta: CuentaDinero,
    cuentas: List<CuentaDinero>,
    saldo: Long,
    movimientos: List<Movimiento>,
    traslados: List<Traslado>,
    moneda: Moneda,
    alIr: (LugarFinanzas) -> Unit,
    alAbrir: (Long) -> Unit,
    alCerrar: () -> Unit,
) {
    val suyos = movimientos.filter { it.cuentaId == cuenta.id }
    val pasos = traslados.filter { it.desde == cuenta.id || it.hacia == cuenta.id }
    SubPantalla(R.string.cuenta_de_dinero, alCerrar) {
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(cuenta.nombre, style = MaterialTheme.typography.titleLarge)
                Text(moneda.formato(saldo), style = MaterialTheme.typography.headlineMedium)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { alIr(LugarFinanzas.Trasladar(desde = cuenta.id)) }) {
                        Text(stringResource(R.string.pasar_dinero))
                    }
                    TextButton(onClick = { alIr(LugarFinanzas.EditarCuenta(cuenta.id)) }) {
                        Text(stringResource(R.string.cambiar_cuenta))
                    }
                }
            }
        }
        if (pasos.isNotEmpty()) {
            Tarjeta {
                Titulo(R.string.entre_cuentas)
                pasos.forEach { paso ->
                    val sale = paso.desde == cuenta.id
                    val otra = nombreDe(cuentas, if (sale) paso.hacia else paso.desde)
                    val texto = stringResource(if (sale) R.string.paso_hacia else R.string.paso_desde, otra)
                    Renglon(
                        "$texto · ${paso.fecha.fechaCorta()}",
                        (if (sale) "" else "+") + moneda.formato(if (sale) -paso.centavos else paso.centavos),
                    ) { alIr(LugarFinanzas.Trasladar(paso.id)) }
                }
            }
        }
        if (suyos.isNotEmpty()) {
            Tarjeta {
                Titulo(R.string.recientes)
                suyos.take(MOVIMIENTOS_DE_CUENTA).forEach {
                    FilaMovimiento(it, moneda, conDia = true) { alAbrir(it.id) }
                }
                if (suyos.size > MOVIMIENTOS_DE_CUENTA) Ayuda(R.string.ayuda_mas_en_historial)
            }
        }
    }
}

/** Crea una cuenta o cambia el nombre de [cuenta] si no es null. */
@Composable
internal fun FormularioCuentaDinero(
    cuenta: CuentaDinero?,
    cuentas: List<CuentaDinero>,
    alGuardar: (CuentaDinero) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(cuenta?.nombre.orEmpty()) }
    var borrando by rememberSaveable { mutableStateOf(false) }
    val escrita = CuentaDinero(cuenta?.id ?: 0, nombre.trim())
    val repetida = cuentas.repite(escrita)
    PantallaFormulario(
        titulo = if (cuenta == null) R.string.agregar_cuenta else R.string.cambiar_cuenta,
        valido = escrita.nombre.isNotEmpty() && !repetida,
        alGuardar = { alGuardar(escrita) },
        alCerrar = alCerrar,
        alBorrar = { borrando = true }.takeIf { cuenta != null },
    ) {
        CampoTexto(R.string.nombre_de_cuenta, nombre) { nombre = it }
        if (repetida) Alerta(stringResource(R.string.cuenta_repetida))
    }
    if (borrando) {
        Confirmar(
            R.string.borrar_cuenta_de_dinero, R.string.borrar_cuenta_conserva, R.string.borrar,
            { borrando = false }, alBorrar,
        )
    }
}

/** Pasa dinero de una cuenta a otra o cambia [traslado] si no es null. [saldos] aún lo incluye. */
@Composable
internal fun FormularioTraslado(
    traslado: Traslado?,
    desdeInicial: Long?,
    cuentas: List<CuentaDinero>,
    saldos: Map<Long?, Long>,
    moneda: Moneda,
    hoy: LocalDate,
    alGuardar: (Traslado) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    // Nace con el formulario y sobrevive a girar el celular: guardar dos veces escribe lo mismo.
    val operacion = rememberSaveable { traslado?.operacion ?: UUID.randomUUID().toString() }
    var desde by rememberSaveable { mutableStateOf(if (traslado == null) desdeInicial else traslado.desde) }
    var hacia by rememberSaveable {
        mutableStateOf(if (traslado == null) cuentas.firstOrNull { it.id != desdeInicial }?.id else traslado.hacia)
    }
    var cantidad by rememberSaveable { mutableStateOf(traslado?.let { aCantidad(it.centavos) }.orEmpty()) }
    var fecha by rememberSaveable { mutableStateOf(traslado?.fecha ?: hoy) }
    var eligiendoFecha by rememberSaveable { mutableStateOf(false) }
    val centavos = aCentavos(cantidad)
    val deEste = when {
        traslado == null -> 0
        traslado.desde == desde -> traslado.centavos
        traslado.hacia == desde -> -traslado.centavos
        else -> 0
    }
    val hay = (saldos[desde] ?: 0) + deEste
    PantallaFormulario(
        titulo = if (traslado == null) R.string.pasar_dinero else R.string.editar_traslado,
        valido = centavos > 0 && desde != hacia,
        alGuardar = { alGuardar(Traslado(traslado?.id ?: 0, operacion, desde, hacia, centavos, fecha)) },
        alCerrar = alCerrar,
        alBorrar = alBorrar.takeIf { traslado != null },
    ) {
        ElegirCuenta(R.string.sale_de, cuentas, desde) { desde = it }
        ElegirCuenta(R.string.entra_a, cuentas, hacia) { hacia = it }
        if (desde == hacia) Alerta(stringResource(R.string.misma_cuenta))
        CampoCantidad(R.string.cantidad, cantidad, moneda, traslado?.centavos) { cantidad = it }
        val textoHay = stringResource(R.string.hay_en_cuenta, nombreDe(cuentas, desde), moneda.formato(hay))
        // Solo avisa: puede faltar registrar un ingreso.
        if (centavos > hay) Alerta(textoHay) else Nota(textoHay)
        Dato(R.string.fecha, fecha.enEspanol()) { eligiendoFecha = true }
        Ayuda(R.string.ayuda_traslado)
    }
    if (eligiendoFecha) ElegirFecha(fecha, { eligiendoFecha = false }, hasta = hoy) { fecha = it }
}

/** Las cuentas para elegir una, o ninguna. */
@Composable
internal fun ElegirCuenta(titulo: Int, cuentas: List<CuentaDinero>, elegida: Long?, alElegir: (Long?) -> Unit) {
    Column {
        TituloCampo(titulo)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (cuentas.map { it.id to it.nombre } + (null to stringResource(R.string.sin_cuenta))).forEach { (id, nombre) ->
                FilterChip(selected = id == elegida, onClick = { alElegir(id) }, label = { Text(nombre) })
            }
        }
    }
}

@Composable
private fun nombreDe(cuentas: List<CuentaDinero>, id: Long?): String =
    cuentas.find { it.id == id }?.nombre ?: stringResource(R.string.sin_cuenta)
