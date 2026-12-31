package com.agenda.personal

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val formatoFecha =
    DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es"))

/** Devuelve la fecha en español, por ejemplo "Jueves 31 de diciembre de 2026". */
fun LocalDate.enEspanol(): String =
    format(formatoFecha).replaceFirstChar { it.uppercase() }
