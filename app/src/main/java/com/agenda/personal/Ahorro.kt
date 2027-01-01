package com.agenda.personal

import com.agenda.personal.datos.Aporte
import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.MetaAhorro
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.TipoMovimiento
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Cómo empieza la operación de comprar una meta. Está guardada en la base de datos: no cambiarla. */
internal const val OPERACION_META = "meta-"

/** Cómo va una meta. [aportes] son los suyos, del más reciente al más antiguo. Todo en centavos. */
data class EstadoMeta(val meta: MetaAhorro, val aportes: List<Aporte>) {
    val apartado: Long get() = aportes.sumOf { it.centavos }
    val falta: Long get() = (meta.centavos - apartado).coerceAtLeast(0)
    val parte: Float get() = (apartado.toDouble() / meta.centavos).toFloat().coerceIn(0f, 1f)
    val alcanzada: Boolean get() = falta == 0L
    val comprada: Boolean get() = meta.compra != null

    /** Cuánto apartar al mes para llegar a tiempo, o null si no hay fecha, ya pasó o no falta nada. */
    fun porMes(hoy: LocalDate): Long? {
        val fecha = meta.fecha?.takeIf { it >= hoy && !alcanzada && !comprada } ?: return null
        val completos = ChronoUnit.MONTHS.between(hoy, fecha)
        // Del 31 de diciembre al 30 de junio también van seis meses, aunque junio no tenga día 31.
        val meses = (if (hoy.plusMonths(completos + 1) <= fecha) completos + 1 else completos).coerceAtLeast(1)
        // Hacia arriba y sin centavos, para que con esa cantidad alcance.
        return divisionHaciaArriba(falta, meses * 100) * 100
    }
}

private fun divisionHaciaArriba(cantidad: Long, entre: Long) = (cantidad + entre - 1) / entre

fun List<MetaAhorro>.conAportes(aportes: List<Aporte>): List<EstadoMeta> {
    val suyos = aportes.groupBy { it.metaId }
    return map { EstadoMeta(it, suyos[it.id].orEmpty()) }
}

/** Lo que hay apartado ahora. Lo de una meta ya comprada salió del saldo con su gasto. */
fun List<EstadoMeta>.apartado(): Long = filterNot { it.comprada }.sumOf { it.apartado }

/** El gasto que resulta de comprar la meta, listo para revisar. No se puede registrar dos veces. */
fun EstadoMeta.gasto(categorias: List<Categoria>, ahora: LocalDateTime) = Movimiento(
    operacion = "$OPERACION_META${meta.id}",
    centavos = if (apartado > 0) apartado else meta.centavos,
    concepto = meta.nombre,
    categoria = categorias.first { it.tipo == TipoMovimiento.GASTO && it.fija },
    fecha = ahora.toLocalDate(),
    minuto = ahora.hour * 60 + ahora.minute,
)
