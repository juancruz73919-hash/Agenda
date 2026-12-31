package com.agenda.personal

import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.Adjunto
import com.agenda.personal.datos.Adjuntos
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.AlmacenProyectos
import com.agenda.personal.datos.ArchivoMuyGrande
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Coleccion
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.FiltroNotas
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.Nota
import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TipoVinculo
import com.agenda.personal.datos.Vinculo
import java.io.File
import java.io.InputStream
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlmacenConocimientoTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val base by lazy { BaseDatos(contexto) }
    private val adjuntos = Adjuntos(contexto)
    private val almacen by lazy { AlmacenConocimiento(base, adjuntos) }
    private val hoy = LocalDate.of(2026, 6, 10)

    @After
    fun cerrar() = base.close()

    private fun crear(titulo: String, cuerpo: String = "", vararg etiquetas: String) =
        almacen.guardar(Nota(titulo = titulo, cuerpo = cuerpo, etiquetas = etiquetas.toList()))

    private fun buscar(texto: String) = almacen.notas(FiltroNotas(texto)).map { it.titulo }.sorted()

    private fun archivo(nombre: String, contenido: String = "x"): Adjunto =
        adjuntos.guardar(contenido.byteInputStream(), nombre, "text/plain")

    private fun crearActividad(): Long {
        AlmacenActividades(base).guardar(
            Actividad(
                nombre = "Estudiar Python",
                color = ColorEvento.AZUL,
                duracionMinutos = null,
                creada = hoy,
                reglas = listOf(Regla(hoy, DayOfWeek.entries.toSet(), 0, 0)),
            ),
        )
        return AlmacenActividades(base).todas().last().id
    }

    @Test
    fun guardaEditaYBorraSinPerderFavoritaNiRelaciones() {
        val coleccion = almacen.colecciones().first { it.nombre == "Programación" }.id
        val otra = crear("Generadores")
        val id = almacen.guardar(Nota(titulo = "Decoradores", cuerpo = "# Uso", coleccionId = coleccion, etiquetas = listOf("python")))
        almacen.marcarFavorita(id, true)
        almacen.vincular(id, Vinculo(TipoVinculo.NOTA, otra), true)

        val leida = almacen.nota(id)!!
        assertEquals(id, almacen.guardar(leida.copy(cuerpo = "nuevo", etiquetas = listOf("funciones"))))
        val editada = almacen.nota(id)!!
        assertEquals("nuevo", editada.cuerpo)
        assertTrue(editada.favorita)
        assertEquals(coleccion, editada.coleccionId)
        assertEquals(listOf("funciones"), almacen.etiquetas()) // La que nadie usa desaparece.
        assertEquals("Generadores", almacen.vinculadas(Vinculo(TipoVinculo.NOTA, id)).single().titulo)

        almacen.borrar(id)
        assertNull(almacen.nota(id))
        assertTrue(almacen.etiquetas().isEmpty())
        assertTrue(almacen.vinculadas(Vinculo(TipoVinculo.NOTA, otra)).isEmpty())
        assertEquals(1, almacen.cuantas())
    }

    @Test
    fun buscaEnTituloTextoYEtiquetasSinImportarTildesNiMayusculas() {
        crear("Álgebra lineal", "Vectores y **matrices**", "Matemáticas")
        crear("Año nuevo", "OR AND NOT \"comillas\" C++")
        assertEquals(listOf("Álgebra lineal"), buscar("algebra"))
        assertEquals(listOf("Álgebra lineal"), buscar("LINEAL vect"))
        assertEquals(listOf("Álgebra lineal"), buscar("matri"))
        assertEquals(listOf("Álgebra lineal"), buscar("matematicas matrices"))
        assertEquals(listOf("Año nuevo"), buscar("ano"))
        assertEquals(listOf("Año nuevo"), buscar("OR NOT"))
        assertEquals(listOf("Año nuevo"), buscar("\"comillas\" c++"))
        assertEquals(listOf("Año nuevo", "Álgebra lineal"), buscar("  "))
        assertTrue(buscar("vectores comillas").isEmpty())
        assertTrue(buscar("'; DROP TABLE notas; --").isEmpty())
        assertTrue(buscar("++").isEmpty())
    }

    @Test
    fun laBusquedaSigueLosCambios() {
        val id = crear("Uno", "manzana")
        almacen.guardar(almacen.nota(id)!!.copy(cuerpo = "pera"))
        assertTrue(buscar("manzana").isEmpty())
        assertEquals(listOf("Uno"), buscar("pera"))
        almacen.marcarFavorita(id, true)
        almacen.borrarColeccion(almacen.colecciones().first().id)
        assertEquals(listOf("Uno"), buscar("pera"))
        almacen.borrar(id)
        assertTrue(buscar("pera").isEmpty())
        base.writableDatabase.execSQL("INSERT INTO notas_fts(notas_fts) VALUES ('integrity-check')")
    }

    @Test
    fun filtraPorColeccionEtiquetaYFavoritas() {
        val coleccion = almacen.guardarColeccion(Coleccion(nombre = "Recetas"))
        val id = almacen.guardar(Nota(titulo = "Arepas", coleccionId = coleccion, etiquetas = listOf("maíz")))
        crear("Otra", "", "Maiz")
        almacen.marcarFavorita(id, true)
        // La misma etiqueta sin tilde se une a la que ya había.
        assertEquals(listOf("maíz"), almacen.etiquetas())
        assertEquals(2, almacen.notas(FiltroNotas(etiqueta = "maíz")).size)
        assertEquals(id, almacen.notas(FiltroNotas(coleccionId = coleccion)).single().id)
        assertEquals(id, almacen.notas(FiltroNotas("are", coleccion, "maíz", true)).single().id)
        almacen.borrarColeccion(coleccion)
        assertNull(almacen.nota(id)!!.coleccionId)
    }

    @Test
    fun dosNotasSeRelacionanUnaSolaVezYEnLosDosSentidos() {
        val una = crear("Una")
        val otra = crear("Otra")
        almacen.vincular(una, Vinculo(TipoVinculo.NOTA, otra), true)
        almacen.vincular(otra, Vinculo(TipoVinculo.NOTA, una), true)
        assertEquals(una, almacen.vinculadas(Vinculo(TipoVinculo.NOTA, otra)).single().id)
        assertEquals(otra, almacen.vinculadas(Vinculo(TipoVinculo.NOTA, una)).single().id)
        almacen.vincular(una, Vinculo(TipoVinculo.NOTA, otra), false)
        assertTrue(almacen.vinculadas(Vinculo(TipoVinculo.NOTA, otra)).isEmpty())
    }

    @Test
    fun lasNotasSobrevivenALaActividadYElProyecto() {
        val actividades = AlmacenActividades(base)
        val proyectos = AlmacenProyectos(base)
        val actividad = Vinculo(TipoVinculo.ACTIVIDAD, crearActividad())
        val proyecto = Vinculo(TipoVinculo.PROYECTO, proyectos.guardar(Proyecto(nombre = "Tesis")))
        actividades.marcar(actividad.id, hoy, Marca.HECHO)
        val id = crear("Decoradores")
        almacen.vincular(id, actividad, true)
        almacen.vincular(id, actividad, true) // Repetirlo no hace nada.
        almacen.vincular(id, proyecto, true)
        assertEquals(setOf(actividad, proyecto), almacen.destinosDe(id))

        // Editar la nota no toca el historial de la actividad.
        val antes = actividades.registros()
        almacen.guardar(almacen.nota(id)!!.copy(titulo = "Decoradores 2"))
        assertEquals(antes, actividades.registros())
        assertEquals("Decoradores 2", almacen.vinculadas(actividad).single().titulo)

        actividades.borrar(actividad.id)
        proyectos.borrar(proyecto.id)
        assertTrue(almacen.destinosDe(id).isEmpty())
        assertEquals("Decoradores 2", almacen.nota(id)!!.titulo)
    }

    @Test
    fun losArchivosSeBorranConSuNota() {
        val uno = archivo("Guía.PDF", "hola")
        val dos = archivo("sin extensión")
        assertTrue(uno.archivo.endsWith(".pdf"))
        assertEquals(4, uno.bytes)
        val id = almacen.guardar(Nota(titulo = "Con archivos", adjuntos = listOf(uno, dos)))
        assertEquals(listOf(uno, dos), almacen.nota(id)!!.adjuntos)
        almacen.guardar(almacen.nota(id)!!.copy(adjuntos = listOf(dos)))
        assertFalse(adjuntos.archivo(uno).exists())
        assertTrue(adjuntos.archivo(dos).exists())
        almacen.borrar(id)
        assertFalse(adjuntos.archivo(dos).exists())
    }

    @Test
    fun limpiaSoloLoAbandonadoHaceTiempo() {
        val viejo = archivo("viejo.txt")
        val reciente = archivo("reciente.txt")
        val enUso = archivo("en uso.txt")
        val ayer = System.currentTimeMillis() - 48 * 60 * 60 * 1000
        listOf(viejo, enUso).forEach { adjuntos.archivo(it).setLastModified(ayer) }
        almacen.guardar(Nota(titulo = "Una", adjuntos = listOf(enUso)))
        assertFalse(adjuntos.archivo(viejo).exists())
        assertTrue(adjuntos.archivo(reciente).exists())
        assertTrue(adjuntos.archivo(enUso).exists())
    }

    @Test
    fun unArchivoEnormeNoDejaRestos() {
        val sinFin = object : InputStream() {
            override fun read() = 0
            override fun read(b: ByteArray, off: Int, len: Int) = len
        }
        assertThrows(ArchivoMuyGrande::class.java) { adjuntos.guardar(sinFin, "v.mp4", "video/mp4") }
        assertTrue(File(contexto.filesDir, "adjuntos").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun guardarLoQueSeBorroMientrasSeEditaba() {
        val coleccion = almacen.guardarColeccion(Coleccion(nombre = "Recetas"))
        val id = almacen.guardar(Nota(titulo = "Arepas", coleccionId = coleccion, etiquetas = listOf("maíz")))
        val abierta = almacen.nota(id)!!
        almacen.borrar(id)
        almacen.borrarColeccion(coleccion)
        val nueva = almacen.guardar(abierta)
        assertEquals("Arepas", almacen.nota(nueva)!!.titulo)
        assertNull(almacen.nota(nueva)!!.coleccionId)
    }

    @Test
    fun unaNotaMuyLargaSeGuardaYSeEncuentra() {
        val id = crear("Larga", "palabra ".repeat(12_000) + "final")
        assertEquals(96_005, almacen.nota(id)!!.cuerpo.length)
        assertEquals(listOf("Larga"), buscar("final"))
        assertTrue(almacen.notas().single().extracto.length <= 300)
    }

    @Test
    fun actualizarDesdeLa015ConservaLoQueHabia() {
        val proyecto = AlmacenProyectos(base).guardar(Proyecto(nombre = "Tesis"))
        base.writableDatabase.volverALaVersion(9)
        base.close()
        assertEquals("Tesis", AlmacenProyectos(base).proyectos().single().nombre)
        assertEquals(6, almacen.colecciones().size)
        val id = crear("Primera")
        almacen.vincular(id, Vinculo(TipoVinculo.PROYECTO, proyecto), true)
        almacen.colecciones().forEach { almacen.borrarColeccion(it.id) }
        base.close()
        assertTrue(almacen.colecciones().isEmpty()) // Las borradas no reaparecen al abrir otra vez.
        assertEquals("Primera", almacen.vinculadas(Vinculo(TipoVinculo.PROYECTO, proyecto)).single().titulo)
    }
}
