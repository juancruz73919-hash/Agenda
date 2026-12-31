package com.agenda.personal.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationResult
import androidx.biometric.BiometricPrompt
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.agenda.personal.R
import com.agenda.personal.datos.Bloqueo

/** Muestra [contenido] solo después de confirmar la huella, si el bloqueo está encendido. */
@Composable
fun Protegido(bloqueo: Bloqueo, titulo: Int, campana: @Composable () -> Unit, contenido: @Composable () -> Unit) {
    if (bloqueo.activo) OcultarEnCapturas()
    // Conserva lo que se estaba escribiendo mientras está cerrado.
    val estados = rememberSaveableStateHolder()
    if (bloqueo.cerrado) {
        Cerrado(bloqueo, titulo, campana)
    } else {
        estados.SaveableStateProvider("contenido", contenido)
    }
}

/** También la quita de la vista de apps recientes. */
@Composable
internal fun OcultarEnCapturas() {
    val ventana = LocalActivity.current?.window ?: return
    DisposableEffect(ventana) {
        ventana.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { ventana.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Cerrado(bloqueo: Bloqueo, titulo: Int, campana: @Composable () -> Unit) {
    var error by remember { mutableStateOf<String?>(null) }
    val confirmar = recordarConfirmacion(
        bloqueo,
        stringResource(R.string.desbloquear_seccion, stringResource(titulo)),
        alFallar = { error = it },
        alConfirmar = bloqueo::abrir,
    )
    // Se pide sola una vez; si se cancela, o al girar el celular, queda el botón.
    var pedida by rememberSaveable { mutableStateOf(false) }
    val ciclo = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        if (!pedida) {
            ciclo.withResumed {
                pedida = true
                confirmar()
            }
        }
    }
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(titulo)) }, actions = { campana() }) },
    ) { margenes ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painterResource(R.drawable.ic_bloqueo),
                contentDescription = null,
                Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                stringResource(R.string.protegido),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = confirmar) { Text(stringResource(R.string.desbloquear)) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
        }
    }
}

/** El ajuste. Cambiarlo también pide la huella, para que nadie más lo apague. */
@Composable
internal fun PantallaBloqueo(bloqueo: Bloqueo, alCerrar: () -> Unit) {
    var error by remember { mutableStateOf<String?>(null) }
    val sinSeguridad = stringResource(R.string.bloqueo_sin_seguridad)
    val cambiar = recordarConfirmacion(
        bloqueo,
        stringResource(R.string.confirmar_identidad),
        alFallar = { error = it },
        alConfirmar = {
            error = null
            bloqueo.alternar()
        },
    )
    SubPantalla(R.string.bloqueo, alCerrar) {
        Tarjeta {
            Interruptor(R.string.pedir_huella, bloqueo.activo) { encender ->
                if (encender && !bloqueo.sePuedeConfirmar) error = sinSeguridad else cambiar()
            }
            Ayuda(R.string.ayuda_bloqueo)
        }
        error?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error) }
    }
}

/**
 * Pide a Android la huella, el rostro o la clave del celular y, si acierta, llama a [alConfirmar].
 * Si se quitó el bloqueo de pantalla del celular confirma sin pedir nada; si no, lo protegido quedaría cerrado para siempre.
 */
@Composable
internal fun recordarConfirmacion(
    bloqueo: Bloqueo,
    titulo: String,
    alFallar: (String) -> Unit,
    alConfirmar: () -> Unit,
): () -> Unit {
    val pedido = rememberAuthenticationLauncher { resultado ->
        when (resultado) {
            is AuthenticationResult.Success -> alConfirmar()
            is AuthenticationResult.Error -> if (resultado.errorCode !in CANCELACIONES) {
                alFallar(resultado.errString.toString())
            }
            is AuthenticationResult.CustomFallbackSelected -> Unit // No se ofrece ninguna.
        }
    }
    return {
        if (bloqueo.sePuedeConfirmar) {
            pedido.launch(
                AuthenticationRequest.biometricRequest(
                    titulo,
                    AuthenticationRequest.Biometric.Fallback.DeviceCredential,
                ) { setIsConfirmationRequired(false) },
            )
        } else {
            alConfirmar()
        }
    }
}

private val CANCELACIONES = setOf(
    BiometricPrompt.ERROR_CANCELED,
    BiometricPrompt.ERROR_USER_CANCELED,
    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
)
