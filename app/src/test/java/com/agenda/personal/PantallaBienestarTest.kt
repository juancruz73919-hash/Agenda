package com.agenda.personal

import android.app.KeyguardManager
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.agenda.personal.datos.Agua
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.datos.Comida
import com.agenda.personal.datos.Medida
import com.agenda.personal.datos.RegistroTiempo
import com.agenda.personal.datos.Sueno
import com.agenda.personal.datos.TipoAviso
import com.agenda.personal.datos.TipoComida
import com.agenda.personal.datos.TipoRecordatorio
import com.agenda.personal.datos.TipoRegistro
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaBienestarTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()
    private val ayer = hoy.minusDays(1)

    private fun nodo(texto: String, substring: Boolean = false) = pantalla.onNodeWithText(texto, substring)
    private fun tocar(texto: String) = nodo(texto).performScrollTo().performClick()
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()
    private fun conDatos(accion: () -> Unit) = pantalla.runOnUiThread(accion)

    private fun abrir() {
        pantalla.abrirDeInicio("Salud y bienestar")
    }

    private fun sueno(despertar: LocalDate): Sueno {
        val zona = ZoneId.systemDefault()
        val (inicio, fin) = suenoDe(despertar, 1380, 420, zona)!!
        return Sueno(0, zona, inicio, fin)
    }

    @Test
    fun registraAguaYAnimoDesdeElPanel() {
        abrir()
        nodo("0 vasos de 8 vasos").assertIsDisplayed()
        tocar("+ 1 vaso")
        tocar("+ 2 vasos")
        nodo("3 vasos de 8 vasos").assertIsDisplayed()
        assertEquals(750, app.bienestar.agua(hoy, hoy).sumOf { it.ml })
        tocar("Bien")
        nodo("Bien").assertIsSelected()
        assertEquals(75, app.bienestar.animos(hoy, hoy).single().valor)
        tocar("Semana")
        nodo("Evolución de los hábitos").performScrollTo().assertIsDisplayed()
        nodo("En promedio, bien").assertExists()
    }

    @Test
    fun registraElSuenoDeAyerYNoDosVecesLasMismasHoras() {
        abrir()
        tocarIcono("Anterior")
        tocar("Sueño")
        tocarIcono("Registrar sueño")
        nodo("Duración: 8 h").assertIsDisplayed()
        tocar("Muy bien")
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo escrito.
        nodo("Guardar").performClick()
        val guardado = app.bienestar.suenos(ayer, ayer).single()
        assertEquals(5, guardado.calidad)
        nodo("8 h · 10:30pm – 6:30am").assertIsDisplayed()
        tocarIcono("Registrar sueño")
        nodo("Ya registraste sueño en esas horas.").assertIsDisplayed()
        nodo("Guardar").assertIsNotEnabled()
        tocarIcono("Cerrar")
        tocar("8 h · 10:30pm – 6:30am")
        tocarIcono("Borrar")
        nodo("Borrar").performClick()
        assertEquals(0, app.bienestar.cuantos(TipoRegistro.SUENO))
    }

    @Test
    fun registraUnaComidaYMedidas() {
        abrir()
        tocarIcono("Anterior")
        tocar("Alimentación")
        tocarIcono("Registrar comida")
        tocar("Cena")
        nodo("Qué comiste (opcional)").performTextInput("Arepa con queso")
        nodo("Guardar").performClick()
        nodo("Arepa con queso").assertIsDisplayed()
        assertEquals(TipoComida.CENA, app.bienestar.comidas(ayer, ayer).single().tipo)
        tocarIcono("Cerrar")

        tocar("Peso y medidas")
        tocarIcono("Registrar medidas")
        nodo("Guardar").assertIsNotEnabled()
        nodo("Peso").performTextReplacement("0")
        nodo("Guardar").assertIsNotEnabled()
        pantalla.onNode(hasText("Peso") and hasSetTextAction()).performTextReplacement("70,5")
        nodo("Guardar").performClick()
        nodo("70,5 kg").assertIsDisplayed()
        nodo("Con otra medición verás cómo cambia.").assertIsDisplayed()
        assertEquals(mapOf(Medida.PESO to 7050), app.bienestar.mediciones(hoy, hoy).single().valores)
    }

    @Test
    fun elEjercicioDeLaAgendaApareceSolo() {
        conDatos {
            val inicio = ayer.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant()
            app.registros.guardar(
                RegistroTiempo(
                    nombre = "Nadar", categoria = CategoriaTiempo.EJERCICIO, dia = ayer, zona = ZoneId.systemDefault(),
                    startTime = inicio, endTime = inicio.plusSeconds(2700),
                ),
            )
        }
        abrir()
        tocarIcono("Anterior")
        nodo("Nadar").performScrollTo().assertIsDisplayed()
        tocar("Actividad física")
        nodo("8 – 8:45am · 45 min").performScrollTo().assertIsDisplayed()
        nodo("Días de ejercicio por semana").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cambiaElObjetivoLaEscalaYBorra() {
        conDatos { app.bienestar.guardar(Agua(0, hoy, 0, 500)) }
        abrir()
        tocar("Ajustes y privacidad")
        tocar("Objetivo de agua")
        tocar("Mililitros")
        nodo("Objetivo diario, en mililitros").performTextReplacement("50")
        nodo("Guardar").assertIsNotEnabled()
        nodo("Objetivo diario, en mililitros").performTextReplacement("1500")
        nodo("Guardar").performClick()
        nodo("1500 ml").assertIsDisplayed()
        tocar("Escala del ánimo")
        tocar("3")
        nodo("Opción 1").performTextReplacement("Genial")
        nodo("Guardar").performClick()
        nodo("Genial, Neutral, Mal").assertIsDisplayed()
        tocar("Agua (1)")
        nodo("Borrar").performClick()
        assertEquals(0, app.bienestar.cuantos(TipoRegistro.AGUA))
        nodo("Todavía no hay nada registrado.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun enciendeUnRecordatorioYSeVeEnLaCampana() {
        abrir()
        tocar("Recordatorios")
        tocar("Beber agua")
        nodo("Cada cuánto").performScrollTo().assertIsDisplayed()
        tocar("3 h")
        val agua = app.bienestar.configurados().single()
        assertEquals(TipoRecordatorio.AGUA, agua.tipo)
        assertEquals(180, agua.cada)
        tocarIcono("Cerrar")
        tocarIcono("Cerrar")
        tocarIcono("Notificaciones")
        nodo("Alarmas").performClick()
        nodo("Beber agua").assertIsDisplayed()
        nodo("8am – 8pm").assertIsDisplayed()
        nodo("Beber agua").performClick()
        nodo("Cada cuánto").assertIsDisplayed()
    }

    @Test
    fun elRecordatorioAbreElPanel() {
        pantalla.activityRule.scenario.onActivity { actividad ->
            val intent = Intent(actividad, MainActivity::class.java).putExtra(EXTRA_TIPO, TipoAviso.BIENESTAR.name)
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(actividad, intent)
        }
        nodo("0 vasos de 8 vasos").assertIsDisplayed()
    }

    @Test
    fun miDiaMuestraElSuenoYLasComidasYLlevaABienestar() {
        conDatos {
            app.bienestar.guardar(sueno(ayer))
            app.bienestar.guardar(Comida(0, ayer, 780, TipoComida.ALMUERZO, "Lentejas"))
        }
        pantalla.irA("Mi día")
        if (hoy.dayOfWeek == DayOfWeek.SUNDAY) tocarIcono("Semana anterior") // Deja el domingo; falta el sábado.
        pantalla.onNodeWithContentDescription(ayer.enEspanol(), substring = true).performClick()
        nodo("Lentejas").performScrollTo().assertIsDisplayed()
        pantalla.onAllNodesWithText("Sueño").onFirst().performScrollTo().performClick()
        nodo("8 h · 11pm – 7am").assertIsDisplayed()
        // Volver a Mi día y abrir la comida.
        pantalla.irA("Mi día")
        nodo("Lentejas").performScrollTo().performClick()
        nodo("Almuerzo · 1pm").assertIsDisplayed()
        conDatos { app.bienestar.guardar(app.bienestar.ajustes().copy(enMiDia = false)) }
        pantalla.irA("Mi día")
        nodo("Lentejas").assertDoesNotExist()
    }

    @Test
    fun conElBloqueoNoSeVeNadaFuera() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        conDatos {
            app.bienestar.guardar(Comida(0, hoy, 0, TipoComida.CENA, "Secreta"))
            app.bienestar.guardar(Agua(0, hoy, 0, 500))
            app.bloqueo.alternar()
            app.bloqueo.cerrar()
        }
        pantalla.irA("Mi día")
        nodo("Secreta").assertDoesNotExist()
        pantalla.irA("Inicio")
        nodo("Agua: 2 vasos de 8 vasos").assertDoesNotExist()
        tocar("Salud y bienestar")
        nodo("Desbloquear").assertIsDisplayed()
        pantalla.runOnUiThread { pantalla.activity.onBackPressedDispatcher.onBackPressed() }
        nodo("Proyectos").assertIsDisplayed()
        tocar("Salud y bienestar")
        conDatos { app.bloqueo.abrir() }
        nodo("2 vasos de 8 vasos").assertIsDisplayed()
        assertTrue(app.bloqueo.activo)
    }

    @Test
    fun cuentaLosPasosDelCelular() {
        val contador = ContadorDePrueba(permiso = true)
        val hora = hoy.atStartOfDay(ZoneId.systemDefault()).toInstant()
        contador.horas[hora] = 5230
        pantalla.runOnUiThread { app.pasosYSueno = PasosYSueno(app.bienestar, contador, SaludDePrueba(), MainScope()) }
        pantalla.activityRule.scenario.recreate()
        abrir()
        tocar("Contar mis pasos")
        tocar("Contar mis pasos")
        pantalla.waitForIdle()
        assertTrue(app.bienestar.ajustes().contarPasos)
        tocarIcono("Cerrar")
        nodo("5.230 de 8.000 pasos").assertIsDisplayed()
        tocar("Pasos")
        nodo("A 2.770 pasos de tu meta").assertIsDisplayed()
        tocar("Meta de pasos")
        nodo("Pasos al día").performTextReplacement("5000")
        nodo("Guardar").performClick()
        nodo("Llegaste a tu meta. ¡Bien!").assertIsDisplayed()
        tocar("Semana")
        nodo("Pasos por día").performScrollTo().assertIsDisplayed()
        nodo("1 de 1").assertIsDisplayed()
    }

    @Test
    fun sinPermisoExplicaQueHacer() {
        conDatos { app.bienestar.guardar(app.bienestar.ajustes().copy(contarPasos = true)) }
        pantalla.runOnUiThread {
            app.pasosYSueno = PasosYSueno(app.bienestar, ContadorDePrueba(permiso = false), SaludDePrueba(), MainScope())
        }
        pantalla.activityRule.scenario.recreate()
        abrir()
        tocar("Pasos")
        tocar("Pasos y sueño automáticos")
        nodo("Abrir los permisos").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun elSuenoDelRelojDiceDeDondeViene() {
        val salud = SaludDePrueba(setOf(PERMISO_SUENO)).apply { suenos = listOf(sueno(ayer).copy(externo = "a")) }
        conDatos { app.bienestar.guardar(app.bienestar.ajustes().copy(healthConnect = true)) }
        pantalla.runOnUiThread { app.pasosYSueno = PasosYSueno(app.bienestar, ContadorDePrueba(), salud, MainScope()) }
        pantalla.activityRule.scenario.recreate()
        abrir()
        tocarIcono("Anterior")
        tocar("Sueño")
        nodo("De Health Connect").assertExists()
        tocarIcono("Cerrar")
        tocar("Pasos")
        tocar("Pasos y sueño automáticos")
        nodo("Falta el permiso para leer: pasos.").performScrollTo().assertIsDisplayed()
        tocar("Desconectar")
        nodo("Conectar").assertExists()
        assertEquals(1, app.bienestar.cuantos(TipoRegistro.SUENO))
    }

    @Test
    fun laAlturaVaEnCentimetros() {
        abrir()
        tocar("Peso y medidas")
        tocarIcono("Registrar medidas")
        pantalla.onNode(hasText("Peso") and hasSetTextAction()).performTextReplacement("70")
        pantalla.onNode(hasText("Altura") and hasSetTextAction()).performTextReplacement("1,70")
        nodo("Escríbela en centímetros, por ejemplo 170.").assertExists()
        nodo("Guardar").assertIsNotEnabled()
        pantalla.onNode(hasText("Altura") and hasSetTextAction()).performTextReplacement("170")
        nodo("Guardar").performClick()
        nodo("Índice de masa corporal: 24,2", substring = true).assertExists()
    }
}
