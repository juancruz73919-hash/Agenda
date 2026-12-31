package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import com.agenda.personal.Cuentas
import com.agenda.personal.EstadoProyecto
import com.agenda.personal.Estadisticas
import com.agenda.personal.Nivel
import com.agenda.personal.Periodo
import com.agenda.personal.Progreso
import com.agenda.personal.R
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenLogros
import com.agenda.personal.datos.AlmacenProyectos
import com.agenda.personal.datos.Apariencia
import com.agenda.personal.datos.Bloqueo
import java.time.LocalDate

private enum class Modulo { PROYECTOS, LISTAS, RUTINAS, CONOCIMIENTO, BIENESTAR, UNIVERSIDAD, ESTADISTICAS, NIVELES, MISIONES, LOGROS, COLORES, BLOQUEO }

/** Lo que no cabe en las demás pestañas: cada módulo es una tarjeta con su resumen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaMas(
    almacen: AlmacenLogros,
    almacenProyectos: AlmacenProyectos,
    proyectos: List<EstadoProyecto>,
    proyectoAbierto: Long?,
    alAbrirProyecto: (Long?) -> Unit,
    cuentas: Cuentas,
    alAbrirCuentas: () -> Unit,
    bloqueo: Bloqueo,
    apariencia: Apariencia,
    actividades: List<Actividad>,
    progreso: Progreso,
    estadisticas: Estadisticas,
    hoy: LocalDate,
    alAbrirActividad: (Long) -> Unit,
    universidad: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenUniversidad: @Composable () -> Unit,
    rutinas: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenRutinas: @Composable () -> Unit,
    listas: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenListas: @Composable () -> Unit,
    conocimiento: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenConocimiento: @Composable () -> Unit,
    bienestarAbierto: Boolean,
    alAbrirBienestar: (Boolean) -> Unit,
    bienestar: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenBienestar: @Composable () -> Unit,
    notasDeProyecto: @Composable (proyectoId: Long) -> Unit,
    campana: @Composable () -> Unit,
) {
    var modulo by rememberSaveable { mutableStateOf<Modulo?>(null) }
    val volver = { modulo = null }
    // También se llega a un proyecto o al bienestar desde Mi día, sin pasar por esta pantalla.
    val actual = when {
        proyectoAbierto != null -> Modulo.PROYECTOS
        bienestarAbierto -> Modulo.BIENESTAR
        else -> modulo
    }
    when (actual) {
        Modulo.PROYECTOS -> PantallaProyectos(
            almacen = almacenProyectos,
            proyectos = proyectos,
            abierto = proyectoAbierto,
            hoy = hoy,
            alAbrir = {
                modulo = Modulo.PROYECTOS
                alAbrirProyecto(it)
            },
            notas = notasDeProyecto,
            alCerrar = volver,
        )
        Modulo.RUTINAS -> rutinas(volver)
        Modulo.LISTAS -> listas(volver)
        Modulo.CONOCIMIENTO -> conocimiento(volver)
        Modulo.BIENESTAR -> bienestar {
            alAbrirBienestar(false)
            volver()
        }
        Modulo.ESTADISTICAS -> PantallaEstadisticas(estadisticas, volver)
        Modulo.NIVELES -> PantallaNiveles(actividades, progreso, alAbrirActividad, volver)
        Modulo.MISIONES -> PantallaMisiones(almacen, actividades, progreso.misiones, hoy, volver)
        Modulo.LOGROS -> PantallaLogros(almacen, actividades, progreso.logros, hoy, volver)
        Modulo.UNIVERSIDAD -> universidad(volver)
        Modulo.COLORES -> PantallaColores(apariencia, volver)
        Modulo.BLOQUEO -> PantallaBloqueo(bloqueo, volver)
        null -> Scaffold(
            topBar = {
                TopAppBar(title = { Text(stringResource(R.string.mas)) }, actions = { campana() })
            },
        ) { margenes ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(margenes)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Entrada(R.drawable.ic_cuenta, R.string.cuentas, alAbrirCuentas) { ResumenCuentas(cuentas) }
                Entrada(R.drawable.ic_proyecto, R.string.proyectos, { modulo = Modulo.PROYECTOS }) {
                    Nota(
                        if (proyectos.isEmpty()) {
                            stringResource(R.string.proyectos_vacio)
                        } else {
                            val terminados = proyectos.count { it.terminado }
                            stringResource(R.string.proyectos_resumen, proyectos.size - terminados, terminados)
                        },
                    )
                }
                Entrada(R.drawable.ic_rutina, R.string.rutinas, { modulo = Modulo.RUTINAS }) { resumenRutinas() }
                Entrada(R.drawable.ic_lista, R.string.listas, { modulo = Modulo.LISTAS }) { resumenListas() }
                Entrada(R.drawable.ic_conocimiento, R.string.conocimiento, { modulo = Modulo.CONOCIMIENTO }) {
                    resumenConocimiento()
                }
                Entrada(R.drawable.ic_bienestar, R.string.bienestar, { alAbrirBienestar(true) }) { resumenBienestar() }
                Entrada(R.drawable.ic_estadisticas, R.string.estadisticas, { modulo = Modulo.ESTADISTICAS }) {
                    val semana = remember(estadisticas) {
                        estadisticas.generales(Periodo.SEMANA.rango(Periodo.SEMANA.inicio(hoy), hoy))
                    }
                    Nota(
                        if (estadisticas.primerDia == null) {
                            stringResource(R.string.estadisticas_vacio)
                        } else {
                            stringResource(R.string.estadisticas_resumen, enTiempo(semana.segundos), semana.completadas)
                        },
                    )
                }
                Entrada(R.drawable.ic_universidad, R.string.universidad, { modulo = Modulo.UNIVERSIDAD }) {
                    resumenUniversidad()
                }
                Entrada(R.drawable.ic_nivel, R.string.niveles, { modulo = Modulo.NIVELES }) {
                    AvanceNivel(
                        "${stringResource(R.string.nivel_general)}: ${progreso.general.numero}",
                        progreso.general,
                        MaterialTheme.colorScheme.primary,
                    )
                }
                Entrada(R.drawable.ic_mision, R.string.misiones, { modulo = Modulo.MISIONES }) {
                    val misiones = progreso.misiones
                    Nota(
                        if (misiones.isEmpty()) {
                            stringResource(R.string.misiones_vacio)
                        } else {
                            stringResource(R.string.misiones_resumen, misiones.count { it.cumplida }, misiones.size)
                        },
                    )
                }
                Entrada(R.drawable.ic_logro, R.string.logros, { modulo = Modulo.LOGROS }) {
                    val logros = progreso.logros
                    Nota(
                        if (logros.isEmpty()) {
                            stringResource(R.string.logros_vacio)
                        } else {
                            stringResource(
                                R.string.logros_resumen,
                                logros.count { it.conseguido != null },
                                logros.count { it.conseguido == null && !it.vencido },
                            )
                        },
                    )
                }
                Entrada(R.drawable.ic_colores, R.string.colores, { modulo = Modulo.COLORES }) {
                    Nota(stringResource(apariencia.paleta.nombre))
                }
                Entrada(R.drawable.ic_bloqueo, R.string.bloqueo, { modulo = Modulo.BLOQUEO }) {
                    Nota(stringResource(if (bloqueo.activo) R.string.bloqueo_encendido else R.string.bloqueo_apagado))
                }
            }
        }
    }
}

@Composable
private fun Entrada(icono: Int, titulo: Int, alTocar: () -> Unit, resumen: @Composable () -> Unit) {
    TarjetaTocable(alTocar) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icono), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(titulo), style = MaterialTheme.typography.titleMedium)
                resumen()
            }
            Icon(
                painterResource(R.drawable.ic_siguiente),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun TarjetaTocable(alTocar: () -> Unit, contenido: @Composable () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = alTocar),
    ) { Tarjeta(contenido) }
}

/** Texto secundario. */
@Composable
internal fun Nota(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto,
        modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun Barra(fraccion: Float, color: Color) {
    LinearProgressIndicator(
        progress = { fraccion },
        modifier = Modifier.fillMaxWidth(),
        color = color,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
        drawStopIndicator = { },
    )
}

/** Un nivel con su barra y lo que falta para el siguiente. */
@Composable
internal fun AvanceNivel(titulo: String, nivel: Nivel, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(titulo, style = MaterialTheme.typography.titleSmall)
        Barra(nivel.fraccion, color)
        Nota(stringResource(R.string.xp_para_subir, nivel.enNivel, nivel.paraSubir, nivel.numero + 1))
    }
}

/** Una pantalla que se abre desde otra. Con [alCrear], lleva el botón de añadir. [debajoDelTitulo] no se desplaza. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubPantalla(
    titulo: Int,
    alCerrar: () -> Unit,
    nombreCrear: Int = R.string.mas,
    alCrear: (() -> Unit)? = null,
    desplazamiento: ScrollState = rememberScrollState(),
    debajoDelTitulo: @Composable () -> Unit = {},
    contenido: @Composable () -> Unit,
) {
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
                debajoDelTitulo()
            }
        },
        floatingActionButton = {
            if (alCrear != null) {
                FloatingActionButton(onClick = alCrear) {
                    Icon(painterResource(R.drawable.ic_mas), stringResource(nombreCrear))
                }
            }
        },
    ) { margenes ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(margenes)
                .verticalScroll(desplazamiento)
                // Deja ver la última tarjeta por encima del botón de crear.
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = if (alCrear == null) 12.dp else 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { contenido() }
    }
}
