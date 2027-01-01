package com.agenda.personal.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.VIDA_POR_CUMPLIR
import com.agenda.personal.XP_MAS_POR_NIVEL
import com.agenda.personal.XP_PRIMER_NIVEL
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.Atributo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Habilidad
import com.agenda.personal.datos.Personaje
import com.agenda.personal.datos.Premio
import com.agenda.personal.datos.Rango
import java.time.LocalDate

private const val LARGO_NOMBRE = 30

/** Menos haría subir un nivel con cada minuto. */
private const val COSTO_MINIMO = 10

// Solo emojis que ya trae Android 8.
private val AVATARES = listOf(
    "🧙", "🧝", "🧛", "🧚", "🧜", "🧞", "👑", "🤴", "👸", "🤖", "👻", "👽",
    "🐉", "🦄", "🦊", "🐺", "🦁", "🐯", "🐻", "🦅", "🦉", "🐱", "🐼", "🐸",
)
private val ICONOS = listOf(
    "⚔️", "💪", "🏋️", "🏃", "🚴", "🏊", "⚽", "🧘", "💻", "📚", "🎓", "🧠", "🔬", "🗣️", "✍️", "🎨",
    "🎸", "🎹", "🎤", "📷", "🎮", "♟️", "🍳", "🥗", "💰", "💼", "🌱", "🧹", "🛠️", "❤️", "🛡️", "⭐",
)
private val ICONOS_PREMIO = listOf(
    "🎁", "🎬", "📺", "🎮", "🍕", "🍔", "🍦", "🍫", "☕", "🍺", "🛍️", "👟", "🎧", "📖", "😴", "🛋️",
    "🎉", "✈️", "🏖️", "🎟️", "💆", "🎲", "⚽", "💸",
)

@Composable
internal fun FormularioPersonaje(
    personaje: Personaje,
    hoy: LocalDate,
    alGuardar: (Personaje) -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(personaje.nombre) }
    var avatar by rememberSaveable { mutableStateOf(personaje.avatar) }
    var sonido by rememberSaveable { mutableStateOf(personaje.sonido) }
    var conVida by rememberSaveable { mutableStateOf(personaje.vidaDesde != null) }
    var dano by rememberSaveable { mutableIntStateOf(personaje.dano) }
    PantallaFormulario(
        titulo = R.string.editar_personaje,
        valido = true,
        alGuardar = {
            alGuardar(Personaje(nombre.trim(), avatar, sonido, if (conVida) personaje.vidaDesde ?: hoy else null, dano))
            alCerrar()
        },
        alCerrar = alCerrar,
    ) {
        Nombre(nombre, R.string.aventurero) { nombre = it }
        TituloCampo(R.string.avatar)
        Iconos(AVATARES, avatar) { avatar = it }
        Interruptor(R.string.sonido_al_subir, sonido) { sonido = it }
        Interruptor(R.string.usar_vida, conVida) { conVida = it }
        Nota(stringResource(R.string.ayuda_vida, VIDA_POR_CUMPLIR))
        if (conVida) {
            TituloCampo(R.string.dificultad)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5 to R.string.facil, 10 to R.string.normal, 20 to R.string.dificil).forEach { (puntos, texto) ->
                    FilterChip(
                        selected = puntos == dano,
                        onClick = { dano = puntos },
                        label = { Text(stringResource(texto, puntos)) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun FormularioHabilidad(
    habilidad: Habilidad?,
    actividades: List<Actividad>,
    atributos: List<Atributo>,
    alGuardar: (Habilidad) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(habilidad?.nombre.orEmpty()) }
    var icono by rememberSaveable { mutableStateOf(habilidad?.icono ?: ICONOS.first()) }
    var color by rememberSaveable { mutableStateOf(habilidad?.color ?: ColorEvento.AZUL) }
    var suyas by rememberSaveable { mutableStateOf(habilidad?.actividades.orEmpty().toList()) }
    var susAtributos by rememberSaveable { mutableStateOf(habilidad?.atributos.orEmpty().toList()) }
    var costo by rememberSaveable { mutableStateOf("${habilidad?.costo ?: XP_PRIMER_NIVEL}") }
    var aumento by rememberSaveable { mutableStateOf("${habilidad?.aumento ?: XP_MAS_POR_NIVEL}") }
    // El nivel y el nombre de cada rango, como se están escribiendo.
    val iniciales = listOf(1 to R.string.rango_novato, 5 to R.string.rango_guerrero, 10 to R.string.rango_leyenda)
        .map { (nivel, texto) -> "$nivel" to stringResource(texto) }
    var rangos by rememberSaveable {
        mutableStateOf(habilidad?.rangos?.map { "${it.nivel}" to it.nombre } ?: iniciales)
    }

    val costoValido = (costo.toIntOrNull() ?: 0) >= COSTO_MINIMO
    val aumentoValido = aumento.toIntOrNull() != null
    // Una fila sin nombre no se guarda.
    val escritos = rangos.filter { it.second.isNotBlank() }
        .map { (nivel, texto) -> Rango(nivel.toIntOrNull() ?: 0, texto.trim()) }
        .sortedBy { it.nivel }
    val rangosValidos = escritos.all { it.nivel > 0 } && escritos.distinctBy { it.nivel }.size == escritos.size

    ConBorrado(nombre, R.string.confirmar_borrar_habilidad, alBorrar, alCerrar) { pedirBorrado ->
        PantallaFormulario(
            titulo = if (habilidad == null) R.string.nueva_habilidad else R.string.editar_habilidad,
            valido = nombre.isNotBlank() && costoValido && aumentoValido && rangosValidos,
            alGuardar = {
                alGuardar(
                    Habilidad(
                        id = habilidad?.id ?: 0,
                        nombre = nombre.trim(),
                        icono = icono,
                        color = color,
                        actividades = suyas.toSet(),
                        atributos = susAtributos.toSet(),
                        costo = costo.toInt(),
                        aumento = aumento.toInt(),
                        rangos = escritos,
                    ),
                )
                alCerrar()
            },
            alCerrar = alCerrar,
            alBorrar = pedirBorrado.takeIf { habilidad != null },
        ) {
            Nombre(nombre) { nombre = it }
            TituloCampo(R.string.icono)
            Iconos(ICONOS, icono) { icono = it }
            Colores(color) { color = it }
            TituloCampo(R.string.actividades_que_suben)
            if (actividades.isEmpty()) Nota(stringResource(R.string.habilidad_crear_actividad))
            Varios(actividades.map { it.id to it.nombre }, suyas) { suyas = it }
            if (atributos.isNotEmpty()) TituloCampo(R.string.atributos_que_sube)
            Varios(atributos.map { it.id to "${it.icono} ${it.nombre}" }, susAtributos) { susAtributos = it }
            TituloCampo(R.string.cuanto_cuesta_subir)
            Numero(
                costo,
                R.string.xp_primer_nivel,
                stringResource(R.string.ayuda_costo, COSTO_MINIMO),
                error = !costoValido,
                digitos = 5,
            ) { costo = it }
            Numero(
                aumento,
                R.string.xp_mas_por_nivel,
                stringResource(R.string.ayuda_aumento),
                error = !aumentoValido,
                digitos = 5,
            ) { aumento = it }
            TituloCampo(R.string.rangos)
            Nota(stringResource(R.string.ayuda_rangos))
            rangos.forEachIndexed { i, (nivel, texto) ->
                fun cambiar(nuevo: Pair<String, String>) {
                    rangos = rangos.toMutableList().also { it[i] = nuevo }
                }
                FilaRango(
                    numero = i + 1,
                    nivel = nivel,
                    nombre = texto,
                    alCambiarNivel = { cambiar(it to texto) },
                    alCambiarNombre = { cambiar(nivel to it) },
                    alQuitar = { rangos = rangos.filterIndexed { otro, _ -> otro != i } },
                )
            }
            if (!rangosValidos) {
                Text(
                    stringResource(R.string.error_rangos),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(
                onClick = {
                    val ultimo = rangos.maxOfOrNull { it.first.toIntOrNull() ?: 0 } ?: 0
                    rangos = rangos + ("${if (ultimo == 0) 1 else ultimo + 5}" to "")
                },
            ) { Text(stringResource(R.string.agregar_rango)) }
        }
    }
}

@Composable
private fun FilaRango(
    numero: Int,
    nivel: String,
    nombre: String,
    alCambiarNivel: (String) -> Unit,
    alCambiarNombre: (String) -> Unit,
    alQuitar: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = nivel,
            onValueChange = { alCambiarNivel(it.filter(Char::isDigit).take(3)) },
            label = { Text(stringResource(R.string.nivel_a_alcanzar)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(88.dp),
        )
        OutlinedTextField(
            value = nombre,
            onValueChange = { alCambiarNombre(it.take(LARGO_NOMBRE)) },
            label = { Text(stringResource(R.string.rango_numero, numero)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = alQuitar) {
            Icon(
                painterResource(R.drawable.ic_borrar),
                stringResource(R.string.quitar_rango, numero),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun FormularioAtributo(
    atributo: Atributo?,
    habilidades: List<Habilidad>,
    alGuardar: (Atributo, habilidades: Set<Long>) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(atributo?.nombre.orEmpty()) }
    var icono by rememberSaveable { mutableStateOf(atributo?.icono ?: ICONOS.last()) }
    var suyas by rememberSaveable {
        mutableStateOf(habilidades.filter { atributo != null && atributo.id in it.atributos }.map { it.id })
    }
    ConBorrado(nombre, R.string.confirmar_borrar_atributo, alBorrar, alCerrar) { pedirBorrado ->
        PantallaFormulario(
            titulo = if (atributo == null) R.string.nuevo_atributo else R.string.editar_atributo,
            valido = nombre.isNotBlank(),
            alGuardar = {
                alGuardar(Atributo(atributo?.id ?: 0, nombre.trim(), icono), suyas.toSet())
                alCerrar()
            },
            alCerrar = alCerrar,
            alBorrar = pedirBorrado.takeIf { atributo != null },
        ) {
            Nombre(nombre) { nombre = it }
            TituloCampo(R.string.icono)
            Iconos(ICONOS, icono) { icono = it }
            TituloCampo(R.string.habilidades_que_lo_suben)
            Nota(stringResource(if (habilidades.isEmpty()) R.string.sin_habilidades_aun else R.string.ayuda_atributo))
            Varios(habilidades.map { it.id to "${it.icono} ${it.nombre}" }, suyas) { suyas = it }
        }
    }
}

@Composable
internal fun FormularioPremio(
    premio: Premio?,
    alGuardar: (Premio) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(premio?.nombre.orEmpty()) }
    var icono by rememberSaveable { mutableStateOf(premio?.icono ?: ICONOS_PREMIO.first()) }
    var precio by rememberSaveable { mutableStateOf("${premio?.precio ?: 100}") }
    val valor = precio.toIntOrNull() ?: 0
    ConBorrado(nombre, R.string.confirmar_borrar_premio, alBorrar, alCerrar) { pedirBorrado ->
        PantallaFormulario(
            titulo = if (premio == null) R.string.nuevo_premio else R.string.editar_premio,
            valido = nombre.isNotBlank() && valor > 0,
            alGuardar = {
                alGuardar(Premio(premio?.id ?: 0, nombre.trim(), icono, valor))
                alCerrar()
            },
            alCerrar = alCerrar,
            alBorrar = pedirBorrado.takeIf { premio != null },
        ) {
            Nombre(nombre) { nombre = it }
            TituloCampo(R.string.icono)
            Iconos(ICONOS_PREMIO, icono) { icono = it }
            Numero(
                precio, R.string.precio_en_monedas, stringResource(R.string.ayuda_precio), error = valor == 0, digitos = 6,
            ) { precio = it }
        }
    }
}

/** Un formulario que pregunta antes de borrar. */
@Composable
private fun ConBorrado(
    nombre: String,
    pregunta: Int,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
    formulario: @Composable (pedirBorrado: () -> Unit) -> Unit,
) {
    var confirmando by remember { mutableStateOf(false) }
    formulario { confirmando = true }
    if (confirmando) {
        ConfirmarBorrado(
            titulo = stringResource(pregunta),
            texto = nombre,
            alBorrar = {
                alBorrar()
                alCerrar()
            },
            alCerrar = { confirmando = false },
        )
    }
}

@Composable
private fun Nombre(nombre: String, siFalta: Int? = null, alCambiar: (String) -> Unit) = OutlinedTextField(
    value = nombre,
    onValueChange = { alCambiar(it.take(LARGO_NOMBRE)) },
    label = { Text(stringResource(R.string.nombre)) },
    placeholder = siFalta?.let { { Text(stringResource(it)) } },
    singleLine = true,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    modifier = Modifier.fillMaxWidth(),
)

/** Fichas para elegir varios, cada uno con su id. */
@Composable
private fun Varios(opciones: List<Pair<Long, String>>, elegidos: List<Long>, alCambiar: (List<Long>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opciones.forEach { (id, nombre) ->
            FilterChip(
                selected = id in elegidos,
                onClick = { alCambiar(if (id in elegidos) elegidos - id else elegidos + id) },
                label = { Text(nombre) },
            )
        }
    }
}

@Composable
private fun Iconos(opciones: List<String>, elegido: String, alElegir: (String) -> Unit) {
    FlowRow {
        opciones.forEach { icono ->
            val marcado = icono == elegido
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(marcado, role = Role.RadioButton) { alElegir(icono) }
                    .semantics { contentDescription = icono } // El lector de pantalla sabe nombrar un emoji.
                    .border(2.dp, if (marcado) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Emoji(icono, 30.dp) }
        }
    }
}
