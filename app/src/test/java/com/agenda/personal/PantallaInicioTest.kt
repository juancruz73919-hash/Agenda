package com.agenda.personal

import android.app.KeyguardManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.Aporte
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Cuenta
import com.agenda.personal.datos.Deuda
import com.agenda.personal.datos.MetaAhorro
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.datos.TimerSession
import com.agenda.personal.datos.TipoMovimiento
import com.agenda.personal.ui.Modulo
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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
class PantallaInicioTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()

    private fun crearActividad(): Long {
        var id = 0L
        pantalla.runOnUiThread {
            val regla = Regla(hoy, DayOfWeek.entries.toSet(), 0, 0)
            id = app.actividades.guardar(Actividad(0, "Programar", ColorEvento.AZUL, null, hoy, listOf(regla)))
        }
        return id
    }

    private fun tocar(texto: String) = pantalla.onNodeWithText(texto).performClick()

    private fun tocarAbajo(texto: String) = pantalla.onNodeWithText(texto).performScrollTo().performClick()

    @Test
    fun laMisionSeCumpleSeCambiaYSeQuita() {
        val id = crearActividad()
        pantalla.irA("Inicio")
        tocarAbajo("Misiones de la semana")
        pantalla.onNodeWithContentDescription("Nueva misión").performClick()
        pantalla.onNodeWithText("Al cumplirla cada semana: +30 XP.").assertIsDisplayed()
        pantalla.onNodeWithText("Cantidad").performTextReplacement("8")
        pantalla.onNodeWithText("Guardar").assertIsNotEnabled()
        tocar("Minutos")
        tocar("Guardar")
        pantalla.onNodeWithText("0 de 8 minutos").assertIsDisplayed()

        pantalla.runOnUiThread {
            val ahora = Instant.now()
            app.actividades.guardarSesion(TimerSession(0, id, hoy, ZoneId.systemDefault(), ahora, ahora, 600))
        }
        pantalla.onNodeWithText("Cumplida").assertIsDisplayed()
        pantalla.onNodeWithText("Misión cumplida en Programar: +1 XP").assertIsDisplayed()

        tocar("Programar")
        pantalla.onNodeWithContentDescription("Borrar").performClick()
        assertTrue(app.logros.misiones().isEmpty())
        pantalla.onNodeWithContentDescription("Cerrar").performClick()
        // El aviso de la misión cumplida tapa esa parte de la pantalla.
        pantalla.onNodeWithText("Niveles").performSemanticsAction(SemanticsActions.OnClick)
        tocar("Programar, nivel 1")
        pantalla.onNodeWithText("Racha actual").assertIsDisplayed()
        // Quitarla esta semana quita también su premio: quedan 10 por el tiempo y 21 por cumplir.
        pantalla.onNodeWithText("31 de 100 XP para el nivel 2").assertIsDisplayed()
    }

    @Test
    fun creaUnLogroPropioYLoConsigue() {
        pantalla.irA("Inicio")
        tocarAbajo("Logros y metas")
        pantalla.onNodeWithContentDescription("Nuevo logro").performClick()
        pantalla.onNodeWithText("Nombre").performTextInput("Correr una maratón")
        tocar("Lo anoto yo")
        pantalla.onNodeWithText("Cantidad").performTextInput("1")
        pantalla.onNodeWithText("Qué cuentas (libros, km…)").performScrollTo().performTextInput("maratón")
        pantalla.activityRule.scenario.recreate() // Girar el celular no pierde lo escrito.
        tocar("Guardar")
        pantalla.onNodeWithText("1 maratón").assertIsDisplayed()
        pantalla.onNodeWithText("0 de 1").assertIsDisplayed()

        tocar("Anotar avance")
        tocar("Guardar")
        pantalla.onNodeWithText("Conseguidos").assertIsDisplayed()
        pantalla.onNodeWithText("¡Logro conseguido: Correr una maratón!").assertIsDisplayed()

        // Borrar el avance lo devuelve a "En camino".
        tocar("Correr una maratón")
        pantalla.onNodeWithContentDescription("Borrar el avance de ${hoy.fechaCorta()}").performScrollTo().performClick()
        pantalla.onNodeWithContentDescription("Cerrar").performClick()
        pantalla.onNodeWithText("En camino").assertIsDisplayed()
        assertEquals(1, app.logros.logros().size)
    }

    private fun arriba(titulo: String) =
        pantalla.onNode(hasText(titulo) and !isSelectable()).fetchSemanticsNode().positionInRoot.y

    @Test
    fun losModulosVanDeADosSalvoElPersonaje() {
        assertTrue(arriba("Personaje") < arriba("Calendario"))
        assertEquals(arriba("Calendario"), arriba("Mi día"))
        assertTrue(arriba("Mi día") < arriba("Actividades"))
    }

    @Test
    @Config(fontScale = 1.3f)
    fun conLaLetraGrandeVanUnoDebajoDelOtro() {
        assertTrue(arriba("Calendario") < arriba("Mi día"))
    }

    private fun icono(nombre: String) = pantalla.onNodeWithContentDescription(nombre)

    @Test
    fun ocultaDestacaYConservaLoElegido() {
        pantalla.runOnUiThread { app.proyectos.guardar(Proyecto(nombre = "Tesis", color = ColorEvento.AZUL)) }
        assertTrue(arriba("Cuenta regresiva") < arriba("Calendario"))
        icono("Personalizar inicio").performClick()
        icono("Mostrar Niveles").performScrollTo().performClick()
        icono("Destacar Proyectos").performScrollTo().performClick()
        icono("Mostrar Proyectos").assertIsOn()
        icono("Cerrar").performClick()

        assertTrue(arriba("Proyectos") < arriba("Calendario"))
        assertTrue(arriba("Cuenta regresiva") < arriba("Calendario")) // Vuelve a su lugar.
        pantalla.onNodeWithText("Niveles").assertDoesNotExist()
        tocarAbajo("Ver 1 módulo oculto")
        tocarAbajo("Niveles")
        pantalla.onNodeWithText("Cómo se gana experiencia", substring = true).assertExists()

        val guardado = AjustesInicio(app).orden
        assertEquals(Modulo.PROYECTOS, guardado.destacado)
        assertEquals(setOf(Modulo.NIVELES), guardado.ocultos)
    }

    @Test
    fun laCuentaRegresivaSaleArribaYAhorroYDeudasAbrenSuSeccion() {
        pantalla.runOnUiThread {
            app.cuentas.guardar(Cuenta(titulo = "Viaje", fecha = hoy.plusDays(12), desde = hoy))
            app.cuentas.guardar(Cuenta(titulo = "Grado", fecha = hoy.plusDays(40), desde = hoy))
            app.finanzas.guardar(
                Movimiento(0, "s", 100_000_000, "Sueldo", app.finanzas.categorias().first(), hoy, 0),
            )
            app.finanzas.guardarMeta(MetaAhorro(nombre = "Bicicleta", centavos = 60_000_000))
            app.finanzas.guardarAporte(Aporte(0, "a", app.finanzas.metas().single().id, 20_000_000, hoy))
            app.finanzas.guardarDeuda(Deuda(sentido = SentidoDeuda.ME_DEBEN, persona = "Laura", centavos = 10_000_000, fecha = hoy))
        }
        pantalla.onNodeWithText("12 días").assertIsDisplayed()
        pantalla.onNodeWithText("40 días").assertIsDisplayed()
        // Lo prestado y lo apartado ya no están disponibles.
        pantalla.onNodeWithText("Saldo disponible: $700.000").assertExists()
        pantalla.onNodeWithText("Bicicleta: faltan $400.000").assertExists()
        pantalla.abrirDeInicio("Metas de ahorro")
        pantalla.onNodeWithContentDescription("Nueva meta").assertIsDisplayed()
        pantalla.onNodeWithText("Bicicleta").performClick()
        pantalla.abrirDeInicio("Deudas y préstamos") // La meta abierta no tapa la sección.
        pantalla.onNodeWithContentDescription("Nueva deuda").assertIsDisplayed()
        pantalla.onNodeWithText("Laura").assertIsDisplayed()
        pantalla.abrirDeInicio("Cuenta regresiva")
        pantalla.onNodeWithContentDescription("Nueva cuenta regresiva").assertIsDisplayed()
    }

    @Test
    fun arrastrarCambiaElOrden() {
        icono("Personalizar inicio").performClick()
        val alto = with(pantalla.density) { 56.dp.toPx() }
        // Varios pasos, como un dedo: la fila cambia de lugar a mitad del gesto y no lo pierde.
        icono("Mover Calendario").performTouchInput {
            down(center)
            repeat(12) { moveBy(Offset(0f, alto / 4)) }
            up()
        }
        pantalla.waitForIdle()
        val orden = app.ajustesInicio.orden.modulos
        assertTrue("$orden", orden.indexOf(Modulo.CALENDARIO) in 4..5)
        assertEquals(Modulo.CUENTAS, orden.first())
    }

    @Test
    fun arrastrarJuntoAlBordeDesplazaLaLista() {
        RuntimeEnvironment.setQualifiers("w411dp-h500dp-xhdpi")
        pantalla.activityRule.scenario.recreate()
        icono("Personalizar inicio").performClick()
        icono("Mover Calendario").assertIsDisplayed()
        pantalla.mainClock.autoAdvance = false
        val lejos = pantalla.onRoot().fetchSemanticsNode().size.height.toFloat()
        icono("Mover Calendario").performTouchInput {
            down(center)
            moveBy(Offset(0f, 60f))
            moveTo(Offset(center.x, lejos * 0.6f))
        }
        repeat(200) {
            pantalla.waitForIdle() // Con el reloj detenido, los cambios de estado no llegan solos.
            pantalla.mainClock.advanceTimeByFrame()
        }
        pantalla.onRoot().performTouchInput { up() }
        pantalla.mainClock.autoAdvance = true
        pantalla.waitForIdle()
        val orden = app.ajustesInicio.orden.modulos
        assertEquals("$orden", Modulo.CALENDARIO, orden.last())
    }

    @Test
    fun conElBloqueoNoMuestraNadaProtegido() {
        pantalla.runOnUiThread {
            val categoria = app.finanzas.categorias().first { it.tipo == TipoMovimiento.INGRESO }
            app.finanzas.guardar(
                Movimiento(0, "prueba", 5_000_000, "Beca", categoria, hoy, 600),
            )
        }
        pantalla.onNodeWithText("$50.000", substring = true).assertExists()
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        pantalla.runOnUiThread { app.bloqueo.alternar() }
        // Aunque se acabe de desbloquear: Inicio queda a la vista y en las capturas.
        pantalla.onNodeWithText("$50.000", substring = true).assertDoesNotExist()
        pantalla.onAllNodesWithText("Está protegido con tu huella.").assertCountEquals(6)
        pantalla.onNode(hasText("Finanzas") and !isSelectable()).performScrollTo().performClick()
        pantalla.onNodeWithContentDescription("Nuevo movimiento").assertIsDisplayed()
    }
}
