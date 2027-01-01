package com.agenda.personal.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.agenda.personal.Cantidades
import com.agenda.personal.CopiaLista
import com.agenda.personal.Copias
import com.agenda.personal.EstadoCopia
import com.agenda.personal.R
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.fechaCorta
import com.agenda.personal.horaCorta
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val CLAVE_MINIMA = 8

private fun Instant.enTexto(): String {
    val local = atZone(ZoneId.systemDefault())
    return "${local.toLocalDate().fechaCorta()}, ${horaCorta(local.hour * 60 + local.minute)}"
}

@Composable
internal fun textoUltimaCopia(copias: Copias): String =
    copias.ultima?.let { stringResource(R.string.copia_ultima, it.enTexto()) } ?: stringResource(R.string.copia_ninguna)

/** Guardar todo en un archivo y volver a ponerlo. Lo que tarda lo hace [copias], aunque se salga de aquí. */
@Composable
internal fun PantallaCopia(copias: Copias, bloqueo: Bloqueo, alCerrar: () -> Unit) {
    var creando by rememberSaveable { mutableStateOf(false) }
    var origen by rememberSaveable { mutableStateOf<Uri?>(null) }
    var sinSelector by remember { mutableStateOf(false) }
    // Si lo último que se tocó fue una copia automática: su resultado sale en su tarjeta.
    var conAutomatica by rememberSaveable { mutableStateOf(false) }
    var borrando by remember { mutableStateOf(false) }
    val estado = copias.estado

    val elegirDestino = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { destino ->
        if (destino != null) { // Si volvió sin elegir dónde, la contraseña sigue escrita.
            creando = false
            copias.guardarEn(destino)
        }
    }
    val elegirOrigen = rememberLauncherForActivityResult(OpenDocument()) { origen = it }
    fun elegir(abrir: () -> Unit) {
        copias.descartar()
        sinSelector = false
        conAutomatica = false
        bloqueo.esperarRegreso()
        try {
            abrir()
        } catch (_: ActivityNotFoundException) {
            sinSelector = true
        }
    }

    if (estado is EstadoCopia.PorConfirmar) {
        ConfirmarRestauracion(estado.copia, copias::confirmar) {
            copias.descartar()
            origen = null
        }
        return
    }
    if (creando) {
        FormularioClave(
            titulo = R.string.copia_guardar,
            ayuda = R.string.copia_ayuda_clave_nueva,
            nueva = true,
            alSeguir = { clave ->
                elegir {
                    copias.recordarClave(clave)
                    elegirDestino.launch("agenda-${LocalDate.now()}.copia")
                }
                if (sinSelector) creando = false
            },
        ) {
            copias.descartar()
            creando = false
        }
        return
    }
    origen?.let { archivo ->
        FormularioClave(
            titulo = R.string.copia_restaurar,
            ayuda = R.string.copia_ayuda_clave,
            nueva = false,
            alSeguir = { copias.revisar(archivo, it) },
            revisando = estado == EstadoCopia.Revisando,
            error = (estado as? EstadoCopia.Fallo)?.mensaje,
        ) {
            copias.descartar()
            origen = null
        }
        return
    }

    SubPantalla(R.string.copia, alCerrar) {
        Tarjeta {
            Titulo(R.string.copia_guardar)
            Ayuda(R.string.copia_ayuda_guardar)
            Button(
                onClick = {
                    copias.descartar()
                    sinSelector = false
                    conAutomatica = false
                    creando = true
                },
                enabled = !copias.ocupada,
                modifier = Modifier.padding(vertical = 8.dp),
            ) { Text(stringResource(R.string.copia_crear)) }
            when (estado) {
                EstadoCopia.Guardando -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Nota(stringResource(R.string.copia_guardando), Modifier.padding(top = 8.dp))
                }
                EstadoCopia.Guardada -> Text(stringResource(R.string.copia_guardada))
                is EstadoCopia.Fallo -> if (!conAutomatica) TextoError(estado.mensaje)
                else -> Unit
            }
            if (sinSelector) TextoError(R.string.copia_sin_selector)
            Nota(textoUltimaCopia(copias))
        }
        Tarjeta {
            Titulo(R.string.copia_restaurar)
            Ayuda(R.string.copia_ayuda_restaurar)
            OutlinedButton(
                // El tipo de estos archivos cambia según la app que los guarde, así que se ofrecen todos.
                onClick = { elegir { elegirOrigen.launch(arrayOf("*/*")) } },
                enabled = !copias.ocupada,
                modifier = Modifier.padding(top = 8.dp),
            ) { Text(stringResource(R.string.copia_elegir)) }
        }
        Tarjeta {
            Titulo(R.string.copia_automaticas)
            Ayuda(R.string.copia_ayuda_automaticas)
            if (copias.automaticas.isEmpty()) {
                Nota(stringResource(R.string.copia_sin_automaticas), Modifier.padding(top = 8.dp))
            }
            copias.automaticas.forEach { copia ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.copia_antes_de, copia.nueva))
                        Nota(copia.creada.enTexto())
                    }
                    TextButton(
                        onClick = {
                            copias.descartar()
                            conAutomatica = true
                            copias.revisar(copia)
                        },
                        enabled = !copias.ocupada,
                    ) { Text(stringResource(R.string.copia_restaurar_esta)) }
                }
            }
            if (conAutomatica && estado == EstadoCopia.Revisando) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Nota(stringResource(R.string.copia_revisando), Modifier.padding(top = 8.dp))
            }
            if (conAutomatica && estado is EstadoCopia.Fallo) TextoError(estado.mensaje)
            if (copias.automaticas.isNotEmpty()) {
                TextButton(onClick = { borrando = true }, enabled = !copias.ocupada) {
                    Text(stringResource(R.string.copia_borrar_automaticas), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (borrando) {
        Confirmar(
            stringResource(R.string.copia_confirmar_borrar),
            stringResource(R.string.copia_ayuda_borrar),
            stringResource(R.string.borrar),
            {
                borrando = false
                copias.borrarAutomaticas()
            },
        ) { borrando = false }
    }
}

@Composable
private fun TextoError(texto: Int) = Text(stringResource(texto), color = MaterialTheme.colorScheme.error)

/** Pide la contraseña. Con [nueva] la pide dos veces, para que un error de dedo no deje la copia sin abrir. */
@Composable
private fun FormularioClave(
    titulo: Int,
    ayuda: Int,
    nueva: Boolean,
    alSeguir: (String) -> Unit,
    revisando: Boolean = false,
    error: Int? = null,
    alCerrar: () -> Unit,
) {
    // Con remember y no rememberSaveable: Android guardaría la contraseña fuera de la app.
    var clave by remember { mutableStateOf("") }
    var repetida by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val sirve = if (nueva) clave.length >= CLAVE_MINIMA && clave == repetida else clave.isNotEmpty()
    PantallaFormulario(
        titulo = titulo,
        valido = sirve && !revisando,
        alGuardar = { alSeguir(clave) },
        alCerrar = { if (!revisando) alCerrar() },
        boton = R.string.siguiente,
    ) {
        Text(stringResource(ayuda))
        CampoClave(R.string.contrasena, clave, visible, !revisando, { visible = !visible }) { clave = it }
        if (nueva) {
            CampoClave(R.string.repetir_contrasena, repetida, visible, true, null) { repetida = it }
            Ayuda(R.string.copia_clave_minima)
            if (repetida.isNotEmpty() && !clave.startsWith(repetida)) TextoError(R.string.copia_claves_distintas)
        }
        if (revisando) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Nota(stringResource(R.string.copia_revisando))
        }
        error?.let { TextoError(it) }
    }
}

@Composable
private fun CampoClave(
    etiqueta: Int,
    valor: String,
    visible: Boolean,
    activo: Boolean,
    alMostrar: (() -> Unit)?,
    alCambiar: (String) -> Unit,
) {
    OutlinedTextField(
        value = valor,
        onValueChange = alCambiar,
        enabled = activo,
        label = { Text(stringResource(etiqueta)) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = alMostrar?.let {
            {
                IconButton(onClick = it) {
                    Icon(
                        painterResource(if (visible) R.drawable.ic_oculto else R.drawable.ic_visible),
                        stringResource(if (visible) R.string.ocultar_contrasena else R.string.mostrar_contrasena),
                    )
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Lo que trae la copia al lado de lo que hay, antes de reemplazarlo. */
@Composable
private fun ConfirmarRestauracion(copia: CopiaLista, alConfirmar: () -> Unit, alCerrar: () -> Unit) {
    var preguntando by remember { mutableStateOf(false) }
    SubPantalla(R.string.copia_restaurar, alCerrar) {
        Tarjeta {
            Titulo(R.string.copia_contiene)
            Nota(
                copia.version?.let { stringResource(R.string.copia_hecha, copia.creada.enTexto(), it) }
                    ?: stringResource(R.string.copia_hecha_sin_version, copia.creada.enTexto()),
            )
            Contenido(copia.contiene)
        }
        Tarjeta {
            Titulo(R.string.copia_hay_ahora)
            Contenido(copia.hayAhora)
        }
        Text(stringResource(R.string.copia_reemplaza), Modifier.padding(horizontal = 4.dp))
        Button(onClick = { preguntando = true }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.copia_reemplazar_todo))
        }
        OutlinedButton(onClick = alCerrar, Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancelar)) }
    }
    if (preguntando) {
        Confirmar(
            stringResource(R.string.copia_confirmar),
            stringResource(R.string.no_se_deshace),
            stringResource(R.string.copia_reemplazar),
            {
                preguntando = false
                alConfirmar()
            },
        ) { preguntando = false }
    }
}

@Composable
private fun Contenido(cantidades: Cantidades) = Text(
    listOf(
        R.string.copia_eventos to cantidades.eventos,
        R.string.copia_actividades to cantidades.actividades,
        R.string.copia_movimientos to cantidades.movimientos,
        R.string.copia_notas to cantidades.notas,
        R.string.copia_bienestar to cantidades.bienestar,
    ).map { (nombre, cantidad) -> stringResource(nombre, cantidad) }.joinToString("\n"),
    Modifier.padding(top = 8.dp),
)
