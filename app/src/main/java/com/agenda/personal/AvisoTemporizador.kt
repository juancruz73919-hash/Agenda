package com.agenda.personal

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.agenda.personal.datos.AjustesAvisos
import com.agenda.personal.datos.AlmacenAvisos
import com.agenda.personal.datos.Aviso
import com.agenda.personal.datos.TimerSession
import com.agenda.personal.datos.TipoAviso
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Avisa con una alarma del sistema, que despierta la app aunque esté cerrada, y una notificación.
 * Su alarma es aparte de la de [ControlAvisos] porque cuenta tiempo real, no una hora del día.
 */
class AvisoTemporizador(
    private val contexto: Context,
    private val historial: AlmacenAvisos,
    private val ajustes: AjustesAvisos,
    private val notificador: Notificador,
) : AvisoFinal {
    private val alarmas = contexto.getSystemService(AlarmManager::class.java)

    private val alSonar = PendingIntent.getBroadcast(
        contexto,
        0,
        Intent(contexto, ReceptorTemporizador::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    override fun programar(cuando: Instant) = alarmas.programarExacta(cuando, alSonar)

    override fun cancelar() = alarmas.cancel(alSonar)

    override fun mostrar(actividad: String, sesion: TimerSession) {
        if (!ajustes.actuales.activas) return // La sesión ya está guardada.
        val aviso = Aviso(
            tipo = TipoAviso.TEMPORIZADOR,
            origen = sesion.actividadId,
            momento = LocalDateTime.ofInstant(sesion.endTime, ZoneId.systemDefault()),
            titulo = contexto.getString(R.string.aviso_titulo, actividad),
            texto = contexto.getString(R.string.sesion_guardada, duracionCorta(sesion.actualDurationSeconds)),
        )
        if (historial.agregar(aviso)) notificador.mostrar(aviso)
    }
}

/** Despierta al sonar la alarma y al reiniciar el celular, que borra las alarmas programadas. */
class ReceptorTemporizador : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        (contexto.applicationContext as AgendaApp).temporizador.recuperar()
    }
}
