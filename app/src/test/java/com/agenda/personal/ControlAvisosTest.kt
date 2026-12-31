package com.agenda.personal

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AjustesAvisos
import com.agenda.personal.datos.Alarma
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenAvisos
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.Aviso
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Deuda
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Frecuencia
import com.agenda.personal.datos.MAXIMO_AVISOS
import com.agenda.personal.datos.Marca
import com.agenda.personal.datos.PagoFijo
import com.agenda.personal.datos.Regla
import com.agenda.personal.datos.SentidoDeuda
import com.agenda.personal.datos.TipoAviso
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ControlAvisosTest {
    private class SistemaFalso : SistemaAvisos {
        var programado: Instant? = null
        val mostrados = mutableListOf<Aviso>()
        override fun programar(cuando: Instant) { programado = cuando }
        override fun cancelar() { programado = null }
        override fun mostrar(aviso: Aviso) { mostrados += aviso }
    }

    private val contexto = RuntimeEnvironment.getApplication()
    private val base by lazy { BaseDatos(contexto) }
    private val eventos by lazy { AlmacenEventos(base) }
    private val actividades by lazy { AlmacenActividades(base) }
    private val finanzas by lazy {
        AlmacenFinanzas(base, contexto.getSharedPreferences("prueba", Context.MODE_PRIVATE))
    }
    private val historial by lazy { AlmacenAvisos(base) }
    private val ajustes = AjustesAvisos(contexto)
    private val sistema = SistemaFalso()
    private var zona = ZoneId.of("America/Bogota")
    private val lunes = LocalDate.of(2026, 6, 1)
    private var ahora = lunes.atStartOfDay(zona).toInstant()
    private var enMarcha: Long? = null
    private var ocultarMontos = false

    /** Un control nuevo solo sabe lo que está guardado, como al despertar con la app cerrada. */
    private fun abrir() = ControlAvisos(
        eventos, actividades, finanzas, historial, ajustes, sistema, contexto.resources,
        { enMarcha }, { ocultarMontos }, { ahora }, { zona },
    )

    private fun a(dia: LocalDate, hora: Int, minuto: Int = 0) {
        ahora = dia.atTime(hora, minuto).atZone(zona).toInstant()
    }

    private fun programado() = sistema.programado?.let { LocalDateTime.ofInstant(it, zona) }
    private fun titulos() = sistema.mostrados.map { it.titulo }

    /** Deja sonar la alarma programada las veces que haga falta hasta [hasta]. */
    private fun pasarHasta(hasta: LocalDateTime) {
        val fin = hasta.atZone(zona).toInstant()
        while (true) {
            val proxima = sistema.programado?.takeIf { it <= fin } ?: break
            assertTrue("La alarma quedó en el pasado", proxima > ahora)
            ahora = proxima
            abrir().revisar()
        }
        ahora = fin
    }

    private fun reunion(alarma: Alarma? = Alarma(10), fecha: LocalDate = lunes) =
        Evento(0, "Reunión", fecha, 600, 660, alarma = alarma)

    private fun sinResumen() =
        ajustes.guardar(ajustes.actuales.copy(pendientes = Alarma(1200, activa = false)))

    private fun crear(nombre: String, alarma: Alarma?, dias: Set<DayOfWeek> = DayOfWeek.entries.toSet()): Long {
        val regla = Regla(lunes, dias, 300, 7)
        val nueva = Actividad(0, nombre, ColorEvento.AZUL, null, lunes, listOf(regla), alarma)
        return abrir().cambiar { actividades.guardar(nueva) }
    }

    @After
    fun cerrar() = base.close()

    @Test
    fun laReunionDeLas10AvisaALas950UnaSolaVez() {
        abrir().cambiar { eventos.guardar(reunion()) }
        assertEquals(lunes.atTime(9, 50), programado())
        a(lunes, 9, 50)
        abrir().revisar()
        abrir().revisar()
        val aviso = sistema.mostrados.single()
        assertEquals("Reunión", aviso.titulo)
        assertEquals("Hoy, 10 – 11am", aviso.texto)
        assertEquals(listOf(aviso), historial.todos())
        assertNull(sistema.programado)
    }

    @Test
    fun moverBorrarOApagarElEventoCambiaLaAlarma() {
        abrir().cambiar { eventos.guardar(reunion()) }
        val guardado = eventos.conAlarma(lunes).single()
        abrir().cambiar { eventos.guardar(guardado.copy(inicio = 720, fin = 780)) }
        assertEquals(lunes.atTime(11, 50), programado())
        abrir().cambiar { eventos.guardar(guardado.copy(alarma = Alarma(10, activa = false))) }
        assertNull(sistema.programado)
        assertEquals(Alarma(10, activa = false), eventos.conAlarma(lunes).single().alarma)
        abrir().cambiar { eventos.guardar(guardado) }
        assertEquals(lunes.atTime(9, 50), programado())
        abrir().cambiar { eventos.borrar(guardado.id) }
        assertNull(sistema.programado)
    }

    @Test
    fun correrAvisaLunesMiercolesYViernesALas7() {
        sinResumen()
        val dias = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        crear("Correr", Alarma(7 * 60), dias)
        pasarHasta(lunes.plusDays(7).atTime(6, 59))
        assertEquals(
            listOf(0L, 2L, 4L).map { lunes.plusDays(it).atTime(7, 0) },
            sistema.mostrados.map { it.momento },
        )
        assertEquals(lunes.plusDays(7).atTime(7, 0), programado())
    }

    @Test
    fun unaActividadSinRecordatorioNoTieneHora() {
        sinResumen()
        crear("Estudiar", null)
        assertNull(sistema.programado)
    }

    @Test
    fun noRecuerdaLoHechoLoQueDescansaNiLoQueEstaEnMarcha() {
        sinResumen()
        val correr = crear("Correr", Alarma(420))
        val leer = crear("Leer", Alarma(420))
        enMarcha = crear("Estudiar", Alarma(420))
        crear("Nadar", Alarma(420))
        actividades.marcar(correr, lunes, Marca.HECHO)
        actividades.marcar(leer, lunes, Marca.DESCANSO)
        a(lunes, 7)
        abrir().revisar()
        assertEquals(listOf("Nadar"), titulos())
        assertEquals("Hoy te toca.", sistema.mostrados.single().texto)
        assertEquals(lunes.plusDays(1).atTime(7, 0), programado())
    }

    @Test
    fun elRecordatorioCuentaLaRacha() {
        sinResumen()
        val correr = crear("Correr", Alarma(420))
        actividades.marcar(correr, lunes, Marca.HECHO)
        a(lunes.plusDays(1), 7)
        abrir().revisar()
        assertEquals("Hoy te toca. Tu racha es de 1 día.", sistema.mostrados.single().texto)
    }

    @Test
    fun elResumenDiceLoQueFaltaYCallaSiNoFaltaNada() {
        val correr = crear("Correr", null)
        val leer = crear("Leer", null)
        crear("Nadar", null, setOf(DayOfWeek.SUNDAY))
        assertEquals(lunes.atTime(20, 0), programado())
        a(lunes, 20)
        abrir().revisar()
        assertEquals("Te faltan 2 actividades hoy", titulos().single())
        assertEquals("Correr, Leer", sistema.mostrados.single().texto)

        val martes = lunes.plusDays(1)
        listOf(correr, leer).forEach { actividades.marcar(it, martes, Marca.HECHO) }
        a(martes, 20)
        abrir().revisar()
        assertEquals(1, sistema.mostrados.size)
        assertEquals(martes.plusDays(1).atTime(20, 0), programado())
    }

    @Test
    fun ponerUnaHoraQueYaPasoEmpiezaManana() {
        sinResumen()
        a(lunes, 20)
        crear("Correr", Alarma(420))
        abrir().revisar()
        assertTrue(sistema.mostrados.isEmpty())
        assertEquals(lunes.plusDays(1).atTime(7, 0), programado())
    }

    @Test
    fun trasEstarApagadoAvisaSoloLoQueAunSirve() {
        sinResumen()
        crear("Correr", Alarma(420))
        abrir().cambiar {
            eventos.guardar(reunion())
            eventos.guardar(reunion(fecha = lunes.plusDays(1)).copy(titulo = "Terminada", inicio = 480, fin = 540))
            eventos.guardar(reunion(fecha = lunes.plusDays(1)).copy(titulo = "Empezada"))
        }
        a(lunes.plusDays(1), 10, 5) // Encendido un día después.
        abrir().revisar()
        assertEquals(listOf("Correr", "Empezada"), titulos())
        assertEquals(lunes.plusDays(1).atTime(7, 0), sistema.mostrados.first().momento)
    }

    @Test
    fun desactivarLasNotificacionesLasCallaYReactivarNoTraeLasViejas() {
        abrir().cambiar { eventos.guardar(reunion()) }
        abrir().cambiar { ajustes.guardar(ajustes.actuales.copy(activas = false)) }
        assertNull(sistema.programado)
        a(lunes, 9, 55)
        abrir().revisar()
        abrir().cambiar { ajustes.guardar(ajustes.actuales.copy(activas = true)) }
        abrir().revisar()
        assertTrue(sistema.mostrados.isEmpty())
    }

    @Test
    fun laAlarmaSigueLaHoraLocalAlViajarSinRepetirse() {
        sinResumen()
        crear("Correr", Alarma(420))
        zona = ZoneId.of("Europe/Madrid")
        ahora = lunes.atTime(6, 0).atZone(zona).toInstant()
        abrir().revisar()
        assertEquals(lunes.atTime(7, 0), programado())
        a(lunes, 7)
        abrir().revisar()
        assertEquals(1, sistema.mostrados.size)

        zona = ZoneId.of("America/Bogota") // Vuelve a ser medianoche del mismo día.
        abrir().revisar()
        assertEquals(lunes.plusDays(1).atTime(7, 0), programado())
        pasarHasta(lunes.atTime(12, 0))
        assertEquals(1, sistema.mostrados.size)
    }

    @Test
    fun elCambioDeHorarioNoSaltaNiRepiteAlarmas() {
        sinResumen()
        zona = ZoneId.of("Europe/Madrid")
        // El 25 de octubre de 2026 las 2:30 pasan dos veces; el 28 de marzo de 2027, ninguna.
        for (dia in listOf(LocalDate.of(2026, 10, 25), LocalDate.of(2027, 3, 28))) {
            sistema.mostrados.clear()
            a(dia, 0)
            abrir().cambiar { eventos.guardar(Evento(0, "Turno $dia", dia, 150, 300, alarma = Alarma(0))) }
            pasarHasta(dia.atTime(12, 0))
            assertEquals(listOf("Turno $dia"), titulos())
        }
        // Una alarma creada en la segunda vuelta de esa hora suena en esa misma vuelta.
        val repetido = LocalDate.of(2028, 10, 29)
        ahora = repetido.atTime(2, 10).atZone(zona).withLaterOffsetAtOverlap().toInstant()
        abrir().cambiar { eventos.guardar(Evento(0, "Tarde", repetido, 150, 300, alarma = Alarma(0))) }
        assertTrue(sistema.programado!! > ahora)
    }

    @Test
    fun unEventoDeTodoElDiaCuentaDesdeLas9() {
        val feria = reunion(Alarma(24 * 60), lunes.plusDays(2)).copy(todoElDia = true)
        abrir().cambiar { eventos.guardar(feria) }
        a(lunes.plusDays(1), 9)
        abrir().revisar()
        assertEquals("Mañana, todo el día", sistema.mostrados.single().texto)
    }

    private fun suscribir(diasAntes: Int = 1, desde: LocalDate = lunes.plusDays(4)): PagoFijo {
        val categoria = finanzas.categorias().single { it.nombre == "Entretenimiento" }
        val nuevo = PagoFijo(0, "Música", 1_990_000, categoria, Frecuencia.MENSUAL, desde, diasAntes, Alarma(540))
        abrir().cambiar { finanzas.guardarPagoFijo(nuevo) }
        return finanzas.pagosFijos().last()
    }

    @Test
    fun avisaAntesDeCadaCobroAunqueElAnteriorSigaSinRegistrar() {
        suscribir()
        assertEquals(lunes.plusDays(3).atTime(9, 0), programado())
        pasarHasta(lunes.plusMonths(1).plusDays(10).atStartOfDay())
        assertEquals(
            listOf(LocalDate.of(2026, 6, 4), LocalDate.of(2026, 7, 4)).map { it.atTime(9, 0) },
            sistema.mostrados.map { it.momento },
        )
        assertEquals(TipoAviso.PAGO, sistema.mostrados.first().tipo)
        assertEquals("Música", titulos().first())
        assertEquals("$19.900 · Se cobra mañana", sistema.mostrados.first().texto)
    }

    @Test
    fun conElBloqueoEncendidoElAvisoDeUnCobroNoDiceElValor() {
        ocultarMontos = true
        suscribir()
        pasarHasta(lunes.plusDays(3).atTime(9, 0))
        assertEquals("Se cobra mañana", sistema.mostrados.single().texto)
        // El historial lo guarda completo, para mostrarlo si se apaga el bloqueo.
        assertEquals("$19.900 · Se cobra mañana", historial.todos().single().texto)
        val evento = historial.todos().single().copy(tipo = TipoAviso.EVENTO)
        assertEquals(evento, evento.sinMonto())
    }

    @Test
    fun avisaDeUnaDeudaMientrasFaltePagarla() {
        val vence = lunes.plusDays(4)
        fun deber(persona: String, sentido: SentidoDeuda): Deuda {
            val nueva = Deuda(0, sentido, persona, "", 5_000_000, lunes, vence = vence, alarma = Alarma(540))
            abrir().cambiar { finanzas.guardarDeuda(nueva) }
            return finanzas.deudas().last()
        }
        val laura = deber("Laura", SentidoDeuda.ME_DEBEN)
        val pagada = deber("Ana", SentidoDeuda.DEBO)
        val cerrada = deber("Luis", SentidoDeuda.DEBO)
        assertEquals(vence.minusDays(1).atTime(9, 0), programado())
        abrir().cambiar {
            finanzas.abonar(laura, "a", 2_000_000, lunes)
            finanzas.abonar(pagada, "b", 5_000_000, lunes)
            finanzas.guardarDeuda(cerrada.copy(cerrada = true))
        }
        ocultarMontos = true
        pasarHasta(vence.plusDays(20).atStartOfDay())
        val aviso = sistema.mostrados.single()
        assertEquals(TipoAviso.DEUDA, aviso.tipo)
        assertEquals("Cobrar a Laura", aviso.titulo)
        assertEquals("Vence mañana", aviso.texto)
        assertEquals("$30.000 · Vence mañana", historial.todos().single().texto)
        assertNull(programado())
    }

    @Test
    fun noAvisaDeUnCobroYaPagadoUOmitidoNiDeUnoQueYaPaso() {
        val pago = suscribir(diasAntes = 3)
        val cobro = pago.desde
        abrir().cambiar { finanzas.pagar(pago.id, cobro, pago.movimiento(cobro, lunes.atTime(8, 0))) }
        assertEquals(LocalDate.of(2026, 7, 2).atTime(9, 0), programado())
        // Borrar el gasto lo deja otra vez pendiente.
        abrir().cambiar { finanzas.borrar(finanzas.movimientos().single().id) }
        assertEquals(LocalDate.of(2026, 6, 2).atTime(9, 0), programado())
        abrir().cambiar { finanzas.omitir(pago.id, cobro) }
        assertEquals(LocalDate.of(2026, 7, 2).atTime(9, 0), programado())

        a(LocalDate.of(2026, 7, 6), 8) // Apagado hasta después del cobro del 5 de julio.
        abrir().revisar()
        assertTrue(sistema.mostrados.isEmpty())
        assertEquals(LocalDate.of(2026, 8, 2).atTime(9, 0), programado())
        abrir().cambiar { finanzas.borrarPagoFijo(pago.id) }
        assertNull(sistema.programado)
    }

    @Test
    fun elHistorialSeLeeSeBorraYNoCreceSinFin() {
        repeat(MAXIMO_AVISOS + 5) {
            val aviso = Aviso(TipoAviso.EVENTO, it.toLong(), lunes.atTime(9, 0), "Aviso $it", "")
            assertTrue(historial.agregar(aviso))
            assertEquals(false, historial.agregar(aviso))
        }
        assertEquals(MAXIMO_AVISOS, historial.todos().size)
        assertEquals("Aviso ${MAXIMO_AVISOS + 4}", historial.todos().first().titulo)
        historial.marcarLeidos()
        assertTrue(historial.todos().all { it.leido })
        historial.borrarTodos()
        assertTrue(historial.todos().isEmpty())
    }

    @Test
    fun laAlarmaRealNotificaYSeMarcaHechaDesdeLaNotificacion() {
        val app = contexto as AgendaApp
        val alarmas = shadowOf(app.getSystemService(AlarmManager::class.java))
        val avisos = shadowOf(app.getSystemService(NotificationManager::class.java))
        val hoy = LocalDate.now()
        val correr = Actividad(
            0, "Correr", ColorEvento.AZUL, null, hoy,
            listOf(Regla(hoy, DayOfWeek.entries.toSet(), 300, 7)), Alarma(0),
        )
        val id = app.avisos.cambiar { app.actividades.guardar(correr) }
        assertEquals(1, alarmas.scheduledAlarms.size)

        app.ajustesAvisos.revisado = hoy.minusDays(1).atTime(12, 0) // Apagado desde ayer.
        ReceptorAvisos().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        val notificacion = avisos.allNotifications.first { it.extras.getString("android.title") == "Correr" }
        val hecha = shadowOf(notificacion.actions.single().actionIntent).savedIntent
        ReceptorAvisos().onReceive(app, hecha)
        assertEquals(Marca.HECHO, app.actividades.registros().getValue(id).single().marca)
        assertTrue(avisos.allNotifications.none { it.extras.getString("android.title") == "Correr" })

        app.avisos.cambiar { app.actividades.borrar(id) }
        ReceptorAvisos().onReceive(app, hecha) // La actividad ya no existe.
        assertTrue(app.actividades.registros().isEmpty())
    }

    @Test
    fun actualizarDesdeLaVersion2ConservaEventosYActividades() {
        // Lo mismo que tenía la 0.3.0: las tablas de ahora sin lo que añadieron las siguientes.
        crear("Correr", null)
        eventos.guardar(reunion(alarma = null))
        val ruta = contexto.getDatabasePath("agenda.db").path
        base.close()
        SQLiteDatabase.openDatabase(ruta, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.volverALaVersion(2)
        }
        BaseDatos(contexto).use {
            assertEquals("Reunión", AlmacenEventos(it).entre(lunes, lunes).single().titulo)
            val correr = AlmacenActividades(it).todas().single()
            assertEquals("Correr", correr.nombre)
            assertNull(correr.alarma)
            assertTrue(AlmacenAvisos(it).todos().isEmpty())
        }
    }
}
