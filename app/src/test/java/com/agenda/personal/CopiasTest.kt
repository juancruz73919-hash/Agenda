package com.agenda.personal

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.Adjuntos
import com.agenda.personal.datos.Agua
import com.agenda.personal.datos.Ajustes
import com.agenda.personal.datos.AjustesAvisos
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.AlmacenEnfoque
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.AlmacenIdiomas
import com.agenda.personal.datos.Apariencia
import com.agenda.personal.datos.BaseBienestar
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Comida
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.FiltroNotas
import com.agenda.personal.datos.Idioma
import com.agenda.personal.datos.Movimiento
import com.agenda.personal.datos.Nota
import com.agenda.personal.datos.Paleta
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.TipoComida
import com.agenda.personal.datos.Traslado
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val CLAVE = "clave de prueba"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CopiasTest {
    private val contexto: Context = RuntimeEnvironment.getApplication()
    private val hoy = LocalDate.of(2026, 12, 31)

    /** Lo que vive en un proceso de la app. Abrir otro después de cerrar este es como reiniciarla. */
    private inner class Proceso {
        val agenda = BaseDatos(contexto)
        val salud = BaseBienestar(contexto)
        var reinicios = 0
        val copias = Copias(contexto, { agenda }, { salud }, { reinicios++ }, CoroutineScope(Dispatchers.Unconfined))
            .also { it.aplicarPendiente() }
        val eventos = AlmacenEventos(agenda)
        val actividades = AlmacenActividades(agenda)
        val finanzas = AlmacenFinanzas(agenda, contexto.getSharedPreferences("finanzas", Context.MODE_PRIVATE))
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

    private fun reiniciar() {
        proceso.cerrar()
        proceso = Proceso()
    }

    @After
    fun cerrar() = proceso.cerrar()

    @Test
    fun llevaLasCuentasSeparadas() {
        val cuentas = proceso.finanzas.run {
            separarCuentas(true)
            guardar(Movimiento(0, "a", 5_000, "Sueldo", categorias().first(), hoy, 0, cuentaId = cuentasDinero()[1].id))
            guardarTraslado(Traslado(0, "t", cuentasDinero()[1].id, null, 1_000, hoy))
            cuentasDinero()
        }
        val copia = guardar()
        proceso.finanzas.separarCuentas(false)
        cuentas.forEach { proceso.finanzas.borrarCuenta(it.id) }

        restaurar(copia)
        assertTrue(proceso.finanzas.cuentasSeparadas)
        assertEquals(cuentas, proceso.finanzas.cuentasDinero())
        assertEquals(
            mapOf(cuentas[1].id to 4_000L, null to 1_000L),
            saldosPorCuenta(proceso.finanzas.movimientos(), proceso.finanzas.traslados()),
        )
    }

    private fun guardar() = ByteArrayOutputStream().also { proceso.copias.crear(it, CLAVE) }.toByteArray()

    private fun preparar(copia: ByteArray, clave: String = CLAVE) =
        proceso.copias.preparar(ByteArrayInputStream(copia), clave)

    /** Como lo hace la pantalla, con el archivo en otra app. */
    private fun revisar(copia: ByteArray, clave: String = CLAVE): EstadoCopia {
        val archivo = Uri.parse("content://archivos/agenda.copia")
        shadowOf(contexto.contentResolver).registerInputStream(archivo, ByteArrayInputStream(copia))
        proceso.copias.revisar(archivo, clave)
        repeat(1000) { if (proceso.copias.ocupada) Thread.sleep(10) }
        return proceso.copias.estado
    }

    private fun restaurar(copia: ByteArray) {
        assertTrue("${revisar(copia)}", proceso.copias.estado is EstadoCopia.PorConfirmar)
        proceso.copias.confirmar()
        assertEquals(1, proceso.reinicios)
        reiniciar()
    }

    /** La misma copia, con sus archivos pasados por [cambiar]; null quita uno. */
    private fun ByteArray.conCambios(cambiar: (String, ByteArray) -> ByteArray?, extra: String? = null): ByteArray {
        val salida = ByteArrayOutputStream()
        val cifrada = SalidaCifrada(salida, CLAVE)
        val nuevo = ZipOutputStream(cifrada)
        val zip = ZipInputStream(EntradaCifrada(ByteArrayInputStream(this), CLAVE))
        generateSequence { zip.nextEntry }.forEach { entrada ->
            val datos = cambiar(entrada.name, zip.readBytes()) ?: return@forEach
            nuevo.putNextEntry(ZipEntry(entrada.name))
            nuevo.write(datos)
        }
        if (extra != null) nuevo.putNextEntry(ZipEntry(extra))
        nuevo.finish()
        cifrada.terminar()
        return salida.toByteArray()
    }

    private fun ByteArray.conAgenda(cambio: (SQLiteDatabase) -> Unit) = conCambios({ nombre, datos ->
        if (nombre != "agenda.db") return@conCambios datos
        val archivo = File(contexto.cacheDir, "vieja.db").apply { writeBytes(datos) }
        SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READWRITE).use(cambio)
        archivo.readBytes()
    })

    private fun carpeta(nombre: String) = File(contexto.filesDir, nombre).list().orEmpty().toList()

    @Test
    fun devuelveTodoComoEstaba() {
        val foto = ByteArray(150_000) { it.toByte() }
        proceso.evento("Yoga")
        proceso.finanzas.run { guardar(Movimiento(0, "a", 5000, "Bus", categorias().first(), hoy, 600)) }
        val adjunto = Adjuntos(contexto).guardar(ByteArrayInputStream(foto), "Foto 1.JPG", "image/jpeg")
        proceso.conocimiento.guardar(Nota(titulo = "Decoradores", cuerpo = "funciones", adjuntos = listOf(adjunto)))
        val plato = Adjuntos(contexto, "comidas").guardar(ByteArrayInputStream(foto), "plato", "image/png")
        proceso.bienestar.guardar(Agua(dia = hoy, minuto = 60, ml = 250))
        proceso.bienestar.guardar(
            Comida(dia = hoy, minuto = 700, tipo = TipoComida.ALMUERZO, nombre = "Arroz", fotos = listOf(plato)),
        )
        Apariencia(contexto).elegir(Paleta.BOSQUE)
        AjustesAvisos(contexto).run {
            guardar(Ajustes(activas = false, anticipacion = 30))
            revisado = LocalDateTime.of(2020, 1, 1, 0, 0)
        }
        AlmacenEnfoque(contexto).ritmo = Ritmo(trabajo = 40)
        val copia = guardar()

        // Otro celular, con otras cosas.
        proceso.eventos.borrar(proceso.eventos.entre(hoy, hoy).single().id)
        proceso.evento("Otro")
        proceso.conocimiento.borrar(proceso.conocimiento.notas().single().id)
        proceso.bienestar.borrarComida(proceso.bienestar.comidas(hoy, hoy).single().id)
        Adjuntos(contexto).guardar(ByteArrayInputStream(foto), "sobra.jpg", "image/jpeg")
        Apariencia(contexto).elegir(Paleta.VINO)
        AjustesAvisos(contexto).guardar(Ajustes())

        val lista = preparar(copia)
        assertEquals(Cantidades(1, 0, 1, 1, 2), lista.contiene)
        assertEquals(Cantidades(1, 0, 1, 0, 1), lista.hayAhora)
        assertEquals(listOf("Otro"), proceso.titulos()) // Revisar no cambia nada.

        restaurar(copia)
        assertTrue(proceso.copias.recienRestaurada)
        assertEquals(listOf("Yoga"), proceso.titulos())
        assertEquals("Bus", proceso.finanzas.movimientos().single().concepto)
        val nota = proceso.conocimiento.notas(FiltroNotas(texto = "funcion")).single()
        val restaurado = proceso.conocimiento.nota(nota.id)!!.adjuntos.single()
        assertArrayEquals(foto, Adjuntos(contexto).archivo(restaurado).readBytes())
        assertEquals(listOf(adjunto.archivo), carpeta("adjuntos"))
        assertEquals(listOf(plato.archivo), carpeta("comidas"))
        assertEquals(250, proceso.bienestar.agua(hoy, hoy).single().ml)
        assertEquals(Paleta.BOSQUE, Apariencia(contexto).paleta)
        assertEquals(30, AjustesAvisos(contexto).actuales.anticipacion)
        assertFalse(AjustesAvisos(contexto).actuales.activas)
        assertNull(AjustesAvisos(contexto).revisado) // Si no, llegarían avisos viejos.
        assertEquals(40, AlmacenEnfoque(contexto).ritmo.trabajo)
        // No quedan restos sin cifrar, y la próxima vez ya no hay nada que aplicar.
        assertEquals(emptyList<String>(), contexto.noBackupFilesDir.list().orEmpty().filter { "copia" in it })
        reiniciar()
        assertFalse(proceso.copias.recienRestaurada)
        assertEquals(listOf("Yoga"), proceso.titulos())
    }

    @Test
    fun elTemporizadorEnMarchaQuedaTerminadoSoloEnLaCopia() {
        proceso.actividades.guardar(
            Actividad(
                nombre = "Correr", color = ColorEvento.AZUL, duracionMinutos = null, creada = hoy,
                reglas = listOf(Regla(hoy, DayOfWeek.entries.toSet(), 0, 0)),
            ),
        )
        val id = proceso.actividades.todas().single().id
        val hace = Instant.now() - Duration.ofMinutes(10)
        proceso.actividades.guardarTemporizador(Temporizador.iniciar(id, null, hace, ZoneId.systemDefault()))
        AlmacenEnfoque(contexto).guardar(Enfoque(id, Ritmo()))
        val copia = guardar()
        assertEquals(id, proceso.actividades.temporizador()?.actividadId)

        restaurar(copia)
        assertNull(proceso.actividades.temporizador())
        assertNull(AlmacenEnfoque(contexto).abierto())
        val sesion = proceso.actividades.registros()[id]!!.flatMap { it.sesiones }.single()
        assertTrue(sesion.actualDurationSeconds in 600..660)
    }

    @Test
    fun poneAlDiaLasCopiasDeVersionesAnteriores() {
        proceso.evento("Yoga")
        val palabras = AlmacenIdiomas(proceso.agenda).tarjetas(Idioma.INGLES).size
        val copia = guardar()
        for (version in listOf(2, 6, 10, 14, 15, 16)) {
            val vieja = copia.conAgenda { it.volverALaVersion(version) }
            preparar(vieja) // Si falla, dice por qué.
            restaurar(vieja)
            assertEquals("base $version", listOf("Yoga"), proceso.titulos())
            assertEquals("base $version", palabras, AlmacenIdiomas(proceso.agenda).tarjetas(Idioma.INGLES).size)
        }
    }

    @Test
    fun loQueNoSirveNoCambiaNada() {
        proceso.evento("Yoga")
        val copia = guardar()
        fun falla(mensaje: Int, copia: ByteArray, clave: String = CLAVE) {
            assertEquals(EstadoCopia.Fallo(mensaje), revisar(copia, clave))
            proceso.copias.confirmar() // Sin una copia revisada no hace nada.
            assertEquals(0, proceso.reinicios)
        }
        falla(R.string.copia_error_clave, copia, "otra")
        falla(R.string.copia_error_otro_archivo, "hola".repeat(50).toByteArray())
        falla(R.string.copia_error_version, copia.conAgenda { it.version = 99 })
        falla(R.string.copia_error_version, copia.conCambios({ _, datos -> datos }, extra = "../../databases/x"))
        falla(R.string.copia_error_danada, copia.conCambios({ nombre, datos -> datos.takeIf { nombre != "bienestar.db" } }))
        falla(R.string.copia_error_danada, copia.conCambios({ nombre, datos -> if (nombre == "copia.json") ByteArray(3) else datos }))
        reiniciar()
        assertEquals(listOf("Yoga"), proceso.titulos())
    }

    @Test
    fun cancelarBorraLoDescifrado() {
        proceso.evento("Yoga")
        val copia = guardar()
        proceso.evento("Otro")
        revisar(copia)
        proceso.copias.descartar()
        assertEquals(EstadoCopia.Libre, proceso.copias.estado)
        assertFalse(File(contexto.noBackupFilesDir, "copia-restaurar").exists())
        revisar(copia) // Y si la app se cierra sin confirmar, tampoco se aplica.
        reiniciar()
        assertEquals(listOf("Yoga", "Otro"), proceso.titulos())
        assertFalse(File(contexto.noBackupFilesDir, "copia-restaurar").exists())
    }

    @Test
    fun sigueSiSeApagoALaMitad() {
        proceso.evento("Yoga")
        proceso.bienestar.guardar(Agua(dia = hoy, minuto = 60, ml = 250))
        val copia = guardar()
        proceso.evento("Otro")
        revisar(copia)
        proceso.copias.confirmar()
        proceso.cerrar()
        // Alcanzó a mover solo la primera base.
        val nueva = File(contexto.noBackupFilesDir, "copia-restaurar/agenda.db")
        SQLiteDatabase.deleteDatabase(contexto.getDatabasePath("agenda.db"))
        assertTrue(nueva.renameTo(contexto.getDatabasePath("agenda.db")))
        proceso = Proceso()
        assertEquals(listOf("Yoga"), proceso.titulos())
        assertEquals(250, proceso.bienestar.agua(hoy, hoy).single().ml)
    }

    @Test
    fun restaurarNoApagaElBloqueo() {
        val copia = guardar()
        Bloqueo(contexto).alternar()
        restaurar(copia)
        assertTrue(Bloqueo(contexto).activo)
    }

    @Test
    fun guardarEnUnaCarpetaRecuerdaCuando() {
        proceso.evento("Yoga")
        val destino = Uri.parse("content://archivos/nueva.copia")
        fun esperar() = repeat(1000) { if (proceso.copias.ocupada) Thread.sleep(10) }
        proceso.copias.guardarEn(destino) // Sin contraseña, como si Android hubiera cerrado la app.
        assertEquals(EstadoCopia.Fallo(R.string.copia_error_guardar), proceso.copias.estado)
        assertNull(proceso.copias.ultima)

        val salida = ByteArrayOutputStream()
        shadowOf(contexto.contentResolver).registerOutputStream(destino, salida)
        proceso.copias.recordarClave(CLAVE)
        proceso.copias.guardarEn(destino)
        esperar()
        assertEquals(EstadoCopia.Guardada, proceso.copias.estado)
        assertEquals(1, preparar(salida.toByteArray()).contiene.eventos)
        reiniciar()
        assertTrue(proceso.copias.ultima != null)
        assertThrows(ClaveIncorrecta::class.java) { preparar(salida.toByteArray(), "x") }
    }
}
