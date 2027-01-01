package com.agenda.personal.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.agenda.personal.EstadoDeuda
import com.agenda.personal.EstadoMeta
import com.agenda.personal.Proyeccion
import com.agenda.personal.apartado
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.CuentaDinero
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.Traslado
import com.agenda.personal.gasto
import com.agenda.personal.saldo
import java.io.Serializable
import java.time.LocalDate
import java.time.LocalDateTime

/** Una pantalla que se abre encima de las secciones. Con id 0, el formulario es de una nueva. */
internal sealed interface LugarFinanzas : Serializable {
    data class Meta(val id: Long) : LugarFinanzas
    data class EditarMeta(val id: Long = 0) : LugarFinanzas
    data class Aportar(val metaId: Long, val id: Long = 0) : LugarFinanzas
    data class Comprar(val metaId: Long) : LugarFinanzas
    data class Deuda(val id: Long) : LugarFinanzas
    data class EditarDeuda(val id: Long = 0) : LugarFinanzas
    data class Abonar(val deudaId: Long, val id: Long = 0) : LugarFinanzas

    data object Cuentas : LugarFinanzas {
        private fun readResolve(): Any = Cuentas
    }
    data class Cuenta(val id: Long) : LugarFinanzas
    data class EditarCuenta(val id: Long = 0) : LugarFinanzas
    data class Trasladar(val id: Long = 0, val desde: Long? = null) : LugarFinanzas
    data object Proyeccion : LugarFinanzas {
        private fun readResolve(): Any = Proyeccion
    }
    data object Simulador : LugarFinanzas {
        private fun readResolve(): Any = Simulador
    }
}

/**
 * La pantalla de ese [lugar]. [alIr] abre otra encima, [alVolver] cierra esta y [alSalir] las cierra
 * todas, al borrar lo que mostraban. [alAbrir] abre un movimiento. [intentar] hace un cambio y dice si se guardó.
 */
@Composable
internal fun PantallaDeLugar(
    lugar: LugarFinanzas,
    almacen: AlmacenFinanzas,
    metas: List<EstadoMeta>,
    deudas: List<EstadoDeuda>,
    movimientos: List<Movimiento>,
    dinero: DineroSeparado,
    proyectar: () -> Proyeccion,
    categorias: List<Categoria>,
    hoy: LocalDate,
    restanteCon: (Movimiento) -> Long?,
    intentar: (() -> Unit) -> Boolean,
    pedirPermiso: () -> Unit,
    alIr: (LugarFinanzas) -> Unit,
    alAbrir: (Long) -> Unit,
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
                    cuentas = dinero.elegibles,
                    cuentaInicial = dinero.propuesta(movimientos),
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
                cuentas = dinero.elegibles,
                cuentaInicial = dinero.propuesta(movimientos),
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
                    cuentas = dinero.elegibles,
                    cuentaInicial = dinero.propuesta(movimientos),
                    moneda = moneda,
                    hoy = hoy,
                    alGuardar = { operacion, centavos, fecha, cuentaId ->
                        volverSi(intentar { almacen.abonar(estado.deuda, operacion, centavos, fecha, cuentaId) })
                    },
                    alBorrar = { volverSi(intentar { almacen.borrar(lugar.id) }) },
                    alCerrar = alVolver,
                )
            }
            LugarFinanzas.Cuentas -> PantallaCuentasDinero(
                separadas = almacen.cuentasSeparadas,
                cuentas = dinero.cuentas,
                saldos = dinero.saldos,
                moneda = moneda,
                alSeparar = { intentar { almacen.separarCuentas(it) } },
                alIr = alIr,
                alCerrar = alVolver,
            )
            is LugarFinanzas.Cuenta -> dinero.cuentas.find { it.id == lugar.id }?.let { cuenta ->
                DetalleCuentaDinero(
                    cuenta = cuenta,
                    cuentas = dinero.cuentas,
                    saldo = dinero.saldos[cuenta.id] ?: 0,
                    movimientos = movimientos,
                    traslados = dinero.traslados,
                    moneda = moneda,
                    alIr = alIr,
                    alAbrir = alAbrir,
                    alCerrar = alVolver,
                )
            } ?: LaunchedEffect(Unit) { alVolver() }
            is LugarFinanzas.EditarCuenta -> FormularioCuentaDinero(
                cuenta = dinero.cuentas.find { it.id == lugar.id },
                cuentas = dinero.cuentas,
                alGuardar = { volverSi(intentar { almacen.guardarCuenta(it) }) },
                // Su detalle, que está debajo, se cierra solo al no encontrarla.
                alBorrar = { volverSi(intentar { almacen.borrarCuenta(lugar.id) }) },
                alCerrar = alVolver,
            )
            is LugarFinanzas.Trasladar -> FormularioTraslado(
                traslado = dinero.traslados.find { it.id == lugar.id },
                desdeInicial = lugar.desde,
                cuentas = dinero.cuentas,
                saldos = dinero.saldos,
                moneda = moneda,
                hoy = hoy,
                alGuardar = { volverSi(intentar { almacen.guardarTraslado(it) }) },
                alBorrar = { volverSi(intentar { almacen.borrarTraslado(lugar.id) }) },
                alCerrar = alVolver,
            )
            LugarFinanzas.Proyeccion -> PantallaProyeccion(remember { proyectar() }, moneda, hoy, alVolver)
            LugarFinanzas.Simulador -> PantallaSimulador(moneda, hoy, alVolver)
        }
    }
}

/** El dinero repartido en cuentas. Si la persona no lo separa, [separado] es false y no se ofrece ninguna. */
internal class DineroSeparado(
    val separado: Boolean,
    val cuentas: List<CuentaDinero>,
    val traslados: List<Traslado>,
    val saldos: Map<Long?, Long>,
) {
    /** Las que se pueden elegir al registrar algo. */
    val elegibles: List<CuentaDinero> get() = if (separado) cuentas else emptyList()

    /** Para un movimiento nuevo, la del último que se registró. */
    fun propuesta(movimientos: List<Movimiento>): Long? =
        if (separado) movimientos.maxByOrNull { it.id }?.cuentaId else null
}
