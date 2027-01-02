package com.agenda.personal

import com.agenda.personal.datos.ALIMENTOS_INCLUIDOS
import com.agenda.personal.datos.Adjuntos
import com.agenda.personal.datos.Alimento
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.BaseBienestar
import com.agenda.personal.datos.Comida
import com.agenda.personal.datos.ComidaFrecuente
import com.agenda.personal.datos.FinDeMeta
import com.agenda.personal.datos.Ingrediente
import com.agenda.personal.datos.NivelActividad
import com.agenda.personal.datos.Nutrientes
import com.agenda.personal.datos.PerfilCalorias
import com.agenda.personal.datos.Sexo
import com.agenda.personal.datos.TipoComida
import com.agenda.personal.datos.TipoRegistro
import com.agenda.personal.datos.total
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class NutricionTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base = BaseBienestar(contexto)
    private val almacen = AlmacenBienestar(base, Adjuntos(contexto, "comidas"))
    private val dia = LocalDate.of(2027, 1, 1)
    private val arroz = ALIMENTOS_INCLUIDOS.single { it.nombre == "Arroz blanco cocido" }

    private fun de(alimento: Alimento, gramos: Int) = Ingrediente(alimento.nombre, gramos, alimento.por100)

    private fun comida(vararg suyos: Ingrediente, fecha: LocalDate = dia) =
        Comida(dia = fecha, minuto = 780, tipo = TipoComida.ALMUERZO, nombre = "Almuerzo", ingredientes = suyos.toList())

    @After
    fun cerrar() = base.close()

    @Test
    fun doscientosCincuentaGramosDeArroz() {
        val aporte = de(arroz, 250).aporte
        assertEquals("325 kcal", enKcal(aporte.kcal))
        assertEquals("6,8 g", enGramos(aporte.proteina))
        assertEquals("70,5 g", enGramos(aporte.carbohidratos))
    }

    /** Un dato mal copiado se nota: las calorías salen casi todas de los macronutrientes. */
    @Test
    fun laListaIncluidaEsCoherente() {
        assertTrue(ALIMENTOS_INCLUIDOS.size > 200)
        assertEquals(ALIMENTOS_INCLUIDOS.size, ALIMENTOS_INCLUIDOS.distinctBy { it.nombre }.size)
        // El alcohol también tiene calorías, y el ácido del limón cuenta como carbohidrato.
        val aparte = listOf("Cerveza", "Chicha", "Vino", "Whisky", "Limón")
        ALIMENTOS_INCLUIDOS.filter { uno -> aparte.none { uno.nombre.startsWith(it) } }.forEach {
            val (kcal, proteina, carbohidratos, grasa) = it.por100
            val esperadas = proteina * 4 + carbohidratos * 4 + grasa * 9
            assertEquals(it.nombre, esperadas.toDouble(), kcal.toDouble(), maxOf(2_000.0, kcal * 0.17))
            assertTrue(it.nombre, proteina + carbohidratos + grasa <= 10_100)
        }
    }

    @Test
    fun buscaSinTildesYPrimeroLoQueEmpiezaAsi() {
        assertEquals("Plátano cocido", ALIMENTOS_INCLUIDOS.buscar("platano").first().nombre)
        assertTrue(ALIMENTOS_INCLUIDOS.buscar("pollo asada").any { it.nombre == "Pechuga de pollo asada, sin piel" })
        assertEquals("Sandía (patilla)", ALIMENTOS_INCLUIDOS.buscar("patilla").first().nombre)
        assertEquals("Almojábana bogotana", ALIMENTOS_INCLUIDOS.buscar("almojabana").first().nombre)
        assertTrue(ALIMENTOS_INCLUIDOS.buscar("xyz").isEmpty())
    }

    @Test
    fun laComidaConservaSusValoresAunqueCambieElAlimento() {
        val mio = almacen.guardar(Alimento(nombre = "Pan de la tienda", por100 = Nutrientes(30_000, 900, 5_500, 400)))
        almacen.guardar(comida(de(mio, 50), de(arroz, 100)))
        almacen.guardar(mio.copy(por100 = Nutrientes(10_000)))
        almacen.borrarAlimento(mio.id)
        val guardada = almacen.comidas(dia, dia).single()
        assertEquals(listOf(de(mio, 50), de(arroz, 100)), guardada.ingredientes)
        assertEquals(15_000 + 13_000, guardada.ingredientes.total().kcal)
        assertTrue(almacen.alimentos().isEmpty())
        almacen.guardar(guardada.copy(ingredientes = listOf(de(arroz, 200))))
        assertEquals(26_000, almacen.comidas(dia, dia).nutrientesPorDia().getValue(dia).kcal)
        almacen.borrarTodo(setOf(TipoRegistro.COMIDAS))
        assertTrue(almacen.recientes().isEmpty())
    }

    @Test
    fun elPromedioSoloCuentaDiasConAlimentos() {
        val comidas = listOf(
            comida(de(arroz, 100)), comida(de(arroz, 300), fecha = dia.plusDays(1)), comida(fecha = dia.plusDays(2)),
        )
        assertEquals(26_000, comidas.nutrientesPorDia().promedio()?.kcal)
        assertNull(emptyList<Comida>().nutrientesPorDia().promedio())
    }

    @Test
    fun losRecientesSalenUnaVezConSuUltimaCantidad() {
        val huevo = ALIMENTOS_INCLUIDOS.single { it.nombre == "Huevo cocido" }
        almacen.guardar(comida(de(arroz, 100)))
        almacen.guardar(comida(de(huevo, 50)))
        almacen.guardar(comida(de(arroz, 250)))
        assertEquals(listOf(de(arroz, 250), de(huevo, 50)), almacen.recientes())
    }

    @Test
    fun unaFrecuenteConElMismoNombreReemplazaLaAnterior() {
        almacen.guardar(ComidaFrecuente(nombre = "Mi desayuno", tipo = TipoComida.DESAYUNO, ingredientes = listOf(de(arroz, 100))))
        almacen.guardar(ComidaFrecuente(nombre = "mi desayuno", tipo = TipoComida.CENA, ingredientes = listOf(de(arroz, 300))))
        val una = almacen.frecuentes().single()
        assertEquals(TipoComida.CENA, una.tipo)
        assertEquals(listOf(de(arroz, 300)), una.ingredientes)
        assertTrue(almacen.recientes().isEmpty()) // Guardarla no es comérsela.
        almacen.borrarFrecuente(una.id)
        assertTrue(almacen.frecuentes().isEmpty())
    }

    @Test
    fun sugiereLaMetaConLaFormulaDeMifflin() {
        fun meta(
            sexo: Sexo, fin: FinDeMeta, edad: Int = 25, peso: Int = 7_000, altura: Int = 17_500,
            actividad: NivelActividad = NivelActividad.MODERADA,
        ) = sugerirMeta(sexo, edad, peso, altura, actividad, fin)
        // En reposo: 700 + 1093,75 - 125 + 5 = 1673,75.
        assertEquals(SugerenciaDeMeta.Meta(2_600), meta(Sexo.HOMBRE, FinDeMeta.MANTENER))
        assertEquals(SugerenciaDeMeta.Meta(2_200), meta(Sexo.HOMBRE, FinDeMeta.BAJAR))
        assertEquals(SugerenciaDeMeta.Meta(2_850), meta(Sexo.HOMBRE, FinDeMeta.SUBIR))
        assertEquals(SugerenciaDeMeta.Meta(2_350), meta(Sexo.MUJER, FinDeMeta.MANTENER))
        assertEquals(SugerenciaDeMeta.Menor, meta(Sexo.HOMBRE, FinDeMeta.SUBIR, edad = 17))
        assertEquals(SugerenciaDeMeta.PesoBajo, meta(Sexo.MUJER, FinDeMeta.BAJAR, peso = 5_000))
        // Nunca por debajo de lo que se puede escribir a mano.
        assertEquals(
            SugerenciaDeMeta.Meta(1_200),
            meta(Sexo.MUJER, FinDeMeta.BAJAR, edad = 70, peso = 4_500, altura = 14_500, actividad = NivelActividad.POCA),
        )
    }

    @Test
    fun laMetaYElPerfilSeGuardanYSePuedenQuitar() {
        assertNull(almacen.ajustes().objetivoKcal)
        val perfil = PerfilCalorias(Sexo.HOMBRE, 2001, NivelActividad.ALTA, FinDeMeta.SUBIR)
        almacen.guardar(almacen.ajustes().copy(objetivoKcal = 2_500, perfil = perfil))
        assertEquals(2_500, almacen.ajustes().objetivoKcal)
        assertEquals(perfil, almacen.ajustes().perfil)
        almacen.guardar(almacen.ajustes().copy(objetivoKcal = null, perfil = PerfilCalorias()))
        assertNull(almacen.ajustes().objetivoKcal)
        assertEquals(PerfilCalorias(), almacen.ajustes().perfil)
    }

    /** La base como la dejaba la versión 0.40.0. */
    @Test
    fun actualizarConservaLasComidas() {
        almacen.guardar(comida().copy(notas = "Antes"))
        base.writableDatabase.volverABienestar2()
        base.close()
        val nueva = BaseBienestar(contexto)
        val despues = AlmacenBienestar(nueva, Adjuntos(contexto, "comidas"))
        val vieja = despues.comidas(dia, dia).single()
        assertEquals("Antes", vieja.notas)
        despues.guardar(vieja.copy(ingredientes = listOf(de(arroz, 250))))
        assertEquals(32_500, despues.comidas(dia, dia).single().ingredientes.total().kcal)
        nueva.close()
    }

    @Test
    fun seExportaLoQueSeComio() {
        almacen.guardar(comida(de(arroz, 250)))
        val salida = ByteArrayOutputStream()
        almacen.exportar(salida)
        val tablas = ZipInputStream(salida.toByteArray().inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes().decodeToString() }
        }
        assertTrue("2027-01-01;13:00;Almuerzo;Arroz blanco cocido;250;325;" in tablas.getValue("alimentos_comidos.csv"))
        assertTrue("2027-01-01;13:00;almuerzo;Almuerzo;;;;325;" in tablas.getValue("comidas.csv"))
    }
}
