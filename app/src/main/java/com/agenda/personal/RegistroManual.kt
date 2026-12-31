package com.agenda.personal

import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenRegistros
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.MINUTOS_DEL_DIA
import com.agenda.personal.datos.RegistroTiempo
import com.agenda.personal.datos.TiempoReal
import com.agenda.personal.datos.TimerSession
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Lo que se escribe en el formulario para decir cuándo se hizo algo. [clave] dice de qué evento o
 * actividad es, o es null si no estaba en la agenda. Con [tiempoId] distinto de 0 corrige un tiempo
 * guardado. Si [fin] es menor que [inicio], terminó al día siguiente.
 */
data class BorradorRegistro(
    val clave: Clave? = null,
    val tiempoId: Long = 0,
    val nombre: String = "",
    val categoria: CategoriaTiempo? = null,
    val color: ColorEvento = ColorEvento.AZUL,
    val notas: String = "",
    val dia: LocalDate,
    val inicio: Int,
    val fin: Int,
) : Serializable {
    val terminaAlDiaSiguiente: Boolean get() = fin < inicio
}

/** Un rato real. [segundos] no incluye las pausas. */
data class Lapso(val inicio: Instant, val fin: Instant, val segundos: Long)

/** El borrador para corregir un [tiempo] de este elemento. */
fun Elemento.corregir(tiempo: TiempoReal) = BorradorRegistro(
    clave = clave,
    tiempoId = tiempo.id,
    nombre = nombre,
    categoria = categoria,
    color = color,
    // Las notas del evento son suyas: no se copian en su registro.
    notas = if (clave.tipo == TipoElemento.LIBRE) notas else "",
    dia = tiempo.dia,
    inicio = tiempo.minutoDeInicio(),
    fin = tiempo.finLocal.let { it.hour * 60 + it.minute },
)

/**
 * Las horas exactas del borrador, o null si no duran nada. Lo que no se cambió del [original]
 * conserva sus segundos, y sus pausas se siguen descontando mientras quepan.
 */
fun BorradorRegistro.lapso(zona: ZoneId, original: TiempoReal?): Lapso? {
    val desde = dia.atStartOfDay().plusMinutes(inicio.toLong())
    val hasta = dia.atStartOfDay().plusMinutes(fin + if (terminaAlDiaSiguiente) 1440L else 0L)
    if (original == null) {
        val primero = desde.atZone(zona).toInstant()
        val ultimo = hasta.atZone(zona).toInstant()
        return if (ultimo > primero) Lapso(primero, ultimo, ultimo.epochSecond - primero.epochSecond) else null
    }
    val mismoInicio = dia == original.dia && inicio == original.minutoDeInicio()
    val mismoFin = fin == original.finLocal.let { it.hour * 60 + it.minute }
    if (mismoInicio && mismoFin) {
        return Lapso(original.startTime, original.endTime, original.actualDurationSeconds)
    }
    val primero = if (mismoInicio) original.startTime else desde.atZone(zona).toInstant()
    val ultimo = hasta.atZone(zona).toInstant()
    val rango = ultimo.epochSecond - primero.epochSecond
    if (rango <= 0) return null
    val pausa = original.endTime.epochSecond - original.startTime.epochSecond - original.actualDurationSeconds
    return Lapso(primero, ultimo, if (pausa in 0 until rango) rango - pausa else rango)
}

/** Guarda el borrador donde le toca: las actividades como sesión y lo demás como registro. */
fun BorradorRegistro.guardar(
    lapso: Lapso,
    zona: ZoneId,
    actividades: AlmacenActividades,
    registros: AlmacenRegistros,
) {
    if (clave?.tipo == TipoElemento.ACTIVIDAD) {
        actividades.guardarSesion(
            TimerSession(tiempoId, clave.id, dia, zona, lapso.inicio, lapso.fin, lapso.segundos),
        )
    } else {
        registros.guardar(
            RegistroTiempo(
                id = tiempoId,
                eventoId = clave?.id?.takeIf { clave.tipo == TipoElemento.EVENTO },
                nombre = nombre.trim(),
                categoria = categoria,
                color = color,
                notas = notas.trim(),
                dia = dia,
                zona = zona,
                startTime = lapso.inicio,
                endTime = lapso.fin,
            ),
        )
    }
}

/** Un rato de hasta una hora dentro del hueco, desde la hora tocada. */
fun Hueco.propuesta(minutoTocado: Int): Pair<Int, Int> {
    val desde = maxOf(inicio, minutoTocado.coerceIn(0, MINUTOS_DEL_DIA - 1) / 60 * 60)
    return desde to minOf(desde + 60, fin)
}
