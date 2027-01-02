package com.agenda.personal.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.AjustesInicio
import com.agenda.personal.Aventura
import com.agenda.personal.Buscador
import com.agenda.personal.ControlAvisos
import com.agenda.personal.ControlDescanso
import com.agenda.personal.ControlTemporizador
import com.agenda.personal.Copias
import com.agenda.personal.HistorialGym
import com.agenda.personal.Novedad
import com.agenda.personal.Pedido
import com.agenda.personal.Progreso
import com.agenda.personal.PasosYSueno
import com.agenda.personal.R
import com.agenda.personal.ResumenesSemanales
import com.agenda.personal.Ritmo
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.ascensosDesde
import com.agenda.personal.conTareas
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AjustesAvisos
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenAvisos
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.AlmacenCuentas
import com.agenda.personal.datos.AlmacenEntrenamientos
import com.agenda.personal.datos.AlmacenEstudio
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.AlmacenHorario
import com.agenda.personal.datos.AlmacenIdiomas
import com.agenda.personal.datos.AlmacenListas
import com.agenda.personal.datos.AlmacenLogros
import com.agenda.personal.datos.AlmacenProyectos
import com.agenda.personal.datos.AlmacenRegistros
import com.agenda.personal.datos.AlmacenRpg
import com.agenda.personal.datos.AlmacenRutinas
import com.agenda.personal.datos.AlmacenUniversidad
import com.agenda.personal.datos.Apariencia
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.datos.TipoVinculo
import com.agenda.personal.datos.Vinculo
import com.agenda.personal.duracionCorta
import com.agenda.personal.entregas
import com.agenda.personal.inicioDeSemana
import com.agenda.personal.novedadesDesde
import com.agenda.personal.recompensa
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class Pestana(val nombre: Int, val icono: Int) {
    /** La pantalla de inicio. Conserva el nombre de antes porque Android puede restaurarlo al actualizar la app. */
    MAS(R.string.inicio, R.drawable.ic_inicio),
    CALENDARIO(R.string.calendario, R.drawable.ic_calendario),
    MI_DIA(R.string.mi_dia, R.drawable.ic_linea_tiempo),
    ACTIVIDADES(R.string.actividades, R.drawable.ic_actividades),
    FINANZAS(R.string.finanzas, R.drawable.ic_finanzas),
}

/**
 * Lo que abre una notificación o un widget: una pestaña, una [seccion] de Finanzas, el [resumenSemanal] de
 * Inicio, el [entrenamiento] en curso o, encima, las [cuentas] regresivas.
 */
data class Destino(
    val pestana: Pestana,
    val seccion: SeccionFinanzas? = null,
    val cuentas: Boolean = false,
    val resumenSemanal: Boolean = false,
    val entrenamiento: Boolean = false,
)

/** Lo que la búsqueda abre sin ayuda de la pantalla a la que llega. */
private val abiertosAqui = setOf(
    TipoHallazgo.MODULO, TipoHallazgo.ACTIVIDAD, TipoHallazgo.PROYECTO,
    TipoHallazgo.SUENO, TipoHallazgo.COMIDA, TipoHallazgo.ANIMO, TipoHallazgo.MEDICION,
)

/** Las pestañas y, debajo de cualquiera de ellas, el temporizador que esté en marcha. */
@Composable
fun PantallaPrincipal(
    eventos: AlmacenEventos,
    almacen: AlmacenActividades,
    registros: AlmacenRegistros,
    finanzas: AlmacenFinanzas,
    logros: AlmacenLogros,
    entrenamientos: AlmacenEntrenamientos,
    rpg: AlmacenRpg,
    proyectos: AlmacenProyectos,
    universidad: AlmacenUniversidad,
    almacenHorario: AlmacenHorario,
    estudio: AlmacenEstudio,
    rutinas: AlmacenRutinas,
    listas: AlmacenListas,
    idiomas: AlmacenIdiomas,
    cuentas: AlmacenCuentas,
    conocimiento: AlmacenConocimiento,
    bienestar: AlmacenBienestar,
    pasosYSueno: PasosYSueno,
    bloqueo: Bloqueo,
    apariencia: Apariencia,
    control: ControlTemporizador,
    descanso: ControlDescanso,
    avisos: ControlAvisos,
    historial: AlmacenAvisos,
    ajustes: AjustesAvisos,
    inicio: AjustesInicio,
    copias: Copias,
    buscador: Buscador,
    destino: Destino?,
    alLlegar: () -> Unit,
) {
    var pestana by rememberSaveable { mutableStateOf(Pestana.MAS) }
    var modulo by rememberSaveable { mutableStateOf<Modulo?>(null) } // El que está abierto en Inicio.
    var actividadAbierta by rememberSaveable { mutableStateOf<Long?>(null) }
    var proyectoAbierto by rememberSaveable { mutableStateOf<Long?>(null) }
    var lugarBienestar by rememberSaveable { mutableStateOf<LugarBienestar?>(null) } // Null es cerrado.
    var semanaAbierta by rememberSaveable { mutableStateOf<LocalDate?>(null) } // El domingo en que empieza. Null es cerrado.
    var enAvisos by rememberSaveable { mutableStateOf(false) }
    var enCuentas by rememberSaveable { mutableStateOf(false) }
    var claseAbierta by rememberSaveable { mutableStateOf<Pair<Long, LocalDate>?>(null) }
    var enBusqueda by rememberSaveable { mutableStateOf(false) }
    var buscado by rememberSaveable { mutableStateOf("") }
    val llegada = LocalLlegada.current
    var seccionPedida by rememberSaveable { mutableStateOf<SeccionFinanzas?>(null) }
    fun abrirBienestar(lugar: LugarBienestar) {
        proyectoAbierto = null
        semanaAbierta = null
        lugarBienestar = lugar
        enAvisos = false
        pestana = Pestana.MAS
    }

    fun abrirModulo(cual: Modulo) {
        when {
            cual.pestana != null -> pestana = cual.pestana
            cual == Modulo.AHORRO || cual == Modulo.DEUDAS -> {
                seccionPedida = if (cual == Modulo.AHORRO) SeccionFinanzas.AHORRO else SeccionFinanzas.DEUDAS
                pestana = Pestana.FINANZAS
            }
            cual == Modulo.CUENTAS -> enCuentas = true
            cual == Modulo.BIENESTAR -> abrirBienestar(LugarBienestar())
            else -> {
                proyectoAbierto = null
                lugarBienestar = null
                semanaAbierta = LocalDate.now().inicioDeSemana().minusWeeks(1).takeIf { cual == Modulo.SEMANA }
                modulo = cual
                pestana = Pestana.MAS
            }
        }
    }

    /** Abre lo que se tocó en la búsqueda. Lo que no se abre desde aquí lo recibe su pantalla con [AlLlegar]. */
    fun abrirHallazgo(pedido: Pedido) {
        enBusqueda = false
        fun enBienestar(seccion: SeccionBienestar) = abrirBienestar(LugarBienestar(seccion, pedido.dia))
        when (pedido.tipo) {
            TipoHallazgo.MODULO -> abrirModulo(Modulo.entries[pedido.id.toInt()])
            TipoHallazgo.ACTIVIDAD -> {
                actividadAbierta = pedido.id
                pestana = Pestana.ACTIVIDADES
            }
            TipoHallazgo.PROYECTO -> {
                abrirModulo(Modulo.PROYECTOS)
                proyectoAbierto = pedido.id
            }
            TipoHallazgo.SUENO -> enBienestar(SeccionBienestar.SUENO)
            TipoHallazgo.COMIDA -> enBienestar(SeccionBienestar.COMIDAS)
            TipoHallazgo.ALIMENTO -> enBienestar(SeccionBienestar.ALIMENTOS)
            TipoHallazgo.FRECUENTE -> enBienestar(SeccionBienestar.FRECUENTES)
            TipoHallazgo.ANIMO -> enBienestar(SeccionBienestar.ANIMO)
            TipoHallazgo.MEDICION -> enBienestar(SeccionBienestar.MEDIDAS)
            TipoHallazgo.EVENTO -> abrirModulo(Modulo.CALENDARIO)
            TipoHallazgo.REGISTRO -> abrirModulo(Modulo.MI_DIA)
            TipoHallazgo.MOVIMIENTO, TipoHallazgo.PAGO_FIJO, TipoHallazgo.META, TipoHallazgo.DEUDA ->
                abrirModulo(Modulo.FINANZAS)
            TipoHallazgo.CUENTA -> abrirModulo(Modulo.CUENTAS)
            TipoHallazgo.RUTINA -> abrirModulo(Modulo.RUTINAS)
            TipoHallazgo.LISTA -> abrirModulo(Modulo.LISTAS)
            TipoHallazgo.NOTA -> abrirModulo(Modulo.CONOCIMIENTO)
            TipoHallazgo.MATERIA -> abrirModulo(Modulo.UNIVERSIDAD)
            TipoHallazgo.TARJETA, TipoHallazgo.TEMA -> abrirModulo(Modulo.IDIOMAS)
            TipoHallazgo.LOGRO -> abrirModulo(Modulo.LOGROS)
            TipoHallazgo.HABILIDAD, TipoHallazgo.ATRIBUTO, TipoHallazgo.PREMIO -> abrirModulo(Modulo.PERSONAJE)
            TipoHallazgo.EJERCICIO, TipoHallazgo.ENTRENAMIENTO -> abrirModulo(Modulo.ENTRENAMIENTOS)
            TipoHallazgo.MAZO, TipoHallazgo.FICHA -> abrirModulo(Modulo.ESTUDIO)
        }
        llegada.pedido = pedido.takeIf { it.tipo !in abiertosAqui }
    }

    // Al tocar una notificación o un widget se abre la pestaña de la que habla.
    LaunchedEffect(destino) {
        if (destino?.entrenamiento == true) {
            // El aviso del descanso lleva a anotar la siguiente serie.
            enAvisos = false
            enCuentas = false
            val enCurso = entrenamientos.entrenamientos().find { it.enCurso }
            if (enCurso == null) {
                enBusqueda = false
                abrirModulo(Modulo.ENTRENAMIENTOS)
            } else {
                abrirHallazgo(Pedido(TipoHallazgo.ENTRENAMIENTO, enCurso.id))
            }
            alLlegar()
        } else if (destino != null) {
            pestana = destino.pestana
            seccionPedida = destino.seccion
            // A Inicio solo se llega así desde el resumen semanal o un recordatorio de bienestar.
            if (destino.pestana == Pestana.MAS) {
                proyectoAbierto = null
                semanaAbierta = LocalDate.now().inicioDeSemana().minusWeeks(1).takeIf { destino.resumenSemanal }
                lugarBienestar = LugarBienestar().takeUnless { destino.resumenSemanal }
            }
            enAvisos = false
            enCuentas = destino.cuentas
            enBusqueda = false
            alLlegar()
        }
    }

    val estados = rememberSaveableStateHolder()
    val actividades = remember(almacen.version) { almacen.todas() }
    val hoy = fechaActual()
    val horario = remember(almacenHorario.version) { almacenHorario.horario() }
    val abrirClase = { id: Long, dia: LocalDate -> claseAbierta = id to dia }
    val susCuentas = recordarCuentas(cuentas, hoy)
    val susProyectos = remember(proyectos.version) { proyectos.proyectos().conTareas(proyectos.tareas()) }
    // También cambia con las actividades: de ellas salen las horas de cada entrenamiento.
    val susEjercicios = remember(entrenamientos.version) { entrenamientos.ejercicios() }
    val susEntrenamientos = remember(entrenamientos.version, almacen.version) { entrenamientos.entrenamientos() }
    val historialGym = remember(susEntrenamientos, susEjercicios) { HistorialGym(susEntrenamientos, susEjercicios) }
    val progreso = remember(almacen.version, logros.version, historialGym, hoy) {
        Progreso(
            actividades, almacen.registros(), logros.misiones(), logros.logros(), logros.avances(), hoy,
            historialGym.experiencia(),
        )
    }
    val aventura = remember(progreso, rpg.version) {
        Aventura(progreso, rpg.personaje(), rpg.habilidades(), rpg.atributos(), rpg.compras())
    }
    val activo = control.activo
    val enMarcha = actividades.find { it.id == control.actividadId }

    val mensajes = remember { SnackbarHostState() }
    val alcance = rememberCoroutineScope()
    val recursos = LocalResources.current
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // Celebra lo que se alcanza mientras la app está abierta, venga de la pantalla que venga.
    var vista by remember { mutableStateOf(aventura) }
    var ascensos by rememberSaveable { mutableStateOf(emptyList<Ascenso>()) }
    LaunchedEffect(aventura) {
        val antes = vista
        vista = aventura
        val (generales, novedades) = progreso.novedadesDesde(antes.progreso).partition { it is Novedad.SubioGeneral }
        val personaje = aventura.personaje
        // Los niveles del personaje y de sus habilidades se celebran en grande; lo demás, con un mensaje.
        val nuevos = generales.map {
            val nombre = personaje.nombre.ifEmpty { recursos.getString(R.string.aventurero) }
            Ascenso(personaje.avatar, nombre, progreso.general.numero)
        } + aventura.ascensosDesde(antes).map { estado ->
            val previo = antes.habilidades.first { it.habilidad.id == estado.habilidad.id }.rango
            Ascenso(
                icono = estado.habilidad.icono,
                nombre = estado.habilidad.nombre,
                nivel = estado.nivel.numero,
                color = estado.habilidad.color,
                rango = estado.rango?.takeIf { it != previo }?.nombre,
            )
        }
        if (nuevos.isNotEmpty()) ascensos = ascensos + nuevos
        if (novedades.isEmpty()) return@LaunchedEffect
        val nombres = actividades.associate { it.id to it.nombre }
        val texto = novedades.joinToString("\n") {
            when (it) {
                is Novedad.SubioActividad ->
                    recursos.getString(R.string.subio_actividad, nombres[it.actividadId], it.nivel)
                is Novedad.SubioGeneral -> "" // Va en la celebración.
                is Novedad.MisionCumplida -> recursos.getString(
                    R.string.aviso_mision, nombres[it.mision.actividadId], it.mision.recompensa,
                )
                is Novedad.LogroConseguido -> recursos.getString(R.string.aviso_logro, it.logro.nombre)
            }
        }
        alcance.launch {
            snapshotFlow { ascensos.isEmpty() }.first { it } // La celebración lo taparía.
            mensajes.showSnackbar(texto)
        }
    }
    // La actividad, y cómo empezarla, que espera a que se confirme el cierre de la que está en marcha.
    var enEspera by remember { mutableStateOf<Pair<Actividad, () -> Unit>?>(null) }

    fun pedirPermiso() {
        // Si ya se respondió, el sistema no vuelve a preguntar.
        if (ajustes.actuales.activas && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permiso.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun iniciar(actividad: Actividad, cuentaRegresiva: Boolean) {
        control.iniciar(actividad, cuentaRegresiva)
        if (cuentaRegresiva) pedirPermiso() // Solo la cuenta regresiva avisa.
    }

    fun confirmar(actividad: Actividad, empezar: () -> Unit) {
        if (control.activo == null) empezar() else enEspera = actividad to empezar
    }

    fun pedirInicio(actividad: Actividad, cuentaRegresiva: Boolean) =
        confirmar(actividad) { iniciar(actividad, cuentaRegresiva) }

    fun pedirEnfoque(actividad: Actividad, ritmo: Ritmo) = confirmar(actividad) {
        control.iniciarEnfoque(actividad, ritmo)
        pedirPermiso()
    }

    // En un celular nuevo falta el permiso, y las alarmas restauradas no sonarían.
    LaunchedEffect(Unit) {
        if (copias.recienRestaurada) {
            copias.olvidarRestauracion()
            pedirPermiso()
            alcance.launch { mensajes.showSnackbar(recursos.getString(R.string.copia_restaurada)) }
        }
    }

    val susRutinas = remember(rutinas.version) { rutinas.todas() }
    val insertarRutina = insertadorDeRutinas(rutinas, eventos, avisos, ::pedirPermiso, mensajes)

    fun terminar() {
        val sesion = control.finalizar() ?: return
        if (sesion.actualDurationSeconds == 0L) return
        val duracion = duracionCorta(sesion.actualDurationSeconds)
        val minimo = enMarcha?.reglaDe(sesion.dia)?.minimoSegundos ?: 0
        val texto = if (sesion.actualDurationSeconds < minimo) {
            recursos.getString(R.string.sesion_corta, duracion, duracionCorta(minimo.toLong()))
        } else {
            recursos.getString(R.string.sesion_guardada, duracion)
        }
        alcance.launch { mensajes.showSnackbar(texto) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(mensajes) },
        bottomBar = {
            Column {
                val enfoque = control.enfoque
                if (activo != null && enMarcha != null) {
                    BarraTemporizador(enMarcha, activo, control, alTerminar = ::terminar)
                } else if (enfoque != null && enMarcha != null) {
                    BarraDescanso(enMarcha, enfoque, control)
                }
                descanso.actual?.let { suyo ->
                    susEjercicios.find { it.id == suyo.ejercicioId }?.let {
                        BarraDescansoSeries(it.nombre, suyo, descanso)
                    }
                }
                NavigationBar {
                    Pestana.entries.forEach { opcion ->
                        NavigationBarItem(
                            selected = opcion == pestana && !enAvisos && !enCuentas && !enBusqueda,
                            onClick = {
                                pestana = opcion
                                enAvisos = false
                                enCuentas = false
                                enBusqueda = false
                            },
                            icon = { Icon(painterResource(opcion.icono), contentDescription = null) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = MaterialTheme.colorScheme.primary,
                            ),
                            // Con cinco pestañas, "Actividades" solo cabe en letra pequeña, que crece poco con la del celular.
                            label = {
                                Text(
                                    stringResource(opcion.nombre),
                                    maxLines = 1,
                                    softWrap = false,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = with(LocalDensity.current) { (11.dp * fontScale.coerceAtMost(1.1f)).toSp() },
                                )
                            },
                        )
                    }
                }
            }
        },
    ) { margenes ->
        Box(
            Modifier
                .padding(margenes)
                .consumeWindowInsets(margenes),
        ) {
            if (enAvisos) {
                PantallaAvisos(
                    eventos = eventos,
                    almacen = almacen,
                    actividades = actividades,
                    finanzas = finanzas,
                    avisos = avisos,
                    historial = historial,
                    ajustes = ajustes,
                    ocultarMontos = bloqueo.activo,
                    bienestar = bienestar,
                    cuentas = cuentas,
                    alAbrirRecordatorios = { abrirBienestar(LugarBienestar(SeccionBienestar.RECORDATORIOS)) },
                    pedirPermiso = ::pedirPermiso,
                    alCerrar = { enAvisos = false },
                )
                return@Box
            }
            // Encima de la pestaña: al cerrarlas se vuelve a donde se estaba.
            if (enCuentas) {
                PantallaCuentas(
                    almacen = cuentas,
                    eventos = eventos,
                    avisos = avisos,
                    anticipacionInicial = ajustes.actuales.anticipacion,
                    pedirPermiso = ::pedirPermiso,
                    alCerrar = { enCuentas = false },
                )
                return@Box
            }
            if (enBusqueda) {
                PantallaBusqueda(
                    buscador = buscador,
                    bloqueo = bloqueo,
                    hoy = hoy,
                    buscado = buscado,
                    alBuscar = { buscado = it },
                    alAbrir = ::abrirHallazgo,
                    alCerrar = { enBusqueda = false },
                )
                return@Box
            }
            val campana = @Composable { Campana(historial) { enAvisos = true } }
            // Las notas se abren encima de la pestaña, y al cerrarlas se vuelve a donde se estaba.
            val conNotas = @Composable { lugar: Long?, contenido: @Composable (AbrirNotas) -> Unit ->
                ConNotas(conocimiento, bloqueo, actividades, susProyectos.map { it.proyecto }, lugar, campana, estudio, contenido)
            }
            val ajustesBienestar = remember(bienestar.version) { bienestar.ajustes() }
            estados.SaveableStateProvider(pestana) {
                when (pestana) {
                    Pestana.CALENDARIO -> PantallaAgenda(
                        almacen = eventos,
                        avisos = avisos,
                        anticipacionInicial = ajustes.actuales.anticipacion,
                        pedirPermiso = ::pedirPermiso,
                        rutinas = susRutinas,
                        alInsertarRutina = insertarRutina,
                        horario = horario,
                        alAbrirClase = abrirClase,
                        campana = campana,
                        franja = { FranjaCuentas(susCuentas) { enCuentas = true } },
                    )
                    Pestana.MI_DIA -> PantallaDia(
                        eventos = eventos,
                        almacen = almacen,
                        registros = registros,
                        entregas = { susProyectos.entregas(it, hoy) },
                        actividades = actividades,
                        control = control,
                        avisos = avisos,
                        anticipacionInicial = ajustes.actuales.anticipacion,
                        pedirPermiso = ::pedirPermiso,
                        alIniciar = ::pedirInicio,
                        alAbrirActividad = {
                            actividadAbierta = it
                            pestana = Pestana.ACTIVIDADES
                        },
                        alAbrirProyecto = {
                            lugarBienestar = null
                            semanaAbierta = null
                            proyectoAbierto = it
                            pestana = Pestana.MAS
                        },
                        // Esta pestaña no pide la huella: con el bloqueo encendido, no enseña nada de salud.
                        bienestar = bienestar.takeIf { !bloqueo.activo && ajustesBienestar.enMiDia },
                        alAbrirBienestar = ::abrirBienestar,
                        horario = horario,
                        alAbrirClase = abrirClase,
                        campana = campana,
                    )
                    Pestana.ACTIVIDADES -> conNotas(actividadAbierta) { notas ->
                        PantallaActividades(
                            almacen = almacen,
                            avisos = avisos,
                            actividades = actividades,
                            niveles = progreso.niveles,
                            enMarcha = enMarcha?.id,
                            abierta = actividadAbierta,
                            alAbrir = { actividadAbierta = it },
                            ritmo = control.ritmo,
                            alIniciar = ::pedirInicio,
                            alEnfocar = ::pedirEnfoque,
                            alBorrar = control::borrarActividad,
                            pedirPermiso = ::pedirPermiso,
                            notas = {
                                SeccionNotas(conocimiento, bloqueo, Vinculo(TipoVinculo.ACTIVIDAD, it), notas)
                            },
                            campana = campana,
                        )
                    }
                    Pestana.FINANZAS -> Protegido(bloqueo, R.string.finanzas, campana) {
                        PantallaFinanzas(
                            almacen = finanzas,
                            avisos = avisos,
                            pedida = seccionPedida,
                            alLlegar = { seccionPedida = null },
                            pedirPermiso = ::pedirPermiso,
                            campana = campana,
                        )
                    }
                    // Llegar al bienestar o al resumen de la semana también quita la nota que estuviera abierta.
                    Pestana.MAS -> conNotas(
                        proyectoAbierto ?: lugarBienestar?.let { -1 } ?: semanaAbierta?.let { -2 },
                    ) { notas ->
                        val todas = recordarEstadisticas(eventos, almacen, registros, actividades)
                        val generales = remember(todas, bienestar.version, bloqueo.activo) {
                            val conSueno = ajustesBienestar.suenoEnEstadisticas && !bloqueo.activo
                            todas.mostrando(
                                suenos = if (conSueno) bienestar.suenos(LocalDate.ofEpochDay(0), hoy) else emptyList(),
                                ejercicio = ajustesBienestar.ejercicioEnEstadisticas,
                            )
                        }
                        val semanas = remember(
                            todas, almacen.version, logros.version, susProyectos, ajustesBienestar, historialGym,
                        ) {
                            ResumenesSemanales(
                                estadisticas = todas.mostrando(
                                    suenos = emptyList(), // Dormir no es algo logrado.
                                    ejercicio = ajustesBienestar.ejercicioEnEstadisticas,
                                ),
                                actividades = actividades,
                                registros = almacen.registros(),
                                misiones = logros.misiones(),
                                logros = logros.logros(),
                                avances = logros.avances(),
                                proyectos = susProyectos,
                                extras = historialGym.experiencia(),
                            )
                        }
                        val (elementos, deHoy) = recordarHoy(eventos, almacen, registros, actividades, control, horario)
                        // Las tarjetas salen de las notas, así que se protegen igual.
                        val pantallaEstudio = @Composable { materiaId: Long?, alCerrar: () -> Unit ->
                            BackHandler(onBack = alCerrar) // Para cuando está bloqueada.
                            Protegido(bloqueo, R.string.estudio, campana) {
                                PantallaEstudio(estudio, universidad, conocimiento, materiaId, hoy, notas.abrir, alCerrar)
                            }
                        }
                        PantallaInicio(
                            ajustes = inicio,
                            modulo = modulo,
                            alAbrirModulo = { modulo = it },
                            alBuscar = { enBusqueda = true },
                            alIrA = { pestana = it },
                            resumenCalendario = { ResumenCalendario(eventos, horario) },
                            resumenMiDia = { ResumenMiDia(elementos, deHoy, susProyectos.entregas(hoy, hoy), it) },
                            resumenActividades = { ResumenActividades(actividades, deHoy, enMarcha) },
                            resumenFinanzas = { ResumenFinanzas(finanzas, hoy) },
                            resumenAhorro = { ResumenAhorro(finanzas) },
                            resumenDeudas = { ResumenDeudas(finanzas, hoy) },
                            alAbrirFinanzas = {
                                seccionPedida = it
                                pestana = Pestana.FINANZAS
                            },
                            almacen = logros,
                            almacenProyectos = proyectos,
                            proyectos = susProyectos,
                            proyectoAbierto = proyectoAbierto,
                            alAbrirProyecto = { proyectoAbierto = it },
                            cuentas = susCuentas,
                            alAbrirCuentas = { enCuentas = true },
                            bloqueo = bloqueo,
                            apariencia = apariencia,
                            actividades = actividades,
                            aventura = aventura,
                            personaje = { alCerrar -> PantallaPersonaje(rpg, aventura, actividades, hoy, alCerrar) },
                            entrenamientos = { alCerrar ->
                                PantallaEntrenamientos(
                                    almacen = entrenamientos,
                                    entrenamientos = susEntrenamientos,
                                    ejercicios = susEjercicios,
                                    historial = historialGym,
                                    actividades = actividades,
                                    habilidades = aventura.habilidades.map { it.habilidad },
                                    descanso = descanso,
                                    pedirPermiso = ::pedirPermiso,
                                    alCerrar = alCerrar,
                                )
                            },
                            resumenEntrenamientos = { ResumenEntrenamientos(susEntrenamientos, hoy) },
                            estadisticas = generales,
                            hoy = hoy,
                            alAbrirActividad = {
                                actividadAbierta = it
                                pestana = Pestana.ACTIVIDADES
                            },
                            universidad = { alCerrar ->
                                PantallaUniversidad(
                                    almacen = universidad,
                                    horario = horario,
                                    almacenHorario = almacenHorario,
                                    alAbrirClase = abrirClase,
                                    avisos = avisos,
                                    hoy = hoy,
                                    pedirPermiso = ::pedirPermiso,
                                    alCerrar = alCerrar,
                                    resumenEstudio = { ResumenEstudio(estudio, universidad, hoy, it) },
                                    estudio = { materiaId, alVolver -> pantallaEstudio(materiaId, alVolver) },
                                )
                            },
                            estudio = { alCerrar -> pantallaEstudio(null, alCerrar) },
                            resumenEstudio = { ResumenEstudio(estudio, universidad, hoy) },
                            resumenUniversidad = { ResumenUniversidad(universidad, horario, hoy) },
                            rutinas = { alCerrar ->
                                PantallaRutinas(
                                    almacen = rutinas,
                                    rutinas = susRutinas,
                                    eventos = eventos,
                                    hoy = hoy,
                                    anticipacionInicial = ajustes.actuales.anticipacion,
                                    alInsertar = insertarRutina,
                                    alCerrar = alCerrar,
                                )
                            },
                            resumenRutinas = { ResumenRutinas(susRutinas) },
                            listas = { alCerrar -> PantallaListas(listas, alCerrar) },
                            resumenListas = { ResumenListas(listas) },
                            idiomas = { alCerrar -> PantallaIdiomas(idiomas, alCerrar) },
                            resumenIdiomas = { ResumenIdiomas(idiomas) },
                            conocimiento = { alCerrar ->
                                PantallaConocimiento(conocimiento, bloqueo, notas, campana, alCerrar)
                            },
                            resumenConocimiento = { ResumenConocimiento(conocimiento) },
                            bienestarAbierto = lugarBienestar != null,
                            alAbrirBienestar = { lugarBienestar = if (it) LugarBienestar() else null },
                            bienestar = { alCerrar ->
                                BackHandler(onBack = alCerrar) // Para cuando está bloqueado.
                                Protegido(bloqueo, R.string.bienestar, campana) {
                                    PantallaBienestar(
                                        almacen = bienestar,
                                        automaticos = pasosYSueno,
                                        bloqueo = bloqueo,
                                        avisos = avisos,
                                        estadisticas = todas,
                                        lugar = lugarBienestar ?: LugarBienestar(),
                                        alIr = { lugarBienestar = it },
                                        pedirPermiso = ::pedirPermiso,
                                        alAbrirActividad = {
                                            actividadAbierta = it
                                            pestana = Pestana.ACTIVIDADES
                                        },
                                        alCerrar = alCerrar,
                                    )
                                }
                            },
                            resumenBienestar = { ResumenBienestar(bienestar, bloqueo, hoy) },
                            semanaAbierta = semanaAbierta != null,
                            alAbrirSemana = { abrir ->
                                semanaAbierta = semanas.semanaInicial.takeIf { abrir }
                                if (abrir && ajustes.actuales.semanal.activa) pedirPermiso()
                            },
                            semana = { alCerrar ->
                                PantallaSemana(
                                    semanas = semanas,
                                    domingo = semanaAbierta ?: semanas.semanaInicial,
                                    estadisticas = todas,
                                    finanzas = finanzas,
                                    bienestar = bienestar,
                                    bloqueo = bloqueo,
                                    aviso = ajustes.actuales,
                                    alMover = { semanaAbierta = it },
                                    alCerrar = alCerrar,
                                )
                            },
                            resumenSemana = { ResumenSemana(semanas) },
                            copia = { alCerrar ->
                                BackHandler(onBack = alCerrar) // Para cuando está bloqueada.
                                Protegido(bloqueo, R.string.copia, campana) { PantallaCopia(copias, bloqueo, alCerrar) }
                            },
                            resumenCopia = { Nota(textoUltimaCopia(copias)) },
                            notasDeProyecto = {
                                SeccionNotas(conocimiento, bloqueo, Vinculo(TipoVinculo.PROYECTO, it), notas)
                            },
                            campana = campana,
                        )
                    }
                }
            }
        }
    }

    claseAbierta?.let { (id, dia) -> horario.en(id, dia) }?.let { clase ->
        DialogoClase(
            clase = clase,
            asistencia = remember(horario, clase.materia) { horario.asistencia(clase.materia) },
            hoy = hoy,
            alMarcar = { almacenHorario.marcar(clase.clase, clase.fecha, it) },
            alAbrirMateria = {
                claseAbierta = null
                abrirHallazgo(Pedido(TipoHallazgo.MATERIA, clase.materia.id))
            },
            alCerrar = { claseAbierta = null },
        )
    }

    if (ascensos.isNotEmpty()) {
        Celebracion(ascensos, aventura.personaje.sonido) { ascensos = emptyList() }
    }

    enEspera?.let { (siguiente, empezar) ->
        AlertDialog(
            onDismissRequest = { enEspera = null },
            title = { Text(stringResource(R.string.otra_en_marcha, enMarcha?.nombre.orEmpty())) },
            text = { Text(stringResource(R.string.otra_en_marcha_texto, siguiente.nombre)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        empezar()
                        enEspera = null
                    },
                ) { Text(stringResource(R.string.guardar_y_empezar)) }
            },
            dismissButton = {
                TextButton(onClick = { enEspera = null }) { Text(stringResource(R.string.cancelar)) }
            },
        )
    }
}
