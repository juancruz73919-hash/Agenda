package com.agenda.personal

import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import com.agenda.personal.datos.Adjuntos
import com.agenda.personal.datos.AjustesAvisos
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenAvisos
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.AlmacenCuentas
import com.agenda.personal.datos.AlmacenDescanso
import com.agenda.personal.datos.AlmacenEnfoque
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
import com.agenda.personal.datos.BaseBienestar
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.datos.CategoriaTiempo
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.MainScope

/** Lo que comparten las pantallas y las alarmas mientras el proceso vive. */
class AgendaApp : Application() {
    private val base by lazy { BaseDatos(this) }
    private val baseBienestar by lazy { BaseBienestar(this) }
    val copias by lazy { Copias(this, { base }, { baseBienestar }, ::reiniciar) }
    val eventos by lazy { AlmacenEventos(base) }
    val actividades by lazy { AlmacenActividades(base) }
    val registros by lazy { AlmacenRegistros(base) }
    val finanzas by lazy { AlmacenFinanzas(base, getSharedPreferences("finanzas", MODE_PRIVATE)) }
    val logros by lazy { AlmacenLogros(base) }
    val entrenamientos by lazy { AlmacenEntrenamientos(base, actividades) }
    val rpg by lazy { AlmacenRpg(base) }
    val proyectos by lazy { AlmacenProyectos(base) }
    val universidad by lazy { AlmacenUniversidad(base, eventos) }
    val horario by lazy { AlmacenHorario(base, universidad) }
    val estudio by lazy { AlmacenEstudio(base) }
    val rutinas by lazy { AlmacenRutinas(base, eventos) }
    val idiomas by lazy { AlmacenIdiomas(base) }
    val listas by lazy { AlmacenListas(base) }
    val cuentas by lazy { AlmacenCuentas(base, eventos) }
    val conocimiento by lazy { AlmacenConocimiento(base, Adjuntos(this)) }
    val bienestar by lazy { AlmacenBienestar(baseBienestar, Adjuntos(this, "comidas")) }
    /** Se puede cambiar en las pruebas, que no tienen ni sensor ni Health Connect. */
    lateinit var pasosYSueno: PasosYSueno
    val buscador by lazy {
        Buscador(
            recursos = resources,
            eventos = eventos,
            registros = registros,
            actividades = actividades,
            finanzas = finanzas,
            cuentas = cuentas,
            proyectos = proyectos,
            rutinas = rutinas,
            listas = listas,
            conocimiento = conocimiento,
            bienestar = bienestar,
            universidad = universidad,
            horario = horario,
            idiomas = idiomas,
            logros = logros,
            rpg = rpg,
            entrenamientos = entrenamientos,
            estudio = estudio,
        )
    }
    val bloqueo by lazy { Bloqueo(this) }
    val apariencia by lazy { Apariencia(this) }
    val historial by lazy { AlmacenAvisos(base) }
    val ajustesInicio by lazy { AjustesInicio(this) }
    val ajustesAvisos by lazy { AjustesAvisos(this) }
    val notificador by lazy { Notificador(this) }
    val temporizador by lazy {
        ControlTemporizador(
            almacen = actividades,
            enfoques = AlmacenEnfoque(this),
            aviso = AvisoTemporizador(this, historial, ajustesAvisos, notificador),
            alCambiar = { widgets.actualizar() },
        )
    }
    val descanso by lazy {
        ControlDescanso(
            almacen = AlmacenDescanso(this),
            aviso = AvisoDescansoAndroid(this, ajustesAvisos, notificador),
            nombreDe = { id -> entrenamientos.ejercicios().find { it.id == id }?.nombre },
        )
    }
    val avisos by lazy {
        ControlAvisos(
            eventos = eventos,
            actividades = actividades,
            finanzas = finanzas,
            historial = historial,
            ajustes = ajustesAvisos,
            sistema = notificador,
            recursos = resources,
            enMarcha = { temporizador.actividadId },
            ocultarMontos = { bloqueo.activo },
            bienestar = RecordatoriosBienestar(bienestar, ::hizoEjercicio),
            cuentas = cuentas,
            resumenSemanal = ::resumenSemanal,
        )
    }
    val widgets by lazy { Widgets(this) }

    override fun onCreate() {
        super.onCreate()
        copias.aplicarPendiente()
        // Antes de que algo abra las bases: al abrirlas pasan a la versión nueva.
        copias.guardarSiSeActualizo()
        if (copias.recienRestaurada) {
            // Las que quedaron en la barra hablan de los datos de antes.
            getSystemService(NotificationManager::class.java).cancelAll()
            widgets.actualizar()
        }
        pasosYSueno = PasosYSueno(bienestar, ContadorDelCelular(this), HealthConnect(this), MainScope()) {
            TareaPasos.programar(this, it)
        }
    }

    /** Vuelve a abrir la app en un proceso nuevo, que no recuerda nada de los datos anteriores. */
    private fun reiniciar() {
        startActivity(Intent.makeRestartActivityTask(ComponentName(this, MainActivity::class.java)))
        Runtime.getRuntime().exit(0)
    }

    private fun resumenSemanal(domingo: LocalDate): ResumenSemanal {
        val ahora = LocalDateTime.now()
        val hoy = ahora.toLocalDate()
        val inicio = LocalDate.ofEpochDay(0)
        val todas = actividades.todas()
        val deActividades = actividades.registros()
        return ResumenesSemanales(
            estadisticas = estadisticasDe(
                eventos.entre(inicio, hoy), todas, deActividades, registros.entre(inicio, hoy), ahora,
            ).mostrando(suenos = emptyList(), ejercicio = bienestar.ajustes().ejercicioEnEstadisticas),
            actividades = todas,
            registros = deActividades,
            misiones = logros.misiones(),
            logros = logros.logros(),
            avances = logros.avances(),
            proyectos = proyectos.proyectos().conTareas(proyectos.tareas()),
            extras = HistorialGym(entrenamientos.entrenamientos(), entrenamientos.ejercicios()).experiencia(),
        ).de(domingo)
    }

    /** También si lo está haciendo ahora. */
    private fun hizoEjercicio(dia: LocalDate): Boolean {
        val todas = actividades.todas()
        val enMarcha = todas.find { it.id == temporizador.actividadId }
        return enMarcha?.categoria == CategoriaTiempo.EJERCICIO || Jornadas(
            eventos = eventos.entre(dia, dia),
            actividades = todas,
            registrosDeActividades = actividades.registros(),
            registros = registros.entre(dia, dia),
            enMarcha = null,
            ahora = dia.atTime(23, 59),
        ).elementos(dia).deEjercicio().isNotEmpty()
    }
}
