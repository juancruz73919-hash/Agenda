package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.AlmacenEstudio
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Ficha
import com.agenda.personal.datos.FiltroNotas
import com.agenda.personal.datos.Materia
import com.agenda.personal.datos.Mazo
import com.agenda.personal.datos.Nota
import com.agenda.personal.nombreDelPeriodo
import com.agenda.personal.sinTildes
import com.agenda.personal.sugerenciasDe
import com.agenda.personal.textoPlano

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FormularioMazo(
    mazo: Mazo?,
    materias: List<Materia>,
    materiaInicial: Long?,
    alGuardar: (Mazo) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var nombre by rememberSaveable { mutableStateOf(mazo?.nombre.orEmpty()) }
    var materiaId by rememberSaveable { mutableStateOf(if (mazo == null) materiaInicial else mazo.materiaId) }
    var color by rememberSaveable {
        mutableStateOf(mazo?.color ?: materias.find { it.id == materiaInicial }?.color ?: ColorEvento.AZUL)
    }
    var confirmarBorrado by remember { mutableStateOf(false) }
    PantallaFormulario(
        titulo = if (mazo == null) R.string.nuevo_mazo else R.string.editar_mazo,
        valido = nombre.isNotBlank(),
        alGuardar = { alGuardar(Mazo(mazo?.id ?: 0, nombre.trim(), color, materiaId)) },
        alCerrar = alCerrar,
        alBorrar = { confirmarBorrado = true }.takeIf { mazo != null },
    ) {
        CampoNombre(nombre) { nombre = it }
        Colores(color) { color = it }
        TituloCampo(R.string.materia)
        if (materias.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                materias.forEach { materia ->
                    FilterChip(
                        selected = materia.id == materiaId,
                        onClick = { materiaId = materia.id.takeIf { it != materiaId } },
                        label = { Text("${materia.nombre} · ${nombreDelPeriodo(materia.periodo)}") },
                    )
                }
            }
        }
        Ayuda(if (materias.isEmpty()) R.string.mazo_sin_materias else R.string.ayuda_materia_de_mazo)
    }
    if (confirmarBorrado) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_mazo),
            stringResource(R.string.borrar_mazo_texto, mazo?.nombre.orEmpty()),
            alBorrar,
        ) { confirmarBorrado = false }
    }
}

private fun Iterable<Ficha>.tienen(pregunta: String): Boolean {
    val buscada = pregunta.trim().sinTildes()
    return any { it.pregunta.sinTildes() == buscada }
}

/** [otras] son las demás del mazo, para no repetir una pregunta. */
@Composable
internal fun FormularioFicha(
    ficha: Ficha?,
    mazoId: Long,
    otras: List<Ficha>,
    alGuardar: (Ficha) -> Unit,
    alBorrar: () -> Unit,
    alCerrar: () -> Unit,
) {
    var pregunta by rememberSaveable { mutableStateOf(ficha?.pregunta.orEmpty()) }
    var respuesta by rememberSaveable { mutableStateOf(ficha?.respuesta.orEmpty()) }
    var confirmarBorrado by remember { mutableStateOf(false) }
    val repetida = remember(pregunta, otras) { otras.tienen(pregunta) }
    PantallaFormulario(
        titulo = if (ficha == null) R.string.nueva_ficha else R.string.editar_ficha,
        valido = pregunta.isNotBlank() && respuesta.isNotBlank() && !repetida,
        alGuardar = {
            val nueva = ficha ?: Ficha(mazoId = mazoId, pregunta = "", respuesta = "")
            alGuardar(nueva.copy(pregunta = pregunta.trim(), respuesta = respuesta.trim()))
        },
        alCerrar = alCerrar,
        alBorrar = { confirmarBorrado = true }.takeIf { ficha != null },
    ) {
        CampoLargo(R.string.pregunta, pregunta, 2) { pregunta = it }
        if (repetida) {
            Text(
                stringResource(R.string.ficha_repetida),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        CampoLargo(R.string.respuesta, respuesta, 4) { respuesta = it }
        Ayuda(R.string.ayuda_ficha)
    }
    if (confirmarBorrado) {
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_tarjeta),
            textoPlano(ficha?.pregunta.orEmpty()),
            alBorrar,
        ) { confirmarBorrado = false }
    }
}

/** De qué nota sacar las preguntas. */
@Composable
internal fun ElegirNotaDeEstudio(almacen: AlmacenConocimiento, alElegir: (Long) -> Unit, alCerrar: () -> Unit) {
    var texto by rememberSaveable { mutableStateOf("") }
    val notas = remember(texto, almacen.version) { almacen.notas(FiltroNotas(texto)) }
    SubPantalla(R.string.elegir_nota, alCerrar) {
        CampoTexto(R.string.buscar_notas, texto) { texto = it }
        if (notas.isEmpty()) {
            Nota(stringResource(if (texto.isBlank()) R.string.estudio_sin_notas else R.string.sin_notas_encontradas))
        }
        notas.forEach { nota ->
            TarjetaTocable({ alElegir(nota.id) }) {
                Text(nota.titulo, style = MaterialTheme.typography.titleSmall)
                if (nota.extracto.isNotEmpty()) Nota(nota.extracto.take(EXTRACTO))
            }
        }
    }
}

private const val EXTRACTO = 100

/**
 * Las preguntas que salen de [nota], para elegir cuáles guardar. Sin [mazoInicial] se elige el mazo o se
 * crea uno con el nombre de la nota.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FichasDeNota(estudio: AlmacenEstudio, nota: Nota, mazoInicial: Long?, alCerrar: () -> Unit) {
    val mazos = remember(estudio.version) { estudio.mazos() }
    val fichas = remember(estudio.version) { estudio.fichas() }
    // Si la nota ya tiene tarjetas, lo más probable es que las nuevas vayan al mismo mazo.
    var mazoId by rememberSaveable {
        mutableStateOf(mazoInicial ?: fichas.lastOrNull { it.notaId == nota.id }?.mazoId ?: 0)
    }
    var nombre by rememberSaveable { mutableStateOf(nota.titulo) }
    val todas = remember(nota.titulo, nota.cuerpo) { sugerenciasDe(nota.titulo, nota.cuerpo) }
    val sugerencias = remember(todas, fichas, mazoId) {
        val suyas = fichas.filter { it.mazoId == mazoId }.map { it.pregunta.sinTildes() }.toSet()
        todas.filter { it.pregunta.sinTildes() !in suyas }
    }
    var quitadas by rememberSaveable { mutableStateOf(todas.filter { it.larga }.map { it.pregunta }) }
    val elegidas = sugerencias.filter { it.pregunta !in quitadas }

    PantallaFormulario(
        titulo = R.string.crear_fichas,
        valido = elegidas.isNotEmpty() && (mazoId != 0L || nombre.isNotBlank()),
        alGuardar = {
            val destino = if (mazoId == 0L) estudio.guardar(Mazo(nombre = nombre.trim())) else mazoId
            estudio.guardar(elegidas.map { Ficha(0, destino, it.pregunta, it.respuesta, nota.id) })
            alCerrar()
        },
        alCerrar = alCerrar,
    ) {
        if (mazoInicial == null) {
            TituloCampo(R.string.mazo)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(mazoId == 0L, { mazoId = 0 }, label = { Text(stringResource(R.string.nuevo_mazo)) })
                mazos.forEach { FilterChip(it.id == mazoId, { mazoId = it.id }, label = { Text(it.nombre) }) }
            }
            if (mazoId == 0L) CampoNombre(nombre) { nombre = it }
        }
        if (sugerencias.isEmpty()) {
            Text(stringResource(if (todas.isEmpty()) R.string.sin_sugerencias else R.string.sugerencias_usadas))
        } else {
            Text(stringResource(R.string.elegir_sugerencias))
        }
        Ayuda(R.string.ayuda_sugerencias)
        Column(Modifier.fillMaxWidth()) {
            sugerencias.forEach { sugerencia ->
                FilaMarcable(
                    textoPlano(sugerencia.pregunta),
                    textoPlano(sugerencia.respuesta),
                    sugerencia.pregunta !in quitadas,
                ) { quitadas = if (it) quitadas - sugerencia.pregunta else quitadas + sugerencia.pregunta }
            }
        }
    }
}
