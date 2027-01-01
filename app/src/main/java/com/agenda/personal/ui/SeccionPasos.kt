package com.agenda.personal.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.agenda.personal.EstadoHealthConnect
import com.agenda.personal.PERMISO_PASOS
import com.agenda.personal.PERMISO_SUENO
import com.agenda.personal.PasosYSueno
import com.agenda.personal.R
import com.agenda.personal.Rango
import com.agenda.personal.datos.AjustesBienestar
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.enMiles
import com.agenda.personal.marcasDeEje
import com.agenda.personal.permisosDeSalud
import com.agenda.personal.resumenDePasos
import java.time.LocalDate

internal val AjustesBienestar.pasosEncendidos get() = contarPasos || healthConnect

/** Por ejemplo "5.230 de 8.000 pasos". */
@Composable
internal fun avanceDePasos(pasos: Int, objetivo: Int): String =
    stringResource(R.string.pasos_de, enMiles(pasos.toLong()), enMiles(objetivo.toLong()))

@Composable
internal fun SeccionPasos(
    almacen: AlmacenBienestar,
    ajustes: AjustesBienestar,
    rango: Rango,
    hoy: LocalDate,
    alConectar: () -> Unit,
    alCambiarMeta: () -> Unit,
) {
    val pasos = remember(almacen.version, rango) { almacen.pasos(rango.desde, rango.hasta) }
    val objetivo = ajustes.objetivoPasos
    if (rango.dias.size == 1) {
        // Hoy, si se están contando, todavía no dar ninguno sí es un cero.
        val suyos = pasos[rango.desde] ?: 0.takeIf { rango.desde == hoy && ajustes.pasosEncendidos }
        if (suyos == null) Nota(stringResource(R.string.pasos_vacio), Modifier.padding(20.dp)) else AroDePasos(suyos, objetivo)
    } else if (pasos.isEmpty()) {
        Nota(stringResource(R.string.pasos_vacio), Modifier.padding(20.dp))
    } else {
        val resumen = pasos.resumenDePasos(objetivo)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Cifra(R.string.promedio_diario, enMiles(resumen.promedio.toLong()), Modifier.weight(1f))
            Cifra(
                R.string.dias_meta_pasos,
                stringResource(R.string.cumplidos_de, resumen.cumplidos, resumen.dias),
                Modifier.weight(1f),
            )
        }
        Tarjeta {
            Titulo(R.string.pasos_por_dia)
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Leyenda(R.string.con_meta_pasos, colorSaldo)
                Leyenda(R.string.sin_objetivo, colorAnterior)
            }
            // El eje trabaja en centésimas.
            val porDia = pasos.mapValues { (_, cantidad) -> cantidad * 100L }
            ColumnasPorDia(rango, porDia, marcasDeEje(0, porDia.values.max()), { enMiles(it / 100) }) {
                if (it >= objetivo * 100L) colorSaldo else colorAnterior
            }
        }
        Cifra(R.string.pasos_en_total, enMiles(pasos.values.sumOf { it.toLong() }), Modifier.fillMaxWidth())
        Nota(stringResource(R.string.ayuda_promedios), Modifier.padding(4.dp))
    }
    TarjetaTocable(alCambiarMeta) {
        Titulo(R.string.meta_pasos)
        Nota(stringResource(R.string.pasos_al_dia, enMiles(objetivo.toLong())))
    }
    TarjetaConexiones(ajustes, alConectar)
}

@Composable
private fun AroDePasos(pasos: Int, objetivo: Int) {
    Tarjeta {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Aro(pasos.toFloat() / objetivo, 200.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        enMiles(pasos.toLong()),
                        style = MaterialTheme.typography.displaySmall.copy(fontFamily = letraTitulos),
                    )
                    Nota(stringResource(R.string.de_pasos, enMiles(objetivo.toLong())))
                }
            }
            val faltan = objetivo - pasos
            Text(
                if (faltan > 0) stringResource(R.string.faltan_pasos, enMiles(faltan.toLong()))
                else stringResource(R.string.meta_pasos_cumplida),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Lleva a donde se encienden los pasos y el sueño automáticos. */
@Composable
internal fun TarjetaConexiones(ajustes: AjustesBienestar, alTocar: () -> Unit) {
    TarjetaTocable(alTocar) {
        Titulo(R.string.automaticos)
        val origenes = listOfNotNull(
            R.string.este_celular.takeIf { ajustes.contarPasos },
            R.string.health_connect.takeIf { ajustes.healthConnect },
        ).map { stringResource(it) }
        Nota(if (origenes.isEmpty()) stringResource(R.string.automaticos_apagado) else origenes.joinToString(" · "))
    }
}

@Composable
internal fun FormularioMetaPasos(ajustes: AjustesBienestar, alGuardar: (AjustesBienestar) -> Unit, alCerrar: () -> Unit) {
    var meta by rememberSaveable { mutableStateOf("${ajustes.objetivoPasos}") }
    val valida = (meta.toIntOrNull() ?: 0) in 500..99_999
    PantallaFormulario(
        titulo = R.string.meta_pasos,
        valido = valida,
        alGuardar = { alGuardar(ajustes.copy(objetivoPasos = meta.toInt())) },
        alCerrar = alCerrar,
    ) {
        Numero(meta, R.string.pasos_diarios, stringResource(R.string.ayuda_objetivo), !valida, digitos = 5) { meta = it }
    }
}

/** Lo que se cuenta con el celular y lo que llega de un reloj, cada uno con su interruptor. */
@Composable
internal fun SeccionConexiones(automaticos: PasosYSueno, ajustes: AjustesBienestar, bloqueo: Bloqueo) {
    // Los permisos y las apps instaladas pueden cambiar mientras la persona está en los ajustes.
    var regresos by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        regresos++
        onPauseOrDispose { }
    }
    ConEsteCelular(automaticos, ajustes, bloqueo, regresos)
    ConHealthConnect(automaticos, ajustes, bloqueo, regresos)
    Nota(stringResource(R.string.ayuda_dos_origenes), Modifier.padding(4.dp))
    Nota(stringResource(R.string.privacidad_salud), Modifier.padding(4.dp))
}

@SuppressLint("InlinedApi") // Antes de Android 10 el permiso siempre está dado, así que no se pide.
@Composable
private fun ConEsteCelular(automaticos: PasosYSueno, ajustes: AjustesBienestar, bloqueo: Bloqueo, regresos: Int) {
    val contexto = LocalContext.current
    val disponible = remember(regresos) { automaticos.contador.disponible() }
    val permiso = remember(regresos) { automaticos.contador.tienePermiso() }
    var negado by rememberSaveable { mutableStateOf(false) }
    val pedir = rememberLauncherForActivityResult(RequestPermission()) { dado ->
        negado = !dado
        if (dado) automaticos.lanzar { encenderCelular() }
    }
    Tarjeta {
        Titulo(R.string.este_celular)
        Ayuda(R.string.ayuda_este_celular)
        if (!disponible && !ajustes.contarPasos) {
            Nota(stringResource(R.string.celular_sin_contador), Modifier.padding(top = 8.dp))
            return@Tarjeta
        }
        Interruptor(R.string.contar_mis_pasos, ajustes.contarPasos && permiso) { encender ->
            when {
                !encender -> automaticos.lanzar { apagarCelular() }
                permiso -> automaticos.lanzar { encenderCelular() }
                else -> pedir.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            }
        }
        if (!permiso && (negado || ajustes.contarPasos)) {
            Nota(stringResource(R.string.falta_permiso_pasos))
            TextButton(
                onClick = {
                    val permisos = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${contexto.packageName}"))
                    contexto.abrirFuera(permisos, bloqueo)
                },
            ) { Text(stringResource(R.string.abrir_permisos)) }
        } else if (ajustes.contarPasos && automaticos.falloElCelular) {
            Nota(stringResource(R.string.fallo_celular))
        }
    }
}

@Composable
private fun ConHealthConnect(automaticos: PasosYSueno, ajustes: AjustesBienestar, bloqueo: Bloqueo, regresos: Int) {
    val contexto = LocalContext.current
    val estado = remember(regresos) { automaticos.salud.estado() }
    var negado by rememberSaveable { mutableStateOf(false) }
    val pedir = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { dados ->
        negado = dados.none { it in permisosDeSalud }
        if (!negado) automaticos.lanzar { encenderHealthConnect() }
    }
    val conectar = {
        bloqueo.esperarRegreso()
        try {
            pedir.launch(permisosDeSalud)
        } catch (_: ActivityNotFoundException) {
            negado = true
        }
    }
    val administrar = { contexto.abrirFuera(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS), bloqueo) }
    Tarjeta {
        Titulo(R.string.health_connect)
        Ayuda(R.string.ayuda_health_connect)
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when {
                estado == EstadoHealthConnect.NO_DISPONIBLE -> Nota(stringResource(R.string.sin_health_connect))
                estado == EstadoHealthConnect.FALTA_INSTALAR -> {
                    Nota(stringResource(R.string.falta_health_connect))
                    Button(onClick = { contexto.abrirFuera(instalarHealthConnect, bloqueo) }) {
                        Text(stringResource(R.string.instalar))
                    }
                }
                !ajustes.healthConnect -> {
                    Button(onClick = conectar) { Text(stringResource(R.string.conectar)) }
                    if (negado) {
                        Nota(stringResource(R.string.health_connect_negado))
                        TextButton(onClick = administrar) { Text(stringResource(R.string.abrir_health_connect)) }
                    }
                }
                else -> {
                    val permisos = automaticos.permisos
                    val faltan = listOf(PERMISO_PASOS to R.string.pasos, PERMISO_SUENO to R.string.sueno)
                        .filter { permisos != null && it.first !in permisos }
                        .map { stringResource(it.second).lowercase() }
                    when {
                        automaticos.falloHealthConnect -> Nota(stringResource(R.string.fallo_health_connect))
                        faltan.isNotEmpty() -> {
                            Nota(stringResource(R.string.faltan_permisos_salud, faltan.joinToString()))
                            TextButton(onClick = conectar) { Text(stringResource(R.string.dar_permiso)) }
                        }
                        else -> Text(stringResource(R.string.conectado))
                    }
                    TextButton(onClick = administrar) { Text(stringResource(R.string.abrir_health_connect)) }
                    TextButton(onClick = automaticos::apagarHealthConnect) { Text(stringResource(R.string.desconectar)) }
                }
            }
        }
    }
}

private val instalarHealthConnect = Intent(
    Intent.ACTION_VIEW,
    Uri.parse("market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding"),
)

/** Abre otra app sin que volver pida otra vez la huella. Si no hay cuál, no hace nada. */
private fun Context.abrirFuera(destino: Intent, bloqueo: Bloqueo) {
    bloqueo.esperarRegreso()
    try {
        startActivity(destino)
    } catch (_: ActivityNotFoundException) {
        // Queda a la vista el texto que explica qué hacer.
    }
}
