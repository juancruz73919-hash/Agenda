package com.agenda.personal

import com.agenda.personal.datos.AlmacenIdiomas
import com.agenda.personal.datos.AlmacenListas
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Idioma
import com.agenda.personal.datos.Lista
import com.agenda.personal.datos.Tarjeta
import com.agenda.personal.datos.Tema
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlmacenIdiomasTest {
    private val base by lazy { BaseDatos(RuntimeEnvironment.getApplication()) }
    private val almacen by lazy { AlmacenIdiomas(base) }

    private fun tarjetas() = almacen.tarjetas(Idioma.INGLES)

    @After
    fun cerrar() = base.close()

    @Test
    fun cambiarLosTextosConservaLosAciertos() {
        val the = tarjetas().first()
        assertEquals("the", the.palabra)
        almacen.anotar(the.id, true)
        almacen.anotar(the.id, true)
        almacen.anotar(the.id, false)
        almacen.guardar(the.copy(significado = "el, la"))
        assertEquals(Tarjeta(the.id, "the", "el, la", aciertos = 2, fallos = 1), tarjetas().first())
        val id = almacen.guardar(Tarjeta(palabra = "sloth", significado = "perezoso"))
        assertEquals(Tarjeta(id, "sloth", "perezoso"), tarjetas().last())
    }

    @Test
    fun guardaCambiaYBorraUnTema() {
        val tema = Tema(0, "Pasado progresivo", "Algo en curso", "was/were + -ing", "I was reading.", "They were eating.")
        val id = almacen.guardar(tema)
        assertEquals(tema.copy(id = id), almacen.temas(Idioma.INGLES).single())
        assertEquals(id, almacen.guardar(Tema(id, "Presente")))
        assertEquals(Tema(id, "Presente"), almacen.temas(Idioma.INGLES).single())
        almacen.borrarTema(id)
        assertTrue(almacen.temas(Idioma.INGLES).isEmpty())
    }

    @Test
    fun alActualizarLlegaConLasPalabrasYLoBorradoNoVuelve() {
        val listas = AlmacenListas(base)
        listas.guardar(Lista(nombre = "Mercado"))
        base.writableDatabase.volverALaVersion(14)
        base.close()
        assertEquals(1000, tarjetas().size)
        assertEquals("Mercado", listas.listas().single().nombre)
        almacen.borrarTarjeta(tarjetas().first().id)
        base.close()
        assertEquals(999, tarjetas().size)
    }

    /** La 0.26.0 traía solo las 100 primeras. */
    @Test
    fun desdeLaDeCienLleganLasDemasSinTocarLoDeLaPersona() {
        base.writableDatabase.volverALaVersion(15)
        assertEquals(100, tarjetas().size)
        val (the, be, to) = tarjetas()
        almacen.guardar(the.copy(significado = "el, la, lo"))
        almacen.anotar(the.id, true)
        almacen.borrarTarjeta(be.id)
        almacen.guardar(to.copy(palabra = "to go"))
        almacen.guardar(Tarjeta(palabra = "House", significado = "mi casa"))
        val antes = tarjetas()
        base.close()

        val ahora = tarjetas()
        assertEquals(antes, ahora.take(antes.size))
        assertEquals(100 - 1 + 900, ahora.size) // La suya de "House" vale por la nueva.
        assertTrue(ahora.none { it.palabra == "be" || it.palabra == "to" })
        base.close()
        assertEquals(ahora, tarjetas())
    }
}
