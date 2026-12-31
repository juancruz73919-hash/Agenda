package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.agenda.personal.Moneda
import com.agenda.personal.R
import com.agenda.personal.aCantidad
import com.agenda.personal.aCentavos
import com.agenda.personal.conMiles
import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.TipoMovimiento
import com.agenda.personal.enEspanol
import com.agenda.personal.formato
import com.agenda.personal.horaCorta
import com.agenda.personal.limpiarCantidad
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

private enum class DialogoMovimiento { FECHA, HORA, CATEGORIA, BORRAR }

/** Pantalla para registrar un ingreso o un gasto, o cambiarlo si [movimiento] no es null. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormularioMovimiento(
    movimiento: Movimiento?,
    categorias: List<Categoria>,
    moneda: Moneda,
    hoy: LocalDate,
    alGuardar: (Movimiento) -> Unit,
    alBorrar: () -> Unit,
    alCrearCategoria: (Categoria) -> Unit,
    alCerrar: () -> Unit,
) {
    // Nace con el formulario y sobrevive a girar el celular: guardar dos veces escribe lo mismo.
    val operacion = rememberSaveable { movimiento?.operacion ?: UUID.randomUUID().toString() }
    var tipo by rememberSaveable { mutableStateOf(movimiento?.tipo ?: TipoMovimiento.GASTO) }
    var cantidad by rememberSaveable { mutableStateOf(movimiento?.let { aCantidad(it.centavos) }.orEmpty()) }
    var concepto by rememberSaveable { mutableStateOf(movimiento?.concepto.orEmpty()) }
    // Por nombre, para que una categoría recién creada quede elegida en cuanto aparece.
    var nombreCategoria by rememberSaveable { mutableStateOf(movimiento?.categoria?.nombre) }
    var fecha by rememberSaveable { mutableStateOf(movimiento?.fecha ?: hoy) }
    var minuto by rememberSaveable {
        mutableStateOf(movimiento?.minuto ?: LocalTime.now().let { it.hour * 60 + it.minute })
    }
    var notas by rememberSaveable { mutableStateOf(movimiento?.notas.orEmpty()) }
    var dialogo by rememberSaveable { mutableStateOf<DialogoMovimiento?>(null) }

    val delTipo = categorias.filter { it.tipo == tipo }
    val categoria = delTipo.find { it.nombre == nombreCategoria }
    val centavos = aCentavos(cantidad)
    // Una cantidad guardada con centavos se puede seguir editando aunque la moneda no los use.
    val conDecimales = moneda.decimales || (movimiento != null && movimiento.centavos % 100 != 0L)
    BackHandler(onBack = alCerrar)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val texto = if (movimiento == null) R.string.nuevo_movimiento else R.string.editar_movimiento
                    Text(stringResource(texto))
                },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                    }
                },
                actions = {
                    if (movimiento != null) {
                        IconButton(onClick = { dialogo = DialogoMovimiento.BORRAR }) {
                            Icon(painterResource(R.drawable.ic_borrar), stringResource(R.string.borrar))
                        }
                    }
                    Button(
                        onClick = {
                            alGuardar(
                                Movimiento(
                                    id = movimiento?.id ?: 0,
                                    operacion = operacion,
                                    centavos = centavos,
                                    concepto = concepto.trim(),
                                    categoria = categoria!!,
                                    fecha = fecha,
                                    minuto = minuto,
                                    notas = notas.trim(),
                                ),
                            )
                        },
                        enabled = centavos > 0 && concepto.isNotBlank() && categoria != null,
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(stringResource(R.string.guardar)) }
                },
            )
        },
    ) { margenes ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(TipoMovimiento.GASTO, TipoMovimiento.INGRESO).forEachIndexed { i, opcion ->
                    SegmentedButton(
                        selected = tipo == opcion,
                        onClick = { tipo = opcion },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                    ) { Text(stringResource(opcion.nombre)) }
                }
            }
            OutlinedTextField(
                value = cantidad,
                onValueChange = { cantidad = limpiarCantidad(it, conDecimales) },
                label = { Text(stringResource(R.string.cantidad)) },
                prefix = { Text(moneda.simbolo) },
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall,
                visualTransformation = remember(moneda) { SeparadorDeMiles(moneda) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (conDecimales) KeyboardType.Decimal else KeyboardType.Number,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = concepto,
                onValueChange = { concepto = it },
                label = { Text(stringResource(R.string.concepto)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.categoria),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                delTipo.forEach {
                    FilterChip(
                        selected = it == categoria,
                        onClick = { nombreCategoria = it.nombre },
                        label = { Text(it.nombre) },
                    )
                }
                AssistChip(
                    onClick = { dialogo = DialogoMovimiento.CATEGORIA },
                    label = { Text(stringResource(R.string.nueva_categoria)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_mas), contentDescription = null) },
                )
            }
            Dato(R.string.fecha, fecha.enEspanol()) { dialogo = DialogoMovimiento.FECHA }
            Dato(R.string.hora, horaCorta(minuto)) { dialogo = DialogoMovimiento.HORA }
            OutlinedTextField(
                value = notas,
                onValueChange = { notas = it },
                label = { Text(stringResource(R.string.notas_opcionales)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val cerrar = { dialogo = null }
    when (dialogo) {
        // El saldo es lo que hay ahora, así que no se registran movimientos de días que no han llegado.
        DialogoMovimiento.FECHA -> ElegirFecha(fecha, cerrar, hasta = hoy) { fecha = it }
        DialogoMovimiento.HORA -> ElegirHora(R.string.hora, minuto, cerrar) { minuto = it }
        DialogoMovimiento.CATEGORIA -> NombrarCategoria(Categoria(tipo = tipo, nombre = ""), categorias, cerrar) {
            alCrearCategoria(it)
            nombreCategoria = it.nombre
        }
        DialogoMovimiento.BORRAR -> movimiento?.let {
            AlertDialog(
                onDismissRequest = cerrar,
                title = { Text(stringResource(R.string.confirmar_borrar_movimiento)) },
                text = {
                    Text(stringResource(R.string.saldo_se_recalcula, it.concepto, moneda.formato(it.efecto)))
                },
                confirmButton = {
                    TextButton(onClick = alBorrar) { Text(stringResource(R.string.borrar)) }
                },
                dismissButton = {
                    TextButton(onClick = cerrar) { Text(stringResource(R.string.cancelar)) }
                },
            )
        }
        null -> Unit
    }
}

internal val TipoMovimiento.nombre: Int
    get() = if (this == TipoMovimiento.INGRESO) R.string.ingreso else R.string.gasto

/** Muestra "1250000.5" como "1.250.000,5" sin cambiar lo que se escribe. */
private class SeparadorDeMiles(private val moneda: Moneda) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val entero = text.text.substringBefore('.')
        val visible = moneda.conMiles(entero) + text.text.drop(entero.length).replace('.', moneda.decimal)
        // Dónde queda en lo visible cada posición de lo escrito: tras un dígito, antes del separador.
        val lugares = listOf(0) + visible.indices.filter { visible[it] != moneda.miles }.map { it + 1 }
        val posiciones = object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = lugares[offset]
            override fun transformedToOriginal(offset: Int) = lugares.indexOfLast { it <= offset }
        }
        return TransformedText(AnnotatedString(visible), posiciones)
    }
}
