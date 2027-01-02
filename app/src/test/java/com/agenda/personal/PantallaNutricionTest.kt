package com.agenda.personal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.agenda.personal.datos.ComidaFrecuente
import com.agenda.personal.datos.Ingrediente
import com.agenda.personal.datos.Medicion
import com.agenda.personal.datos.Medida
import com.agenda.personal.datos.Nutrientes
import com.agenda.personal.datos.TipoComida
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaNutricionTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()

    private fun nodo(texto: String, substring: Boolean = false) = pantalla.onNodeWithText(texto, substring)
    private fun tocar(texto: String) = nodo(texto).performScrollTo().performClick()
    private fun campo(texto: String) = pantalla.onNode(hasText(texto) and hasSetTextAction())
    private fun tocarIcono(nombre: String) = pantalla.onNodeWithContentDescription(nombre).performClick()

    private fun abrirComidas() {
        pantalla.abrirDeInicio("Salud y bienestar")
        tocar("Alimentación")
    }

    private fun agregar(alimento: String, gramos: String) {
        tocar("Agregar alimento")
        campo("Buscar alimento").performTextInput(alimento)
        pantalla.onNode(hasText(alimento) and !hasSetTextAction()).performClick()
        campo("Cuántos gramos").performTextReplacement(gramos)
        nodo("Agregar").performClick()
    }

    @Test
    fun anotaDoscientosCincuentaGramosYLoGuardaComoFrecuente() {
        abrirComidas()
        tocarIcono("Registrar comida")
        agregar("Arroz blanco cocido", "250")
        nodo("Total: 325 kcal").performScrollTo().assertIsDisplayed()
        agregar("Huevo cocido", "50")
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo agregado.
        nodo("Total: 403 kcal").performScrollTo().assertIsDisplayed()
        // Cambiar la cantidad de uno y quitar el otro.
        tocar("Arroz blanco cocido")
        campo("Cuántos gramos").performTextReplacement("100")
        nodo("Guardar").performClick()
        tocar("Huevo cocido")
        tocarIcono("Borrar")
        nodo("Total: 130 kcal").performScrollTo().assertIsDisplayed()
        tocar("Guardar también en comidas frecuentes")
        nodo("Guardar").performClick()
        nodo("130").assertIsDisplayed()
        assertEquals("Arroz blanco cocido", app.bienestar.comidas(hoy, hoy).single().nombre)
        // Con un toque, otra vez.
        tocar("Arroz blanco cocido · 130 kcal")
        assertEquals(2, app.bienestar.comidas(hoy, hoy).size)
        nodo("260").performScrollTo().assertIsDisplayed()
        tocar("Semana")
        nodo("Calorías por día").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun creaUnAlimentoConLosDatosDeUnaPorcion() {
        abrirComidas()
        tocarIcono("Registrar comida")
        tocar("Agregar alimento")
        campo("Buscar alimento").performTextInput("Galleta rara")
        nodo("Crear alimento").performClick()
        nodo("Guardar").assertIsNotEnabled()
        campo("Valores por cuántos gramos").performTextReplacement("30")
        campo("Calorías").performTextInput("150")
        campo("Proteína").performTextInput("40")
        nodo("Guardar").assertIsNotEnabled() // No caben 40 g de proteína en 30 g.
        campo("Proteína").performTextReplacement("3")
        nodo("Guardar").performClick()
        nodo("500 kcal por cada 100 g").assertIsDisplayed()
        campo("Cuántos gramos").performTextInput("60")
        nodo("300 kcal").assertIsDisplayed()
        nodo("Agregar").performClick()
        nodo("Guardar").performClick()
        nodo("300").assertIsDisplayed()
        assertEquals(Nutrientes(50_000, 1_000), app.bienestar.alimentos().single().por100)
        tocar("Calorías de los alimentos")
        nodo("Galleta rara").performClick()
        nodo("Editar alimento").performClick()
        campo("Nombre").performTextReplacement("Galleta")
        nodo("Guardar").performClick()
        assertEquals("Galleta", app.bienestar.alimentos().single().nombre)
    }

    @Test
    fun consultaLasCaloriasDeUnAlimento() {
        abrirComidas()
        tocar("Calorías de los alimentos")
        pantalla.onNode(hasScrollToNodeAction()).assertExists()
        campo("Buscar alimento").performTextInput("banano")
        nodo("89 kcal por cada 100 g").assertIsDisplayed()
        nodo("Banano").performClick()
        campo("Cuántos gramos").performTextReplacement("120")
        nodo("107 kcal").assertIsDisplayed()
        assertEquals(0, app.bienestar.comidas(hoy, hoy).size)
    }

    @Test
    fun calculaLaMetaConLasMedidas() {
        pantalla.runOnUiThread {
            app.bienestar.guardar(Medicion(dia = hoy, valores = mapOf(Medida.PESO to 7_000, Medida.ALTURA to 17_500)))
        }
        abrirComidas()
        tocar("Meta de calorías")
        campo("Calorías al día").performTextInput("800")
        nodo("Guardar").assertIsNotEnabled()
        tocar("Hombre")
        campo("Año en que naciste").performTextInput("${hoy.year - 25}")
        tocar("3 a 5 días por semana")
        nodo("Completa todos los datos para ver la sugerencia.").assertExists()
        tocar("Mantener")
        nodo("Sugerencia: 2.600 kcal al día").performScrollTo().assertIsDisplayed()
        tocar("Usar esta meta")
        nodo("Guardar").performClick()
        nodo("Te quedan 2.600 kcal para tu meta").assertIsDisplayed()
        assertEquals(2_600, app.bienestar.ajustes().objetivoKcal)
    }

    @Test
    fun editaUnaFrecuenteYLaAnotaEnAyer() {
        pantalla.runOnUiThread {
            app.bienestar.guardar(
                ComidaFrecuente(
                    nombre = "Mi cena", tipo = TipoComida.CENA,
                    ingredientes = listOf(Ingrediente("Arepa", 100, Nutrientes(20_000))),
                ),
            )
        }
        abrirComidas()
        tocar("Comidas frecuentes")
        tocar("Mi cena")
        tocar("Arepa")
        campo("Cuántos gramos").performTextReplacement("150")
        nodo("Guardar").performClick()
        nodo("Guardar").performClick()
        tocarIcono("Cerrar")
        tocarIcono("Anterior")
        tocar("Mi cena · 300 kcal")
        val anotada = app.bienestar.comidas(hoy.minusDays(1), hoy.minusDays(1)).single()
        assertEquals(19 * 60, anotada.minuto)
        nodo("Cena · 7pm").performScrollTo().assertIsDisplayed()
    }
}
