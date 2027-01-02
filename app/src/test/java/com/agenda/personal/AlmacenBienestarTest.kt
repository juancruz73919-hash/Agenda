package com.agenda.personal

import com.agenda.personal.datos.Adjuntos
import com.agenda.personal.datos.Agua
import com.agenda.personal.datos.AjustesBienestar
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.Animo
import com.agenda.personal.datos.BaseBienestar
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Comida
import com.agenda.personal.datos.Medicion
import com.agenda.personal.datos.Medida
import com.agenda.personal.datos.OrigenPasos
import com.agenda.personal.datos.Recordatorio
import com.agenda.personal.datos.Sueno
import com.agenda.personal.datos.TipoComida
import com.agenda.personal.datos.TipoRecordatorio
import com.agenda.personal.datos.TipoRegistro
import com.agenda.personal.datos.TramoDePasos
import com.agenda.personal.datos.UnidadAgua
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipInputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlmacenBienestarTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base = BaseBienestar(contexto)
    private val fotos = Adjuntos(contexto, "comidas")
    private val almacen = AlmacenBienestar(base, fotos)
    private val zona = ZoneId.of("America/Bogota")
    private val dia = LocalDate.of(2026, 6, 1)

    private fun sueno(despertar: LocalDate, acostarse: Int, levantarse: Int) =
        suenoDe(despertar, acostarse, levantarse, zona)!!.let { (inicio, fin) -> Sueno(0, zona, inicio, fin, 4, "Bien") }

    private fun foto(nombre: String) = fotos.guardar(nombre.byteInputStream(), nombre, "image/jpeg")

    @After
    fun cerrar() = base.close()

    @Test
    fun elSuenoSeGuardaEnElDiaDelDespertarYNoSeCruza() {
        almacen.guardar(sueno(dia, 1380, 420))
        val guardado = almacen.suenos(dia, dia).single()
        assertEquals(sueno(dia, 1380, 420).copy(id = guardado.id), guardado)
        assertTrue(almacen.suenos(dia.minusDays(1), dia.minusDays(1)).isEmpty())
        assertTrue(almacen.seCruza(sueno(dia, 400, 500)))
        assertFalse(almacen.seCruza(sueno(dia, 420, 500))) // Empieza justo al terminar el otro.
        assertFalse(almacen.seCruza(guardado)) // Consigo mismo no.
        almacen.guardar(guardado.copy(calidad = null))
        assertNull(almacen.suenos(dia, dia).single().calidad)
        almacen.borrarSueno(guardado.id)
        assertEquals(0, almacen.cuantos(TipoRegistro.SUENO))
    }

    @Test
    fun hayUnAnimoPorDia() {
        almacen.guardar(Animo(dia, 100, "Vacaciones"))
        almacen.guardar(Animo(dia, 25))
        assertEquals(listOf(Animo(dia, 25)), almacen.animos(dia, dia))
    }

    @Test
    fun quitarUnaFotoOBorrarLaComidaBorraElArchivo() {
        val una = foto("una.jpg")
        val otra = foto("otra.jpg")
        almacen.guardar(Comida(0, dia, 780, TipoComida.ALMUERZO, "Sopa", fotos = listOf(una, otra)))
        val comida = almacen.comidas(dia, dia).single()
        assertEquals(listOf(una, otra), comida.fotos)
        almacen.guardar(comida.copy(nombre = "Sopa de pollo", fotos = listOf(otra)))
        assertFalse(fotos.archivo(una).exists())
        assertTrue(fotos.archivo(otra).exists())
        almacen.borrarComida(comida.id)
        assertFalse(fotos.archivo(otra).exists())
    }

    @Test
    fun lasMedidasSonOpcionales() {
        almacen.guardar(Medicion(0, dia, mapOf(Medida.PESO to 7050, Medida.BRAZO to 3000)))
        val guardada = almacen.mediciones(dia, dia).single()
        almacen.guardar(guardada.copy(valores = mapOf(Medida.PESO to 7000)))
        assertEquals(mapOf(Medida.PESO to 7000), almacen.mediciones(dia, dia).single().valores)
    }

    @Test
    fun losAjustesYRecordatoriosSeConservan() {
        assertEquals(AjustesBienestar(), almacen.ajustes())
        val nuevos = AjustesBienestar(UnidadAgua.ONZAS, 300, 2500, listOf("Mal", "Así así", "Bien"), false, true, false, 6000, true, true)
        almacen.guardar(nuevos)
        assertEquals(nuevos, almacen.ajustes())

        assertTrue(almacen.recordatorios().none { it.activo })
        assertTrue(almacen.configurados().isEmpty())
        val agua = Recordatorio(TipoRecordatorio.AGUA, true, 540, 1080, 90, setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY))
        almacen.guardar(agua)
        assertEquals(agua, almacen.recordatorios().first { it.tipo == TipoRecordatorio.AGUA })
        assertEquals(TipoRecordatorio.entries, almacen.recordatorios().map { it.tipo })
    }

    private fun llenar() {
        almacen.guardar(sueno(dia, 1380, 420))
        almacen.guardar(Agua(0, dia, 480, 250))
        almacen.guardar(
            Comida(0, dia, 780, TipoComida.ALMUERZO, "Arroz; \"mixto\"", "Con\nensalada", fotos = listOf(foto("a.jpg"))),
        )
        almacen.guardar(Animo(dia, 75))
        almacen.guardar(Medicion(0, dia, mapOf(Medida.PESO to 7050)))
        almacen.guardarPasos(OrigenPasos.CELULAR, listOf(TramoDePasos(1, dia, 300), TramoDePasos(2, dia, 200)))
    }

    @Test
    fun borraPorTipoOTodo() {
        llenar()
        almacen.borrarTodo(setOf(TipoRegistro.AGUA))
        assertEquals(listOf(1, 0, 1, 1, 1, 1), TipoRegistro.entries.map(almacen::cuantos))
        val archivo = fotos.archivo(almacen.comidas(dia, dia).single().fotos.single())
        assertTrue(archivo.exists())
        almacen.borrarTodo(TipoRegistro.entries.toSet())
        assertTrue(TipoRegistro.entries.all { almacen.cuantos(it) == 0 })
        assertFalse(archivo.exists())
        llenar() // Se puede volver a empezar, también con fotos.
        assertEquals(1, almacen.comidas(dia, dia).single().fotos.size)
    }

    @Test
    fun exportaTablasYFotos() {
        llenar()
        val salida = ByteArrayOutputStream()
        almacen.exportar(salida)
        val archivos = HashMap<String, String>()
        ZipInputStream(salida.toByteArray().inputStream()).use { zip ->
            while (true) archivos[(zip.nextEntry ?: break).name] = zip.readBytes().decodeToString()
        }
        assertEquals(10, archivos.size)
        assertTrue(archivos.getValue("sueno.csv").contains("2026-06-01;2026-05-31 23:00;2026-06-01 07:00;480;4;Bien\r\n"))
        assertTrue(archivos.getValue("agua.csv").contains("2026-06-01;08:00;250\r\n"))
        assertTrue(archivos.getValue("comidas.csv").contains("almuerzo;\"Arroz; \"\"mixto\"\"\";\"Con\nensalada\";"))
        assertTrue(archivos.getValue("animo.csv").contains("2026-06-01;75;Bien;\r\n"))
        assertTrue(archivos.getValue("medidas.csv").contains("2026-06-01;70,5;;;;;;;\r\n"))
        assertTrue(archivos.getValue("pasos.csv").contains("2026-06-01;500\r\n"))
        assertEquals("a.jpg", archivos.entries.single { it.key.startsWith("fotos/") }.value)
    }

    @Test
    fun vacioTambienSeExporta() {
        val salida = ByteArrayOutputStream()
        almacen.exportar(salida)
        assertTrue(salida.size() > 0)
    }

    /** Si alguien mueve los datos o cambia los nombres, la copia en la nube volvería a llevárselos. */
    @Test
    fun losDatosDeSaludNoVanALaCopiaEnLaNube() {
        almacen.guardar(Agua(0, dia, 480, 250))
        assertEquals("bienestar.db", File(base.readableDatabase.path).name)
        BaseDatos(contexto).use { agenda ->
            val tablas = agenda.readableDatabase.rawQuery("SELECT name FROM sqlite_master WHERE name IN ('agua', 'sueno', 'animo')", null)
            assertEquals(0, tablas.use { it.count })
        }
        for (recurso in listOf(R.xml.copia_de_seguridad, R.xml.copia_de_seguridad_anterior)) {
            val excluidos = HashSet<String>()
            contexto.resources.getXml(recurso).use { xml ->
                while (xml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                    if (xml.name == "exclude" && xml.eventType == org.xmlpull.v1.XmlPullParser.START_TAG) {
                        excluidos += xml.getAttributeValue(null, "domain") + ":" + xml.getAttributeValue(null, "path")
                    }
                }
            }
            assertTrue(
                excluidos.containsAll(
                    listOf("database:bienestar.db", "database:bienestar.db-journal", "database:bienestar.db-wal", "file:comidas/"),
                ),
            )
        }
    }
}
