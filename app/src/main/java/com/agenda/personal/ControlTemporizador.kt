package com.agenda.personal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.TimerSession
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** El aviso del final de la cuenta regresiva, que debe sonar aunque la app esté cerrada. */
interface AvisoFinal {
    fun programar(cuando: Instant)
    fun cancelar()
    fun mostrar(actividad: String, sesion: TimerSession)
}

/**
 * El único que cambia el temporizador. Guarda cada paso antes de seguir, así que lo que hay en la
 * base de datos basta para recuperarlo. Se usa siempre desde el hilo principal.
 */
class ControlTemporizador(
    private val almacen: AlmacenActividades,
    private val aviso: AvisoFinal,
    private val reloj: () -> Instant = Instant::now,
    private val zona: () -> ZoneId = ZoneId::systemDefault,
) {
    /** El temporizador abierto, o null. Las pantallas lo observan. */
    var activo: Temporizador? by mutableStateOf(almacen.temporizador())
        private set

    fun ahora(): Instant = reloj().truncatedTo(ChronoUnit.MILLIS)

    /** Empieza la actividad. Si había otra en marcha, primero guarda su sesión. */
    fun iniciar(actividad: Actividad, cuentaRegresiva: Boolean) {
        finalizar()
        val objetivo = actividad.duracionMinutos
            ?.takeIf { cuentaRegresiva }
            ?.let { Duration.ofMinutes(it.toLong()) }
        cambiar(Temporizador.iniciar(actividad.id, objetivo, ahora(), zona()))
    }

    fun pausar() {
        recuperar() // Si ya venció, no queda nada que pausar.
        activo?.let { cambiar(it.pausar(ahora())) }
    }

    fun reanudar() {
        activo?.let { cambiar(it.reanudar(ahora())) }
    }

    /** Termina y guarda la sesión, que devuelve. No hace nada si no hay temporizador. */
    fun finalizar(): TimerSession? {
        val sesion = activo?.finalizar(ahora()) ?: return null
        aviso.cancelar()
        almacen.cerrarTemporizador(sesion)
        activo = null
        return sesion
    }

    /**
     * Pone todo al día después de abrir la app, reiniciar el celular o sonar la alarma: si la cuenta
     * regresiva ya venció la guarda con su hora exacta de fin y avisa; si no, reprograma la alarma.
     */
    fun recuperar() {
        val temporizador = activo ?: return
        if (temporizador.vencido(ahora())) {
            val nombre = almacen.todas().first { it.id == temporizador.actividadId }.nombre
            finalizar()?.let { aviso.mostrar(nombre, it) }
        } else {
            temporizador.vence?.let(aviso::programar)
        }
    }

    /** Borra la actividad y, si era la que estaba en marcha, también su temporizador. */
    fun borrarActividad(id: Long) {
        almacen.borrar(id)
        if (activo?.actividadId == id) {
            aviso.cancelar()
            activo = null
        }
    }

    private fun cambiar(nuevo: Temporizador) {
        almacen.guardarTemporizador(nuevo)
        activo = nuevo
        val vence = nuevo.vence
        if (vence != null) aviso.programar(vence) else aviso.cancelar()
    }
}
