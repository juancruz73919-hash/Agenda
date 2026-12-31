package com.agenda.personal

import com.agenda.personal.datos.AlmacenListas
import com.agenda.personal.datos.AlmacenProyectos
import com.agenda.personal.datos.Articulo
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Lista
import com.agenda.personal.datos.Proyecto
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
class AlmacenListasTest {
    private val base by lazy { BaseDatos(RuntimeEnvironment.getApplication()) }
    private val almacen by lazy { AlmacenListas(base) }

    @After
    fun cerrar() = base.close()

    private fun enTexto() = almacen.articulos().map { (if (it.marcado) "x " else "") + it.nombre }

    @Test
    fun agregarAlgoQueYaEstabaNoLoRepite() {
        val lista = almacen.guardar(Lista(nombre = "Mercado"))
        val otra = almacen.guardar(Lista(nombre = "Compras"))
        val cafe = almacen.agregar(lista, "Café")
        almacen.agregar(lista, "Pan")
        almacen.marcar(cafe, true)
        assertEquals(listOf("x Café", "Pan"), enTexto())
        assertEquals(cafe, almacen.agregar(lista, "cafe"))
        assertEquals(listOf("Café", "Pan"), enTexto())
        almacen.agregar(otra, "Café") // Cada lista es aparte.
        assertEquals(listOf("Café", "Pan", "Café"), enTexto())
    }

    @Test
    fun lasAccionesDeUnaListaNoTocanLasDemas() {
        val listas = List(2) { almacen.guardar(Lista(nombre = "$it")) }
        listas.forEach { lista ->
            almacen.marcar(almacen.agregar(lista, "Pan"), true)
            almacen.agregar(lista, "Leche")
        }
        almacen.desmarcarTodo(listas[0])
        assertEquals(listOf("Pan", "Leche", "x Pan", "Leche"), enTexto())
        almacen.borrarMarcados(listas[1])
        assertEquals(listOf("Pan", "Leche", "Leche"), enTexto())
        val nueva = Lista(listas[0], "Plaza", ColorEvento.VERDE)
        almacen.guardar(nueva)
        assertEquals(nueva, almacen.listas().first())
        val pan = almacen.articulos().first()
        almacen.guardarArticulo(pan.copy(nombre = "Pan integral"))
        assertEquals(Articulo(pan.id, listas[0], "Pan integral"), almacen.articulos().first())
        almacen.borrarArticulo(pan.id)
        almacen.borrar(listas[1])
        assertEquals(listOf("Leche"), enTexto())
    }

    /** Desde la 0.17.0 y desde las versiones de prueba paralelas, que no tienen estas tablas. */
    @Test
    fun apareceEnUnaBaseDeOtraVersionSinPerderNada() {
        val proyectos = AlmacenProyectos(base)
        proyectos.guardar(Proyecto(nombre = "Tesis"))
        for (version in 10..14) {
            base.writableDatabase.volverALaVersion(10)
            base.writableDatabase.version = version
            base.close()
            assertTrue(almacen.listas().isEmpty())
            almacen.agregar(almacen.guardar(Lista(nombre = "Mercado")), "Pan")
            base.close()
            assertEquals(listOf("Pan"), enTexto()) // Abrir otra vez no la vacía.
            assertEquals("Tesis", proyectos.proyectos().single().nombre)
        }
    }
}
