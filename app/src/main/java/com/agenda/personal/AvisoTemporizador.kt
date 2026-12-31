package com.agenda.personal

import android.app.AlarmManager
import android.app.Notification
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

private const val ACCION_EMPEZAR = "com.agenda.personal.EMPEZAR_BLOQUE"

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

    override fun programar(cuando: Instant, enfoque: Boolean) =
        if (enfoque) alarmas.programarReloj(cuando, alSonar, abrir) else alarmas.programarExacta(cuando, alSonar)

    /** Lo que se abre al tocar la próxima alarma en la pantalla de bloqueo. */
    private val abrir = PendingIntent.getActivity(
        contexto,
        TipoAviso.TEMPORIZADOR.ordinal,
        Intent(contexto, MainActivity::class.java)
            .putExtra(EXTRA_TIPO, TipoAviso.TEMPORIZADOR.name)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    override fun cancelar() = alarmas.cancel(alSonar)

    override fun mostrar(actividad: String, sesion: TimerSession) = avisar(
        sesion.actividadId,
        sesion.endTime,
        contexto.getString(R.string.aviso_titulo, actividad),
        contexto.getString(R.string.sesion_guardada, duracionCorta(sesion.actualDurationSeconds)),
    )

    override fun empezoDescanso(actividad: String, enfoque: Enfoque, sesion: TimerSession) = avisar(
        sesion.actividadId,
        sesion.endTime,
        contexto.getString(R.string.descansa, enfoque.minutosDescanso),
        contexto.getString(
            R.string.bloque_guardado,
            actividad,
            enfoque.posicion,
            enfoque.ritmo.bloques,
            duracionCorta(sesion.actualDurationSeconds),
        ),
    )

    override fun terminoDescanso(actividad: String, enfoque: Enfoque) = avisar(
        enfoque.actividadId,
        enfoque.termina!!,
        contexto.getString(R.string.descanso_terminado),
        contexto.getString(
            R.string.sigue_bloque_de,
            actividad,
            enfoque.siguienteBloque().posicion,
            enfoque.ritmo.bloques,
        ),
        accion = empezarBloque,
    )

    override fun quitar(actividadId: Long) = notificador.quitar(TipoAviso.TEMPORIZADOR, actividadId)

    private val empezarBloque: Notification.Action by lazy {
        val alTocar = PendingIntent.getBroadcast(
            contexto,
            0,
            Intent(contexto, ReceptorTemporizador::class.java).setAction(ACCION_EMPEZAR),
            PendingIntent.FLAG_IMMUTABLE,
        )
        Notification.Action.Builder(null, contexto.getString(R.string.empezar_bloque), alTocar).build()
    }

    /** Lo que pasó ya está guardado: con las notificaciones apagadas no hace falta nada más. */
    private fun avisar(
        actividadId: Long,
        cuando: Instant,
        titulo: String,
        texto: String,
        accion: Notification.Action? = null,
    ) {
        if (!ajustes.actuales.activas) return
        val momento = LocalDateTime.ofInstant(cuando, ZoneId.systemDefault())
        val aviso = Aviso(TipoAviso.TEMPORIZADOR, actividadId, momento, titulo, texto)
        if (historial.agregar(aviso)) notificador.mostrar(aviso, accion)
    }
}

/**
 * Despierta al sonar la alarma y al reiniciar el celular, que borra las alarmas programadas. También
 * atiende el botón "Empezar" de la notificación.
 */
class ReceptorTemporizador : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val temporizador = (contexto.applicationContext as AgendaApp).temporizador
        if (intent.action == ACCION_EMPEZAR) temporizador.empezarBloque() else temporizador.recuperar()
    }
}
