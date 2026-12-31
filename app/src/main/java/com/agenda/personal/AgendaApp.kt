package com.agenda.personal

import android.app.Application
import com.agenda.personal.datos.Adjuntos
import com.agenda.personal.datos.AjustesAvisos
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenAvisos
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.AlmacenEnfoque
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.AlmacenLogros
import com.agenda.personal.datos.AlmacenProyectos
import com.agenda.personal.datos.AlmacenRegistros
import com.agenda.personal.datos.AlmacenUniversidad
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Bloqueo

/** Lo que comparten las pantallas y las alarmas mientras el proceso vive. */
class AgendaApp : Application() {
    private val base by lazy { BaseDatos(this) }
    val eventos by lazy { AlmacenEventos(base) }
    val actividades by lazy { AlmacenActividades(base) }
    val registros by lazy { AlmacenRegistros(base) }
    val finanzas by lazy { AlmacenFinanzas(base, getSharedPreferences("finanzas", MODE_PRIVATE)) }
    val logros by lazy { AlmacenLogros(base) }
    val proyectos by lazy { AlmacenProyectos(base) }
    val universidad by lazy { AlmacenUniversidad(base, eventos) }
    val conocimiento by lazy { AlmacenConocimiento(base, Adjuntos(this)) }
    val bloqueo by lazy { Bloqueo(this) }
    val historial by lazy { AlmacenAvisos(base) }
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
        )
    }
    val widgets by lazy { Widgets(this) }
}
