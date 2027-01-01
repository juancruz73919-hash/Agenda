package com.agenda.personal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.EjercicioHecho
import com.agenda.personal.datos.Entrenamiento
import com.agenda.personal.datos.Habilidad
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.Serie
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaEntrenamientosTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()
    private fun tocarAbajo(texto: String) = pantalla.onNodeWithText(texto).performScrollTo().performClick()
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()
    private fun campo(ejercicio: String, etiqueta: String) =
        pantalla.onNode(hasContentDescription(ejercicio) and hasText(etiqueta) and hasSetTextAction())

    /** La actividad Gym, su habilidad y un entrenamiento de hace dos días con 60 kg × 10 en banca. */
    private fun preparar(): Long {
        var gym = 0L
        pantalla.runOnUiThread {
            val regla = Regla(hoy, DayOfWeek.entries.toSet(), 0, 0)
            gym = app.actividades.guardar(Actividad(0, "Gym", ColorEvento.ROJO, null, hoy, listOf(regla)))
            app.rpg.guardar(Habilidad(0, "Fuerza bruta", "💪", ColorEvento.ROJO, setOf(gym), emptySet(), 500, 50))
            val banca = app.entrenamientos.ejercicios().first().id
            val antes = Instant.now().minus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MILLIS)
            val zona = ZoneId.systemDefault()
            val id = app.entrenamientos.guardar(
                Entrenamiento(
                    0, "Pecho", gym, antes.atZone(zona).toLocalDate(), zona, antes, 3600,
                    ejercicios = listOf(EjercicioHecho(banca)),
                ),
            )
            app.entrenamientos.agregarSerie(id, banca, Serie(0, 60_000, 10))
        }
        return gym
    }

    @Test
    fun repiteUnEntrenamientoYUnRecordSubeLaHabilidad() {
        val gym = preparar()
        pantalla.abrirDeInicio("Entrenamientos")
        val antes = pantalla.runOnUiThread<Long> { experiencia(gym) }
        pantalla.onNode(hasText("Pecho") and !hasText("1 ejercicio · 1 serie")).performClick()
        pantalla.onNodeWithText("La última vez: 60 kg × 10").assertIsDisplayed()
        // Ya trae lo de la última vez: basta con cambiar el peso.
        campo("Press de banca", "Peso (kg)").performTextReplacement("62,5")
        tocarIcono("Agregar serie de Press de banca")
        pantalla.onNodeWithText("62,5 kg × 10").assertIsDisplayed()
        pantalla.onNodeWithText("🏆 Récord").assertIsDisplayed()
        pantalla.activityRule.scenario.recreate() // Girar el celular no cierra el entrenamiento.

        tocar("Terminar")
        pantalla.onNodeWithText("Sube 💪 Fuerza bruta", substring = true).assertIsDisplayed()
        tocar("Guardar")
        pantalla.onNodeWithText("🏆 1 récord").assertIsDisplayed()
        pantalla.onNodeWithText("Gym: +${XP_SERIE + XP_RECORD} XP por series y récords").assertIsDisplayed()
        // Además, un minuto y el día cumplido, el primero de la racha.
        assertEquals(antes + XP_SERIE + XP_RECORD + 1 + XP_DIA_CUMPLIDO + 1, experiencia(gym))
    }

    private fun experiencia(id: Long): Long {
        val extras = app.entrenamientos.run { HistorialGym(entrenamientos(), ejercicios()) }.experiencia()
        return app.actividades.run { Progreso(todas(), registros(), emptyList(), emptyList(), emptyMap(), hoy, extras) }
            .niveles.getValue(id).xp
    }

    @Test
    fun empiezaDeCeroConUnEjercicioPropio() {
        pantalla.abrirDeInicio("Entrenamientos")
        tocar("Empezar entrenamiento")
        tocar("Agregar ejercicio")
        pantalla.onNodeWithText("Buscar").performTextInput("aperturas")
        pantalla.onNodeWithText("No hay ninguno con ese nombre. Toca + para crearlo.").assertIsDisplayed()
        tocarIcono("Nuevo ejercicio")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        pantalla.onNodeWithText("Nombre").performTextInput("Aperturas")
        tocar("lb")
        tocar("Guardar")
        pantalla.onNodeWithText("Es la primera vez que lo anotas.").assertIsDisplayed()
        pantalla.onNodeWithContentDescription("Agregar serie de Aperturas").assertIsNotEnabled()
        campo("Aperturas", "Peso (lb)").performTextInput("25")
        campo("Aperturas", "Repeticiones").performTextInput("12")
        tocarIcono("Agregar serie de Aperturas")
        tocar("25 lb × 12")
        pantalla.onNode(hasText("Repeticiones") and hasSetTextAction()).performTextReplacement("15")
        tocar("Guardar")
        pantalla.onNodeWithText("25 lb × 15").assertIsDisplayed()

        tocarIcono("Cerrar")
        pantalla.onNodeWithText("En curso: Entrenamiento").assertIsDisplayed()
        tocar("Continuar")
        tocar("Terminar")
        pantalla.onNodeWithText("Cuántos minutos duró").performScrollTo().performTextReplacement("0")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        tocarIcono("Borrar")
        tocar("Borrar")
        assertTrue(app.entrenamientos.entrenamientos().isEmpty())
        pantalla.onNodeWithText("Empezar entrenamiento").assertIsDisplayed()
    }

    @Test
    fun anotarUnaSerieEmpiezaElDescanso() {
        preparar()
        pantalla.abrirDeInicio("Entrenamientos")
        pantalla.onNode(hasText("Pecho") and !hasText("1 ejercicio · 1 serie")).performClick()
        pantalla.onNodeWithText("Descansar 1:30").assertIsDisplayed()
        tocarIcono("Cambiar el descanso de Press de banca")
        repeat(2) { tocarIcono("Aumentar: Descanso") }
        pantalla.onNodeWithText("2:00").assertIsDisplayed()
        tocar("Guardar")
        tocarIcono("Agregar serie de Press de banca")
        assertEquals(120L, app.descanso.actual!!.total.seconds)
        tocar("+15 s")
        assertEquals(135L, app.descanso.actual!!.total.seconds)
        pantalla.irA("Calendario") // La barra sigue en las otras pestañas.
        tocarIcono("Saltar el descanso")
        assertNull(app.descanso.actual)

        pantalla.irA("Inicio")
        tocarIcono("Cambiar el descanso de Press de banca")
        tocar("Empezar solo al anotar una serie")
        tocar("Guardar")
        tocarIcono("Agregar serie de Press de banca")
        assertNull(app.descanso.actual)
        tocar("Descansar 2:00")
        pantalla.onNodeWithContentDescription("Saltar el descanso").assertIsDisplayed()
        tocar("Terminar")
        tocar("Guardar")
        assertNull(app.descanso.actual)
        pantalla.onNodeWithText("Descansar 2:00").assertDoesNotExist() // En uno terminado no hace falta.
    }

    @Test
    fun muestraLosRecordsDeUnEjercicio() {
        preparar()
        pantalla.abrirDeInicio("Entrenamientos")
        tocar("Ejercicios")
        pantalla.onNodeWithText("Mejor: 60 kg × 10").assertIsDisplayed()
        tocar("Press de banca")
        pantalla.onNodeWithText("Peso máximo").assertIsDisplayed()
        pantalla.onNodeWithText("80 kg").assertIsDisplayed()
        tocarIcono("Editar")
        pantalla.onNodeWithText("No se puede cambiar porque ya tiene series.").assertIsDisplayed()
        tocar("lb")
        tocar("Guardar")
        pantalla.onNodeWithText("132,28 lb").assertIsDisplayed()
    }

    @Test
    fun anotaUnoQueYaSeHizo() {
        val gym = preparar()
        pantalla.abrirDeInicio("Entrenamientos")
        tocar("Anotar uno que ya hice")
        pantalla.onNodeWithText("Nombre").performTextReplacement("Pierna")
        tocar("Guardar")
        pantalla.onNodeWithText("Agrega el primer ejercicio para anotar sus series.").assertIsDisplayed()
        assertEquals(2, app.actividades.registros().getValue(gym).sumOf { it.sesiones.size })
        tocar("Continuar") // La hora entrenada subió el nivel general.
        tocarIcono("Cerrar")
        tocarAbajo("Anotar uno que ya hice")
        pantalla.onNodeWithText("Cuántos minutos duró").performScrollTo().performTextReplacement("200")
        pantalla.onNodeWithText("Esa hora todavía no ha llegado.").assertExists()
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
    }
}
