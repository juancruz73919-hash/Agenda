package com.agenda.personal

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import com.agenda.personal.datos.Entrenamiento
import com.agenda.personal.datos.TipoAviso
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Cada aviso de Inicio abre lo suyo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class AbrirAvisoSemanalTest {
    @get:Rule
    val pantalla = createEmptyComposeRule()

    private fun abrir(tipo: TipoAviso, seVe: String) {
        val intent = Intent(RuntimeEnvironment.getApplication(), MainActivity::class.java).putExtra(EXTRA_TIPO, tipo.name)
        ActivityScenario.launch<MainActivity>(intent).use { pantalla.onNodeWithText(seVe).assertIsDisplayed() }
    }

    @Test
    fun elSemanalAbreElResumen() = abrir(TipoAviso.SEMANA, "No hay nada registrado en esta semana.")

    @Test
    fun elDeBienestarSigueAbriendoElBienestar() = abrir(TipoAviso.BIENESTAR, "Salud y bienestar")

    @Test
    fun elDelDescansoAbreElEntrenamientoEnCurso() {
        val app = RuntimeEnvironment.getApplication() as AgendaApp
        app.entrenamientos.guardar(
            Entrenamiento(0, "Pierna", null, LocalDate.now(), ZoneId.systemDefault(), Instant.now()),
        )
        abrir(TipoAviso.DESCANSO, "Agrega el primer ejercicio para anotar sus series.")
    }
}
