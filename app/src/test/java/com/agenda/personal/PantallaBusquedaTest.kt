package com.agenda.personal

import android.app.KeyguardManager
import android.view.WindowManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.Alimento
import com.agenda.personal.datos.Animo
import com.agenda.personal.datos.Atributo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Comida
import com.agenda.personal.datos.ComidaFrecuente
import com.agenda.personal.datos.Cuenta
import com.agenda.personal.datos.Deuda
import com.agenda.personal.datos.Ejercicio
import com.agenda.personal.datos.EjercicioHecho
import com.agenda.personal.datos.Entrenamiento
import com.agenda.personal.datos.Evaluacion
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Ficha
import com.agenda.personal.datos.Frecuencia
import com.agenda.personal.datos.Habilidad
import com.agenda.personal.datos.Ingrediente
import com.agenda.personal.datos.Lista
import com.agenda.personal.datos.Logro
import com.agenda.personal.datos.Materia
import com.agenda.personal.datos.Mazo
import com.agenda.personal.datos.MedidaLogro
import com.agenda.personal.datos.MetaAhorro
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.Musculo
import com.agenda.personal.datos.Nota
import com.agenda.personal.datos.Nutrientes
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.Premio
import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.RegistroTiempo
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.Rutina
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.datos.Tarea
import com.agenda.personal.datos.Tema
import com.agenda.personal.datos.TipoComida
import com.agenda.personal.datos.TipoMovimiento
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PantallaBusquedaTest {
    @get:Rule
    val pantalla = createAndroidComposeRule<MainActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as AgendaApp
    private val hoy = LocalDate.now()
    private val ayer = hoy.minusDays(1)

    @Before
    fun llenar() {
        pantalla.runOnUiThread(::crearTodo)
    }

    private fun crearTodo() {
        app.eventos.guardar(Evento(titulo = "Parcial de física", fecha = hoy.plusDays(40), inicio = 480, fin = 600, notas = "Llevar calculadora"))
        app.actividades.guardar(
            Actividad(0, "Trotar", ColorEvento.VERDE, null, hoy, listOf(Regla(hoy, DayOfWeek.entries.toSet(), 0, 0))),
        )
        val zona = ZoneId.systemDefault()
        val seis = ayer.atTime(6, 0).atZone(zona).toInstant()
        app.registros.guardar(
            RegistroTiempo(nombre = "Ayudar a la mudanza", dia = ayer, zona = zona, startTime = seis, endTime = seis.plusSeconds(3600)),
        )
        val gasto = app.finanzas.categorias().first { it.tipo == TipoMovimiento.GASTO }
        app.finanzas.guardar(Movimiento(0, "a", 2_500_000, "Zapatos", gasto, ayer, 600))
        app.finanzas.guardarPagoFijo(
            PagoFijo(nombre = "Arriendo", centavos = 80_000_000, categoria = gasto, frecuencia = Frecuencia.MENSUAL, desde = hoy),
        )
        app.finanzas.guardarMeta(MetaAhorro(nombre = "Bicicleta", centavos = 60_000_000))
        app.finanzas.guardarDeuda(Deuda(sentido = SentidoDeuda.ME_DEBEN, persona = "Laura", centavos = 10_000_000, fecha = hoy))
        app.cuentas.guardar(Cuenta(titulo = "Viaje a Cartagena", fecha = hoy.plusDays(90), desde = hoy))
        val tesis = app.proyectos.guardar(Proyecto(nombre = "Tesis"))
        app.proyectos.guardarTarea(Tarea(proyectoId = tesis, nombre = "Encuestar vecinos"))
        app.rutinas.guardar(
            Rutina(nombre = "Mañana ligera", eventos = listOf(Evento(1, "Estirar", LocalDate.ofEpochDay(0), 360, 390))),
        )
        app.listas.agregar(app.listas.guardar(Lista(nombre = "Mercado")), "Lentejas")
        app.conocimiento.guardar(Nota(titulo = "Ideas sueltas", cuerpo = "Un **invernadero** en el balcón"))
        app.bienestar.guardar(Comida(dia = ayer, minuto = 720, tipo = TipoComida.ALMUERZO, nombre = "Ajiaco"))
        val quinua = Nutrientes(12_000, 440, 2_130, 190)
        app.bienestar.guardar(Alimento(nombre = "Quinua de la casa", por100 = quinua))
        app.bienestar.guardar(
            ComidaFrecuente(nombre = "Calentado", tipo = TipoComida.DESAYUNO, ingredientes = listOf(Ingrediente("Fríjoles", 100, quinua))),
        )
        app.bienestar.guardar(Animo(ayer, 75, "Mucha tranquilidad"))
        app.universidad.guardarMateria(Materia(nombre = "Óptica", creditos = 3, periodo = 20251))
        app.universidad.guardarEvaluacion(
            Evaluacion(materiaId = app.universidad.materias().single().id, nombre = "Informe del láser"),
        )
        app.idiomas.guardar(Tema(titulo = "Pasado progresivo", reglas = "was + ing"))
        app.logros.guardarLogro(Logro(nombre = "Maratón", medida = MedidaLogro.MANUAL, cantidad = 1, unidad = "carrera"))
        app.rpg.guardar(Habilidad(nombre = "Guitarra", icono = "🎸", color = ColorEvento.ROJO, costo = 100, aumento = 50))
        app.rpg.guardar(Atributo(nombre = "Paciencia", icono = "🧘"), emptySet())
        app.rpg.guardar(Premio(nombre = "Noche de cine", icono = "🎬", precio = 50))
        val zancadas = app.entrenamientos.guardar(Ejercicio(nombre = "Zancadas búlgaras", musculo = Musculo.PIERNAS))
        app.entrenamientos.guardar(
            Entrenamiento(
                nombre = "Día de pierna", actividadId = null, dia = ayer, zona = zona, inicio = seis, segundos = 3600,
                notas = "Rodilla sin molestias", ejercicios = listOf(EjercicioHecho(zancadas)),
            ),
        )
        val mazo = app.estudio.guardar(Mazo(nombre = "Biología celular"))
        app.estudio.guardar(listOf(Ficha(mazoId = mazo, pregunta = "¿Qué hace la **mitocondria**?", respuesta = "Fabrica el ATP")))
    }

    private fun buscar(texto: String) {
        pantalla.irA("Inicio")
        // Tocar Inicio no cierra un módulo que ya estuviera abierto.
        repeat(5) {
            if (pantalla.onAllNodes(hasText("Buscar en toda la agenda")).fetchSemanticsNodes().isEmpty()) {
                pantalla.runOnUiThread { pantalla.activity.onBackPressedDispatcher.onBackPressed() }
                pantalla.waitForIdle()
            }
        }
        pantalla.onNodeWithText("Buscar en toda la agenda").performClick()
        pantalla.onNode(hasSetTextAction()).performTextReplacement(texto)
    }

    private fun resultado(texto: String) = hasText(texto) and !hasSetTextAction()

    private fun abrir(busqueda: String, resultado: String) {
        buscar(busqueda)
        pantalla.waitUntilAtLeastOneExists(resultado(resultado), 10_000)
        pantalla.onAllNodes(resultado(resultado))[0].performClick()
    }

    private fun seVe(texto: String) = pantalla.onAllNodes(hasText(texto, substring = true))[0].assertExists()

    private fun icono(nombre: String) = pantalla.onNodeWithContentDescription(nombre)

    @Test
    fun cadaResultadoAbreLoSuyo() {
        abrir("calculadora", "Parcial de física")
        pantalla.onNode(hasSetTextAction() and hasText("Parcial de física")).assertIsDisplayed()
        abrir("trotar", "Trotar")
        seVe("Racha actual")
        abrir("mudanza", "Ayudar a la mudanza")
        seVe("6 – 7am")
        abrir("viaje", "Viaje a Cartagena")
        pantalla.onNode(hasSetTextAction() and hasText("Viaje a Cartagena")).assertExists()
        abrir("vecinos", "Encuestar vecinos")
        seVe("Tesis")
        abrir("laser", "Informe del láser")
        seVe("Óptica")
        abrir("estirar", "Mañana ligera")
        pantalla.onNode(hasSetTextAction() and hasText("Mañana ligera")).assertExists()
        abrir("lentejas", "Lentejas")
        seVe("Mercado")
        abrir("maraton", "Maratón")
        pantalla.onNode(hasSetTextAction() and hasText("Maratón")).assertExists()
        abrir("guitarra", "Guitarra")
        pantalla.onNode(hasSetTextAction() and hasText("Guitarra")).assertExists()
        abrir("paciencia", "Paciencia")
        pantalla.onNode(hasSetTextAction() and hasText("Paciencia")).assertExists()
        abrir("cine", "Noche de cine")
        pantalla.onNode(hasSetTextAction() and hasText("Noche de cine")).assertExists()
        abrir("progresivo", "Pasado progresivo")
        seVe("was + ing")
        abrir("because", "because")
        seVe("porque")
        abrir("bulgaras", "Zancadas búlgaras")
        seVe("Todavía no tiene series.")
        abrir("molestias", "Día de pierna")
        seVe("Rodilla sin molestias")
        seVe("Zancadas búlgaras")
        abrir("paleta", "Paleta de colores")
        icono("Cerrar").assertIsDisplayed()
    }

    @Test
    fun loProtegidoTambienSeAbre() {
        abrir("25.000", "Zapatos")
        pantalla.onNode(hasSetTextAction() and hasText("Zapatos")).assertIsDisplayed()
        abrir("arriendo", "Arriendo")
        pantalla.onNode(hasSetTextAction() and hasText("Arriendo")).assertExists()
        abrir("bici", "Bicicleta")
        seVe("Faltan")
        abrir("laura", "Laura")
        seVe("Registrar abono")
        abrir("invernadero", "Ideas sueltas")
        seVe("en el balcón")
        abrir("celular", "Biología celular")
        icono("Editar mazo").assertIsDisplayed()
        abrir("fabrica el atp", "¿Qué hace la mitocondria?")
        pantalla.onNode(hasSetTextAction() and hasText("Fabrica el ATP")).assertExists()
        abrir("ajiaco", "Ajiaco")
        icono("Registrar comida").assertIsDisplayed()
        seVe("Ajiaco")
        abrir("quinua", "Quinua de la casa")
        pantalla.onNode(hasText("120 kcal")).assertExists()
        seVe("Editar alimento")
        abrir("calentado", "Calentado")
        pantalla.onNode(hasSetTextAction() and hasText("Calentado")).assertExists()
        abrir("tranquilidad", "Estado de ánimo")
        seVe("Mucha tranquilidad")
    }

    @Test
    fun conElBloqueoCerradoNoMuestraNadaProtegido() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        pantalla.runOnUiThread { app.bloqueo.alternar() }
        fun esperar(texto: String) = pantalla.waitUntilAtLeastOneExists(resultado(texto), 10_000)
        fun noEsta(busqueda: String, texto: String) {
            pantalla.onNode(hasSetTextAction()).performTextReplacement(busqueda)
            pantalla.onNode(hasText("No hay nada con", substring = true)).assertIsDisplayed()
            pantalla.onNode(resultado(texto)).assertDoesNotExist()
        }
        buscar("zapatos")
        esperar("Zapatos")
        assertTrue(pantalla.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)

        pantalla.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        pantalla.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        pantalla.onNode(resultado("Zapatos")).assertDoesNotExist()
        pantalla.waitUntilAtLeastOneExists(hasText("No hay nada con", substring = true), 10_000)
        noEsta("25000", "Zapatos")
        noEsta("arriendo", "Arriendo")
        noEsta("bicicleta", "Bicicleta")
        noEsta("laura", "Laura")
        noEsta("ideas", "Ideas sueltas")
        noEsta("invernadero", "Ideas sueltas")
        noEsta("biologia", "Biología celular")
        noEsta("mitocondria", "¿Qué hace la mitocondria?")
        noEsta("fabrica el atp", "¿Qué hace la mitocondria?")
        noEsta("ajiaco", "Ajiaco")
        noEsta("tranquilidad", "Estado de ánimo")
        // Lo demás sí, y los módulos por su nombre.
        pantalla.onNode(hasSetTextAction()).performTextReplacement("vecinos")
        pantalla.onNode(resultado("Encuestar vecinos")).assertIsDisplayed()

        pantalla.onNodeWithText("Desbloquear").assertIsDisplayed()
        pantalla.onNode(hasSetTextAction()).performTextReplacement("zapatos")
        pantalla.runOnUiThread { app.bloqueo.abrir() }
        esperar("Zapatos")
    }

    @Test
    fun recuerdaLoBuscadoYMuestraMasAlPedirlo() {
        pantalla.runOnUiThread {
            repeat(7) { app.eventos.guardar(Evento(titulo = "Clase $it", fecha = hoy.plusDays(it.toLong()), inicio = 60, fin = 120)) }
        }
        buscar("clase")
        pantalla.waitUntilAtLeastOneExists(hasText("Ver los 7"), 10_000)
        pantalla.onNodeWithText("Clase 6").assertDoesNotExist()
        pantalla.onNodeWithText("Ver los 7").performClick()
        pantalla.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Clase 6"))
        icono("Cerrar").performClick()
        pantalla.onNodeWithText("Buscar en toda la agenda").performClick()
        pantalla.onNode(hasSetTextAction()).assertTextContains("clase")
        icono("Borrar la búsqueda").performClick()
        pantalla.onNodeWithText("Escribe al menos dos letras", substring = true).assertIsDisplayed()
        assertEquals(1, pantalla.onAllNodes(hasText("Buscar en toda la agenda")).fetchSemanticsNodes().size)
    }
}
