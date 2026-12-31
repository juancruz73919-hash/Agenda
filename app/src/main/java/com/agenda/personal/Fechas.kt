package com.agenda.personal

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val formatoFecha =
    DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es"))

private val meses =
    listOf("Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct", "Nov", "Dic")

private val diasCortos = listOf("LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB", "DOM")

/** Devuelve la fecha en español, por ejemplo "Jueves 31 de diciembre de 2026". */
fun LocalDate.enEspanol(): String =
    format(formatoFecha).replaceFirstChar { it.uppercase() }

/** Mes abreviado y año, por ejemplo "Ene 2026". */
fun LocalDate.mesCorto(): String = "${meses[monthValue - 1]} $year"

/** Día de la semana abreviado, por ejemplo "MIÉ". */
fun LocalDate.diaCorto(): String = diasCortos[dayOfWeek.value - 1]

/** El domingo con el que empieza la semana de esta fecha. */
fun LocalDate.inicioDeSemana(): LocalDate =
    with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))

/** Hora de un minuto del día, por ejemplo "7am" o "12:30pm". */
fun horaCorta(minuto: Int): String = horaSinSufijo(minuto) + sufijo(minuto)

/** Rango de horas, por ejemplo "9 – 10:30am" u "11am – 1pm". */
fun rangoCorto(inicio: Int, fin: Int): String {
    val primera = if (sufijo(inicio) == sufijo(fin)) horaSinSufijo(inicio) else horaCorta(inicio)
    return "$primera – ${horaCorta(fin)}"
}

private fun sufijo(minuto: Int) = if (minuto / 60 % 24 < 12) "am" else "pm"

private fun horaSinSufijo(minuto: Int): String {
    val hora = (minuto / 60 % 12).let { if (it == 0) 12 else it }
    val resto = minuto % 60
    return if (resto == 0) "$hora" else "$hora:${resto.toString().padStart(2, '0')}"
}
