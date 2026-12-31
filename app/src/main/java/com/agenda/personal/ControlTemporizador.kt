package com.agenda.personal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenEnfoque
import com.agenda.personal.datos.TimerSession
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Los avisos del temporizador, que deben sonar aunque la app esté cerrada. */
interface AvisoFinal {
    /** [enfoque] pide la mayor puntualidad: sus fases son cortas y van muy seguidas. */
    fun programar(cuando: Instant, enfoque: Boolean)
    fun cancelar()

    /** Terminó la cuenta regresiva. */
    fun mostrar(actividad: String, sesion: TimerSession)

    /** Terminó un bloque del modo enfoque y empezó su descanso. */
    fun empezoDescanso(actividad: String, enfoque: Enfoque, sesion: TimerSession)

    /** Terminó el descanso: el siguiente bloque espera a la persona. */
    fun terminoDescanso(actividad: String, enfoque: Enfoque)

    /** Quita la notificación de la actividad, que ya no aplica. */
    fun quitar(actividadId: Long)
}

/**
 * El único que cambia el temporizador. Guarda cada paso antes de seguir, así que lo que hay en la
 * base de datos basta para recuperarlo. Se usa siempre desde el hilo principal.
 *
 * También lleva el modo enfoque. El descanso empieza solo, pero cada bloque de trabajo lo empieza la
 * persona: así nunca se registra como trabajo un rato en el que no estaba.
 */
class ControlTemporizador(
    private val almacen: AlmacenActividades,
    private val enfoques: AlmacenEnfoque,
    private val aviso: AvisoFinal,
    private val reloj: () -> Instant = Instant::now,
    private val zona: () -> ZoneId = ZoneId::systemDefault,
    /** Se llama después de cada cambio, para lo que no observa [activo] ni [enfoque]: los widgets. */
    private val alCambiar: () -> Unit = {},
) {
    /** El temporizador abierto, o null. Las pantallas lo observan. */
    var activo: Temporizador? by mutableStateOf(almacen.temporizador())
        private set

    /**
     * El modo enfoque abierto, trabajando o en descanso, o null. Si un cierre repentino lo dejó sin
     * cuadrar con el temporizador, manda el temporizador, que es el que tiene el tiempo.
     */
    var enfoque: Enfoque? by mutableStateOf(enfoques.abierto()?.takeIf { it.cuadraCon(activo) })
        private set

    /** La actividad en la que se está, aunque sea en un descanso. */
    val actividadId: Long? get() = activo?.actividadId ?: enfoque?.actividadId

    /** El ritmo que se propone al empezar: el último que se usó. */
    val ritmo: Ritmo get() = enfoques.ritmo

    fun ahora(): Instant = reloj().truncatedTo(ChronoUnit.MILLIS)

    /** Empieza la actividad. Si había otra en marcha, primero guarda su sesión. */
    fun iniciar(actividad: Actividad, cuentaRegresiva: Boolean) {
        finalizar()
        val objetivo = actividad.duracionMinutos
            ?.takeIf { cuentaRegresiva }
            ?.let { Duration.ofMinutes(it.toLong()) }
        cambiar(Temporizador.iniciar(actividad.id, objetivo, ahora(), zona()))
    }

    /** Empieza el primer bloque del modo enfoque. Si había otra actividad en marcha, la guarda. */
    fun iniciarEnfoque(actividad: Actividad, ritmo: Ritmo) {
        finalizar()
        enfoques.ritmo = ritmo
        empezar(Enfoque(actividad.id, ritmo))
    }

    /** Empieza el siguiente bloque, también si al descanso aún le falta. Solo vale en un descanso. */
    fun empezarBloque() {
        val descanso = enfoque?.takeIf { it.descansoDesde != null } ?: return
        aviso.quitar(descanso.actividadId)
        empezar(descanso.siguienteBloque())
    }

    private fun empezar(bloque: Enfoque) {
        val trabajo = Duration.ofMinutes(bloque.ritmo.trabajo.toLong())
        guardarEnfoque(bloque)
        cambiar(Temporizador.iniciar(bloque.actividadId, trabajo, ahora(), zona()))
    }

    fun pausar() {
        recuperar() // Si ya venció, no queda nada que pausar.
        activo?.let { cambiar(it.pausar(ahora())) }
    }

    fun reanudar() {
        activo?.let { cambiar(it.reanudar(ahora())) }
    }

    /**
     * Termina y guarda la sesión, que devuelve si había temporizador. También cierra el modo enfoque,
     * esté trabajando o en descanso.
     */
    fun finalizar(): TimerSession? {
        cerrarEnfoque()
        return cerrarSesion()
    }

    private fun cerrarSesion(): TimerSession? {
        val sesion = activo?.finalizar(ahora()) ?: return null
        aviso.cancelar()
        almacen.cerrarTemporizador(sesion)
        activo = null
        alCambiar()
        return sesion
    }

    /**
     * Pone todo al día después de abrir la app, reiniciar el celular o sonar la alarma: si la cuenta
     * regresiva ya venció la guarda con su hora exacta de fin y avisa; si no, reprograma la alarma.
     * En el modo enfoque, el descanso cuenta desde esa hora exacta aunque se vea tarde.
     */
    fun recuperar() {
        val temporizador = activo ?: return recuperarDescanso()
        if (!temporizador.vencido(ahora())) {
            temporizador.vence?.let { aviso.programar(it, enfoque != null) }
            return
        }
        val nombre = nombreDe(temporizador.actividadId)
        val sesion = cerrarSesion() ?: return
        val descanso = enfoque?.copy(descansoDesde = sesion.endTime)
        if (descanso == null || descanso.abandonado()) {
            guardarEnfoque(null)
            aviso.mostrar(nombre, sesion)
            return
        }
        guardarEnfoque(descanso)
        if (descanso.restante(ahora()) > Duration.ZERO) aviso.empezoDescanso(nombre, descanso, sesion)
        recuperarDescanso()
    }

    private fun recuperarDescanso() {
        val descanso = enfoque ?: return
        val termina = descanso.termina ?: return
        when {
            ahora() < termina -> aviso.programar(termina, enfoque = true)
            descanso.abandonado() -> cerrarEnfoque()
            !descanso.avisado -> {
                guardarEnfoque(descanso.copy(avisado = true))
                aviso.terminoDescanso(nombreDe(descanso.actividadId), descanso)
            }
        }
    }

    private fun Enfoque.abandonado(): Boolean = termina?.let { ahora() >= it + ESPERA_MAXIMA } ?: false

    private fun nombreDe(actividadId: Long) = almacen.todas().first { it.id == actividadId }.nombre

    /** Borra la actividad y, si era la que estaba en marcha, también su temporizador. */
    fun borrarActividad(id: Long) {
        if (enfoque?.actividadId == id) cerrarEnfoque()
        almacen.borrar(id)
        if (activo?.actividadId == id) {
            aviso.cancelar()
            activo = null
        }
        alCambiar()
    }

    private fun cambiar(nuevo: Temporizador) {
        almacen.guardarTemporizador(nuevo)
        activo = nuevo
        val vence = nuevo.vence
        if (vence != null) aviso.programar(vence, enfoque != null) else aviso.cancelar()
        alCambiar()
    }

    private fun cerrarEnfoque() {
        val abierto = enfoque ?: return
        if (abierto.descansoDesde != null) {
            aviso.cancelar()
            aviso.quitar(abierto.actividadId)
        }
        guardarEnfoque(null)
    }

    private fun guardarEnfoque(nuevo: Enfoque?) {
        enfoques.guardar(nuevo)
        enfoque = nuevo
        alCambiar()
    }

    /** Trabajando hay un temporizador de la misma actividad; en descanso, ninguno. */
    private fun Enfoque.cuadraCon(temporizador: Temporizador?): Boolean =
        if (descansoDesde == null) temporizador?.actividadId == actividadId else temporizador == null
}
