package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ActivityLog
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.MINUTOS_DEL_DIA
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.MarcaClase
import com.agenda.personal.datos.RegistroTiempo
import com.agenda.personal.datos.Sueno
import com.agenda.personal.datos.TiempoReal
import com.agenda.personal.datos.TimerSession
import com.agenda.personal.datos.Tramo
import java.io.Serializable
import java.time.LocalDate
import java.time.LocalDateTime

/** Un rato vacío más corto que esto no se muestra. */
const val HUECO_MINIMO = 15

enum class TipoElemento { EVENTO, ACTIVIDAD, LIBRE, SUENO, CLASE }

/** Identifica un elemento dentro de su día: el id es el del evento, la actividad, el registro, el sueño o la clase. */
data class Clave(val tipo: TipoElemento, val id: Long) : Serializable

enum class EstadoElemento {
    /** Aún se puede hacer. */
    PENDIENTE,

    /** Tiene el temporizador abierto. */
    EN_CURSO,
    HECHO,

    /** Hay sesiones, pero ninguna llega al mínimo de la actividad. */
    PARCIAL,
    DESCANSO,

    /** La persona marcó que no lo hizo. */
    OMITIDO,

    /** Ya pasó y no se sabe si se hizo: nadie lo registró. */
    SIN_REGISTRAR,
}

/** Algo del día, con lo planeado y lo que pasó de verdad. */
data class Elemento(
    val clave: Clave,
    val dia: LocalDate,
    val nombre: String,
    val categoria: CategoriaTiempo?,
    val color: ColorEvento,
    val estado: EstadoElemento,
    /** Falso si se hizo sin que tocara o sin estar en la agenda. */
    val planeado: Boolean,
    /** La hora fija. Las actividades flexibles y los eventos de todo el día no tienen. */
    val programado: Tramo?,
    val estimadoSegundos: Long?,
    /** Las veces que se hizo, por hora. Vacío si solo se marcó a mano. */
    val tiempos: List<TiempoReal>,
    val notas: String = "",
) {
    val realSegundos: Long get() = tiempos.sumOf { it.actualDurationSeconds }
}

data class BloquePlan(
    val elemento: Elemento,
    override val inicio: Int,
    override val fin: Int,
) : Tramo

/** La parte de un [tiempo] que cae en el día que se mira. Su [elemento] puede ser de la víspera. */
data class BloqueReal(
    val elemento: Elemento,
    val tiempo: TiempoReal,
    override val inicio: Int,
    override val fin: Int,
) : Tramo

/** Un rato sin nada planeado ni registrado. */
data class Hueco(override val inicio: Int, override val fin: Int, val pasado: Boolean) : Tramo

data class LineaDelDia(
    val elementos: List<Elemento>,
    val plan: List<BloquePlan>,
    val real: List<BloqueReal>,
    val huecos: List<Hueco>,
)

/** Planificación contra ejecución de uno o varios días. */
data class ResumenPlan(
    val planeadoSegundos: Long,
    val realSegundos: Long,
    /** La parte de [realSegundos] que no estaba en el plan. */
    val fueraDelPlanSegundos: Long,
    val cumplidos: Int,
    val planeados: Int,
)

fun Collection<Elemento>.resumen(): ResumenPlan {
    val (planeados, otros) = partition { it.planeado }
    val fuera = otros.sumOf { it.realSegundos }
    return ResumenPlan(
        planeadoSegundos = planeados.sumOf { it.estimadoSegundos ?: 0 },
        realSegundos = planeados.sumOf { it.realSegundos } + fuera,
        fueraDelPlanSegundos = fuera,
        cumplidos = planeados.count { it.estado == EstadoElemento.HECHO },
        planeados = planeados.size,
    )
}

/**
 * Junta lo que guardan los demás módulos, sin copiar nada: los [eventos] y [registros] de las fechas
 * que se quieran ver y los de la víspera, y todo lo de las [actividades]. [enMarcha] es la sesión que
 * quedaría si el temporizador se cerrara ahora. Los [suenos] solo ocupan su lugar en [linea]: no son
 * parte del plan ni de lo que se hizo, así que no están en [elementos]. Las clases del [horario] tampoco,
 * para que no cuenten como tiempo registrado ni como algo por cumplir: salen en [linea] y en [conClases].
 */
class Jornadas(
    eventos: List<Evento>,
    private val actividades: List<Actividad>,
    registrosDeActividades: Map<Long, List<ActivityLog>>,
    registros: List<RegistroTiempo>,
    private val enMarcha: TimerSession?,
    private val ahora: LocalDateTime,
    private val suenos: List<Sueno> = emptyList(),
    private val horario: Horario? = null,
) {
    private val hoy = ahora.toLocalDate()
    private val eventosPorDia = eventos.groupBy { it.fecha }
    private val registrosPorEvento = registros.filter { it.eventoId != null }.associateBy { it.eventoId }
    private val sueltosPorDia = registros.filter { it.eventoId == null }.groupBy { it.dia }
    private val registrosPorDia =
        registrosDeActividades.mapValues { (_, suyos) -> suyos.associateBy { it.dia } }
    private val tiempos: List<TiempoReal> =
        registros + registrosDeActividades.values.flatten().flatMap { it.sesiones } + listOfNotNull(enMarcha)

    /** Lo planeado y lo hecho ese día, primero lo que tiene hora. */
    fun elementos(dia: LocalDate): List<Elemento> {
        val todos = eventosPorDia[dia].orEmpty().map(::deEvento) +
            actividades.mapNotNull { deActividad(it, dia) } +
            sueltosPorDia[dia].orEmpty().map(::deRegistro)
        return todos.enOrden()
    }

    /** Los [elementos] y las clases de ese día, para mostrar lo que hay sin sumarlo. */
    fun conClases(dia: LocalDate): List<Elemento> = (elementos(dia) + clases(dia)).enOrden()

    private fun List<Elemento>.enOrden() =
        sortedBy { it.programado?.inicio ?: it.tiempos.firstOrNull()?.minutoDeInicio() ?: MINUTOS_DEL_DIA }

    /** Las que no hubo dejan ese rato libre. */
    private fun clases(dia: LocalDate): List<Elemento> =
        horario?.en(dia).orEmpty().filter { it.marca != MarcaClase.NO_HUBO }.map(::deClase)

    fun linea(dia: LocalDate): LineaDelDia {
        val delDia = elementos(dia)
        val plan = (delDia + clases(dia)).mapNotNull { e -> e.programado?.let { BloquePlan(e, it.inicio, it.fin) } }
        // Lo que empezó antes y pasó de la medianoche también ocupa este día.
        val anteriores = tiempos.filter { it.dia < dia && it.parteDe(dia) != null }
            .mapTo(HashSet()) { it.dia }
            .flatMap(::elementos)
        val real = (anteriores + delDia).flatMap { e ->
            e.tiempos.mapNotNull { t -> t.parteDe(dia)?.let { (inicio, fin) -> BloqueReal(e, t, inicio, fin) } }
        } + suenos.mapNotNull { sueno ->
            sueno.parteDe(dia)?.let { (inicio, fin) -> BloqueReal(sueno.comoElemento(sueno.dia), sueno, inicio, fin) }
        }
        return LineaDelDia(delDia, plan, real, huecos(dia, plan + real))
    }

    private fun huecos(dia: LocalDate, ocupado: List<Tramo>): List<Hueco> {
        // Hasta este minuto el día ya pasó.
        val corte = when {
            dia < hoy -> MINUTOS_DEL_DIA
            dia > hoy -> 0
            else -> ahora.hour * 60 + ahora.minute
        }
        val huecos = mutableListOf<Hueco>()
        var libreDesde = 0
        fun cerrar(hasta: Int) {
            if (libreDesde < corte) huecos += Hueco(libreDesde, minOf(hasta, corte), pasado = true)
            if (hasta > corte) huecos += Hueco(maxOf(libreDesde, corte), hasta, pasado = false)
        }
        for (tramo in ocupado.sortedBy { it.inicio }) {
            if (tramo.inicio > libreDesde) cerrar(tramo.inicio)
            libreDesde = maxOf(libreDesde, tramo.fin)
        }
        if (libreDesde < MINUTOS_DEL_DIA) cerrar(MINUTOS_DEL_DIA)
        return huecos.filter { it.fin - it.inicio >= HUECO_MINIMO }
    }

    private fun deEvento(evento: Evento): Elemento {
        val registro = registrosPorEvento[evento.id]
        val fin = evento.fecha.atStartOfDay().plusMinutes(if (evento.todoElDia) 1440L else evento.fin.toLong())
        return Elemento(
            clave = Clave(TipoElemento.EVENTO, evento.id),
            dia = evento.fecha,
            nombre = evento.titulo,
            categoria = evento.categoria,
            color = evento.color,
            estado = when {
                registro != null -> EstadoElemento.HECHO
                evento.omitido -> EstadoElemento.OMITIDO
                fin <= ahora -> EstadoElemento.SIN_REGISTRAR
                else -> EstadoElemento.PENDIENTE
            },
            planeado = true,
            programado = evento.takeUnless { it.todoElDia },
            estimadoSegundos = if (evento.todoElDia) null else (evento.fin - evento.inicio) * 60L,
            tiempos = listOfNotNull(registro),
            notas = evento.notas,
        )
    }

    /** Mientras no se marque una falta, se da por hecho que se fue. */
    private fun deClase(clase: ClaseDelDia) = Elemento(
        clave = Clave(TipoElemento.CLASE, clase.clase.id),
        dia = clase.fecha,
        nombre = clase.nombre,
        categoria = CategoriaTiempo.ESTUDIO,
        color = clase.materia.color,
        estado = when {
            clase.marca == MarcaClase.FALTE -> EstadoElemento.OMITIDO
            clase.termino(ahora) -> EstadoElemento.HECHO
            else -> EstadoElemento.PENDIENTE
        },
        planeado = true,
        programado = clase,
        estimadoSegundos = (clase.fin - clase.inicio) * 60L,
        tiempos = emptyList(),
    )

    /** Null si ese día no tocaba ni se hizo. */
    private fun deActividad(actividad: Actividad, dia: LocalDate): Elemento? {
        val regla = actividad.reglaDe(dia)
        val registro = registrosPorDia[actividad.id]?.get(dia) ?: ActivityLog(dia)
        val abierta = enMarcha?.takeIf { it.actividadId == actividad.id && it.dia == dia }
        val toca = dia >= actividad.creada && dia.dayOfWeek in regla.dias
        if (!toca && abierta == null && registro.marca == null && registro.sesiones.isEmpty()) return null
        val estado = when {
            abierta != null -> EstadoElemento.EN_CURSO
            registro.completado(regla) -> EstadoElemento.HECHO
            registro.marca == Marca.DESCANSO -> EstadoElemento.DESCANSO
            registro.sesiones.isNotEmpty() -> EstadoElemento.PARCIAL
            dia < hoy -> EstadoElemento.SIN_REGISTRAR
            else -> EstadoElemento.PENDIENTE
        }
        return Elemento(
            clave = Clave(TipoElemento.ACTIVIDAD, actividad.id),
            dia = dia,
            nombre = actividad.nombre,
            categoria = actividad.categoria,
            color = actividad.color,
            estado = estado,
            planeado = toca && estado != EstadoElemento.DESCANSO,
            programado = null,
            estimadoSegundos = actividad.duracionMinutos?.let { it * 60L },
            tiempos = (registro.sesiones + listOfNotNull(abierta)).sortedBy { it.startTime },
        )
    }

    private fun deRegistro(registro: RegistroTiempo) = Elemento(
        clave = Clave(TipoElemento.LIBRE, registro.id),
        dia = registro.dia,
        nombre = registro.nombre,
        categoria = registro.categoria,
        color = registro.color,
        estado = EstadoElemento.HECHO,
        planeado = false,
        programado = null,
        estimadoSegundos = null,
        tiempos = listOf(registro),
        notas = registro.notas,
    )
}

internal fun TiempoReal.minutoDeInicio(): Int = inicioLocal.minutoDelDia()

private fun LocalDateTime.minutoDelDia() = hour * 60 + minute

/** Los minutos de [dia] que ocupa, o null si no lo toca. */
private fun TiempoReal.parteDe(dia: LocalDate): Pair<Int, Int>? {
    val inicio = inicioLocal
    val fin = finLocal
    // Acabar justo a medianoche no ocupa nada del día que empieza.
    val loToca = inicio.toLocalDate() == dia || (inicio.toLocalDate() < dia && fin > dia.atStartOfDay())
    if (!loToca) return null
    return Pair(
        if (inicio.toLocalDate() < dia) 0 else inicio.minutoDelDia(),
        if (fin.toLocalDate() > dia) MINUTOS_DEL_DIA else fin.minutoDelDia(),
    )
}
