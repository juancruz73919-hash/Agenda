package com.agenda.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agenda.personal.ControlAvisos
import com.agenda.personal.Cuentas
import com.agenda.personal.EstadoCuenta
import com.agenda.personal.R
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.cuando
import com.agenda.personal.cuantoFalta
import com.agenda.personal.datos.AlmacenCuentas
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.TipoCuenta
import com.agenda.personal.duracionCorta
import com.agenda.personal.empieza
import com.agenda.personal.enSemanas
import com.agenda.personal.estados
import com.agenda.personal.fechaCorta
import com.agenda.personal.horaCorta
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

private const val SIGUIENTES_EN_INICIO = 3

internal val TipoCuenta.icono: Int
    get() = when (this) {
        TipoCuenta.EXAMEN -> R.drawable.ic_universidad
        TipoCuenta.VIAJE -> R.drawable.ic_viaje
        TipoCuenta.CUMPLEANOS -> R.drawable.ic_cumpleanos
        TipoCuenta.OTRO -> R.drawable.ic_cuenta
    }

@Composable
internal fun recordarCuentas(almacen: AlmacenCuentas, hoy: LocalDate): Cuentas =
    remember(almacen.version, hoy) { almacen.todas().estados(hoy) }

/** Una ficha por cada cuenta que viene, primero la principal. Sin ninguna no ocupa espacio. */
@Composable
internal fun FranjaCuentas(cuentas: Cuentas, alAbrir: () -> Unit) {
    if (cuentas.proximas.isEmpty()) return
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        cuentas.enOrden.forEach { estado ->
            val principal = estado == cuentas.principal
            val color = estado.cuenta.color
            Surface(
                onClick = alAbrir,
                shape = RoundedCornerShape(12.dp),
                color = if (principal) color.fondo else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (principal) Color.White else MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painterResource(estado.cuenta.tipo.icono),
                        contentDescription = null,
                        Modifier.size(20.dp),
                        tint = if (principal) Color.White else color.borde,
                    )
                    Text(
                        LocalResources.current.cuantoFalta(estado.faltan),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        estado.cuenta.titulo,
                        Modifier.widthIn(max = 180.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Lo que dice la tarjeta de Inicio. Si está [destacado], la principal va en grande y debajo las que siguen. */
@Composable
internal fun ResumenCuentas(cuentas: Cuentas, destacado: Boolean) {
    val principal = cuentas.principal
    val recursos = LocalResources.current
    if (principal == null) {
        Nota(stringResource(R.string.cuentas_vacio))
        return
    }
    if (!destacado) {
        Nota("${principal.cuenta.titulo}: ${recursos.cuantoFalta(principal.faltan).lowercase()}")
        return
    }
    Text(
        recursos.cuantoFalta(principal.faltan),
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold,
    )
    Text(
        principal.cuenta.titulo,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    Nota(principal.cuando())
    Box(Modifier.padding(vertical = 6.dp)) { Barra(principal.fraccion, principal.cuenta.color.borde) }
    val siguientes = cuentas.enOrden.drop(1)
    siguientes.take(SIGUIENTES_EN_INICIO).forEach {
        FilaDeInicio(it.cuenta.titulo, recursos.cuantoFalta(it.faltan), it.cuenta.color)
    }
    val sobran = siguientes.size - SIGUIENTES_EN_INICIO
    if (sobran > 0) Nota(stringResource(R.string.widget_y_mas, sobran))
}

/** Todas las cuentas regresivas: la principal en grande, las que vienen y las que ya pasaron. */
@Composable
internal fun PantallaCuentas(
    almacen: AlmacenCuentas,
    eventos: AlmacenEventos,
    avisos: ControlAvisos,
    anticipacionInicial: Int,
    pedirPermiso: () -> Unit,
    alCerrar: () -> Unit,
) {
    val ahora = horaActual()
    val hoy = ahora.toLocalDate()
    val cuentas = recordarCuentas(almacen, hoy)
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es una nueva.
    var eligiendo by rememberSaveable { mutableStateOf(false) }
    var evento by rememberSaveable { mutableStateOf<Evento?>(null) }
    val formularios = rememberSaveableStateHolder()

    AlLlegar(TipoHallazgo.CUENTA) { enFormulario = it.id }

    evento?.let {
        EditorEvento(it, eventos, avisos, anticipacionInicial, pedirPermiso, alCambiar = { nuevo -> evento = nuevo })
        return
    }

    if (eligiendo) {
        ElegirEvento(
            eventos = remember(eventos.version, hoy) { eventos.desde(hoy).filter { !it.cuentaRegresiva } },
            hoy = hoy,
            alElegir = {
                avisos.cambiar { eventos.contarDias(it.id, true, hoy) }
                pedirPermiso()
                eligiendo = false
            },
            alCerrar = { eligiendo = false },
        )
        return
    }

    val formulario = enFormulario
    val abierta = (cuentas.proximas + cuentas.pasadas).find { it.cuenta.id == formulario }?.cuenta
    // Al cambiar su evento en el calendario la cuenta pudo desaparecer: entonces se ve la lista.
    if (formulario != null && (formulario == 0L || abierta != null)) {
        fun cerrar() {
            formularios.removeState(formulario)
            enFormulario = null
        }
        // Conserva lo escrito mientras se edita el evento.
        formularios.SaveableStateProvider(formulario) {
            FormularioCuenta(
                cuenta = abierta,
                hoy = hoy,
                alGuardar = {
                    avisos.cambiar { almacen.guardar(it) }
                    if (it.avisar) pedirPermiso()
                    cerrar()
                },
                alBorrar = {
                    avisos.cambiar { almacen.borrar(formulario) }
                    cerrar()
                },
                alElegirEvento = {
                    cerrar()
                    eligiendo = true
                },
                alEditarEvento = { evento = eventos.conId(it) },
                alCerrar = ::cerrar,
            )
        }
        return
    }

    SubPantalla(R.string.cuentas, alCerrar, R.string.nueva_cuenta, { enFormulario = 0 }) {
        val principal = cuentas.principal
        if (principal == null) {
            Text(
                stringResource(R.string.sin_cuentas),
                Modifier.padding(20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = { eligiendo = true }, Modifier.padding(horizontal = 20.dp)) {
                Text(stringResource(R.string.elegir_del_calendario))
            }
        } else {
            TarjetaPrincipal(principal, ahora) { enFormulario = principal.cuenta.id }
            cuentas.proximas.filter { it != principal }.forEach { FilaCuenta(it) { enFormulario = it.cuenta.id } }
        }
        if (cuentas.pasadas.isNotEmpty()) {
            Text(
                stringResource(R.string.ya_pasaron),
                Modifier.padding(start = 4.dp, top = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            cuentas.pasadas.forEach { FilaCuenta(it) { enFormulario = it.cuenta.id } }
        }
    }
}

/** La más importante, en grande y con el color de su evento. */
@Composable
private fun TarjetaPrincipal(estado: EstadoCuenta, ahora: LocalDateTime, alTocar: () -> Unit) {
    val cuenta = estado.cuenta
    val recursos = LocalResources.current
    Surface(
        onClick = alTocar,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = cuenta.color.fondo,
        contentColor = Color.White,
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(cuenta.tipo.icono), contentDescription = null)
                Text(cuenta.titulo, style = MaterialTheme.typography.titleLarge)
            }
            if (estado.faltan <= 1) {
                Text(
                    recursos.cuantoFalta(estado.faltan),
                    fontSize = 56.sp,
                    lineHeight = 72.sp,
                    fontWeight = FontWeight.Bold,
                )
            } else {
                Row {
                    Text(
                        "${estado.faltan}",
                        Modifier.alignByBaseline(),
                        fontSize = 80.sp,
                        lineHeight = 96.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        pluralStringResource(R.plurals.dias_sin_numero, estado.faltan),
                        Modifier
                            .alignByBaseline()
                            .padding(start = 10.dp),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
            }
            // El mismo día, lo que importa son las horas.
            val empieza = cuenta.empieza(estado.dia)
            val detalle = when {
                estado.faltan > 0 || empieza == null -> recursos.enSemanas(estado.faltan)
                empieza > ahora -> recursos.getString(
                    R.string.faltan_horas,
                    // Hacia arriba, para no decir 0 min cuando aún no empieza.
                    duracionCorta(Duration.between(ahora, empieza).seconds + 59),
                )
                else -> recursos.getString(R.string.ya_empezo)
            }
            if (detalle != null) Text(detalle, style = MaterialTheme.typography.titleMedium)
            Text(
                estado.cuando(),
                Modifier.padding(top = 4.dp, bottom = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            LinearProgressIndicator(
                progress = { estado.fraccion },
                modifier = Modifier.fillMaxWidth(),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.25f),
                drawStopIndicator = { },
            )
        }
    }
}

@Composable
private fun FilaCuenta(estado: EstadoCuenta, alTocar: () -> Unit) {
    val cuenta = estado.cuenta
    val paso = estado.faltan < 0
    TarjetaTocable(alTocar) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(
                        if (paso) MaterialTheme.colorScheme.surfaceContainerHighest else cuenta.color.fondo,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(cuenta.tipo.icono), contentDescription = null, Modifier.size(22.dp), tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(
                    cuenta.titulo,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Nota(estado.cuando())
            }
            Text(
                LocalResources.current.cuantoFalta(estado.faltan),
                style = if (paso) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleLarge,
                fontWeight = if (paso) null else FontWeight.Bold,
                color = if (paso) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** Los eventos que vienen y aún no tienen cuenta regresiva. */
@Composable
private fun ElegirEvento(eventos: List<Evento>, hoy: LocalDate, alElegir: (Evento) -> Unit, alCerrar: () -> Unit) {
    SubPantalla(R.string.elegir_del_calendario, alCerrar) {
        if (eventos.isEmpty()) {
            Text(
                stringResource(R.string.sin_eventos_para_contar),
                Modifier.padding(20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        eventos.forEach {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { alElegir(it) }
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(12.dp)
                        .background(it.color.borde, CircleShape),
                )
                Column(Modifier.weight(1f)) {
                    Text(it.titulo, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Nota(it.fecha.fechaCorta() + if (it.todoElDia) "" else ", ${horaCorta(it.inicio)}")
                }
                Nota(LocalResources.current.cuantoFalta((it.fecha.toEpochDay() - hoy.toEpochDay()).toInt()))
            }
        }
    }
}
