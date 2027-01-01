package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.Recuerdo
import com.agenda.personal.Repaso
import com.agenda.personal.datos.Ficha

/** Una tarjeta a la vez: se piensa la respuesta, se destapa y se dice qué tan bien se supo. */
@Composable
internal fun PantallaRepaso(
    repaso: Repaso,
    ficha: Ficha?,
    /** Las que siguen tocando hoy, para ofrecer otra tanda al terminar. */
    faltan: List<Ficha>,
    notaExiste: (Long) -> Boolean,
    alResponder: (Ficha, Recuerdo) -> Unit,
    alEditar: (Long) -> Unit,
    alAbrirNota: (Long) -> Unit,
    alSeguir: (List<Ficha>) -> Unit,
    alCerrar: () -> Unit,
) {
    // Cambia con cada respuesta, también si la misma tarjeta vuelve a salir.
    var respondidas by rememberSaveable { mutableIntStateOf(0) }
    key(respondidas) {
        SubPantalla(R.string.repaso, alCerrar, desplazamiento = rememberScrollState()) {
            if (ficha == null) {
                Final(repaso, faltan, alSeguir, alCerrar)
                return@SubPantalla
            }
            var destapada by rememberSaveable { mutableStateOf(false) }
            Nota(stringResource(R.string.progreso_de, "${repaso.hechas + 1}", "${repaso.total}"))
            Barra(repaso.hechas.toFloat() / repaso.total, MaterialTheme.colorScheme.primary)
            Tarjeta { TextoConFormato(ficha.pregunta, Modifier.padding(vertical = 12.dp)) }
            if (!destapada) {
                Button(onClick = { destapada = true }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ver_respuesta))
                }
                return@SubPantalla
            }
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Tarjeta {
                    Titulo(R.string.respuesta)
                    TextoConFormato(ficha.respuesta, Modifier.padding(vertical = 8.dp))
                }
            }
            Text(
                stringResource(R.string.que_tal),
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                textAlign = TextAlign.Center,
            )
            val responder = { recuerdo: Recuerdo ->
                alResponder(ficha, recuerdo)
                respondidas++
            }
            Button(onClick = { responder(Recuerdo.SI) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.la_sabia))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { responder(Recuerdo.NO) }, Modifier.weight(1f)) {
                    Text(stringResource(R.string.no_la_sabia))
                }
                OutlinedButton(onClick = { responder(Recuerdo.CON_ESFUERZO) }, Modifier.weight(1f)) {
                    Text(stringResource(R.string.me_costo))
                }
            }
            Row {
                TextButton(onClick = { alEditar(ficha.id) }) { Text(stringResource(R.string.editar)) }
                val nota = ficha.notaId?.takeIf { remember(it) { notaExiste(it) } }
                if (nota != null) {
                    TextButton(onClick = { alAbrirNota(nota) }) { Text(stringResource(R.string.ver_nota)) }
                }
            }
        }
    }
}

@Composable
private fun Final(repaso: Repaso, faltan: List<Ficha>, alSeguir: (List<Ficha>) -> Unit, alCerrar: () -> Unit) {
    Text(
        pluralStringResource(R.plurals.repasaste, repaso.total, repaso.total),
        style = MaterialTheme.typography.headlineSmall,
    )
    val falladas = repaso.falladas.size
    Text(
        if (falladas == 0) {
            stringResource(R.string.repaso_perfecto)
        } else {
            pluralStringResource(R.plurals.repaso_falladas, falladas, falladas)
        },
    )
    if (faltan.isNotEmpty()) {
        Button(onClick = { alSeguir(faltan) }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.seguir_repasando, faltan.size))
        }
    }
    OutlinedButton(onClick = alCerrar, Modifier.fillMaxWidth()) { Text(stringResource(R.string.terminar_ronda)) }
}
