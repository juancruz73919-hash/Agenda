package com.agenda.personal.datos

import java.io.Serializable
import java.time.LocalDate

/** La fecha de los eventos de una rutina, que no tienen una hasta que se insertan en un día. */
val SIN_FECHA: LocalDate = LocalDate.ofEpochDay(0)

/** Un grupo de eventos con sus horas, para insertarlo en cualquier día. Van en orden y [SIN_FECHA]. */
data class Rutina(
    val id: Long = 0,
    val nombre: String = "",
    val eventos: List<Evento> = emptyList(),
) : Serializable {
    /** Agrega el evento o cambia el que tenga su id. A los nuevos les da uno para distinguirlos. */
    fun con(evento: Evento): Rutina {
        val id = if (evento.id == 0L) (eventos.maxOfOrNull { it.id } ?: 0) + 1 else evento.id
        val nuevos = eventos.filter { it.id != id } + evento.copy(id = id, fecha = SIN_FECHA, omitido = false)
        return copy(eventos = nuevos.sortedWith(enOrden))
    }

    fun sin(eventoId: Long): Rutina = copy(eventos = eventos.filter { it.id != eventoId })

    /** Lo que ya hay en un día a la misma hora que algo de la rutina. */
    fun choques(delDia: List<Evento>): List<Evento> = delDia.filter { otro ->
        eventos.any {
            if (it.todoElDia || otro.todoElDia) {
                it.todoElDia && otro.todoElDia && it.titulo == otro.titulo
            } else {
                it.inicio < otro.fin && otro.inicio < it.fin
            }
        }
    }
}

private val enOrden = compareByDescending<Evento> { it.todoElDia }.thenBy { it.inicio }.thenBy { it.fin }
