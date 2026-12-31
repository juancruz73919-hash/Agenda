package com.agenda.personal

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.agenda.personal.datos.TimerSession
import java.time.Instant

private const val CANAL = "temporizador"

/** Avisa con una alarma del sistema, que despierta la app aunque esté cerrada, y una notificación. */
class AvisoTemporizador(private val contexto: Context) : AvisoFinal {
    private val alarmas = contexto.getSystemService(AlarmManager::class.java)
    private val notificaciones = contexto.getSystemService(NotificationManager::class.java)

    private val alSonar = PendingIntent.getBroadcast(
        contexto,
        0,
        Intent(contexto, ReceptorTemporizador::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    override fun programar(cuando: Instant) {
        val exacta = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmas.canScheduleExactAlarms()
        if (exacta) {
            alarmas.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando.toEpochMilli(), alSonar)
        } else {
            alarmas.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando.toEpochMilli(), alSonar)
        }
    }

    override fun cancelar() = alarmas.cancel(alSonar)

    override fun mostrar(actividad: String, sesion: TimerSession) {
        notificaciones.createNotificationChannel(
            NotificationChannel(
                CANAL,
                contexto.getString(R.string.canal_temporizador),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { enableVibration(true) },
        )
        val abrir = PendingIntent.getActivity(
            contexto,
            0,
            Intent(contexto, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val duracion = duracionCorta(sesion.actualDurationSeconds)
        // Sin permiso de notificaciones el sistema la descarta; la sesión ya está guardada.
        notificaciones.notify(
            1,
            Notification.Builder(contexto, CANAL)
                .setSmallIcon(R.drawable.ic_temporizador)
                .setContentTitle(contexto.getString(R.string.aviso_titulo, actividad))
                .setContentText(contexto.getString(R.string.sesion_guardada, duracion))
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .build(),
        )
    }
}

/** Despierta al sonar la alarma y al reiniciar el celular, que borra las alarmas programadas. */
class ReceptorTemporizador : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        (contexto.applicationContext as AgendaApp).temporizador.recuperar()
    }
}
