package com.agenda.personal

import kotlin.math.abs

/**
 * Monedas con las que se pueden mostrar las cantidades; para añadir otra basta una línea aquí.
 * Los nombres son los códigos ISO y se guardan en los ajustes: no renombrarlos.
 */
enum class Moneda(val nombre: String, val simbolo: String, val decimales: Boolean, val miles: Char) {
    COP("Peso colombiano", "$", false, '.'),
    USD("Dólar estadounidense", "US$", true, ','),
    EUR("Euro", "€", true, '.'),
    MXN("Peso mexicano", "$", true, ','),
    ARS("Peso argentino", "$", true, '.'),
    CLP("Peso chileno", "$", false, '.'),
    PEN("Sol peruano", "S/", true, ',');

    val decimal: Char get() = if (miles == '.') ',' else '.'
}

/** Cantidad para leer, por ejemplo "$1.250.000" o "−US$12.50". */
fun Moneda.formato(centavos: Long): String {
    val resto = abs(centavos % 100)
    // Los centavos nunca se esconden, aunque la moneda no suela usarlos.
    val fraccion = if (decimales || resto != 0L) "$decimal${resto.toString().padStart(2, '0')}" else ""
    return signo(centavos) + simbolo + conMiles(abs(centavos / 100).toString()) + fraccion
}

/** Cantidad corta para los ejes, por ejemplo "$500 mil" o "$1,5 M". */
fun Moneda.formatoCorto(centavos: Long): String {
    val unidades = abs(centavos / 100)
    val numero = when {
        unidades >= 1_000_000 -> conUnDecimal(unidades, 1_000_000) + " M"
        unidades >= 10_000 -> conUnDecimal(unidades, 1_000) + " mil"
        else -> return formato(centavos).removeSuffix("${decimal}00")
    }
    return signo(centavos) + simbolo + numero
}

/** Separa los miles de un número escrito solo con dígitos. */
fun Moneda.conMiles(digitos: String): String =
    digitos.reversed().chunked(3).joinToString("$miles").reversed()

/**
 * Deja en [texto] solo lo que forma una cantidad: dígitos y, si [conDecimales], un separador con
 * hasta dos decimales. El separador queda siempre como punto.
 */
fun limpiarCantidad(texto: String, conDecimales: Boolean): String {
    val corte = if (conDecimales) texto.indexOfFirst { it == '.' || it == ',' } else -1
    val entero = (if (corte < 0) texto else texto.take(corte)).filter(Char::isDigit)
        .trimStart('0').take(MAX_DIGITOS)
    if (corte < 0) return entero.ifEmpty { if ('0' in texto) "0" else "" }
    return entero.ifEmpty { "0" } + "." + texto.drop(corte).filter(Char::isDigit).take(2)
}

/** Los centavos de una cantidad ya limpia, o 0 si está vacía. */
fun aCentavos(cantidad: String): Long {
    val entero = cantidad.substringBefore('.').ifEmpty { "0" }.toLong()
    return entero * 100 + cantidad.substringAfter('.', "").padEnd(2, '0').toLong()
}

/** Lo contrario de [aCentavos], para volver a editar una cantidad guardada. */
fun aCantidad(centavos: Long): String =
    "${centavos / 100}" + if (centavos % 100 == 0L) "" else ".${(centavos % 100).toString().padStart(2, '0')}"

/** Tope de dígitos enteros: deja sumar decenas de miles de movimientos sin desbordar un Long. */
private const val MAX_DIGITOS = 11

private fun signo(centavos: Long) = if (centavos < 0) "−" else ""

private fun Moneda.conUnDecimal(unidades: Long, divisor: Long): String {
    val decimas = (unidades * 10 + divisor / 2) / divisor
    val entero = conMiles("${decimas / 10}")
    return if (decimas % 10 == 0L) entero else "$entero$decimal${decimas % 10}"
}
