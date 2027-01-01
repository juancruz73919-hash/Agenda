package com.agenda.personal

import com.agenda.personal.datos.Categoria
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.TipoMovimiento
import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth

/** Lo que se ganó y se gastó en un conjunto de movimientos, sin los préstamos. Todo en centavos. */
data class Totales(val ingresos: Long, val gastos: Long) {
    val diferencia: Long get() = ingresos - gastos
}

fun Iterable<Movimiento>.totales(): Totales {
    val (ingresos, gastos) = filter { it.deudaId == null }.partition { it.tipo == TipoMovimiento.INGRESO }
    return Totales(ingresos.sumOf { it.centavos }, gastos.sumOf { it.centavos })
}

/** Lo que suman y restan todos, también lo prestado y lo devuelto. */
fun Iterable<Movimiento>.saldo(): Long = sumOf { it.efecto }

/** Cuánto cambiaron el saldo los préstamos: lo que entró menos lo que salió. */
fun Iterable<Movimiento>.deDeudas(): Long = filter { it.deudaId != null }.saldo()

fun List<Movimiento>.delMes(mes: YearMonth): List<Movimiento> =
    filter { it.fecha.year == mes.year && it.fecha.monthValue == mes.monthValue }

/** Los totales de [cantidad] meses seguidos que terminan en [ultimo], también los que no tienen nada. */
fun List<Movimiento>.porMes(ultimo: YearMonth, cantidad: Int): List<Pair<YearMonth, Totales>> {
    val grupos = groupBy { YearMonth.from(it.fecha) }
    return List(cantidad) { ultimo.minusMonths(cantidad - 1L - it) }
        .map { it to grupos[it].orEmpty().totales() }
}

/** Cuánto se gastó en cada categoría, de más a menos. Prestar o devolver dinero no es gastarlo. */
fun List<Movimiento>.gastosPorCategoria(): List<Pair<Categoria, Long>> =
    filter { it.tipo == TipoMovimiento.GASTO && it.deudaId == null }
        .groupBy { it.categoria }
        .map { (categoria, suyos) -> categoria to suyos.sumOf { it.centavos } }
        .sortedByDescending { it.second }

/**
 * El saldo al final de cada día entre [desde] y [hasta], contando lo anterior a [desde].
 * Empieza en el primer movimiento si es posterior, para no dibujar meses sin datos.
 */
fun List<Movimiento>.saldoPorDia(desde: LocalDate, hasta: LocalDate): List<Pair<LocalDate, Long>> {
    val primero = minOfOrNull { it.fecha } ?: return emptyList()
    val inicio = maxOf(desde, primero)
    if (inicio > hasta) return emptyList()
    var saldo = filter { it.fecha < inicio }.sumOf { it.efecto }
    val porDia = groupBy { it.fecha }
    return generateSequence(inicio) { it.plusDays(1) }.takeWhile { it <= hasta }.map { dia ->
        saldo += porDia[dia].orEmpty().sumOf { it.efecto }
        dia to saldo
    }.toList()
}

/** Si ya hay otra categoría del mismo tipo que se llama igual, sin contar tildes ni mayúsculas. */
fun List<Categoria>.repite(categoria: Categoria): Boolean = any {
    it.tipo == categoria.tipo && it.id != categoria.id &&
        it.nombre.sinTildes() == categoria.nombre.sinTildes()
}

/** Qué movimientos mostrar en el historial. Lo que es null o está vacío no filtra. */
data class Filtro(
    val texto: String = "",
    val tipo: TipoMovimiento? = null,
    val categoriaId: Long? = null,
    val cuentaId: Long? = null,
    val desde: LocalDate? = null,
    val hasta: LocalDate? = null,
)

fun List<Movimiento>.filtrar(filtro: Filtro): List<Movimiento> {
    val buscado = filtro.texto.trim().sinTildes()
    return filter { m ->
        (filtro.tipo == null || m.tipo == filtro.tipo) &&
            (filtro.categoriaId == null || m.categoria.id == filtro.categoriaId) &&
            (filtro.cuentaId == null || m.cuentaId == filtro.cuentaId) &&
            (filtro.desde == null || m.fecha >= filtro.desde) &&
            (filtro.hasta == null || m.fecha <= filtro.hasta) &&
            listOf(m.concepto, m.categoria.nombre, m.notas).any { buscado in it.sinTildes() }
    }
}

/** Para comparar textos sin importar tildes ni mayúsculas. */
fun String.sinTildes(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(marcasDeTilde, "").lowercase()

private val marcasDeTilde = Regex("\\p{Mn}+")

/** Marcas redondas para un eje que incluye el cero y cubre de [minimo] a [maximo]. */
fun marcasDeEje(minimo: Long, maximo: Long): List<Long> {
    val abajo = minOf(minimo, 0)
    val arriba = maxOf(maximo, 0)
    // Al menos una unidad entera por marca, para que ninguna se repita al escribirla.
    val ideal = ((arriba - abajo) / 4).coerceAtLeast(100)
    var potencia = 100L
    while (potencia * 10 <= ideal) potencia *= 10
    val paso = listOf(1, 2, 5, 10).map { it * potencia }.first { it >= ideal }
    val primera = Math.floorDiv(abajo, paso)
    val ultima = -Math.floorDiv(-arriba, paso)
    return (primera..maxOf(ultima, primera + 1)).map { it * paso }
}
