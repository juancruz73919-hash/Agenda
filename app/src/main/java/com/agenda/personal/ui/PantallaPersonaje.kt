package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.agenda.personal.Aventura
import com.agenda.personal.EstadoHabilidad
import com.agenda.personal.MONEDAS_DIA_CUMPLIDO
import com.agenda.personal.MONEDAS_LOGRO
import com.agenda.personal.Nivel
import com.agenda.personal.R
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.VIDA_MAXIMA
import com.agenda.personal.VIDA_POR_CUMPLIR
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenRpg
import com.agenda.personal.datos.Compra
import com.agenda.personal.datos.Personaje
import com.agenda.personal.datos.Premio
import com.agenda.personal.fechaCorta
import java.time.LocalDate

/** Las habilidades que se ven en la tarjeta de Inicio. */
private const val HABILIDADES_EN_INICIO = 3

internal val colorMoneda = Color(0xFFF2C14E)
internal val colorVida = Color(0xFFE0566B)

private enum class SeccionPersonaje(val nombre: Int) {
    FICHA(R.string.ficha),
    HABILIDADES(R.string.habilidades),
    TIENDA(R.string.tienda),
}

/** Lo que se está creando o cambiando. */
private enum class EnEdicion { PERSONAJE, HABILIDAD, ATRIBUTO, PREMIO }

/** El personaje, sus habilidades y la tienda. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PantallaPersonaje(
    almacen: AlmacenRpg,
    aventura: Aventura,
    actividades: List<Actividad>,
    hoy: LocalDate,
    alCerrar: () -> Unit,
) {
    var seccion by rememberSaveable { mutableStateOf(SeccionPersonaje.FICHA) }
    var editando by rememberSaveable { mutableStateOf<EnEdicion?>(null) }
    var id by rememberSaveable { mutableLongStateOf(0L) } // 0 es algo nuevo.
    fun editar(que: EnEdicion, cual: Long = 0) {
        id = cual
        editando = que
    }
    AlLlegar(TipoHallazgo.HABILIDAD, TipoHallazgo.ATRIBUTO, TipoHallazgo.PREMIO) {
        when (it.tipo) {
            TipoHallazgo.ATRIBUTO -> editar(EnEdicion.ATRIBUTO, it.id)
            TipoHallazgo.PREMIO -> {
                seccion = SeccionPersonaje.TIENDA
                editar(EnEdicion.PREMIO, it.id)
            }
            else -> {
                seccion = SeccionPersonaje.HABILIDADES
                editar(EnEdicion.HABILIDAD, it.id)
            }
        }
    }
    val cerrarFormulario = { editando = null }
    val habilidades = aventura.habilidades.map { it.habilidad }
    val atributos = aventura.atributos.map { it.atributo }

    when (editando) {
        EnEdicion.PERSONAJE -> FormularioPersonaje(aventura.personaje, hoy, almacen::guardar, cerrarFormulario)
        EnEdicion.HABILIDAD -> FormularioHabilidad(
            habilidad = habilidades.find { it.id == id },
            actividades = actividades,
            atributos = atributos,
            alGuardar = { almacen.guardar(it) },
            alBorrar = { almacen.borrarHabilidad(id) },
            alCerrar = cerrarFormulario,
        )
        EnEdicion.ATRIBUTO -> FormularioAtributo(
            atributo = atributos.find { it.id == id },
            habilidades = habilidades,
            alGuardar = { atributo, suyas -> almacen.guardar(atributo, suyas) },
            alBorrar = { almacen.borrarAtributo(id) },
            alCerrar = cerrarFormulario,
        )
        EnEdicion.PREMIO -> FormularioPremio(
            premio = remember(almacen.version) { almacen.premios() }.find { it.id == id },
            alGuardar = { almacen.guardar(it) },
            alBorrar = { almacen.borrarPremio(id) },
            alCerrar = cerrarFormulario,
        )
        null -> Unit
    }
    if (editando != null) return

    BackHandler(onBack = alCerrar)
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.personaje)) },
                    navigationIcon = {
                        IconButton(onClick = alCerrar) {
                            Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.cerrar))
                        }
                    },
                    actions = {
                        if (seccion == SeccionPersonaje.FICHA) {
                            IconButton(onClick = { editar(EnEdicion.PERSONAJE) }) {
                                Icon(painterResource(R.drawable.ic_editar), stringResource(R.string.editar_personaje))
                            }
                        }
                    },
                )
                SecondaryTabRow(selectedTabIndex = seccion.ordinal) {
                    SeccionPersonaje.entries.forEach {
                        Tab(it == seccion, { seccion = it }, text = { Text(stringResource(it.nombre)) })
                    }
                }
            }
        },
        floatingActionButton = {
            val (nombre, que) = when (seccion) {
                SeccionPersonaje.FICHA -> return@Scaffold
                SeccionPersonaje.HABILIDADES -> R.string.nueva_habilidad to EnEdicion.HABILIDAD
                SeccionPersonaje.TIENDA -> R.string.nuevo_premio to EnEdicion.PREMIO
            }
            FloatingActionButton(onClick = { editar(que) }) {
                Icon(painterResource(R.drawable.ic_mas), stringResource(nombre))
            }
        },
    ) { margenes ->
        // Cada sección empieza arriba.
        key(seccion) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(margenes)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = 12.dp,
                        bottom = if (seccion == SeccionPersonaje.FICHA) 12.dp else 88.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (seccion) {
                    SeccionPersonaje.FICHA -> Ficha(aventura) { editar(EnEdicion.ATRIBUTO, it) }
                    SeccionPersonaje.HABILIDADES ->
                        Habilidades(aventura, actividades) { editar(EnEdicion.HABILIDAD, it) }
                    SeccionPersonaje.TIENDA -> Tienda(almacen, aventura, hoy) { editar(EnEdicion.PREMIO, it) }
                }
            }
        }
    }
}

@Composable
private fun Ficha(aventura: Aventura, alEditarAtributo: (Long) -> Unit) {
    val general = aventura.progreso.general
    Tarjeta {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Emblema(aventura.personaje.avatar, MaterialTheme.colorScheme.primary, 88.dp)
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(aventura.personaje.comoSeLlama(), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.nivel, general.numero),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Monedas(aventura.monedas)
            }
        }
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Experiencia(general, MaterialTheme.colorScheme.primary)
            aventura.vida?.let { Vida(it) }
        }
    }
    TituloDeGrupo(R.string.atributos)
    aventura.atributos.forEach { estado ->
        TarjetaTocable({ alEditarAtributo(estado.atributo.id) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Emoji(estado.atributo.icono, 32.dp)
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 16.dp),
                ) {
                    Text(estado.atributo.nombre, style = MaterialTheme.typography.titleMedium)
                    Nota(
                        estado.habilidades.joinToString { it.nombre }
                            .ifEmpty { stringResource(R.string.atributo_sin_habilidades) },
                    )
                }
                Text("${estado.valor}", style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
    TextButton(onClick = { alEditarAtributo(0) }) { Text(stringResource(R.string.nuevo_atributo)) }
    Tarjeta {
        Text(stringResource(R.string.como_se_juega), style = MaterialTheme.typography.titleSmall)
        Nota(
            stringResource(R.string.reglas_personaje, MONEDAS_DIA_CUMPLIDO, MONEDAS_LOGRO) +
                if (aventura.vida == null) {
                    ""
                } else {
                    "\n" + stringResource(R.string.reglas_vida, VIDA_POR_CUMPLIR, aventura.personaje.dano)
                },
            Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun Habilidades(aventura: Aventura, actividades: List<Actividad>, alEditar: (Long) -> Unit) {
    if (aventura.habilidades.isEmpty()) Vacio(R.string.sin_habilidades)
    aventura.habilidades.forEach { estado ->
        val habilidad = estado.habilidad
        TarjetaTocable({ alEditar(habilidad.id) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Emblema(habilidad.icono, habilidad.color.borde, 52.dp)
                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(habilidad.nombre, style = MaterialTheme.typography.titleMedium)
                    Text(
                        nivelYRango(estado),
                        style = MaterialTheme.typography.titleSmall,
                        color = habilidad.color.borde,
                    )
                    Experiencia(estado.nivel, habilidad.color.borde)
                    estado.siguiente?.let { Nota(stringResource(R.string.siguiente_rango, it.nombre, it.nivel)) }
                    Nota(
                        actividades.filter { it.id in habilidad.actividades }.joinToString { it.nombre }
                            .ifEmpty { stringResource(R.string.habilidad_sin_actividades) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Tienda(almacen: AlmacenRpg, aventura: Aventura, hoy: LocalDate, alEditar: (Long) -> Unit) {
    val premios = remember(almacen.version) { almacen.premios() }
    val compras = remember(almacen.version) { almacen.compras() }
    var porCanjear by remember { mutableStateOf<Premio?>(null) }
    var porDeshacer by remember { mutableStateOf<Compra?>(null) }

    Tarjeta {
        Monedas(aventura.monedas, grande = true)
        Nota(
            stringResource(
                if (aventura.monedas < 0) R.string.monedas_negativas else R.string.como_ganar_monedas,
                MONEDAS_DIA_CUMPLIDO,
                MONEDAS_LOGRO,
            ),
            Modifier.padding(top = 4.dp),
        )
    }
    if (premios.isEmpty()) Vacio(R.string.sin_premios)
    premios.forEach { premio ->
        val faltan = premio.precio - aventura.monedas
        TarjetaTocable({ alEditar(premio.id) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Emoji(premio.icono, 32.dp)
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 16.dp),
                ) {
                    Text(premio.nombre, style = MaterialTheme.typography.titleMedium)
                    Monedas(premio.precio.toLong())
                    if (faltan > 0) Nota(stringResource(R.string.te_faltan, faltan))
                }
                Button(onClick = { porCanjear = premio }, enabled = faltan <= 0) {
                    Text(stringResource(R.string.canjear))
                }
            }
        }
    }
    if (compras.isNotEmpty()) TituloDeGrupo(R.string.canjeados)
    compras.forEach { compra ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Emoji(compra.icono, 24.dp)
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
            ) {
                Text(compra.nombre)
                Nota("${compra.dia.fechaCorta()} · ${monedasEnTexto(compra.precio.toLong())}")
            }
            TextButton(onClick = { porDeshacer = compra }) { Text(stringResource(R.string.deshacer)) }
        }
    }

    porCanjear?.let { premio ->
        Confirmar(
            titulo = stringResource(R.string.confirmar_canje, premio.nombre),
            texto = stringResource(
                R.string.confirmar_canje_texto,
                monedasEnTexto(premio.precio.toLong()),
                monedasEnTexto(aventura.monedas - premio.precio),
            ),
            boton = stringResource(R.string.canjear),
            alConfirmar = {
                // Dos toques seguidos no lo canjean dos veces.
                if (porCanjear != null) almacen.canjear(premio, hoy)
                porCanjear = null
            },
            alCerrar = { porCanjear = null },
        )
    }
    porDeshacer?.let { compra ->
        Confirmar(
            titulo = stringResource(R.string.confirmar_deshacer_canje),
            texto = stringResource(R.string.deshacer_canje_texto, compra.nombre, monedasEnTexto(compra.precio.toLong())),
            boton = stringResource(R.string.deshacer),
            alConfirmar = {
                almacen.borrarCompra(compra.id)
                porDeshacer = null
            },
            alCerrar = { porDeshacer = null },
        )
    }
}

/** La tarjeta de Inicio: el personaje y las barras de sus habilidades, todas si está destacado. */
@Composable
internal fun ResumenPersonaje(aventura: Aventura, destacado: Boolean) {
    val general = aventura.progreso.general
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Emoji(aventura.personaje.avatar, if (destacado) 48.dp else 32.dp)
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    stringResource(R.string.nivel_de, aventura.personaje.comoSeLlama(), general.numero),
                    style = MaterialTheme.typography.titleSmall,
                )
                Monedas(aventura.monedas)
            }
        }
        Experiencia(general, MaterialTheme.colorScheme.primary)
        aventura.vida?.let { Vida(it) }
        val porNivel = aventura.habilidades.sortedByDescending { it.nivel.xp }
        (if (destacado) porNivel else porNivel.take(HABILIDADES_EN_INICIO)).forEach {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Emoji(it.habilidad.icono, 18.dp)
                    Text(
                        it.habilidad.nombre,
                        Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Nota(nivelYRango(it))
                }
                BarraRpg(it.nivel.fraccion, it.habilidad.color.borde)
            }
        }
        if (porNivel.isEmpty()) Nota(stringResource(R.string.personaje_vacio))
    }
}

@Composable
internal fun Personaje.comoSeLlama(): String = nombre.ifEmpty { stringResource(R.string.aventurero) }

/** Por ejemplo "Nivel 5 · Guerrero". */
@Composable
internal fun nivelYRango(estado: EstadoHabilidad): String =
    listOfNotNull(stringResource(R.string.nivel, estado.nivel.numero), estado.rango?.nombre).joinToString(" · ")

@Composable
private fun monedasEnTexto(monedas: Long): String =
    pluralStringResource(R.plurals.monedas, monedas.coerceIn(0, 2_000_000_000).toInt(), monedas)

@Composable
private fun Monedas(monedas: Long, grande: Boolean = false) {
    Text(
        monedasEnTexto(monedas),
        style = MaterialTheme.typography.run { if (grande) headlineSmall else labelLarge },
        color = colorMoneda,
    )
}

@Composable
private fun Vida(vida: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BarraRpg(vida.toFloat() / VIDA_MAXIMA, colorVida)
        Nota(
            stringResource(R.string.vida_de, vida, VIDA_MAXIMA) +
                if (vida == 0) " · " + stringResource(R.string.sin_vida) else "",
        )
    }
}

@Composable
private fun Experiencia(nivel: Nivel, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BarraRpg(nivel.fraccion, color)
        Nota(stringResource(R.string.xp_para_subir, nivel.enNivel, nivel.paraSubir, nivel.numero + 1))
    }
}

/** Más gruesa que [Barra], con brillo, y se llena poco a poco cuando cambia. */
@Composable
private fun BarraRpg(fraccion: Float, color: Color) {
    val lleno by animateFloatAsState(fraccion.coerceIn(0f, 1f), tween(700))
    Box(
        Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outlineVariant)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraccion, 0f..1f) },
    ) {
        Box(
            Modifier
                .fillMaxWidth(lleno)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.35f), color))),
        )
    }
}

/** Un emoji dentro de un círculo de su color. */
@Composable
internal fun Emblema(icono: String, color: Color, lado: Dp) {
    Box(
        Modifier
            .size(lado)
            .background(color.copy(alpha = 0.22f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Emoji(icono, lado * 0.55f) }
}

/** Un emoji de adorno, que mide lo mismo sin importar el tamaño de letra del celular. */
@Composable
internal fun Emoji(icono: String, lado: Dp) {
    val letra = with(LocalDensity.current) { (lado * 0.82f).toSp() }
    Text(icono, Modifier.clearAndSetSemantics { }, fontSize = letra, lineHeight = letra * 1.2f, maxLines = 1)
}

@Composable
private fun TituloDeGrupo(texto: Int) = Text(
    stringResource(texto),
    Modifier.padding(start = 4.dp, top = 8.dp),
    style = MaterialTheme.typography.labelLarge,
    fontWeight = FontWeight.Medium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun Vacio(texto: Int) =
    Text(stringResource(texto), Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
