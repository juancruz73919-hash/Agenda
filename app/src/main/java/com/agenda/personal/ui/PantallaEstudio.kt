package com.agenda.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agenda.personal.EstadoMateria
import com.agenda.personal.EstadoMazo
import com.agenda.personal.R
import com.agenda.personal.Repaso
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.AlmacenEstudio
import com.agenda.personal.datos.AlmacenUniversidad
import com.agenda.personal.datos.Ficha
import com.agenda.personal.datos.Materia
import com.agenda.personal.estadosDeMazos
import com.agenda.personal.proxima
import com.agenda.personal.respondida
import com.agenda.personal.tanda
import com.agenda.personal.textoPlano
import com.agenda.personal.toca
import java.time.LocalDate

@Composable
private fun recordarMazos(
    estudio: AlmacenEstudio,
    universidad: AlmacenUniversidad,
    hoy: LocalDate,
): List<EstadoMazo> = remember(estudio.version, universidad.version, hoy) {
    val evaluaciones = universidad.evaluaciones().groupBy { it.materiaId }
    val escala = universidad.escala()
    val materias = universidad.materias().map { EstadoMateria(it, evaluaciones[it.id].orEmpty(), escala) }
    estadosDeMazos(estudio.mazos(), estudio.fichas(), materias, hoy)
}

/** Cuántas tocan hoy y el parcial más cercano. Con [materiaId], solo lo de esa materia. */
@Composable
internal fun ResumenEstudio(
    estudio: AlmacenEstudio,
    universidad: AlmacenUniversidad,
    hoy: LocalDate,
    materiaId: Long? = null,
) {
    val mazos = recordarMazos(estudio, universidad, hoy).filter { materiaId == null || it.mazo.materiaId == materiaId }
    if (mazos.all { it.fichas.isEmpty() }) {
        Nota(stringResource(R.string.estudio_vacio))
        return
    }
    Nota(porRepasar(mazos.sumOf { it.porRepasar.size }))
    if (materiaId == null) mazos.firstOrNull { it.fichas.isNotEmpty() }?.let { TextoParcial(it, hoy) }
}

@Composable
private fun porRepasar(cuantas: Int): String =
    if (cuantas == 0) stringResource(R.string.nada_por_repasar) else pluralStringResource(R.plurals.por_repasar, cuantas, cuantas)

/** Por ejemplo "Parcial 1 · Cálculo: en 5 días". */
@Composable
private fun TextoParcial(estado: EstadoMazo, hoy: LocalDate) {
    val parcial = estado.parcial ?: return
    Nota("${parcial.evaluacion.nombre} · ${parcial.materia.nombre}: ${cuantoFalta(parcial.evento.fecha, hoy).lowercase()}")
}

/** Los mazos, sus tarjetas y el repaso. Con [materiaId], solo los de esa materia. */
@Composable
internal fun PantallaEstudio(
    estudio: AlmacenEstudio,
    universidad: AlmacenUniversidad,
    conocimiento: AlmacenConocimiento,
    materiaId: Long?,
    hoy: LocalDate,
    alAbrirNota: (Long) -> Unit,
    alCerrar: () -> Unit,
) {
    val todos = recordarMazos(estudio, universidad, hoy)
    val mazos = todos.filter { materiaId == null || it.mazo.materiaId == materiaId }
    val materias = remember(universidad.version) { universidad.materias().sortedByDescending { it.periodo } }
    val fichas = remember(todos) { todos.flatMap { it.fichas }.associateBy { it.id } }
    var mazoAbierto by rememberSaveable { mutableStateOf<Long?>(null) }
    var mazoEnFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es uno nuevo.
    var fichaEnFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es una nueva.
    var eligiendoNota by rememberSaveable { mutableStateOf(false) }
    var notaElegida by rememberSaveable { mutableStateOf<Long?>(null) }
    var repasoGuardado by rememberSaveable { mutableStateOf<Repaso?>(null) }

    AlLlegar(TipoHallazgo.MAZO, TipoHallazgo.FICHA) { pedido ->
        val esFicha = pedido.tipo == TipoHallazgo.FICHA
        mazoAbierto = if (esFicha) fichas[pedido.id]?.mazoId else pedido.id
        fichaEnFormulario = pedido.id.takeIf { esFicha }
        mazoEnFormulario = null
        repasoGuardado = null
        notaElegida = null
        eligiendoNota = false
    }

    val abierto = todos.find { it.mazo.id == mazoAbierto }
    val repaso = repasoGuardado?.soloCon(fichas.keys)
    val ficha = fichas[fichaEnFormulario]
    val nota = remember(notaElegida, conocimiento.version) { notaElegida?.let(conocimiento::nota) }

    val deMazo = mazoEnFormulario
    val destino = ficha?.mazoId ?: abierto?.mazo?.id
    when {
        deMazo != null -> FormularioMazo(
            mazo = todos.find { it.mazo.id == deMazo }?.mazo,
            materias = materias,
            materiaInicial = materiaId,
            alGuardar = {
                val id = estudio.guardar(it)
                if (deMazo == 0L) mazoAbierto = id
                mazoEnFormulario = null
            },
            alBorrar = {
                estudio.borrarMazo(deMazo)
                mazoEnFormulario = null
                mazoAbierto = null
            },
            alCerrar = { mazoEnFormulario = null },
        )
        fichaEnFormulario != null && destino != null -> FormularioFicha(
            ficha = ficha,
            mazoId = destino,
            otras = fichas.values.filter { it.mazoId == destino && it.id != ficha?.id },
            alGuardar = {
                estudio.guardar(listOf(it))
                fichaEnFormulario = null
            },
            alBorrar = {
                ficha?.let { estudio.borrarFicha(it.id) }
                fichaEnFormulario = null
            },
            alCerrar = { fichaEnFormulario = null },
        )
        repaso != null -> PantallaRepaso(
            repaso = repaso,
            ficha = fichas[repaso.actual],
            faltan = (abierto?.let { listOf(it) } ?: mazos).flatMap { it.porRepasar },
            notaExiste = { conocimiento.existe(it) },
            alResponder = { suya, recuerdo ->
                estudio.anotar(suya.respondida(recuerdo, hoy))
                repasoGuardado = repaso.responder(recuerdo)
            },
            alEditar = { fichaEnFormulario = it },
            alAbrirNota = alAbrirNota,
            alSeguir = { repasoGuardado = Repaso(it.tanda()) },
            alCerrar = { repasoGuardado = null },
        )
        abierto != null && nota != null -> FichasDeNota(estudio, nota, abierto.mazo.id) {
            notaElegida = null
            eligiendoNota = false
        }
        abierto != null && eligiendoNota ->
            ElegirNotaDeEstudio(conocimiento, { notaElegida = it }) { eligiendoNota = false }
        abierto != null -> DetalleMazo(
            estado = abierto,
            materia = materias.find { it.id == abierto.mazo.materiaId },
            hoy = hoy,
            alRepasar = { repasoGuardado = Repaso(it.tanda()) },
            alEditar = { mazoEnFormulario = abierto.mazo.id },
            alCrear = { fichaEnFormulario = 0 },
            alCrearDeNota = { eligiendoNota = true },
            alAbrirFicha = { fichaEnFormulario = it },
            alCerrar = { mazoAbierto = null },
        )
        else -> ListaDeMazos(
            mazos = mazos,
            hoy = hoy,
            alRepasar = { repasoGuardado = Repaso(it.tanda()) },
            alAbrir = { mazoAbierto = it },
            alCrear = { mazoEnFormulario = 0 },
            alCerrar = alCerrar,
        )
    }
}

@Composable
private fun ListaDeMazos(
    mazos: List<EstadoMazo>,
    hoy: LocalDate,
    alRepasar: (List<Ficha>) -> Unit,
    alAbrir: (Long) -> Unit,
    alCrear: () -> Unit,
    alCerrar: () -> Unit,
) = SubPantalla(R.string.estudio, alCerrar, R.string.nuevo_mazo, alCrear) {
    if (mazos.isEmpty()) {
        Text(
            stringResource(R.string.sin_mazos),
            Modifier.padding(20.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val deHoy = mazos.flatMap { it.porRepasar }
    if (mazos.size > 1 && deHoy.isNotEmpty()) {
        Button(onClick = { alRepasar(deHoy) }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.repasar_lo_de_hoy, deHoy.size))
        }
    }
    mazos.forEach { estado ->
        TarjetaTocable({ alAbrir(estado.mazo.id) }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(10.dp).background(estado.mazo.color.borde, CircleShape))
                    Text(estado.mazo.nombre, style = MaterialTheme.typography.titleMedium)
                }
                TextoParcial(estado, hoy)
                AvanceMazo(estado)
            }
        }
    }
}

@Composable
private fun AvanceMazo(estado: EstadoMazo) {
    val total = estado.fichas.size
    if (total == 0) {
        Nota(stringResource(R.string.mazo_vacio))
        return
    }
    Barra(estado.sabidas.toFloat() / total, estado.mazo.color.borde)
    Row {
        Nota(stringResource(R.string.te_sabes, estado.sabidas, total), Modifier.weight(1f))
        Nota(porRepasar(estado.porRepasar.size))
    }
}

@Composable
private fun DetalleMazo(
    estado: EstadoMazo,
    materia: Materia?,
    hoy: LocalDate,
    alRepasar: (List<Ficha>) -> Unit,
    alEditar: () -> Unit,
    alCrear: () -> Unit,
    alCrearDeNota: () -> Unit,
    alAbrirFicha: (Long) -> Unit,
    alCerrar: () -> Unit,
) = SubPantalla(R.string.mazo, alCerrar, R.string.nueva_ficha, alCrear) {
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(estado.mazo.nombre, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = alEditar) {
                    Icon(
                        painterResource(R.drawable.ic_editar),
                        stringResource(R.string.editar_mazo),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when {
                estado.parcial != null -> TextoParcial(estado, hoy)
                materia != null -> Nota(stringResource(R.string.mazo_sin_parcial, materia.nombre))
            }
            AvanceMazo(estado)
        }
    }
    val tocan = estado.porRepasar
    if (tocan.isNotEmpty()) {
        Button(onClick = { alRepasar(tocan) }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.repasar_cuantas, tocan.size))
        }
    } else if (estado.fichas.isNotEmpty()) {
        OutlinedButton(onClick = { alRepasar(estado.fichas) }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.repasar_igual))
        }
    }
    OutlinedButton(onClick = alCrearDeNota, Modifier.fillMaxWidth()) { Text(stringResource(R.string.crear_de_nota)) }
    estado.fichas.forEach { ficha ->
        TarjetaTocable({ alAbrirFicha(ficha.id) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(textoPlano(ficha.pregunta), style = MaterialTheme.typography.titleSmall)
                Text(
                    textoPlano(ficha.respuesta),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    when {
                        ficha.ultimo == null -> stringResource(R.string.ficha_nueva)
                        ficha.toca(hoy, estado.parcial?.evento?.fecha) -> stringResource(R.string.ficha_toca_hoy)
                        else -> stringResource(R.string.ficha_toca, cuantoFalta(ficha.proxima!!, hoy).lowercase())
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
