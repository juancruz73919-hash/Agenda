package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agenda.personal.METAS_KCAL
import com.agenda.personal.R
import com.agenda.personal.Rango
import com.agenda.personal.SugerenciaDeMeta
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.aCantidad
import com.agenda.personal.aCentavos
import com.agenda.personal.buscar
import com.agenda.personal.datos.ALIMENTOS_INCLUIDOS
import com.agenda.personal.datos.AjustesBienestar
import com.agenda.personal.datos.Alimento
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.Comida
import com.agenda.personal.datos.ComidaFrecuente
import com.agenda.personal.datos.FinDeMeta
import com.agenda.personal.datos.Ingrediente
import com.agenda.personal.datos.Medida
import com.agenda.personal.datos.NivelActividad
import com.agenda.personal.datos.Nutrientes
import com.agenda.personal.datos.PerfilCalorias
import com.agenda.personal.datos.Sexo
import com.agenda.personal.datos.TipoComida
import com.agenda.personal.datos.total
import com.agenda.personal.enGramos
import com.agenda.personal.enKcal
import com.agenda.personal.enMiles
import com.agenda.personal.historiaDe
import com.agenda.personal.marcasDeEje
import com.agenda.personal.nutrientesPorDia
import com.agenda.personal.promedio
import com.agenda.personal.sugerirMeta
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

private const val MAXIMO_GRAMOS = 5_000

/** Nada tiene más calorías que la grasa pura: unas 900 en 100 gramos. */
private const val MAXIMO_KCAL = 95_000

/** Las cantidades de 100 gramos que se suman, con algo de margen por el redondeo de las etiquetas. */
private const val MAXIMO_MACROS = 10_500

/** Por ejemplo "Proteína 12 g · Carbohidratos 40 g · Grasa 5 g". */
@Composable
internal fun macros(valores: Nutrientes): String = listOf(
    R.string.proteina to valores.proteina,
    R.string.carbohidratos to valores.carbohidratos,
    R.string.grasa to valores.grasa,
).map { (nombre, cantidad) -> "${stringResource(nombre)} ${enGramos(cantidad)}".replace(' ', '\u00A0') }.joinToString(" · ")

@Composable
private fun CifrasDeMacros(valores: Nutrientes) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Cifra(R.string.proteina, enGramos(valores.proteina), Modifier.weight(1f))
        Cifra(R.string.carbohidratos, enGramos(valores.carbohidratos), Modifier.weight(1.4f))
        Cifra(R.string.grasa, enGramos(valores.grasa), Modifier.weight(1f))
    }
}

@Composable
internal fun avanceDeCalorias(centesimas: Int, objetivo: Int?): String =
    if (objetivo == null) enKcal(centesimas)
    else stringResource(R.string.gastado_de, enMiles((centesimas / 100.0).roundToInt().toLong()), enKcal(objetivo * 100))

/** Lo comido en unas fechas: el avance si es un día, los promedios si son más. */
@Composable
internal fun ResumenDeCalorias(comidas: List<Comida>, objetivo: Int?, rango: Rango) {
    val porDia = comidas.nutrientesPorDia()
    if (rango.dias.size == 1) {
        AvanceDelDia(porDia[rango.desde] ?: Nutrientes(), objetivo)
    } else {
        val promedio = porDia.promedio() ?: return
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Cifra(R.string.promedio_diario, enKcal(promedio.kcal), Modifier.weight(1f))
            if (objetivo != null) Cifra(R.string.meta_calorias, enKcal(objetivo * 100), Modifier.weight(1f))
        }
        CifrasDeMacros(promedio)
        Tarjeta {
            Titulo(R.string.calorias_por_dia)
            val kcal = porDia.mapValues { it.value.kcal.toLong() }
            ColumnasPorDia(rango, kcal, marcasDeEje(0, kcal.values.max()), { enKcal(it.toInt()) })
        }
        Nota(stringResource(R.string.ayuda_promedios), Modifier.padding(4.dp))
    }
    val sinAlimentos = comidas.count { it.ingredientes.isEmpty() }
    if (sinAlimentos > 0) {
        Nota(pluralStringResource(R.plurals.comidas_sin_alimentos, sinAlimentos, sinAlimentos), Modifier.padding(4.dp))
    }
}

@Composable
private fun AvanceDelDia(total: Nutrientes, objetivo: Int?) {
    Tarjeta {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val kcal = (total.kcal / 100.0).roundToInt()
            val numero = @Composable {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        enMiles(kcal.toLong()),
                        style = MaterialTheme.typography.displaySmall.copy(fontFamily = letraTitulos),
                    )
                    Nota(
                        if (objetivo == null) stringResource(R.string.kcal)
                        else stringResource(R.string.de_kcal, enMiles(objetivo.toLong())),
                    )
                }
            }
            if (objetivo == null) {
                numero()
            } else {
                Aro(kcal.toFloat() / objetivo, 180.dp) { numero() }
                val faltan = objetivo - kcal
                Text(
                    when {
                        faltan > 0 -> stringResource(R.string.quedan_kcal, enMiles(faltan.toLong()))
                        faltan == 0 -> stringResource(R.string.justo_en_la_meta)
                        else -> stringResource(R.string.encima_kcal, enMiles(-faltan.toLong()))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
    CifrasDeMacros(total)
}

/** La hora a la que suele ser, para lo que se anota en un día que ya pasó. */
private val TipoComida.minutoHabitual: Int
    get() = when (this) {
        TipoComida.DESAYUNO -> 8 * 60
        TipoComida.ALMUERZO -> 13 * 60
        TipoComida.MERIENDA -> 16 * 60
        TipoComida.CENA -> 19 * 60
    }

/** Un botón por cada comida frecuente, que la anota en el [dia] sin abrir nada. */
@Composable
internal fun AnotarFrecuente(almacen: AlmacenBienestar, dia: LocalDate, hoy: LocalDate) {
    val frecuentes = remember(almacen.version) { almacen.frecuentes() }
    if (frecuentes.isEmpty()) return
    Tarjeta {
        Titulo(R.string.anotar_con_un_toque)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            frecuentes.forEach { una ->
                SuggestionChip(
                    onClick = {
                        val minuto = if (dia == hoy) LocalTime.now().let { it.hour * 60 + it.minute } else una.tipo.minutoHabitual
                        almacen.guardar(
                            Comida(dia = dia, minuto = minuto, tipo = una.tipo, nombre = una.nombre, ingredientes = una.ingredientes),
                        )
                    },
                    label = { Text("${una.nombre} · ${enKcal(una.ingredientes.total().kcal)}") },
                )
            }
        }
    }
}

@Composable
internal fun SeccionFrecuentes(almacen: AlmacenBienestar, alAbrir: (Long) -> Unit) {
    val frecuentes = remember(almacen.version) { almacen.frecuentes() }
    Nota(stringResource(R.string.ayuda_frecuentes), Modifier.padding(4.dp))
    frecuentes.forEach { una ->
        TarjetaTocable({ alAbrir(una.id) }) {
            Text(una.nombre, style = MaterialTheme.typography.titleSmall)
            Nota("${stringResource(una.tipo.nombre)} · ${enKcal(una.ingredientes.total().kcal)}")
            Nota(una.ingredientes.joinToString { it.nombre })
        }
    }
}

/** Lo que se agregó, con su total, y el botón para agregar más. */
@Composable
internal fun ListaDeIngredientes(ingredientes: List<Ingrediente>, alAbrir: (Int) -> Unit, alAgregar: () -> Unit) {
    TituloCampo(R.string.alimentos)
    if (ingredientes.isNotEmpty()) {
        Column {
            ingredientes.forEachIndexed { i, uno ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { alAbrir(i) }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(uno.nombre)
                        Nota(stringResource(R.string.gramos_de, enMiles(uno.gramos.toLong())))
                    }
                    Text(enKcal(uno.aporte.kcal), textAlign = TextAlign.End)
                }
            }
        }
        val total = ingredientes.total()
        Tarjeta {
            Text(stringResource(R.string.total_kcal, enKcal(total.kcal)), style = MaterialTheme.typography.titleMedium)
            Nota(macros(total))
        }
    }
    OutlinedButton(onClick = alAgregar) { Text(stringResource(R.string.agregar_alimento)) }
}

/** Buscar un alimento, decir cuántos gramos y, si no está, crearlo. */
@Composable
internal fun ElegirAlimento(almacen: AlmacenBienestar, alElegir: (Ingrediente) -> Unit, alCerrar: () -> Unit) {
    var elegido by rememberSaveable { mutableStateOf<Ingrediente?>(null) }
    var creando by rememberSaveable { mutableStateOf(false) }
    var texto by rememberSaveable { mutableStateOf("") }
    if (creando) {
        return FormularioAlimento(
            null,
            nombreInicial = texto.trim(),
            alGuardar = {
                almacen.guardar(it)
                elegido = Ingrediente(it.nombre, 0, it.por100)
                creando = false
            },
            alCerrar = { creando = false },
        )
    }
    elegido?.let { uno ->
        return FormularioGramos(uno, R.string.agregar_articulo, alElegir, { elegido = null })
    }
    ListaDeAlimentos(
        R.string.agregar_alimento,
        texto,
        { texto = it },
        almacen,
        recientes = remember { almacen.recientes() },
        alTocar = { elegido = it },
        alCrear = { creando = true },
        alCerrar = alCerrar,
    )
}

/** Para saber qué trae un alimento sin registrarlo, y para crear o corregir los propios. */
@Composable
internal fun SeccionAlimentos(almacen: AlmacenBienestar, alAbrir: (Long) -> Unit, alCrear: () -> Unit, alCerrar: () -> Unit) {
    var consultado by rememberSaveable { mutableStateOf<Alimento?>(null) }
    var texto by rememberSaveable { mutableStateOf("") }
    val propios = remember(almacen.version) { almacen.alimentos() }
    AlLlegar(TipoHallazgo.ALIMENTO) { pedido -> consultado = propios.find { it.id == pedido.id } }
    consultado?.let { alimento ->
        return SubPantalla(R.string.calorias_de_alimento, { consultado = null }) {
            var gramos by rememberSaveable { mutableStateOf("100") }
            Text(alimento.nombre, Modifier.padding(4.dp), style = MaterialTheme.typography.titleLarge)
            CampoDeGramos(gramos) { gramos = it }
            AporteDe(Ingrediente(alimento.nombre, gramos.toIntOrNull() ?: 0, alimento.por100))
            if (alimento.id != 0L) {
                OutlinedButton(
                    onClick = {
                        consultado = null
                        alAbrir(alimento.id)
                    },
                ) { Text(stringResource(R.string.editar_alimento)) }
            }
        }
    }
    ListaDeAlimentos(
        R.string.tabla_de_alimentos,
        texto,
        { texto = it },
        almacen,
        recientes = emptyList(),
        alTocar = { uno ->
            consultado = propios.find { it.nombre == uno.nombre && it.por100 == uno.por100 }
                ?: Alimento(nombre = uno.nombre, por100 = uno.por100)
        },
        alCrear = alCrear,
        alCerrar = alCerrar,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListaDeAlimentos(
    titulo: Int,
    texto: String,
    alBuscar: (String) -> Unit,
    almacen: AlmacenBienestar,
    recientes: List<Ingrediente>,
    alTocar: (Ingrediente) -> Unit,
    alCrear: () -> Unit,
    alCerrar: () -> Unit,
) {
    val todos = remember(almacen.version) { almacen.alimentos() }
    val propios = remember(todos, texto) { todos.buscar(texto) }
    val incluidos = remember(texto) { ALIMENTOS_INCLUIDOS.buscar(texto) }
    BackHandler(onBack = alCerrar)
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(titulo)) },
                    navigationIcon = {
                        IconButton(onClick = alCerrar) {
                            Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                        }
                    },
                )
                OutlinedTextField(
                    value = texto,
                    onValueChange = { alBuscar(it.take(100)) },
                    label = { Text(stringResource(R.string.buscar_alimento)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                )
            }
        },
        floatingActionButton = { BotonMas(R.string.crear_alimento, alCrear) },
    ) { margenes ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .imePadding(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp),
        ) {
            if (texto.isBlank() && recientes.isNotEmpty()) {
                item { TituloDeLista(stringResource(R.string.alimentos_recientes)) }
                items(recientes) { FilaDeAlimento(it.nombre, it.por100, it.gramos) { alTocar(it) } }
            }
            if (propios.isNotEmpty()) {
                item { TituloDeLista(stringResource(R.string.tus_alimentos)) }
                items(propios) { FilaDeAlimento(it.nombre, it.por100) { alTocar(Ingrediente(it.nombre, 0, it.por100)) } }
            }
            if (incluidos.isNotEmpty()) {
                item { TituloDeLista(stringResource(R.string.alimentos_de_la_app)) }
                items(incluidos) { FilaDeAlimento(it.nombre, it.por100) { alTocar(Ingrediente(it.nombre, 0, it.por100)) } }
                item { Nota(stringResource(R.string.de_donde_salen), Modifier.padding(4.dp, 16.dp)) }
            }
            if (propios.isEmpty() && incluidos.isEmpty()) {
                item {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Nota(stringResource(R.string.alimento_no_esta, texto.trim()))
                        Button(onClick = alCrear) { Text(stringResource(R.string.crear_alimento)) }
                    }
                }
            }
        }
    }
}

/** Con los [gramos] de la última vez, o los valores de 100 gramos si no hay una. */
@Composable
private fun FilaDeAlimento(nombre: String, por100: Nutrientes, gramos: Int? = null, alTocar: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = alTocar)
            .padding(horizontal = 4.dp, vertical = 10.dp),
    ) {
        Text(nombre)
        if (gramos == null) {
            Nota(stringResource(R.string.por_100_g, enKcal(por100.kcal)))
            Nota(macros(por100))
        } else {
            val cantidad = stringResource(R.string.gramos_de, enMiles(gramos.toLong()))
            Nota("$cantidad · ${enKcal(Ingrediente(nombre, gramos, por100).aporte.kcal)}")
        }
    }
}

@Composable
private fun CampoDeGramos(gramos: String, alCambiar: (String) -> Unit) {
    val mucho = (gramos.toIntOrNull() ?: 0) > MAXIMO_GRAMOS
    Numero(
        gramos,
        R.string.cuantos_gramos,
        stringResource(if (mucho) R.string.error_muchos_gramos else R.string.ayuda_gramos),
        error = mucho || gramos.toIntOrNull() == 0,
        digitos = 5,
        alCambiar = alCambiar,
    )
}

@Composable
private fun AporteDe(ingrediente: Ingrediente) {
    Tarjeta {
        Text(enKcal(ingrediente.aporte.kcal), style = MaterialTheme.typography.headlineSmall)
        Nota(macros(ingrediente.aporte))
    }
}

/** Cuánto se comió de [ingrediente]. Con [alQuitar], es uno que ya estaba en la comida. */
@Composable
internal fun FormularioGramos(
    ingrediente: Ingrediente,
    boton: Int,
    alGuardar: (Ingrediente) -> Unit,
    alCerrar: () -> Unit,
    alQuitar: (() -> Unit)? = null,
) {
    var gramos by rememberSaveable { mutableStateOf(ingrediente.gramos.takeIf { it > 0 }?.toString().orEmpty()) }
    val cantidad = gramos.toIntOrNull() ?: 0
    PantallaFormulario(
        titulo = R.string.cantidad,
        valido = cantidad in 1..MAXIMO_GRAMOS,
        alGuardar = { alGuardar(ingrediente.copy(gramos = cantidad)) },
        alCerrar = alCerrar,
        alBorrar = alQuitar,
        boton = boton,
    ) {
        Text(ingrediente.nombre, style = MaterialTheme.typography.titleLarge)
        CampoDeGramos(gramos) { gramos = it }
        AporteDe(ingrediente.copy(gramos = cantidad.coerceAtMost(MAXIMO_GRAMOS)))
        Nota(stringResource(R.string.por_100_g, enKcal(ingrediente.por100.kcal)))
    }
}

/**
 * Un alimento propio. Los valores se escriben como vengan en la etiqueta, por los gramos que diga, y se
 * guardan por cada 100.
 */
@Composable
internal fun FormularioAlimento(
    alimento: Alimento?,
    nombreInicial: String = "",
    alGuardar: (Alimento) -> Unit,
    alCerrar: () -> Unit,
    alBorrar: (() -> Unit)? = null,
) {
    fun inicial(valor: Int?) = valor?.let { aCantidad(it.toLong()) }.orEmpty()
    var nombre by rememberSaveable { mutableStateOf(alimento?.nombre ?: nombreInicial) }
    var base by rememberSaveable { mutableStateOf("100") }
    var kcal by rememberSaveable { mutableStateOf(inicial(alimento?.por100?.kcal)) }
    var proteina by rememberSaveable { mutableStateOf(inicial(alimento?.por100?.proteina)) }
    var carbohidratos by rememberSaveable { mutableStateOf(inicial(alimento?.por100?.carbohidratos)) }
    var grasa by rememberSaveable { mutableStateOf(inicial(alimento?.por100?.grasa)) }
    var borrando by remember { mutableStateOf(false) }

    val gramos = base.toIntOrNull() ?: 0
    // El tope solo evita que una cantidad absurda no quepa en un entero.
    fun porCien(texto: String) = if (gramos == 0) 0 else (aCentavos(texto).coerceAtMost(1_000_000) * 100.0 / gramos).roundToInt()
    val valores = Nutrientes(porCien(kcal), porCien(proteina), porCien(carbohidratos), porCien(grasa))
    val muchasKcal = valores.kcal > MAXIMO_KCAL
    val muchosMacros = valores.proteina.toLong() + valores.carbohidratos + valores.grasa > MAXIMO_MACROS
    PantallaFormulario(
        titulo = if (alimento == null) R.string.crear_alimento else R.string.editar_alimento,
        valido = nombre.isNotBlank() && gramos > 0 && kcal.isNotEmpty() && !muchasKcal && !muchosMacros,
        alGuardar = { alGuardar(Alimento(alimento?.id ?: 0, nombre.trim(), valores)) },
        alCerrar = alCerrar,
        alBorrar = { borrando = true }.takeIf { alBorrar != null },
    ) {
        CampoTexto(nombre, R.string.nombre, maximo = 100) { nombre = it }
        Numero(base, R.string.valores_por_gramos, stringResource(R.string.ayuda_valores_por), gramos == 0, digitos = 4) {
            base = it
        }
        val unidad = stringResource(R.string.gramos)
        CampoDecimal(
            kcal, R.string.calorias, stringResource(if (muchasKcal) R.string.error_muchas_kcal else R.string.kcal), muchasKcal,
        ) { kcal = it }
        CampoDecimal(proteina, R.string.proteina, unidad, muchosMacros) { proteina = it }
        CampoDecimal(carbohidratos, R.string.carbohidratos, unidad, muchosMacros) { carbohidratos = it }
        CampoDecimal(
            grasa, R.string.grasa, if (muchosMacros) stringResource(R.string.error_muchos_macros) else unidad, muchosMacros,
        ) { grasa = it }
        Ayuda(R.string.ayuda_macros)
    }
    if (borrando && alBorrar != null) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_alimento), stringResource(R.string.borrar_alimento_conserva), alBorrar,
        ) { borrando = false }
    }
}

@Composable
internal fun FormularioFrecuente(
    frecuente: ComidaFrecuente?,
    almacen: AlmacenBienestar,
    alGuardar: (ComidaFrecuente) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(frecuente?.nombre.orEmpty()) }
    var tipo by rememberSaveable { mutableStateOf(frecuente?.tipo ?: TipoComida.DESAYUNO) }
    val alimentos = recordarIngredientes(frecuente?.ingredientes.orEmpty())
    var borrando by remember { mutableStateOf(false) }
    if (editarIngredientes(alimentos, almacen)) return
    PantallaFormulario(
        titulo = if (frecuente == null) R.string.nueva_frecuente else R.string.editar_frecuente,
        valido = nombre.isNotBlank() && alimentos.lista.isNotEmpty(),
        alGuardar = { alGuardar(ComidaFrecuente(frecuente?.id ?: 0, nombre.trim(), tipo, alimentos.lista)) },
        alCerrar = alCerrar,
        alBorrar = { borrando = true }.takeIf { frecuente != null },
    ) {
        CampoTexto(nombre, R.string.nombre, maximo = 200) { nombre = it }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TipoComida.entries.forEach {
                FilterChip(selected = it == tipo, onClick = { tipo = it }, label = { Text(stringResource(it.nombre)) })
            }
        }
        ListaDeIngredientes(alimentos.lista, { alimentos.abierto = it }, { alimentos.abierto = NUEVO })
    }
    if (borrando) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_frecuente), stringResource(R.string.borrar_frecuente_conserva), alBorrar,
        ) { borrando = false }
    }
}

/** En [IngredientesEnEdicion.abierto], que se está agregando uno. */
internal const val NUEVO = -1

/** Los alimentos de una comida mientras se edita, y el puesto del que está [abierto], si hay. */
internal class IngredientesEnEdicion(
    lista: MutableState<List<Ingrediente>>,
    abierto: MutableState<Int?>,
) {
    var lista by lista
    var abierto by abierto
}

@Composable
internal fun recordarIngredientes(iniciales: List<Ingrediente>): IngredientesEnEdicion {
    val lista = rememberSaveable { mutableStateOf(iniciales) }
    val abierto = rememberSaveable { mutableStateOf<Int?>(null) }
    return remember(lista, abierto) { IngredientesEnEdicion(lista, abierto) }
}

/** La pantalla para agregar o cambiar un alimento, encima del formulario. Dice si se está viendo. */
@Composable
internal fun editarIngredientes(alimentos: IngredientesEnEdicion, almacen: AlmacenBienestar): Boolean {
    val abierto = alimentos.abierto ?: return false
    val cerrar = { alimentos.abierto = null }
    val uno = alimentos.lista.getOrNull(abierto)
    if (uno == null) {
        ElegirAlimento(almacen, { alimentos.lista += it; cerrar() }, cerrar)
    } else {
        FormularioGramos(
            uno,
            R.string.guardar,
            alGuardar = { nuevo ->
                alimentos.lista = alimentos.lista.mapIndexed { i, otro -> if (i == abierto) nuevo else otro }
                cerrar()
            },
            alCerrar = cerrar,
            alQuitar = {
                alimentos.lista = alimentos.lista.filterIndexed { i, _ -> i != abierto }
                cerrar()
            },
        )
    }
    return true
}

private val Sexo.nombre: Int
    get() = when (this) {
        Sexo.HOMBRE -> R.string.hombre
        Sexo.MUJER -> R.string.mujer
    }

private val NivelActividad.nombre: Int
    get() = when (this) {
        NivelActividad.POCA -> R.string.actividad_poca
        NivelActividad.LIGERA -> R.string.actividad_ligera
        NivelActividad.MODERADA -> R.string.actividad_moderada
        NivelActividad.ALTA -> R.string.actividad_alta
    }

private val FinDeMeta.nombre: Int
    get() = when (this) {
        FinDeMeta.BAJAR -> R.string.fin_bajar
        FinDeMeta.MANTENER -> R.string.fin_mantener
        FinDeMeta.SUBIR -> R.string.fin_subir
    }

@Composable
private fun <T> Opciones(titulo: Int, opciones: List<T>, elegida: T?, nombre: (T) -> Int, alElegir: (T) -> Unit) {
    TituloCampo(titulo)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opciones.forEach {
            FilterChip(selected = it == elegida, onClick = { alElegir(it) }, label = { Text(stringResource(nombre(it))) })
        }
    }
}

/** Escribir la meta o sacarla de unas preguntas. Vacía, no hay meta. */
@Composable
internal fun FormularioMetaCalorias(
    almacen: AlmacenBienestar,
    ajustes: AjustesBienestar,
    hoy: LocalDate,
    alCerrar: () -> Unit,
) {
    val medidas = remember { almacen.mediciones(LocalDate.ofEpochDay(0), hoy) }
    fun ultima(medida: Medida) = medidas.historiaDe(medida).lastOrNull()?.let { aCantidad(it.second) }.orEmpty()
    var meta by rememberSaveable { mutableStateOf(ajustes.objetivoKcal?.toString().orEmpty()) }
    var sexo by rememberSaveable { mutableStateOf(ajustes.perfil.sexo) }
    var nacimiento by rememberSaveable { mutableStateOf(ajustes.perfil.nacimiento?.toString().orEmpty()) }
    var peso by rememberSaveable { mutableStateOf(ultima(Medida.PESO)) }
    var altura by rememberSaveable { mutableStateOf(ultima(Medida.ALTURA)) }
    var actividad by rememberSaveable { mutableStateOf(ajustes.perfil.actividad) }
    var fin by rememberSaveable { mutableStateOf(ajustes.perfil.fin) }

    val valida = meta.isEmpty() || meta.toInt() in METAS_KCAL
    val anio = nacimiento.toIntOrNull()?.takeIf { hoy.year - it in 0..120 }
    val kilos = aCentavos(peso).takeIf { it in 2_000..40_000 }?.toInt()
    val centimetros = aCentavos(altura).takeIf { it in 10_000..25_000 }?.toInt()
    PantallaFormulario(
        titulo = R.string.meta_calorias,
        valido = valida,
        alGuardar = {
            almacen.guardar(
                ajustes.copy(objetivoKcal = meta.toIntOrNull(), perfil = PerfilCalorias(sexo, anio, actividad, fin)),
            )
            alCerrar()
        },
        alCerrar = alCerrar,
    ) {
        Numero(
            meta, R.string.calorias_al_dia, stringResource(if (valida) R.string.ayuda_meta_calorias else R.string.error_meta_calorias),
            !valida, digitos = 4,
        ) { meta = it }
        Titulo(R.string.sugerir_meta)
        Ayuda(R.string.ayuda_sugerir_meta)
        Opciones(R.string.sexo, Sexo.entries, sexo, { it.nombre }) { sexo = it }
        Numero(
            nacimiento, R.string.anio_nacimiento, stringResource(R.string.ejemplo_anio),
            nacimiento.length == 4 && anio == null, digitos = 4,
        ) { nacimiento = it }
        CampoDecimal(peso, R.string.peso, Medida.PESO.unidad, peso.isNotEmpty() && kilos == null) { peso = it }
        CampoDecimal(
            altura, R.string.altura, stringResource(R.string.error_altura), altura.isNotEmpty() && centimetros == null,
        ) { altura = it }
        Opciones(R.string.cuanto_te_mueves, NivelActividad.entries, actividad, { it.nombre }) { actividad = it }
        Opciones(R.string.que_buscas, FinDeMeta.entries, fin, { it.nombre }) { fin = it }
        val (s, a, f) = Triple(sexo, actividad, fin)
        if (s == null || a == null || f == null || anio == null || kilos == null || centimetros == null) {
            Nota(stringResource(R.string.faltan_datos_meta))
        } else {
            when (val sugerencia = sugerirMeta(s, hoy.year - anio, kilos, centimetros, a, f)) {
                SugerenciaDeMeta.Menor -> Nota(stringResource(R.string.meta_menor_de_edad))
                SugerenciaDeMeta.PesoBajo -> Nota(stringResource(R.string.meta_peso_bajo))
                is SugerenciaDeMeta.Meta -> Tarjeta {
                    Text(
                        stringResource(R.string.meta_sugerida, enKcal(sugerencia.kcal * 100)),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Button(onClick = { meta = "${sugerencia.kcal}" }, Modifier.padding(top = 8.dp)) {
                        Text(stringResource(R.string.usar_esta_meta))
                    }
                }
            }
        }
        Nota(stringResource(R.string.meta_no_medica))
    }
}
