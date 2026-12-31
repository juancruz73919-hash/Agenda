package com.agenda.personal

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo

/** Toca una pestaña de la barra de abajo; en Inicio puede haber una tarjeta con el mismo nombre. */
fun SemanticsNodeInteractionsProvider.irA(pestana: String): SemanticsNodeInteraction =
    onNode(hasText(pestana) and isSelectable()).performClick()

/** Abre un módulo desde su tarjeta de Inicio, aunque esté más abajo de lo que cabe en la pantalla. */
fun SemanticsNodeInteractionsProvider.abrirDeInicio(tarjeta: String): SemanticsNodeInteraction {
    irA("Inicio")
    return onNode(hasText(tarjeta) and !isSelectable()).performScrollTo().performClick()
}
