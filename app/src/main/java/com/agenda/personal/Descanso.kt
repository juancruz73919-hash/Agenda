package com.agenda.personal

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.agenda.personal.datos.AjustesAvisos
import com.agenda.personal.datos.AlmacenDescanso
import com.agenda.personal.datos.Aviso
import com.agenda.personal.datos.TipoAviso
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Lo que se puede elegir de descanso, en segundos. */
val SEGUNDOS_DESCANSO = 15..600 step 15

/** Lo que alarga un descanso cada toque. */
val MAS_DESCANSO: Duration = Duration.ofSeconds(15)

/** Después de este rato terminado, el descanso se cierra solo y su aviso se quita. */
val DESCANSO_OLVIDADO: Duration = Duration.ofMinutes(10)

/** El descanso después de una serie. [avisado] dice que ya terminó y se avisó. */
data class Descanso(
    val entrenamientoId: Long,
    val ejercicioId: Long,
    val desde: Instant,
    val total: Duration,
    val avisado: Boolean = false,
) {
    val termina: Instant get() = desde + total

    /** Nunca más que el total, aunque la hora del celular se atrase. */
    fun restante(ahora: Instant): Duration = Duration.between(ahora, termina).coerceIn(Duration.ZERO, total)
}

/** El aviso del final, que debe sonar aunque la app esté cerrada. */
interface AvisoDescanso {
    fun programar(cuando: Instant)
    fun cancelar()
    fun mostrar(ejercicio: String, descanso: Descanso)
    fun quitar()
}

/** El único que cambia el descanso entre series. Se usa siempre desde el hilo principal. */
class ControlDescanso(
    private val almacen: AlmacenDescanso,
    private val aviso: AvisoDescanso,
    private val nombreDe: (ejercicioId: Long) -> String?,
    private val reloj: () -> Instant = Instant::now,
) {
    /** El que corre o acaba de terminar, o null. Las pantallas lo observan. */
    var actual: Descanso? by mutableStateOf(almacen.abierto())
        private set

    /** Sube al cambiar lo que dura o si empieza solo, para que las pantallas vuelvan a leer. */
    private var version by mutableIntStateOf(0)

    val automatico: Boolean get() = version.let { almacen.automatico }

    fun segundos(ejercicioId: Long): Int = version.let { almacen.segundos(ejercicioId) }

    fun ahora(): Instant = reloj().truncatedTo(ChronoUnit.MILLIS)

    /** Guarda lo que dura en el ejercicio, o en todos, y si empieza solo. No cambia el que ya corre. */
    fun configurar(ejercicioId: Long, segundos: Int, paraTodos: Boolean, automatico: Boolean) {
        if (paraTodos) almacen.guardarParaTodos(segundos) else almacen.guardarSegundos(ejercicioId, segundos)
        almacen.automatico = automatico
        version++
    }

    /** Empieza de nuevo, también si había otro corriendo. */
    fun empezar(entrenamientoId: Long, ejercicioId: Long) {
        aviso.quitar()
        val total = Duration.ofSeconds(segundos(ejercicioId).toLong())
        cambiar(Descanso(entrenamientoId, ejercicioId, ahora(), total))
    }

    fun alargar() {
        recuperar() // Si ya terminó, no queda nada que alargar.
        actual?.takeIf { !it.avisado }?.let { cambiar(it.copy(total = it.total + MAS_DESCANSO)) }
    }

    /** Lo salta si corre, o quita el que ya terminó. */
    fun cerrar() {
        if (actual == null) return
        aviso.cancelar()
        aviso.quitar()
        guardar(null)
    }

    /** El entrenamiento terminó o se borró: su descanso ya no importa. */
    fun cerrarDe(entrenamientoId: Long) {
        if (actual?.entrenamientoId == entrenamientoId) cerrar()
    }

    fun borrarEjercicio(ejercicioId: Long) {
        if (actual?.ejercicioId == ejercicioId) cerrar()
        almacen.olvidar(ejercicioId)
        version++
    }

    /** Lo pone al día al sonar la alarma, al abrir la app o cuando la pantalla llega a cero. */
    fun recuperar() {
        val descanso = actual ?: return
        val ahora = ahora()
        val nombre = nombreDe(descanso.ejercicioId)
        when {
            nombre == null || ahora >= descanso.termina + DESCANSO_OLVIDADO -> cerrar()
            descanso.avisado -> Unit
            ahora < descanso.termina -> aviso.programar(descanso.termina)
            else -> {
                aviso.cancelar() // Si la pantalla llegó antes que la alarma.
                guardar(descanso.copy(avisado = true))
                aviso.mostrar(nombre, descanso)
            }
        }
    }

    private fun cambiar(nuevo: Descanso) {
        guardar(nuevo)
        aviso.programar(nuevo.termina)
    }

    private fun guardar(nuevo: Descanso?) {
        almacen.guardar(nuevo)
        actual = nuevo
    }
}

/**
 * Avisa con una alarma del tipo despertador, como el modo enfoque: las demás se pueden retrasar más de lo
 * que dura un descanso. No pasa por el historial de notificaciones, que se llenaría en un entrenamiento.
 */
class AvisoDescansoAndroid(
    private val contexto: Context,
    private val ajustes: AjustesAvisos,
    private val notificador: Notificador,
) : AvisoDescanso {
    private val alarmas = contexto.getSystemService(AlarmManager::class.java)

    private val alSonar = PendingIntent.getBroadcast(
        contexto,
        0,
        Intent(contexto, ReceptorDescanso::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    override fun programar(cuando: Instant) =
        alarmas.programarReloj(cuando, alSonar, notificador.abrir(TipoAviso.DESCANSO))

    override fun cancelar() = alarmas.cancel(alSonar)

    override fun mostrar(ejercicio: String, descanso: Descanso) {
        if (!ajustes.actuales.activas) return
        val momento = LocalDateTime.ofInstant(descanso.termina, ZoneId.systemDefault())
        val titulo = contexto.getString(R.string.descanso_terminado)
        val texto = contexto.getString(R.string.siguiente_serie_de, ejercicio)
        notificador.mostrar(
            Aviso(TipoAviso.DESCANSO, 0, momento, titulo, texto), accion = null, seQuita = DESCANSO_OLVIDADO,
        )
    }

    override fun quitar() = notificador.quitar(TipoAviso.DESCANSO, 0)
}

/** Despierta al terminar el descanso. */
class ReceptorDescanso : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) =
        (contexto.applicationContext as AgendaApp).descanso.recuperar()
}
