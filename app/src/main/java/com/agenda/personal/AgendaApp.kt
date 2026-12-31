package com.agenda.personal

import android.app.Application
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.BaseDatos

/** Lo que comparten la pantalla y la alarma del temporizador mientras el proceso vive. */
class AgendaApp : Application() {
    private val base by lazy { BaseDatos(this) }
    val eventos by lazy { AlmacenEventos(base) }
    val actividades by lazy { AlmacenActividades(base) }
    val temporizador by lazy { ControlTemporizador(actividades, AvisoTemporizador(this)) }
}
