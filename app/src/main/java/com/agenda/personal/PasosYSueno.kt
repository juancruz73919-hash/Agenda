package com.agenda.personal

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.agenda.personal.datos.AjustesBienestar
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.OrigenPasos
import com.agenda.personal.datos.Sueno
import com.agenda.personal.datos.TramoDePasos
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lo que guarda el sistema, para no perder ninguno si la app no se abre en varios días. */
internal const val DIAS_DEL_CELULAR = 9L

/** Health Connect no da más a quien acaba de recibir el permiso. */
private const val DIAS_DE_HEALTH_CONNECT = 29L

/** El contador de pasos de este celular. */
interface ContadorDePasos {
    /** Si el celular puede contar pasos sin ayuda de otro aparato. */
    fun disponible(): Boolean
    fun tienePermiso(): Boolean

    /** Empieza a contar, también con la app cerrada. Volver a llamarlo puede olvidar lo que no se haya leído. */
    suspend fun empezar()
    suspend fun parar()

    /** Cuándo se empezó por última vez en este celular, o null si no se está contando. */
    fun empezoEn(): Instant?

    /** Los pasos de cada hora desde [desde], que es una hora en punto. Solo las horas con pasos. */
    suspend fun leer(desde: Instant): Map<Instant, Int>
}

enum class EstadoHealthConnect { LISTO, FALTA_INSTALAR, NO_DISPONIBLE }

/** Lo que otras apps, y los relojes que se conectan con ellas, guardan en el celular. */
interface FuenteDeSalud {
    fun estado(): EstadoHealthConnect

    /** Los permisos que la persona ya dio, de [permisosDeSalud]. */
    suspend fun permisos(): Set<String>

    /** Sin contar dos veces lo que midieron varios aparatos. Solo los días con pasos. */
    suspend fun pasos(desde: LocalDate, hasta: LocalDate): Map<LocalDate, Int>
    suspend fun suenos(desde: Instant): List<Sueno>
}

/** Trae los pasos y el sueño automáticos a [AlmacenBienestar]. No hace nada hasta que la persona lo enciende. */
class PasosYSueno(
    private val almacen: AlmacenBienestar,
    val contador: ContadorDePasos,
    val salud: FuenteDeSalud,
    private val alcance: CoroutineScope,
    /** Revisa de vez en cuando con la app cerrada, o deja de hacerlo. */
    private val programar: (Boolean) -> Unit = {},
) {
    /** Las pantallas los observan. Dicen si la última lectura de cada origen falló. */
    var falloElCelular by mutableStateOf(false)
        private set
    var falloHealthConnect by mutableStateOf(false)
        private set

    /** Lo que la persona permite leer de Health Connect. Null hasta la primera lectura. */
    var permisos: Set<String>? by mutableStateOf(null)
        private set

    private val turno = Mutex()

    /** Hace algo que debe terminar aunque la persona salga de la pantalla. */
    fun lanzar(accion: suspend PasosYSueno.() -> Unit) {
        alcance.launch { accion() }
    }

    private fun cambiar(cambio: (AjustesBienestar) -> AjustesBienestar) = almacen.guardar(cambio(almacen.ajustes()))

    /** Llamar cuando ya se tiene el permiso. */
    suspend fun encenderCelular() {
        cambiar { it.copy(contarPasos = true) }
        programar(true)
        turno.withLock { falloElCelular = !intentar { contador.empezar() } }
        sincronizar()
    }

    suspend fun apagarCelular() {
        cambiar { it.copy(contarPasos = false) }
        programar(false)
        turno.withLock {
            intentar { contador.parar() }
            falloElCelular = false
        }
    }

    suspend fun encenderHealthConnect() {
        cambiar { it.copy(healthConnect = true) }
        sincronizar()
    }

    fun apagarHealthConnect() {
        cambiar { it.copy(healthConnect = false) }
        falloHealthConnect = false
    }

    /** Lee lo que falte de los orígenes encendidos. Se puede llamar cuantas veces haga falta. */
    suspend fun sincronizar(ahora: Instant = Instant.now(), zona: ZoneId = ZoneId.systemDefault()) = turno.withLock {
        val ajustes = almacen.ajustes()
        if (ajustes.contarPasos && contador.tienePermiso()) {
            programar(true)
            falloElCelular = !intentar { leerCelular(ahora, zona) }
        }
        if (ajustes.healthConnect) falloHealthConnect = !intentar { leerHealthConnect(ahora, zona) }
    }

    /** Solo los del celular, que son los que se pierden si nadie los lee. */
    suspend fun leerConLaAppCerrada() = turno.withLock {
        if (almacen.ajustes().contarPasos && contador.tienePermiso()) {
            intentar { leerCelular(Instant.now(), ZoneId.systemDefault()) }
        }
    }

    private suspend fun leerCelular(ahora: Instant, zona: ZoneId) {
        val desde = ahora.atZone(zona).toLocalDate().minusDays(DIAS_DEL_CELULAR).atStartOfDay(zona).toInstant()
            .truncatedTo(ChronoUnit.HOURS)
        // Encendido pero sin empezar: pasa al restaurar una copia en otro celular.
        if (contador.empezoEn() == null) contador.empezar()
        val horas = contador.leer(desde)
        almacen.guardarPasos(
            OrigenPasos.CELULAR,
            horas.map { (hora, pasos) ->
                TramoDePasos(hora.epochSecond / 3600, hora.atZone(zona).toLocalDate(), pasos)
            },
        )
        // Un día entero sin un paso es raro: tal vez el sistema dejó de contar. No se hace antes de ese día,
        // porque los pasos recién dados tardan en aparecer y empezar de nuevo los perdería.
        val haceUnDia = ahora.minus(1, ChronoUnit.DAYS)
        val empezo = contador.empezoEn()
        if (horas.keys.none { it > haceUnDia } && empezo != null && empezo < haceUnDia) contador.empezar()
    }

    private suspend fun leerHealthConnect(ahora: Instant, zona: ZoneId) {
        val permisos = salud.permisos().also { this.permisos = it }
        val hoy = ahora.atZone(zona).toLocalDate()
        val desde = hoy.minusDays(DIAS_DE_HEALTH_CONNECT)
        if (PERMISO_PASOS in permisos) {
            almacen.guardarPasos(
                OrigenPasos.HEALTH_CONNECT,
                salud.pasos(desde, hoy).map { (dia, pasos) -> TramoDePasos(dia.toEpochDay(), dia, pasos) },
            )
        }
        if (PERMISO_SUENO in permisos) {
            val inicio = desde.atStartOfDay(zona).toInstant()
            almacen.importar(salud.suenos(inicio).filter { it.endTime > it.startTime && it.endTime <= ahora }, inicio)
        }
    }

    /** Si [accion] terminó bien. Lo que lee es de otra app, que puede fallar de cualquier forma. */
    private suspend fun intentar(accion: suspend () -> Unit): Boolean = try {
        accion()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("Agenda", "No se pudieron leer los datos de salud", e)
        false
    }
}
