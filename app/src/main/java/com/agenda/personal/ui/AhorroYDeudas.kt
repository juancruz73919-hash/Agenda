package com.agenda.personal.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.agenda.personal.EstadoDeuda
import com.agenda.personal.EstadoMeta
import com.agenda.personal.apartado
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.gasto
import com.agenda.personal.saldo
import java.io.Serializable
import java.time.LocalDate
import java.time.LocalDateTime

/** Una pantalla que se abre desde las metas o las deudas. Con id 0, el formulario es de una nueva. */
internal sealed interface LugarFinanzas : Serializable {
    data class Meta(val id: Long) : LugarFinanzas
    data class EditarMeta(val id: Long = 0) : LugarFinanzas
    data class Aportar(val metaId: Long, val id: Long = 0) : LugarFinanzas
    data class Comprar(val metaId: Long) : LugarFinanzas
    data class Deuda(val id: Long) : LugarFinanzas
    data class EditarDeuda(val id: Long = 0) : LugarFinanzas
    data class Abonar(val deudaId: Long, val id: Long = 0) : LugarFinanzas
}

/**
 * La pantalla de ese [lugar]. [alIr] abre otra encima, [alVolver] cierra esta y [alSalir] las cierra
 * todas, al borrar lo que mostraban. [intentar] hace un cambio y dice si se guardó.
 */
@Composable
internal fun PantallaAhorroYDeudas(
    lugar: LugarFinanzas,
    almacen: AlmacenFinanzas,
    metas: List<EstadoMeta>,
    deudas: List<EstadoDeuda>,
    movimientos: List<Movimiento>,
    categorias: List<Categoria>,
    hoy: LocalDate,
    restanteCon: (Movimiento) -> Long?,
    intentar: (() -> Unit) -> Boolean,
    pedirPermiso: () -> Unit,
    alIr: (LugarFinanzas) -> Unit,
    alVolver: () -> Unit,
    alSalir: () -> Unit,
) {
    val moneda = almacen.moneda
    fun meta(id: Long) = metas.find { it.meta.id == id }
    fun deuda(id: Long) = deudas.find { it.deuda.id == id }
    fun volverSi(guardado: Boolean) {
        if (guardado) alVolver()
    }

    key(lugar) {
        when (lugar) {
            is LugarFinanzas.Meta -> meta(lugar.id)?.let { DetalleMeta(it, moneda, hoy, alIr, alVolver) }
                ?: LaunchedEffect(Unit) { alSalir() }
            is LugarFinanzas.EditarMeta -> FormularioMeta(
                meta = meta(lugar.id)?.meta,
                moneda = moneda,
                hoy = hoy,
                alGuardar = { volverSi(intentar { almacen.guardarMeta(it) }) },
                alBorrar = { if (intentar { almacen.borrarMeta(lugar.id) }) alSalir() },
                alCerrar = alVolver,
            )
            is LugarFinanzas.Aportar -> {
                val estado = meta(lugar.metaId)
                val aporte = estado?.aportes?.find { it.id == lugar.id }
                val este = aporte?.centavos ?: 0
                FormularioAporte(
                    metaId = lugar.metaId,
                    aporte = aporte,
                    otros = (estado?.apartado ?: 0) - este,
                    disponible = movimientos.saldo() - metas.apartado() + este,
                    moneda = moneda,
                    hoy = hoy,
                    alGuardar = { volverSi(intentar { almacen.guardarAporte(it) }) },
                    alBorrar = { volverSi(intentar { almacen.borrarAporte(lugar.id) }) },
                    alCerrar = alVolver,
                )
            }
            is LugarFinanzas.Comprar -> meta(lugar.metaId)?.let { estado ->
                FormularioMovimiento(
                    movimiento = remember { estado.gasto(categorias, LocalDateTime.now()) },
                    categorias = categorias,
                    moneda = moneda,
                    hoy = hoy,
                    restanteCon = restanteCon,
                    alGuardar = { volverSi(intentar { almacen.comprarMeta(lugar.metaId, it) }) },
                    alBorrar = { },
                    alCrearCategoria = { nueva -> intentar { almacen.guardarCategoria(nueva) } },
                    alCerrar = alVolver,
                )
            }
            is LugarFinanzas.Deuda -> deuda(lugar.id)?.let { estado ->
                DetalleDeuda(
                    estado = estado,
                    moneda = moneda,
                    hoy = hoy,
                    alIr = alIr,
                    alCambiar = { intentar { almacen.guardarDeuda(it) } },
                    alCerrar = alVolver,
                )
            } ?: LaunchedEffect(Unit) { alSalir() }
            is LugarFinanzas.EditarDeuda -> FormularioDeuda(
                estado = deuda(lugar.id),
                moneda = moneda,
                hoy = hoy,
                alGuardar = {
                    if (intentar { almacen.guardarDeuda(it) }) {
                        alVolver()
                        if (it.alarma?.activa == true) pedirPermiso()
                    }
                },
                alBorrar = { if (intentar { almacen.borrarDeuda(lugar.id) }) alSalir() },
                alCerrar = alVolver,
            )
            is LugarFinanzas.Abonar -> deuda(lugar.deudaId)?.let { estado ->
                FormularioAbono(
                    estado = estado,
                    abono = estado.abonos.find { it.id == lugar.id },
                    moneda = moneda,
                    hoy = hoy,
                    alGuardar = { operacion, centavos, fecha ->
                        volverSi(intentar { almacen.abonar(estado.deuda, operacion, centavos, fecha) })
                    },
                    alBorrar = { volverSi(intentar { almacen.borrar(lugar.id) }) },
                    alCerrar = alVolver,
                )
            }
        }
    }
}
