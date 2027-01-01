package com.agenda.personal

import android.content.Context
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenCuentas
import com.agenda.personal.datos.AlmacenEntrenamientos
import com.agenda.personal.datos.AlmacenEstudio
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.AlmacenHorario
import com.agenda.personal.datos.AlmacenListas
import com.agenda.personal.datos.AlmacenRutinas
import com.agenda.personal.datos.AlmacenUniversidad
import com.agenda.personal.datos.BaseDatos
import com.agenda.personal.datos.Clase
import com.agenda.personal.datos.Cuenta
import com.agenda.personal.datos.CuentaDinero
import com.agenda.personal.datos.Deuda
import com.agenda.personal.datos.Ejercicio
import com.agenda.personal.datos.Evento
import com.agenda.personal.datos.Ficha
import com.agenda.personal.datos.Lista
import com.agenda.personal.datos.Materia
import com.agenda.personal.datos.Mazo
import com.agenda.personal.datos.MetaAhorro
import com.agenda.personal.datos.Musculo
import com.agenda.personal.datos.Rutina
import com.agenda.personal.datos.SIN_FECHA
import com.agenda.personal.datos.SentidoDeuda
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Las versiones 0.18.0 a 0.23.0 también se publicaron por separado, cada una solo con sus tablas. Venga
 * de la que venga, la app conserva lo guardado y tiene lo de todas.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActualizarDesdeParalelasTest {
    private val contexto = RuntimeEnvironment.getApplication()
    private val dia = LocalDate.of(2026, 6, 1)

    private val deCuentas = listOf("cuentas")
    private val deRutinas = listOf("rutina_eventos", "rutinas")
    private val deAhorro = listOf("movimientos_deuda", "deudas", "aportes", "metas_ahorro")
    private val deListas = listOf("articulos", "listas")

    private class Datos(contexto: Context, base: BaseDatos) {
        val eventos = AlmacenEventos(base)
        val finanzas = AlmacenFinanzas(base, contexto.getSharedPreferences("prueba", Context.MODE_PRIVATE))
        val cuentas = AlmacenCuentas(base, eventos)
        val rutinas = AlmacenRutinas(base, eventos)
        val listas = AlmacenListas(base)

        fun cuantos() = listOf(
            cuentas.todas().size,
            rutinas.todas().sumOf { it.eventos.size },
            finanzas.metas().size,
            finanzas.deudas().size,
            listas.articulos().size,
        )
    }

    private fun Datos.llenar() {
        cuentas.guardar(Cuenta(titulo = "Viaje", fecha = dia, desde = dia))
        rutinas.guardar(Rutina(nombre = "Mañana").con(Evento(titulo = "Correr", fecha = SIN_FECHA, inicio = 420, fin = 480)))
        finanzas.guardarMeta(MetaAhorro(0, "Bicicleta", 60_000_000, null))
        finanzas.guardarDeuda(Deuda(0, SentidoDeuda.ME_DEBEN, "Laura", "", 20_000_000, dia))
        listas.agregar(listas.guardar(Lista(nombre = "Mercado")), "Leche")
    }

    /** Deja la base como la de una versión de prueba, con [faltan] sin crear, y abre la app nueva. */
    private fun actualizar(version: Int, faltan: List<String>, quedan: List<Int>) {
        BaseDatos(contexto).use { base ->
            Datos(contexto, base).run {
                eventos.guardar(Evento(titulo = "Yoga", fecha = dia, inicio = 0, fin = 60))
                llenar()
            }
            base.writableDatabase.volverALaVersion(14)
            faltan.forEach { base.writableDatabase.execSQL("DROP TABLE $it") }
            base.writableDatabase.version = version
        }
        BaseDatos(contexto).use { base ->
            Datos(contexto, base).run {
                assertEquals("Yoga", eventos.entre(dia, dia).single().titulo)
                assertEquals(quedan, cuantos())
                llenar() // Lo que faltaba también se puede usar.
                assertEquals(quedan.map { it + 1 }, cuantos())
            }
        }
    }

    @Test
    fun desdeBienestarPaletasOInicio() =
        actualizar(10, deCuentas + deRutinas + deAhorro + deListas, listOf(0, 0, 0, 0, 0))

    @Test
    fun desdeCuentas() = actualizar(11, deRutinas + deAhorro + deListas, listOf(1, 0, 0, 0, 0))

    @Test
    fun desdeRutinas() = actualizar(12, deCuentas + deAhorro + deListas, listOf(0, 1, 0, 0, 0))

    @Test
    fun desdeAhorroYDeudas() = actualizar(13, deCuentas + deRutinas + deListas, listOf(0, 0, 1, 1, 0))

    @Test
    fun desdeListas() = actualizar(14, deCuentas + deRutinas + deAhorro, listOf(0, 0, 0, 0, 1))

    /** Lo mismo con las de prueba 0.31.0 (entrenamientos, base 18) y 0.32.0 (tarjetas de estudio, base 19). */
    private fun actualizarGymOEstudio(version: Int, faltan: List<String>) {
        fun AlmacenEstudio.llenar() = guardar(listOf(Ficha(mazoId = guardar(Mazo(nombre = "Física")), pregunta = "a", respuesta = "b")))
        fun gym(base: BaseDatos) = AlmacenEntrenamientos(base, AlmacenActividades(base))
        val press = Ejercicio(nombre = "Press de prueba", musculo = Musculo.PECHO)
        val conEstudio = "fichas" !in faltan
        BaseDatos(contexto).use { base ->
            AlmacenEstudio(base).llenar()
            gym(base).guardar(press)
            faltan.forEach { base.writableDatabase.execSQL("DROP TABLE $it") }
            base.writableDatabase.version = version
        }
        BaseDatos(contexto).use { base ->
            assertEquals(if (conEstudio) 1 else 0, AlmacenEstudio(base).fichas().size)
            assertEquals(if (conEstudio) 0 else 1, gym(base).ejercicios().count { it.nombre == press.nombre })
            AlmacenEstudio(base).llenar()
            gym(base).guardar(press)
            assertEquals(if (conEstudio) 2 else 1, AlmacenEstudio(base).fichas().size)
            assertEquals(if (conEstudio) 1 else 2, gym(base).ejercicios().count { it.nombre == press.nombre })
        }
    }

    @Test
    fun desdeEntrenamientos() = actualizarGymOEstudio(18, listOf("fichas", "mazos"))

    @Test
    fun desdeTarjetasDeEstudio() =
        actualizarGymOEstudio(19, listOf("series", "entrenamiento_ejercicio", "entrenamientos", "ejercicios"))

    private val deCuentasDinero = listOf("traslados", "movimientos_cuenta", "cuentas_dinero")
    private val deHorario = listOf("marcas_clase", "clases", "fechas_periodo", "faltas_permitidas")

    /** Lo mismo con las de prueba 0.37.0 (cuentas separadas, base 20) y 0.39.0 (horario de clases, base 21). */
    private fun actualizarFinanzasOHorario(version: Int, faltan: List<String>, cuentas: Int, clases: Int) {
        fun finanzas(base: BaseDatos) = AlmacenFinanzas(base, contexto.getSharedPreferences("prueba", Context.MODE_PRIVATE))
        fun universidad(base: BaseDatos) = AlmacenUniversidad(base, AlmacenEventos(base))
        fun horario(base: BaseDatos) = AlmacenHorario(base, universidad(base))
        fun llenar(base: BaseDatos) {
            finanzas(base).guardarCuenta(CuentaDinero(nombre = "Nequi"))
            val materia = universidad(base).materias().single()
            horario(base).guardar(listOf(Clase(materiaId = materia.id, dia = dia.dayOfWeek, inicio = 480, fin = 600)))
        }
        BaseDatos(contexto).use { base ->
            universidad(base).guardarMateria(Materia(nombre = "Física", creditos = 3, periodo = 20261))
            AlmacenEventos(base).guardar(Evento(titulo = "Yoga", fecha = dia, inicio = 0, fin = 60))
            llenar(base)
            faltan.forEach { base.writableDatabase.execSQL("DROP TABLE $it") }
            base.writableDatabase.version = version
        }
        BaseDatos(contexto).use { base ->
            assertEquals("Yoga", AlmacenEventos(base).entre(dia, dia).single().titulo)
            assertEquals("Física", universidad(base).materias().single().nombre)
            assertEquals(cuentas, finanzas(base).cuentasDinero().count { it.nombre == "Nequi" })
            assertEquals(clases, horario(base).horario().clases.size)
            llenar(base)
            assertEquals(cuentas + 1, finanzas(base).cuentasDinero().count { it.nombre == "Nequi" })
            assertEquals(clases + 1, horario(base).horario().clases.size)
        }
    }

    @Test
    fun desdeDescansoOPasos() = actualizarFinanzasOHorario(19, deCuentasDinero + deHorario, cuentas = 0, clases = 0)

    @Test
    fun desdeCuentasSeparadas() = actualizarFinanzasOHorario(20, deHorario, cuentas = 1, clases = 0)

    @Test
    fun desdeHorario() = actualizarFinanzasOHorario(21, deCuentasDinero, cuentas = 0, clases = 1)
}
