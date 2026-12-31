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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.agenda.personal.EstadoMeta
import com.agenda.personal.Moneda
import com.agenda.personal.R
import com.agenda.personal.aCantidad
import com.agenda.personal.aCentavos
import com.agenda.personal.apartado
import com.agenda.personal.datos.Aporte
import com.agenda.personal.datos.MetaAhorro
import com.agenda.personal.enEspanol
import com.agenda.personal.fechaCorta
import com.agenda.personal.formato
import java.time.LocalDate
import java.util.UUID

/** Las metas de ahorro, con cuánto falta para cada una. [saldo] cuenta también lo apartado. */
@Composable
internal fun SeccionAhorro(
    metas: List<EstadoMeta>,
    saldo: Long,
    moneda: Moneda,
    hoy: LocalDate,
    alIr: (LugarFinanzas) -> Unit,
) {
    if (metas.isEmpty()) {
        Vacio(stringResource(R.string.sin_metas))
        return
    }
    val (compradas, activas) = metas.partition { it.comprada }
    Lista {
        Tarjeta { Saldos(saldo, metas.apartado(), moneda) }
        activas.forEach { estado ->
            Meta(estado, moneda, hoy, alAbrir = { alIr(LugarFinanzas.Meta(estado.meta.id)) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (estado.alcanzada) {
                        TextButton(
                            onClick = { alIr(LugarFinanzas.Comprar(estado.meta.id)) },
                            contentPadding = SIN_MARGEN,
                        ) { Text(stringResource(R.string.ya_lo_compre)) }
                    } else {
                        TextButton(
                            onClick = { alIr(LugarFinanzas.Aportar(estado.meta.id)) },
                            contentPadding = SIN_MARGEN,
                        ) { Text(stringResource(R.string.apartar_dinero)) }
                    }
                }
            }
        }
        if (compradas.isNotEmpty()) {
            Tarjeta {
                Titulo(R.string.metas_compradas)
                compradas.forEach {
                    Renglon(it.meta.nombre, moneda.formato(it.meta.centavos)) {
                        alIr(LugarFinanzas.Meta(it.meta.id))
                    }
                }
            }
        }
    }
}

/** Una lista de tarjetas que deja ver la última por encima del botón de crear. */
@Composable
internal fun Lista(contenido: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(PaddingValues(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 88.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { contenido() }
}

/** Un nombre y su cantidad, que se pueden tocar si hay [alTocar]. */
@Composable
internal fun Renglon(nombre: String, valor: String, alTocar: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (alTocar == null) Modifier else Modifier.clickable(onClick = alTocar))
            .padding(vertical = if (alTocar == null) 4.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(nombre, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor)
    }
}

/** El disponible en grande y, si hay algo apartado, de dónde sale. */
@Composable
internal fun Saldos(saldo: Long, apartado: Long, moneda: Moneda) {
    Text(stringResource(R.string.saldo_disponible), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(moneda.formato(saldo - apartado), style = MaterialTheme.typography.displaySmall)
    if (apartado != 0L) {
        Renglon(stringResource(R.string.saldo_total), moneda.formato(saldo))
        Renglon(stringResource(R.string.apartado_en_metas), moneda.formato(apartado))
    }
}

@Composable
private fun Meta(
    estado: EstadoMeta,
    moneda: Moneda,
    hoy: LocalDate,
    alAbrir: () -> Unit,
    botones: @Composable () -> Unit,
) {
    Tarjeta {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = alAbrir),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(estado.meta.nombre, style = MaterialTheme.typography.titleMedium)
            AvanceMeta(estado, moneda, hoy)
        }
        botones()
    }
}

@Composable
private fun AvanceMeta(estado: EstadoMeta, moneda: Moneda, hoy: LocalDate) {
    Text(
        when {
            estado.comprada -> stringResource(R.string.meta_comprada)
            estado.alcanzada -> stringResource(R.string.meta_alcanzada)
            else -> stringResource(R.string.faltan, moneda.formato(estado.falta))
        },
        color = if (estado.alcanzada || estado.comprada) colorIngreso else MaterialTheme.colorScheme.onSurface,
    )
    Barra(if (estado.comprada) 1f else estado.parte, if (estado.alcanzada) colorIngreso else colorSaldo)
    Nota(stringResource(R.string.gastado_de, moneda.formato(estado.apartado), moneda.formato(estado.meta.centavos)))
    val fecha = estado.meta.fecha
    if (fecha != null && !estado.alcanzada && !estado.comprada) {
        val porMes = estado.porMes(hoy)
        Nota(
            if (porMes == null) {
                stringResource(R.string.era_para, fecha.corta())
            } else {
                stringResource(R.string.para_el_al_mes, fecha.corta(), moneda.formato(porMes))
            },
        )
    }
}

/** Una meta con todo lo que se ha apartado para ella. */
@Composable
internal fun DetalleMeta(
    estado: EstadoMeta,
    moneda: Moneda,
    hoy: LocalDate,
    alIr: (LugarFinanzas) -> Unit,
    alCerrar: () -> Unit,
) {
    val id = estado.meta.id
    SubPantalla(R.string.meta_de_ahorro, alCerrar) {
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(estado.meta.nombre, style = MaterialTheme.typography.titleLarge)
                AvanceMeta(estado, moneda, hoy)
                if (!estado.comprada) {
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { alIr(LugarFinanzas.Aportar(id)) }) {
                            Text(stringResource(R.string.apartar_dinero))
                        }
                        OutlinedButton(onClick = { alIr(LugarFinanzas.Comprar(id)) }) {
                            Text(stringResource(R.string.ya_lo_compre))
                        }
                    }
                } else {
                    Nota(stringResource(R.string.ayuda_comprada))
                }
                TextButton(onClick = { alIr(LugarFinanzas.EditarMeta(id)) }, contentPadding = SIN_MARGEN) {
                    Text(stringResource(R.string.editar_meta))
                }
            }
        }
        if (estado.aportes.isNotEmpty()) {
            Tarjeta {
                Titulo(R.string.lo_apartado)
                estado.aportes.forEach { aporte ->
                    val texto = (if (aporte.centavos > 0) "+" else "") + moneda.formato(aporte.centavos)
                    // Lo de una meta comprada ya se usó: cambiarlo no movería nada.
                    val abrir = { alIr(LugarFinanzas.Aportar(id, aporte.id)) }.takeIf { !estado.comprada }
                    Renglon(aporte.fecha.fechaCorta(), texto, abrir)
                }
            }
        }
    }
}

/** Crea una meta o cambia [meta] si no es null. */
@Composable
internal fun FormularioMeta(
    meta: MetaAhorro?,
    moneda: Moneda,
    hoy: LocalDate,
    alGuardar: (MetaAhorro) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(meta?.nombre.orEmpty()) }
    var cantidad by rememberSaveable { mutableStateOf(meta?.let { aCantidad(it.centavos) }.orEmpty()) }
    var conFecha by rememberSaveable { mutableStateOf(meta?.fecha != null) }
    var fecha by rememberSaveable { mutableStateOf(meta?.fecha ?: hoy.plusMonths(6)) }
    var eligiendoFecha by rememberSaveable { mutableStateOf(false) }
    var borrando by rememberSaveable { mutableStateOf(false) }
    val centavos = aCentavos(cantidad)
    PantallaFormulario(
        titulo = if (meta == null) R.string.nueva_meta else R.string.editar_meta,
        valido = nombre.isNotBlank() && centavos > 0,
        alGuardar = {
            val fechaElegida = fecha.takeIf { conFecha }
            alGuardar(MetaAhorro(meta?.id ?: 0, nombre.trim(), centavos, fechaElegida, meta?.compra))
        },
        alCerrar = alCerrar,
        alBorrar = { borrando = true }.takeIf { meta != null },
    ) {
        CampoTexto(R.string.para_que_ahorras, nombre) { nombre = it }
        CampoCantidad(R.string.cuanto_cuesta, cantidad, moneda, meta?.centavos) { cantidad = it }
        Interruptor(R.string.tiene_fecha, conFecha) { conFecha = it }
        if (conFecha) {
            Dato(R.string.para_cuando, fecha.enEspanol()) { eligiendoFecha = true }
            Ayuda(R.string.ayuda_fecha_meta)
        }
        Ayuda(R.string.ayuda_apartar)
    }
    if (eligiendoFecha) ElegirFecha(fecha, { eligiendoFecha = false }) { fecha = it }
    if (borrando) {
        val texto = if (meta?.compra == null) R.string.meta_devuelve_dinero else R.string.meta_conserva_gasto
        Confirmar(R.string.confirmar_borrar_meta, texto, R.string.borrar, { borrando = false }, alBorrar)
    }
}

/**
 * Aparta dinero para una meta, lo devuelve o cambia [aporte]. [otros] es lo que suman sus demás aportes y
 * [disponible], lo que hay sin apartar, ambos sin contar este.
 */
@Composable
internal fun FormularioAporte(
    metaId: Long,
    aporte: Aporte?,
    otros: Long,
    disponible: Long,
    moneda: Moneda,
    hoy: LocalDate,
    alGuardar: (Aporte) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    // Nace con el formulario y sobrevive a girar el celular: guardar dos veces escribe lo mismo.
    val operacion = rememberSaveable { aporte?.operacion ?: UUID.randomUUID().toString() }
    var aparta by rememberSaveable { mutableStateOf(aporte == null || aporte.centavos > 0) }
    val inicial = aporte?.let { kotlin.math.abs(it.centavos) }
    var cantidad by rememberSaveable { mutableStateOf(inicial?.let(::aCantidad).orEmpty()) }
    var fecha by rememberSaveable { mutableStateOf(aporte?.fecha ?: hoy) }
    var eligiendoFecha by rememberSaveable { mutableStateOf(false) }
    val centavos = aCentavos(cantidad) * if (aparta) 1 else -1
    PantallaFormulario(
        titulo = when {
            aporte != null -> R.string.editar_aporte
            aparta -> R.string.apartar_dinero
            else -> R.string.devolver_al_disponible
        },
        valido = centavos != 0L && otros + centavos >= 0,
        alGuardar = { alGuardar(Aporte(aporte?.id ?: 0, operacion, metaId, centavos, fecha)) },
        alCerrar = alCerrar,
        // Sin este, no puede quedar devuelto más de lo que se apartó.
        alBorrar = alBorrar.takeIf { aporte != null && otros >= 0 },
    ) {
        DosOpciones(R.string.apartar, R.string.devolver, aparta) { aparta = it }
        CampoCantidad(R.string.cantidad, cantidad, moneda, inicial) { cantidad = it }
        when {
            otros + centavos < 0 ->
                Alerta(stringResource(R.string.devuelve_de_mas, moneda.formato(otros.coerceAtLeast(0))))
            aparta && centavos > disponible ->
                Alerta(stringResource(R.string.aparta_de_mas, moneda.formato(disponible)))
            aparta -> Nota(stringResource(R.string.disponible_ahora, moneda.formato(disponible)))
            else -> Nota(stringResource(R.string.apartado_ahora, moneda.formato(otros)))
        }
        Dato(R.string.fecha, fecha.enEspanol()) { eligiendoFecha = true }
    }
    if (eligiendoFecha) ElegirFecha(fecha, { eligiendoFecha = false }, hasta = hoy) { fecha = it }
}

@Composable
internal fun Alerta(texto: String) =
    Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)

@Composable
internal fun Confirmar(titulo: Int, texto: Int, accion: Int, alCerrar: () -> Unit, alAceptar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(stringResource(titulo)) },
        text = { Text(stringResource(texto)) },
        confirmButton = { TextButton(onClick = alAceptar) { Text(stringResource(accion)) } },
        dismissButton = { TextButton(onClick = alCerrar) { Text(stringResource(R.string.cancelar)) } },
    )
}
