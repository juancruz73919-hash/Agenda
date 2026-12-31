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

/** Fecha abreviada, por ejemplo "Jue 31 Dic 2026". */
fun LocalDate.fechaCorta(): String =
    "${diaCorto().lowercase().replaceFirstChar { it.uppercase() }} $dayOfMonth ${mesCorto()}"

/** Día de la semana abreviado, por ejemplo "MIÉ". */
fun LocalDate.diaCorto(): String = diasCortos[dayOfWeek.value - 1]

private val inicialesDias = listOf("L", "M", "X", "J", "V", "S", "D")

/** Inicial del día, por ejemplo "X" para el miércoles. */
fun DayOfWeek.inicial(): String = inicialesDias[value - 1]

/** Los días en el orden de la semana de la app, que empieza en domingo. */
val diasDeLaSemana: List<DayOfWeek> = List(7) { DayOfWeek.SUNDAY.plus(it.toLong()) }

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

/** Tiempo de un reloj en marcha, por ejemplo "25:03" o "1:05:03". */
fun formatoReloj(segundos: Long): String {
    fun dos(n: Long) = n.toString().padStart(2, '0')
    val horas = segundos / 3600
    val resto = "${segundos / 60 % 60}".let { if (horas > 0) it.padStart(2, '0') else it }
    return (if (horas > 0) "$horas:" else "") + "$resto:${dos(segundos % 60)}"
}

/** Duración para leer, por ejemplo "40 s", "25 min" o "1 h 5 min". */
fun duracionCorta(segundos: Long): String {
    val minutos = segundos / 60
    return when {
        segundos < 60 -> "$segundos s"
        minutos < 60 -> "$minutos min"
        minutos % 60 == 0L -> "${minutos / 60} h"
        else -> "${minutos / 60} h ${minutos % 60} min"
    }
}

private fun sufijo(minuto: Int) = if (minuto / 60 % 24 < 12) "am" else "pm"

private fun horaSinSufijo(minuto: Int): String {
    val hora = (minuto / 60 % 12).let { if (it == 0) 12 else it }
    val resto = minuto % 60
    return if (resto == 0) "$hora" else "$hora:${resto.toString().padStart(2, '0')}"
}
