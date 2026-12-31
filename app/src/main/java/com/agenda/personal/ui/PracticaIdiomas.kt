package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.Ronda
import com.agenda.personal.acierta
import com.agenda.personal.aprendida
import com.agenda.personal.datos.AlmacenIdiomas
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Tarjeta
import com.agenda.personal.paraPracticar

/** Sale una palabra y se escribe su significado, o al revés. Cambiar de sección termina la ronda. */
@Composable
internal fun Practica(almacen: AlmacenIdiomas, tarjetas: List<Tarjeta>) {
    var alReves by rememberSaveable { mutableStateOf(false) }
    var ronda by rememberSaveable { mutableStateOf<Ronda?>(null) }
    val empezar = { ronda = Ronda(tarjetas.paraPracticar().map { it.id }, alReves) }
    val enCurso = ronda
    val actual = tarjetas.find { it.id == enCurso?.actual }

    if (enCurso != null) BackHandler { ronda = null }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when {
            enCurso == null -> Comienzo(tarjetas, alReves, { alReves = it }, empezar)
            actual == null -> Resultado(enCurso, tarjetas, empezar) { ronda = null }
            else -> Pregunta(
                ronda = enCurso,
                tarjeta = actual,
                alResponder = { respuesta ->
                    val bien = respuesta != null && actual.acierta(respuesta, enCurso.alReves, tarjetas)
                    almacen.anotar(actual.id, bien)
                    ronda = enCurso.responder(bien)
                },
                alSeguir = { ronda = enCurso.siguiente() },
            )
        }
    }
}

@Composable
private fun Comienzo(tarjetas: List<Tarjeta>, alReves: Boolean, alElegir: (Boolean) -> Unit, alEmpezar: () -> Unit) {
    if (tarjetas.isEmpty()) {
        Text(stringResource(R.string.practicar_sin_tarjetas), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    DosOpciones(R.string.ingles_a_espanol, R.string.espanol_a_ingles, enPrimera = !alReves) { alElegir(!it) }
    Text(stringResource(if (alReves) R.string.ayuda_espanol_a_ingles else R.string.ayuda_ingles_a_espanol))
    Nota(stringResource(R.string.ayuda_ronda))
    val aprendidas = tarjetas.count { it.aprendida }
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Text(stringResource(R.string.palabras_aprendidas), Modifier.weight(1f))
                Text(stringResource(R.string.progreso_de, "$aprendidas", "${tarjetas.size}"))
            }
            Barra(aprendidas.toFloat() / tarjetas.size, ColorEvento.VERDE.borde)
        }
    }
    Button(onClick = alEmpezar, Modifier.fillMaxWidth()) { Text(stringResource(R.string.empezar_ronda)) }
}

/** [alResponder] recibe null si la persona no la sabe. */
@Composable
private fun Pregunta(ronda: Ronda, tarjeta: Tarjeta, alResponder: (String?) -> Unit, alSeguir: () -> Unit) {
    var respuesta by rememberSaveable(ronda.lugar) { mutableStateOf("") }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    val acierto = ronda.acierto
    val puedeComprobar = acierto == null && respuesta.isNotBlank()

    Nota(stringResource(R.string.progreso_de, "${ronda.lugar + 1}", "${ronda.tarjetas.size}"))
    Barra((ronda.lugar + 1f) / ronda.tarjetas.size, MaterialTheme.colorScheme.primary)
    Text(
        if (ronda.alReves) tarjeta.significado else tarjeta.palabra,
        Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.run { if (ronda.alReves) headlineSmall else displaySmall },
    )
    OutlinedTextField(
        value = respuesta,
        // Sin desactivar el campo al corregir: así el teclado sigue abierto entre una palabra y otra.
        onValueChange = { if (acierto == null) respuesta = it },
        label = { Text(stringResource(if (ronda.alReves) R.string.escribe_en_ingles else R.string.escribe_en_espanol)) },
        singleLine = true,
        isError = acierto == false,
        // Sin corrector, que daría la respuesta.
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(
            onDone = {
                when {
                    acierto != null -> alSeguir()
                    puedeComprobar -> alResponder(respuesta)
                }
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(foco),
    )
    if (acierto == null) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { alResponder(null) }, Modifier.weight(1f)) {
                Text(stringResource(R.string.no_la_se))
            }
            Button(onClick = { alResponder(respuesta) }, Modifier.weight(1f), enabled = puedeComprobar) {
                Text(stringResource(R.string.comprobar))
            }
        }
    } else {
        Button(onClick = alSeguir, Modifier.fillMaxWidth()) {
            Text(stringResource(if (ronda.esLaUltima) R.string.ver_resultado else R.string.siguiente))
        }
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(
                stringResource(if (acierto) R.string.respuesta_correcta else R.string.respuesta_incorrecta),
                style = MaterialTheme.typography.titleMedium,
                color = if (acierto) ColorEvento.VERDE.borde else MaterialTheme.colorScheme.error,
            )
            Nota(stringResource(R.string.respuesta_era), Modifier.padding(top = 8.dp))
            Text(
                if (ronda.alReves) tarjeta.palabra else tarjeta.significado,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun Resultado(ronda: Ronda, tarjetas: List<Tarjeta>, alRepetir: () -> Unit, alTerminar: () -> Unit) {
    val total = ronda.tarjetas.size
    Text(
        stringResource(R.string.resultado_ronda, total - ronda.falladas.size, total),
        style = MaterialTheme.typography.headlineSmall,
    )
    if (ronda.falladas.isEmpty()) {
        Text(stringResource(R.string.ronda_perfecta))
    } else {
        Text(stringResource(R.string.para_repasar), style = MaterialTheme.typography.titleMedium)
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                tarjetas.filter { it.id in ronda.falladas }.forEach {
                    Column {
                        Text(it.palabra, style = MaterialTheme.typography.titleSmall)
                        Nota(it.significado)
                    }
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = alTerminar, Modifier.weight(1f)) { Text(stringResource(R.string.terminar_ronda)) }
        Button(onClick = alRepetir, Modifier.weight(1f)) { Text(stringResource(R.string.otra_ronda)) }
    }
}
