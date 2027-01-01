package com.agenda.personal

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.Adjunto
import com.agenda.personal.datos.Adjuntos
import com.agenda.personal.datos.Agua
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.Apariencia
import com.agenda.personal.datos.BaseBienestar
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Comida
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Nota
import com.agenda.personal.datos.Paleta
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TipoComida
import com.agenda.personal.datos.TipoRegistro
import java.io.ByteArrayInputStream
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class CopiasAutomaticasTest {
    private val contexto: Context = RuntimeEnvironment.getApplication()
    private val hoy = LocalDate.of(2026, 12, 31)
    private val apartados = File(contexto.noBackupFilesDir, "antes-de-actualizar/archivos")

    /** Arranca como [AgendaApp]: primero lo pendiente, luego la copia, y después se abren las bases. */
    private inner class Proceso {
        val agenda = BaseDatos(contexto)
        val salud = BaseBienestar(contexto)
        val copias = Copias(contexto, { agenda }, { salud }, {}, CoroutineScope(Dispatchers.Unconfined)).also {
            it.aplicarPendiente()
            it.guardarSiSeActualizo()
        }
        val eventos = AlmacenEventos(agenda)
        val actividades = AlmacenActividades(agenda)
        val conocimiento = AlmacenConocimiento(agenda, Adjuntos(contexto))
        val bienestar = AlmacenBienestar(salud, Adjuntos(contexto, "comidas"))

        fun cerrar() {
            agenda.close()
            salud.close()
        }

        fun evento(titulo: String) = eventos.guardar(Evento(titulo = titulo, fecha = hoy, inicio = 60, fin = 120))
        fun titulos() = eventos.entre(hoy, hoy).map { it.titulo }
    }

    private var proceso = Proceso()

    @After
    fun cerrar() = proceso.cerrar()

    private fun reiniciar() {
        proceso.cerrar()
        proceso = Proceso()
    }

    private fun instalar(codigo: Int) {
        shadowOf(contexto.packageManager).getInternalMutablePackageInfo(contexto.packageName).run {
            @Suppress("DEPRECATION") // El que lo reemplaza no existe en Android 8.
            versionCode = codigo
            versionName = "0.$codigo.0"
        }
        Thread.sleep(5) // Cada copia se llama como el momento en que se hizo.
    }

    private fun actualizar(codigo: Int) {
        instalar(codigo)
        reiniciar()
    }

    private fun restaurar(copia: CopiaAutomatica): CopiaLista {
        proceso.copias.revisar(copia)
        repeat(1000) { if (proceso.copias.ocupada) Thread.sleep(10) }
        val estado = proceso.copias.estado
        assertTrue("$estado", estado is EstadoCopia.PorConfirmar)
        proceso.copias.confirmar()
        reiniciar()
        return (estado as EstadoCopia.PorConfirmar).copia
    }

    private fun adjunto(datos: ByteArray, carpeta: String = "adjuntos"): Adjunto {
        val adjuntos = Adjuntos(contexto, carpeta)
        return adjuntos.guardar(ByteArrayInputStream(datos), "foto.jpg", "image/jpeg")
            .also { adjuntos.archivo(it).setLastModified(System.currentTimeMillis() - 60_000) }
    }

    @Test
    fun guardaUnaConCadaActualizacionYConservaTres() {
        assertEquals(emptyList<CopiaAutomatica>(), proceso.copias.automaticas) // Recién instalada.
        proceso.evento("Yoga")
        reiniciar() // La misma versión.
        assertEquals(0, proceso.copias.automaticas.size)
        (101..105).forEach(::actualizar)
        assertEquals(listOf("0.105.0", "0.104.0", "0.103.0"), proceso.copias.automaticas.map { it.nueva })
        reiniciar()
        assertEquals(3, proceso.copias.automaticas.size)
        proceso.copias.borrarAutomaticas()
        assertEquals(listOf("Yoga"), proceso.titulos())
        reiniciar()
        assertEquals(0, proceso.copias.automaticas.size)
    }

    @Test
    fun vuelveAComoEstabaAntesDeActualizar() {
        val foto = ByteArray(9000) { it.toByte() }
        proceso.evento("Yoga")
        val suyo = adjunto(foto)
        proceso.conocimiento.guardar(Nota(titulo = "Nota", adjuntos = listOf(suyo)))
        val plato = adjunto(foto, "comidas")
        proceso.bienestar.guardar(
            Comida(dia = hoy, minuto = 700, tipo = TipoComida.ALMUERZO, nombre = "Arroz", fotos = listOf(plato)),
        )
        Apariencia(contexto).elegir(Paleta.BOSQUE)
        actualizar(101)
        val primera = proceso.copias.automaticas.single()

        // Después de actualizar cambia todo, y la app borra los archivos.
        proceso.evento("Otro")
        proceso.conocimiento.borrar(proceso.conocimiento.notas().single().id)
        proceso.bienestar.borrarComida(proceso.bienestar.comidas(hoy, hoy).single().id)
        Apariencia(contexto).elegir(Paleta.VINO)
        assertFalse(Adjuntos(contexto).archivo(suyo).exists())

        val lista = restaurar(primera)
        assertEquals(1, lista.contiene.eventos)
        assertEquals(2, lista.hayAhora.eventos)
        assertEquals(listOf("Yoga"), proceso.titulos())
        val nota = proceso.conocimiento.nota(proceso.conocimiento.notas().single().id)!!
        assertArrayEquals(foto, Adjuntos(contexto).archivo(nota.adjuntos.single()).readBytes())
        val comida = proceso.bienestar.comidas(hoy, hoy).single()
        assertArrayEquals(foto, Adjuntos(contexto, "comidas").archivo(comida.fotos.single()).readBytes())
        assertEquals(Paleta.BOSQUE, Apariencia(contexto).paleta)

        // La copia sigue sirviendo, aunque ahora se borre otra vez lo que se restauró.
        proceso.conocimiento.borrar(nota.id)
        restaurar(proceso.copias.automaticas.single())
        assertArrayEquals(foto, Adjuntos(contexto).archivo(suyo).readBytes())
    }

    @Test
    fun restaurarUnaNoDejaSinArchivosALaOtra() {
        proceso.evento("Yoga")
        actualizar(101) // Sin la nota.
        val foto = ByteArray(9000) { 7 }
        val suyo = adjunto(foto)
        proceso.conocimiento.guardar(Nota(titulo = "Nota", adjuntos = listOf(suyo)))
        actualizar(102)
        restaurar(proceso.copias.automaticas.last())
        assertFalse(Adjuntos(contexto).archivo(suyo).exists())
        restaurar(proceso.copias.automaticas.first())
        assertArrayEquals(foto, Adjuntos(contexto).archivo(suyo).readBytes())
    }

    @Test
    fun laCopiaEsDeAntesDeCambiarLasBases() {
        proceso.evento("Yoga")
        proceso.agenda.writableDatabase.volverALaVersion(16)
        proceso.cerrar()
        // La 0.34.0 y las anteriores no anotaban su versión.
        contexto.getSharedPreferences("copia", Context.MODE_PRIVATE).edit().clear().commit()
        proceso = Proceso()
        assertEquals(listOf("Yoga"), proceso.titulos()) // Ya quedó en la base nueva.
        val copia = proceso.copias.automaticas.single()
        val version = SQLiteDatabase.openDatabase("${copia.carpeta}/agenda.db", null, SQLiteDatabase.OPEN_READONLY)
            .use { it.version }
        assertEquals(16, version)
        proceso.evento("Otro")
        assertNull(restaurar(copia).version)
        assertEquals(listOf("Yoga"), proceso.titulos())
    }

    @Test
    fun incluyeLoQueAunNoPasabaAlArchivoPrincipal() {
        val db = proceso.agenda.writableDatabase
        db.enableWriteAheadLogging()
        proceso.evento("Yoga")
        assertTrue(File("${db.path}-wal").length() > 0)
        instalar(101)
        // Sin cerrar la base, como cuando Android termina la app para instalar.
        val copias = Copias(contexto, { proceso.agenda }, { proceso.salud }, {})
        copias.guardarSiSeActualizo()
        proceso.eventos.borrar(proceso.eventos.entre(hoy, hoy).single().id)
        assertEquals(1, copias.preparar(copias.automaticas.single()).contiene.eventos)
    }

    @Test
    fun elTemporizadorTerminaCuandoSeHizoLaCopia() {
        proceso.actividades.guardar(
            Actividad(
                nombre = "Correr", color = ColorEvento.AZUL, duracionMinutos = null, creada = hoy,
                reglas = listOf(Regla(hoy, DayOfWeek.entries.toSet(), 0, 0)),
            ),
        )
        val id = proceso.actividades.todas().single().id
        val hace = Instant.now() - Duration.ofMinutes(10)
        proceso.actividades.guardarTemporizador(Temporizador.iniciar(id, null, hace, ZoneId.systemDefault()))
        actualizar(101)
        assertEquals(id, proceso.actividades.temporizador()?.actividadId) // Actualizar no lo detiene.
        val copia = proceso.copias.automaticas.single()
        Thread.sleep(1500)
        restaurar(copia)
        val sesion = proceso.actividades.registros()[id]!!.flatMap { it.sesiones }.single()
        assertEquals(copia.creada, sesion.endTime)
    }

    @Test
    fun borrarBienestarLoQuitaTambienDeLasCopias() {
        proceso.evento("Yoga")
        proceso.bienestar.guardar(Agua(dia = hoy, minuto = 60, ml = 250))
        val foto = adjunto(ByteArray(10), "comidas")
        proceso.bienestar.guardar(
            Comida(dia = hoy, minuto = 700, tipo = TipoComida.CENA, nombre = "Lentejas", fotos = listOf(foto)),
        )
        actualizar(101)
        proceso.bienestar.borrarComida(proceso.bienestar.comidas(hoy, hoy).single().id)
        assertTrue(File(apartados, "comidas/${foto.archivo}").exists())

        proceso.bienestar.borrarTodo(setOf(TipoRegistro.COMIDAS))
        val copia = proceso.copias.automaticas.single()
        assertFalse(File(apartados, "comidas").exists())
        copia.carpeta.listFiles()!!.forEach { assertFalse(it.name, "Lentejas" in it.readText(Charsets.ISO_8859_1)) }
        restaurar(copia)
        assertEquals(listOf("Yoga"), proceso.titulos())
        assertEquals(emptyList<Comida>(), proceso.bienestar.comidas(hoy, hoy))
        assertEquals(250, proceso.bienestar.agua(hoy, hoy).single().ml)
    }

    /** Una copia hecha antes de la 0.38.0 no tiene la tabla de los pasos. */
    @Test
    fun borrarPasosNoDanaUnaCopiaDeBienestarVieja() {
        proceso.evento("Yoga")
        proceso.bienestar.guardar(Agua(dia = hoy, minuto = 60, ml = 250))
        proceso.salud.writableDatabase.volverABienestar1()
        actualizar(101)
        val copia = proceso.copias.automaticas.single()
        proceso.bienestar.borrarTodo(setOf(TipoRegistro.PASOS, TipoRegistro.SUENO))
        restaurar(copia)
        assertEquals(250, proceso.bienestar.agua(hoy, hoy).single().ml)
        assertEquals(emptyMap<LocalDate, Int>(), proceso.bienestar.pasos(hoy, hoy))
    }

    @Test
    fun loBorradoSeVaConLaUltimaCopiaQueLoUsaba() {
        val suyo = adjunto(ByteArray(10))
        proceso.conocimiento.guardar(Nota(titulo = "Nota", adjuntos = listOf(suyo)))
        actualizar(101)
        proceso.conocimiento.borrar(proceso.conocimiento.notas().single().id)
        val apartado = File(apartados, "adjuntos/${suyo.archivo}")
        assertTrue(apartado.exists())
        apartado.setLastModified(apartado.lastModified() - 5000)
        // Lo mismo que si la actualización hubiera sido un poco antes.
        val copia = proceso.copias.automaticas.single().carpeta
        assertTrue(copia.renameTo(File(copia.parentFile, "${copia.name.toLong() - 10_000}")))
        actualizar(102)
        actualizar(103)
        assertTrue(apartado.exists())
        actualizar(104)
        assertFalse(apartado.exists())
    }

    @Test
    fun siFallaLaAppAbreYLoIntentaOtraVez() {
        proceso.evento("Yoga")
        proceso.cerrar()
        instalar(101)
        val estorbo = File(contexto.noBackupFilesDir, "antes-de-actualizar").apply { writeText("x") }
        proceso = Proceso()
        assertEquals(listOf("Yoga"), proceso.titulos())
        assertEquals(0, proceso.copias.automaticas.size)
        estorbo.delete()
        reiniciar()
        assertEquals("0.101.0", proceso.copias.automaticas.single().nueva)
    }
}
