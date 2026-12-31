package com.agenda.personal

import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.Tarea
import java.time.LocalDate

/** Una tarea con sus subtareas. Si las tiene, está hecha cuando lo están todas. */
data class EstadoTarea(val tarea: Tarea, val subtareas: List<Tarea>) {
    /** Lo que de verdad hay que hacer: sus subtareas o, si no tiene, ella misma. */
    val pasos: List<Tarea> get() = subtareas.ifEmpty { listOf(tarea) }
    val hechos: Int get() = pasos.count { it.hecha != null }
    val hecha: Boolean get() = hechos == pasos.size
}

/** Un proyecto con sus tareas. El avance cuenta pasos, así que una tarea dividida pesa más. */
data class EstadoProyecto(val proyecto: Proyecto, val tareas: List<EstadoTarea>) {
    val pasos: Int = tareas.sumOf { it.pasos.size }
    val hechos: Int = tareas.sumOf { it.hechos }
    val fraccion: Float get() = if (pasos == 0) 0f else hechos.toFloat() / pasos

    /** Uno vacío no está terminado: falta decir qué pasos tiene. */
    val terminado: Boolean get() = pasos > 0 && hechos == pasos

    /** El día en que se hizo el último paso, o null si falta alguno. */
    val terminadoEl: LocalDate?
        get() = if (terminado) tareas.flatMap { it.pasos }.maxOf { it.hecha!! } else null

    fun vencido(hoy: LocalDate): Boolean = !terminado && proyecto.limite.paso(hoy)
}

/** Si ya pasó esta fecha límite. El mismo día todavía se está a tiempo. */
fun LocalDate?.paso(hoy: LocalDate): Boolean = this != null && this < hoy

fun List<Proyecto>.conTareas(tareas: List<Tarea>): List<EstadoProyecto> {
    val principales = tareas.filter { it.padreId == null }.groupBy { it.proyectoId }
    val subtareas = tareas.filter { it.padreId != null }.groupBy { it.padreId }
    return map { proyecto ->
        EstadoProyecto(
            proyecto,
            principales[proyecto.id].orEmpty().map { EstadoTarea(it, subtareas[it.id].orEmpty()) },
        )
    }
}

/** Una fecha límite que se muestra en Mi día: la de un proyecto, una tarea o una subtarea. */
data class Entrega(
    val proyectoId: Long,
    val nombre: String,
    val color: ColorEvento,
    val limite: LocalDate,
    val hecha: Boolean,
)

/** Lo que hay que entregar ese [dia]. Hoy trae además lo atrasado, que va primero. */
fun List<EstadoProyecto>.entregas(dia: LocalDate, hoy: LocalDate): List<Entrega> = flatMap { estado ->
    val proyecto = estado.proyecto
    fun entrega(nombre: String, limite: LocalDate?, hecha: Boolean) =
        limite?.let { Entrega(proyecto.id, nombre, proyecto.color, it, hecha) }
    estado.tareas.flatMap { tarea ->
        listOf(entrega(tarea.tarea.nombre, tarea.tarea.limite, tarea.hecha)) +
            tarea.subtareas.map { entrega(it.nombre, it.limite, it.hecha != null) }
    } + entrega(proyecto.nombre, proyecto.limite, estado.terminado)
}.filterNotNull()
    .filter { it.limite == dia || (dia == hoy && !it.hecha && it.limite < hoy) }
    .sortedBy { it.limite }
