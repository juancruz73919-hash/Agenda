package com.agenda.personal

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.agenda.personal.datos.Aviso
import com.agenda.personal.datos.TipoAviso
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** En el intent que abre la app desde una notificación: el nombre de su [TipoAviso]. */
const val EXTRA_TIPO = "tipo"

private const val ACCION_HECHA = "com.agenda.personal.HECHA"
private const val EXTRA_ACTIVIDAD = "actividad"
private const val EXTRA_DIA = "dia"

/** Muestra las notificaciones de la app y despierta la app para el próximo aviso. */
class Notificador(private val contexto: Context) : SistemaAvisos {
    private val alarmas = contexto.getSystemService(AlarmManager::class.java)
    private val notificaciones = contexto.getSystemService(NotificationManager::class.java)

    private val alSonar = PendingIntent.getBroadcast(
        contexto,
        0,
        Intent(contexto, ReceptorAvisos::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    override fun programar(cuando: Instant) = alarmas.programarExacta(cuando, alSonar)

    override fun cancelar() = alarmas.cancel(alSonar)

    override fun mostrar(aviso: Aviso) =
        mostrar(aviso, if (aviso.tipo == TipoAviso.ACTIVIDAD) marcarHecha(aviso) else null)

    /** Lo que se abre al tocar un aviso de ese [tipo]. */
    fun abrir(tipo: TipoAviso): PendingIntent = PendingIntent.getActivity(
        contexto,
        tipo.ordinal,
        Intent(contexto, MainActivity::class.java)
            .putExtra(EXTRA_TIPO, tipo.name)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Muestra el [aviso] con el botón de su [accion], si tiene. Con [seQuita], desaparece solo después de ese rato. */
    fun mostrar(aviso: Aviso, accion: Notification.Action?, seQuita: Duration? = null) {
        // Un canal por tipo: cada uno se puede silenciar o cambiar de sonido en los ajustes de Android.
        val canal = aviso.tipo.name.lowercase()
        notificaciones.createNotificationChannel(
            NotificationChannel(
                canal,
                contexto.getString(aviso.tipo.canal()),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { enableVibration(true) },
        )
        val notificacion = Notification.Builder(contexto, canal)
            .setSmallIcon(aviso.tipo.icono())
            .setContentTitle(aviso.titulo)
            .setContentText(aviso.texto)
            .setStyle(Notification.BigTextStyle().bigText(aviso.texto))
            .setCategory(
                if (aviso.tipo == TipoAviso.TEMPORIZADOR || aviso.tipo == TipoAviso.DESCANSO) Notification.CATEGORY_ALARM
                else Notification.CATEGORY_REMINDER,
            )
            .setContentIntent(abrir(aviso.tipo))
            .setAutoCancel(true)
        if (accion != null) notificacion.addAction(accion)
        if (seQuita != null) notificacion.setTimeoutAfter(seQuita.toMillis())
        // La etiqueta es el origen: el aviso de hoy reemplaza al de ayer de la misma actividad.
        // Sin permiso de notificaciones el sistema la descarta, pero queda en el historial.
        notificaciones.notify(etiqueta(aviso.tipo, aviso.origen), ID, notificacion.build())
    }

    fun quitar(tipo: TipoAviso, origen: Long) = notificaciones.cancel(etiqueta(tipo, origen), ID)

    private fun marcarHecha(aviso: Aviso): Notification.Action {
        val intent = Intent(contexto, ReceptorAvisos::class.java)
            .setAction(ACCION_HECHA)
            // Los extras no distinguen un PendingIntent de otro; los datos sí.
            .setData(Uri.parse("agenda:${aviso.origen}/${aviso.momento.toLocalDate()}"))
            .putExtra(EXTRA_ACTIVIDAD, aviso.origen)
            .putExtra(EXTRA_DIA, aviso.momento.toLocalDate().toEpochDay())
        val alTocar = PendingIntent.getBroadcast(contexto, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(null, contexto.getString(R.string.ya_la_hice), alTocar).build()
    }

    private companion object {
        const val ID = 1
        fun etiqueta(tipo: TipoAviso, origen: Long) = "$tipo-$origen"
    }
}

/** Despierta a la hora exacta si el sistema lo permite, aunque el celular esté en reposo. */
fun AlarmManager.programarExacta(cuando: Instant, alSonar: PendingIntent) {
    if (permiteExactas()) {
        setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando.toEpochMilli(), alSonar)
    } else {
        setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando.toEpochMilli(), alSonar)
    }
}

/**
 * Como la del reloj despertador. En reposo, Android puede retrasar las demás a una cada nueve minutos
 * por app, y un descanso dura menos. A cambio, muestra el icono de alarma en la barra de estado y
 * [alTocarla] abre la app desde ahí.
 */
fun AlarmManager.programarReloj(cuando: Instant, alSonar: PendingIntent, alTocarla: PendingIntent) {
    if (permiteExactas()) {
        setAlarmClock(AlarmManager.AlarmClockInfo(cuando.toEpochMilli(), alTocarla), alSonar)
    } else {
        programarExacta(cuando, alSonar)
    }
}

/** Para lo que solo importa si alguien mira la pantalla: con el celular en reposo, espera a que despierte. */
fun AlarmManager.programarSinDespertar(cuando: Instant, alSonar: PendingIntent) {
    if (permiteExactas()) {
        setExact(AlarmManager.RTC, cuando.toEpochMilli(), alSonar)
    } else {
        set(AlarmManager.RTC, cuando.toEpochMilli(), alSonar)
    }
}

private fun AlarmManager.permiteExactas() =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S || canScheduleExactAlarms()

/**
 * Despierta con la alarma del próximo aviso y cuando el sistema la borra o la deja mal puesta: al
 * reiniciar, actualizar la app o cambiar la hora o la zona. También atiende "Ya la hice".
 */
class ReceptorAvisos : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val app = contexto.applicationContext as AgendaApp
        if (intent.action == ACCION_HECHA) {
            val actividad = intent.getLongExtra(EXTRA_ACTIVIDAD, 0)
            app.avisos.marcarHecha(actividad, LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_DIA, 0)))
            app.notificador.quitar(TipoAviso.ACTIVIDAD, actividad)
        } else {
            app.avisos.revisar()
        }
        app.widgets.actualizar()
    }
}

fun TipoAviso.icono(): Int = when (this) {
    TipoAviso.EVENTO -> R.drawable.ic_calendario
    TipoAviso.ACTIVIDAD, TipoAviso.PENDIENTES -> R.drawable.ic_actividades
    TipoAviso.TEMPORIZADOR -> R.drawable.ic_temporizador
    TipoAviso.PAGO, TipoAviso.DEUDA -> R.drawable.ic_finanzas
    TipoAviso.BIENESTAR -> R.drawable.ic_bienestar
    TipoAviso.CUENTA -> R.drawable.ic_cuenta
    TipoAviso.SEMANA -> R.drawable.ic_semana
    TipoAviso.DESCANSO -> R.drawable.ic_entrenamiento
}

private fun TipoAviso.canal(): Int = when (this) {
    TipoAviso.EVENTO -> R.string.canal_eventos
    TipoAviso.ACTIVIDAD -> R.string.canal_actividades
    TipoAviso.PENDIENTES -> R.string.canal_pendientes
    TipoAviso.TEMPORIZADOR -> R.string.canal_temporizador
    TipoAviso.PAGO -> R.string.canal_pagos
    TipoAviso.DEUDA -> R.string.canal_deudas
    TipoAviso.BIENESTAR -> R.string.canal_bienestar
    TipoAviso.CUENTA -> R.string.canal_cuentas
    TipoAviso.SEMANA -> R.string.resumen_semanal
    TipoAviso.DESCANSO -> R.string.canal_descanso
}
