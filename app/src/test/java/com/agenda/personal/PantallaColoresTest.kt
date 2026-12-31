package com.agenda.personal

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.agenda.personal.datos.Apariencia
import com.agenda.personal.datos.Paleta
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaColoresTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp

    @Test
    fun laElegidaSeAplicaYSeGuarda() {
        pantalla.onNodeWithText("Más").performClick()
        pantalla.onNodeWithText("Paleta de colores").performScrollTo().performClick()
        pantalla.onNodeWithText("Azul noche").assertIsSelected()
        pantalla.onNodeWithText("Bosque").performClick()
        pantalla.onNodeWithText("Bosque").assertIsSelected()
        pantalla.onNodeWithText("Azul noche").assertIsNotSelected()
        assertEquals(Paleta.BOSQUE, Apariencia(app).paleta)

        pantalla.activityRule.scenario.recreate()
        pantalla.onNodeWithText("Bosque").assertIsSelected()
        pantalla.onNodeWithContentDescription("Cerrar").performClick()
        pantalla.onNodeWithText("Bosque").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun unaPaletaQueYaNoExisteVuelveALaPrimera() {
        app.getSharedPreferences("apariencia", Context.MODE_PRIVATE).edit().putString("paleta", "OTRA").commit()
        assertEquals(Paleta.AZUL, Apariencia(app).paleta)
    }
}
