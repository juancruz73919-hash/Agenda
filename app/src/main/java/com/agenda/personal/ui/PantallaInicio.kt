package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.agenda.personal.AjustesInicio
import com.agenda.personal.Aventura
import com.agenda.personal.Cuentas
import com.agenda.personal.Estadisticas
import com.agenda.personal.EstadoProyecto
import com.agenda.personal.Nivel
import com.agenda.personal.Periodo
import com.agenda.personal.Progreso
import com.agenda.personal.R
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenLogros
import com.agenda.personal.datos.AlmacenProyectos
import com.agenda.personal.datos.Apariencia
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.enEspanol
import java.time.LocalDate

/**
 * Lo que puede salir en la pantalla de inicio, en el orden en que sale mientras no se personalice.
 * Un módulo nuevo se añade aquí, y el compilador pide su pantalla y su resumen en [PantallaInicio].
 * Los nombres se guardan en los ajustes: no renombrarlos.
 */
enum class Modulo(
    val titulo: Int,
    val icono: Int,
    /** El de su familia: el tiempo, el dinero, el cuerpo, el estudio o el juego. Los ajustes no tienen. */
    val color: ColorEvento?,
    /** La pestaña que abre, si tiene una propia. */
    val pestana: Pestana? = null,
    /** Con el bloqueo encendido, su tarjeta no muestra datos. */
    val protegido: Boolean = false,
) {
    CUENTAS(R.string.cuentas, R.drawable.ic_cuenta, ColorEvento.ROJO),
    PERSONAJE(R.string.personaje, R.drawable.ic_personaje, ColorEvento.AMARILLO),
    CALENDARIO(R.string.calendario, R.drawable.ic_calendario, ColorEvento.AZUL, Pestana.CALENDARIO),
    MI_DIA(R.string.mi_dia, R.drawable.ic_linea_tiempo, ColorEvento.AZUL, Pestana.MI_DIA),
    ACTIVIDADES(R.string.actividades, R.drawable.ic_actividades, ColorEvento.ROJO, Pestana.ACTIVIDADES),
    ENTRENAMIENTOS(R.string.entrenamientos, R.drawable.ic_entrenamiento, ColorEvento.ROJO),
    FINANZAS(R.string.finanzas, R.drawable.ic_finanzas, ColorEvento.VERDE, Pestana.FINANZAS, protegido = true),
    AHORRO(R.string.metas_de_ahorro, R.drawable.ic_ahorro, ColorEvento.VERDE, protegido = true),
    DEUDAS(R.string.deudas_y_prestamos, R.drawable.ic_deuda, ColorEvento.VERDE, protegido = true),
    PROYECTOS(R.string.proyectos, R.drawable.ic_proyecto, ColorEvento.AZUL),
    RUTINAS(R.string.rutinas, R.drawable.ic_rutina, ColorEvento.AZUL),
    LISTAS(R.string.listas, R.drawable.ic_lista, ColorEvento.AZUL),
    CONOCIMIENTO(R.string.conocimiento, R.drawable.ic_conocimiento, ColorEvento.LAVANDA, protegido = true),
    BIENESTAR(R.string.bienestar, R.drawable.ic_bienestar, ColorEvento.ROJO, protegido = true),
    SEMANA(R.string.resumen_semanal, R.drawable.ic_semana, ColorEvento.AZUL),
    ESTADISTICAS(R.string.estadisticas, R.drawable.ic_estadisticas, ColorEvento.AZUL),
    UNIVERSIDAD(R.string.universidad, R.drawable.ic_universidad, ColorEvento.LAVANDA),
    ESTUDIO(R.string.estudio, R.drawable.ic_estudio, ColorEvento.LAVANDA, protegido = true),
    IDIOMAS(R.string.idiomas, R.drawable.ic_idioma, ColorEvento.LAVANDA),
    NIVELES(R.string.niveles, R.drawable.ic_nivel, ColorEvento.AMARILLO),
    MISIONES(R.string.misiones, R.drawable.ic_mision, ColorEvento.AMARILLO),
    LOGROS(R.string.logros, R.drawable.ic_logro, ColorEvento.AMARILLO),
    COLORES(R.string.colores, R.drawable.ic_colores, null),
    BLOQUEO(R.string.bloqueo, R.drawable.ic_bloqueo, null),
    COPIA(R.string.copia, R.drawable.ic_copia, null),
}

/**
 * La pantalla de inicio: cada módulo es una tarjeta con su resumen, en el orden que elija la persona.
 * Los que no tienen pestaña propia se abren aquí mismo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaInicio(
    ajustes: AjustesInicio,
    modulo: Modulo?,
    alAbrirModulo: (Modulo?) -> Unit,
    alBuscar: () -> Unit,
    alIrA: (Pestana) -> Unit,
    resumenCalendario: @Composable () -> Unit,
    resumenMiDia: @Composable (destacado: Boolean) -> Unit,
    resumenActividades: @Composable () -> Unit,
    resumenFinanzas: @Composable () -> Unit,
    resumenAhorro: @Composable () -> Unit,
    resumenDeudas: @Composable () -> Unit,
    alAbrirFinanzas: (SeccionFinanzas) -> Unit,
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
    aventura: Aventura,
    personaje: @Composable (alCerrar: () -> Unit) -> Unit,
    entrenamientos: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenEntrenamientos: @Composable () -> Unit,
    estadisticas: Estadisticas,
    hoy: LocalDate,
    alAbrirActividad: (Long) -> Unit,
    universidad: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenUniversidad: @Composable () -> Unit,
    estudio: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenEstudio: @Composable () -> Unit,
    rutinas: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenRutinas: @Composable () -> Unit,
    listas: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenListas: @Composable () -> Unit,
    idiomas: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenIdiomas: @Composable () -> Unit,
    conocimiento: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenConocimiento: @Composable () -> Unit,
    bienestarAbierto: Boolean,
    alAbrirBienestar: (Boolean) -> Unit,
    bienestar: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenBienestar: @Composable () -> Unit,
    semanaAbierta: Boolean,
    alAbrirSemana: (Boolean) -> Unit,
    semana: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenSemana: @Composable () -> Unit,
    copia: @Composable (alCerrar: () -> Unit) -> Unit,
    resumenCopia: @Composable () -> Unit,
    notasDeProyecto: @Composable (proyectoId: Long) -> Unit,
    campana: @Composable () -> Unit,
) {
    val progreso = aventura.progreso
    var personalizando by rememberSaveable { mutableStateOf(false) }
    var verOcultos by rememberSaveable { mutableStateOf(false) }
    val desplazamiento = rememberScrollState() // Aquí, para volver de un módulo a la misma altura.
    val volver = { alAbrirModulo(null) }
    // También se llega a un proyecto o al bienestar desde Mi día, y a la semana desde su aviso, sin pasar por esta pantalla.
    val actual = when {
        proyectoAbierto != null -> Modulo.PROYECTOS
        bienestarAbierto -> Modulo.BIENESTAR
        semanaAbierta -> Modulo.SEMANA
        else -> modulo
    }
    if (actual == null && personalizando) {
        PersonalizarInicio(ajustes) { personalizando = false }
        return
    }
    when (actual) {
        Modulo.PROYECTOS -> PantallaProyectos(
            almacen = almacenProyectos,
            proyectos = proyectos,
            abierto = proyectoAbierto,
            hoy = hoy,
            alAbrir = {
                alAbrirModulo(Modulo.PROYECTOS)
                alAbrirProyecto(it)
            },
            notas = notasDeProyecto,
            alCerrar = volver,
        )
        Modulo.PERSONAJE -> personaje(volver)
        Modulo.ENTRENAMIENTOS -> entrenamientos(volver)
        Modulo.RUTINAS -> rutinas(volver)
        Modulo.LISTAS -> listas(volver)
        Modulo.IDIOMAS -> idiomas(volver)
        Modulo.CONOCIMIENTO -> conocimiento(volver)
        Modulo.BIENESTAR -> bienestar {
            alAbrirBienestar(false)
            volver()
        }
        Modulo.SEMANA -> semana {
            alAbrirSemana(false)
            volver()
        }
        Modulo.ESTADISTICAS -> PantallaEstadisticas(estadisticas, volver)
        Modulo.NIVELES -> PantallaNiveles(actividades, progreso, alAbrirActividad, volver)
        Modulo.MISIONES -> PantallaMisiones(almacen, actividades, progreso.misiones, hoy, volver)
        Modulo.LOGROS -> PantallaLogros(almacen, actividades, progreso.logros, hoy, volver)
        Modulo.UNIVERSIDAD -> universidad(volver)
        Modulo.ESTUDIO -> estudio(volver)
        Modulo.COLORES -> PantallaColores(apariencia, volver)
        Modulo.BLOQUEO -> PantallaBloqueo(bloqueo, volver)
        Modulo.COPIA -> copia(volver)
        // Tienen su pestaña o, como las cuentas, se abren encima de todas: nunca se abren aquí.
        Modulo.CUENTAS, Modulo.CALENDARIO, Modulo.MI_DIA, Modulo.ACTIVIDADES,
        Modulo.FINANZAS, Modulo.AHORRO, Modulo.DEUDAS, null,
        -> Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(hoy.enEspanol().substringBeforeLast(" de "), style = MaterialTheme.typography.headlineSmall)
                    },
                    actions = {
                        IconButton(onClick = { personalizando = true }) {
                            Icon(painterResource(R.drawable.ic_editar), stringResource(R.string.personalizar_inicio))
                        }
                        campana()
                    },
                )
            },
        ) { margenes ->
            val orden = ajustes.orden
            val tarjeta = @Composable { cual: Modulo, forma: FormaEntrada, modifier: Modifier ->
                val destacado = forma == FormaEntrada.DESTACADA
                Entrada(
                    modulo = cual,
                    forma = forma,
                    // La cuenta regresiva destacada lleva el color de lo que se espera.
                    color = cuentas.principal?.cuenta?.color.takeIf { cual == Modulo.CUENTAS } ?: cual.color,
                    modifier = modifier,
                    alTocar = {
                        when {
                            cual.pestana != null -> alIrA(cual.pestana)
                            cual == Modulo.AHORRO -> alAbrirFinanzas(SeccionFinanzas.AHORRO)
                            cual == Modulo.DEUDAS -> alAbrirFinanzas(SeccionFinanzas.DEUDAS)
                            cual == Modulo.CUENTAS -> alAbrirCuentas()
                            cual == Modulo.BIENESTAR -> alAbrirBienestar(true)
                            cual == Modulo.SEMANA -> alAbrirSemana(true)
                            else -> alAbrirModulo(cual)
                        }
                    },
                ) {
                    if (cual.protegido && bloqueo.activo) {
                        Nota(stringResource(R.string.protegido))
                        return@Entrada
                    }
                    when (cual) {
                        Modulo.CUENTAS -> ResumenCuentas(cuentas, destacado)
                        Modulo.PERSONAJE -> ResumenPersonaje(aventura, destacado)
                        Modulo.CALENDARIO -> resumenCalendario()
                        Modulo.MI_DIA -> resumenMiDia(destacado)
                        Modulo.ACTIVIDADES -> resumenActividades()
                        Modulo.ENTRENAMIENTOS -> resumenEntrenamientos()
                        Modulo.FINANZAS -> resumenFinanzas()
                        Modulo.AHORRO -> resumenAhorro()
                        Modulo.DEUDAS -> resumenDeudas()
                        Modulo.PROYECTOS -> ResumenProyectos(proyectos)
                        Modulo.RUTINAS -> resumenRutinas()
                        Modulo.LISTAS -> resumenListas()
                        Modulo.IDIOMAS -> resumenIdiomas()
                        Modulo.CONOCIMIENTO -> resumenConocimiento()
                        Modulo.BIENESTAR -> resumenBienestar()
                        Modulo.SEMANA -> resumenSemana()
                        Modulo.ESTADISTICAS -> ResumenEstadisticas(estadisticas, hoy)
                        Modulo.UNIVERSIDAD -> resumenUniversidad()
                        Modulo.ESTUDIO -> resumenEstudio()
                        Modulo.NIVELES -> AvanceNivel(
                            "${stringResource(R.string.nivel_general)}: ${progreso.general.numero}",
                            progreso.general,
                            MaterialTheme.colorScheme.primary,
                        )
                        Modulo.MISIONES -> ResumenMisiones(progreso)
                        Modulo.LOGROS -> ResumenLogros(progreso)
                        Modulo.COLORES -> Nota(stringResource(apariencia.paleta.nombre))
                        Modulo.BLOQUEO -> Nota(
                            stringResource(if (bloqueo.activo) R.string.bloqueo_encendido else R.string.bloqueo_apagado),
                        )
                        Modulo.COPIA -> resumenCopia()
                    }
                }
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(margenes)
                    .verticalScroll(desplazamiento)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BotonBuscar(alBuscar)
                orden.destacado?.let { tarjeta(it, FormaEntrada.DESTACADA, Modifier) }
                Mosaico(orden.visibles, tarjeta)
                val ocultos = orden.modulos.filter { it in orden.ocultos }
                if (ocultos.isNotEmpty()) {
                    TextButton(onClick = { verOcultos = !verOcultos }) {
                        Text(
                            if (verOcultos) {
                                stringResource(R.string.no_ver_ocultos)
                            } else {
                                pluralStringResource(R.plurals.ver_ocultos, ocultos.size, ocultos.size)
                            },
                        )
                    }
                    if (verOcultos) Mosaico(ocultos, tarjeta)
                }
            }
        }
    }
}

/** Parece el campo de la búsqueda, que se abre al tocarlo. */
@Composable
private fun BotonBuscar(alTocar: () -> Unit) {
    Surface(
        onClick = alTocar,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_buscar), contentDescription = null)
            Text(stringResource(R.string.buscar_en_todo))
        }
    }
}

@Composable
private fun ResumenProyectos(proyectos: List<EstadoProyecto>) = Nota(
    if (proyectos.isEmpty()) {
        stringResource(R.string.proyectos_vacio)
    } else {
        val terminados = proyectos.count { it.terminado }
        stringResource(R.string.proyectos_resumen, proyectos.size - terminados, terminados)
    },
)

@Composable
private fun ResumenEstadisticas(estadisticas: Estadisticas, hoy: LocalDate) {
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

@Composable
private fun ResumenMisiones(progreso: Progreso) {
    val misiones = progreso.misiones
    Nota(
        if (misiones.isEmpty()) {
            stringResource(R.string.misiones_vacio)
        } else {
            stringResource(R.string.misiones_resumen, misiones.count { it.cumplida }, misiones.size)
        },
    )
}

@Composable
private fun ResumenLogros(progreso: Progreso) {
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

private enum class FormaEntrada { DESTACADA, ANCHA, MEDIA }

/**
 * Los módulos en su orden, de a dos por fila. Ocupan la fila entera el personaje, por sus barras, el que
 * queda sin pareja y, con la letra del celular grande, todos.
 */
@Composable
private fun Mosaico(modulos: List<Modulo>, tarjeta: @Composable (Modulo, FormaEntrada, Modifier) -> Unit) {
    val letraGrande = LocalDensity.current.fontScale > LETRA_GRANDE
    val filas = remember(modulos, letraGrande) {
        buildList<List<Modulo>> {
            var suelto: Modulo? = null
            modulos.forEach { modulo ->
                val previo = suelto
                when {
                    letraGrande || modulo == Modulo.PERSONAJE -> {
                        previo?.let { add(listOf(it)) }
                        suelto = null
                        add(listOf(modulo))
                    }
                    previo == null -> suelto = modulo
                    else -> {
                        add(listOf(previo, modulo))
                        suelto = null
                    }
                }
            }
            suelto?.let { add(listOf(it)) }
        }
    }
    filas.forEach { fila ->
        if (fila.size == 1) {
            tarjeta(fila.single(), FormaEntrada.ANCHA, Modifier)
        } else {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                fila.forEach {
                    tarjeta(
                        it,
                        FormaEntrada.MEDIA,
                        Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun Entrada(
    modulo: Modulo,
    forma: FormaEntrada,
    color: ColorEvento?,
    modifier: Modifier,
    alTocar: () -> Unit,
    resumen: @Composable () -> Unit,
) {
    val titulo = stringResource(modulo.titulo)
    when (forma) {
        FormaEntrada.DESTACADA -> {
            val fondo = color?.fondo ?: MaterialTheme.colorScheme.primaryContainer
            SobreColor(fondo) {
                Baldosa(alTocar, modifier, relleno = 20.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(painterResource(modulo.icono), contentDescription = null, Modifier.size(20.dp))
                        Text(titulo, style = MaterialTheme.typography.titleSmall)
                    }
                    resumen()
                }
            }
        }
        FormaEntrada.ANCHA -> Baldosa(alTocar, modifier) {
            Row {
                IconoEnBloque(modulo.icono, color?.fondo)
                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(titulo, style = MaterialTheme.typography.titleMedium)
                    resumen()
                }
            }
        }
        FormaEntrada.MEDIA -> Baldosa(alTocar, modifier) {
            IconoEnBloque(modulo.icono, color?.fondo)
            Text(titulo, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium)
            resumen()
        }
    }
}

@Composable
private fun Baldosa(
    alTocar: () -> Unit,
    modifier: Modifier,
    relleno: Dp = 16.dp,
    contenido: @Composable () -> Unit,
) {
    Surface(
        onClick = alTocar,
        modifier = modifier.fillMaxWidth(),
        shape = formaTarjeta,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(relleno), verticalArrangement = Arrangement.spacedBy(4.dp)) { contenido() }
    }
}

@Composable
internal fun TarjetaTocable(alTocar: () -> Unit, modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    Box(
        modifier
            .clip(formaTarjeta)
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
        color = color.visible,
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
                BotonMas(nombreCrear, alCrear)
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
