package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.MINUTOS_DEL_DIA
import java.time.LocalDateTime

/** Lo que un widget muestra de hoy, a partir de los [elementos] del día en su orden. */
class ResumenDeHoy(private val elementos: List<Elemento>, private val ahora: LocalDateTime) {
    private val minuto = ahora.hour * 60 + ahora.minute

    /** Lo que aún se puede hacer. Lo que tiene el temporizador abierto va aparte. */
    val faltan: List<Elemento> = elementos.filter { it.estado in PENDIENTES }

    /** Primero lo que falta y después lo que ya pasó, por si no cabe todo. */
    val enOrden: List<Elemento> = faltan + elementos.filter { it.estado in PASADOS }

    /** Tiene hora fija y es la de este momento. */
    fun esAhora(elemento: Elemento): Boolean =
        elemento.programado?.let { minuto >= it.inicio && minuto < it.fin } ?: false

    /** Todas las actividades, primero las que faltan hoy. */
    fun paraIniciar(actividades: List<Actividad>): List<Actividad> {
        val pendientes = faltan.filter { it.clave.tipo == TipoElemento.ACTIVIDAD }.mapTo(HashSet()) { it.clave.id }
        return actividades.sortedBy { it.id !in pendientes }
    }

    /** Cuándo cambia lo que se muestra sin que nadie toque nada: empieza o termina algo, o el día. */
    val proximoCambio: LocalDateTime
        get() {
            val siguiente = elementos.mapNotNull { it.programado }
                .flatMap { listOf(it.inicio, it.fin) }
                .filter { it > minuto }
                .minOrNull() ?: MINUTOS_DEL_DIA
            return ahora.toLocalDate().atStartOfDay().plusMinutes(siguiente.toLong())
        }

    private companion object {
        val PENDIENTES = setOf(EstadoElemento.PENDIENTE, EstadoElemento.PARCIAL)
        val PASADOS = setOf(EstadoElemento.HECHO, EstadoElemento.OMITIDO, EstadoElemento.SIN_REGISTRAR)
    }
}
