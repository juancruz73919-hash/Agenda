package com.agenda.personal

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.performClick

/** Toca una pestaña de la barra de abajo; en Inicio puede haber una tarjeta con el mismo nombre. */
fun SemanticsNodeInteractionsProvider.irA(pestana: String): SemanticsNodeInteraction =
    onNode(hasText(pestana) and isSelectable()).performClick()
