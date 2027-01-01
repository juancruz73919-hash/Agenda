package com.agenda.personal

import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToLong

/** Hasta dónde se simula. Lo que tarde más no es un plan de pago. */
const val MAX_CUOTAS = 600

/** Un mes de la deuda. [resta] es lo que queda después de pagar la [cuota]. Todo en centavos. */
data class Cuota(val numero: Int, val cuota: Long, val interes: Long, val resta: Long) {
    /** La parte de la cuota que baja la deuda. */
    val abono: Long get() = cuota - interes
}

sealed interface Simulacion {
    data class Termina(val cuotas: List<Cuota>) : Simulacion {
        val intereses: Long = cuotas.sumOf { it.interes }
        val total: Long = cuotas.sumOf { it.cuota }
    }

    /** La cuota no alcanza ni para el interés del primer mes, así que la deuda nunca baja. */
    data class NuncaTermina(val interes: Long) : Simulacion

    /** Baja, pero tan despacio que pasa de [MAX_CUOTAS]. */
    data object TardaDemasiado : Simulacion
}

/** El interés de un mes, como parte de uno. [porcentaje] es mensual o, si [anual], efectivo anual (E.A.). */
fun interesMensual(porcentaje: Double, anual: Boolean): Double =
    if (anual) (1 + porcentaje / 100).pow(1.0 / 12) - 1 else porcentaje / 100

/**
 * Paga [centavos] con una [cuota] fija al mes. El interés de cada mes es sobre lo que se debe, y la última
 * cuota es solo lo que falte. El interés se redondea a [unidad] centavos: 100 si la moneda no usa decimales.
 */
fun simularCuota(centavos: Long, mensual: Double, cuota: Long, unidad: Long = 1): Simulacion {
    var resta = centavos
    val cuotas = mutableListOf<Cuota>()
    while (resta > 0) {
        val interes = (resta * mensual / unidad).roundToLong() * unidad
        val pago = minOf(cuota, resta + interes)
        if (pago <= interes) return Simulacion.NuncaTermina(interes)
        if (cuotas.size == MAX_CUOTAS) return Simulacion.TardaDemasiado
        resta += interes - pago
        cuotas += Cuota(cuotas.size + 1, pago, interes, resta)
    }
    return Simulacion.Termina(cuotas)
}

/** La cuota fija más baja, sin centavos, con la que se termina en [meses] o antes. */
fun cuotaPara(centavos: Long, mensual: Double, meses: Int, unidad: Long = 1): Long {
    val exacta = if (mensual == 0.0) {
        centavos.toDouble() / meses
    } else {
        centavos * mensual / (1 - (1 + mensual).pow(-meses))
    }
    // Redondear el interés de cada mes puede dejar un poco para un mes más.
    return generateSequence(ceil(exacta / 100).toLong() * 100) { it + 100 }.first { cuota ->
        val simulacion = simularCuota(centavos, mensual, cuota, unidad)
        simulacion is Simulacion.Termina && simulacion.cuotas.size <= meses
    }
}
