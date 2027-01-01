package com.agenda.personal

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.agenda.personal.datos.TipoAviso
import com.agenda.personal.ui.AgendaTheme
import com.agenda.personal.ui.Destino
import com.agenda.personal.ui.Llegada
import com.agenda.personal.ui.LocalLlegada
import com.agenda.personal.ui.PantallaPrincipal
import com.agenda.personal.ui.Pestana
import com.agenda.personal.ui.SeccionFinanzas

class MainActivity : ComponentActivity() {
    /** Lo que abre la notificación o el widget que se tocó, hasta que la pantalla lo muestra. */
    private var destino: Destino? by mutableStateOf(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val barras = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = barras, navigationBarStyle = barras)
        // Al girar el celular el intent es el mismo, pero ya se atendió.
        if (savedInstanceState == null) destino = destinoDe(intent)
        val app = application as AgendaApp
        setContent {
            AgendaTheme(app.apariencia.paleta) {
                val llegada = remember { Llegada() }
                CompositionLocalProvider(LocalLlegada provides llegada) {
                    PantallaPrincipal(
                        eventos = app.eventos,
                        almacen = app.actividades,
                        registros = app.registros,
                        finanzas = app.finanzas,
                        logros = app.logros,
                        entrenamientos = app.entrenamientos,
                        rpg = app.rpg,
                        proyectos = app.proyectos,
                        universidad = app.universidad,
                        almacenHorario = app.horario,
                        estudio = app.estudio,
                        rutinas = app.rutinas,
                        listas = app.listas,
                        idiomas = app.idiomas,
                        cuentas = app.cuentas,
                        conocimiento = app.conocimiento,
                        bienestar = app.bienestar,
                        pasosYSueno = app.pasosYSueno,
                        bloqueo = app.bloqueo,
                        apariencia = app.apariencia,
                        control = app.temporizador,
                        descanso = app.descanso,
                        avisos = app.avisos,
                        historial = app.historial,
                        ajustes = app.ajustesAvisos,
                        inicio = app.ajustesInicio,
                        copias = app.copias,
                        buscador = app.buscador,
                        destino = destino,
                        alLlegar = { destino = null },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Por si el sistema borró las alarmas, por ejemplo al forzar el cierre de la app.
        val app = application as AgendaApp
        app.bloqueo.alVolver()
        app.temporizador.recuperar()
        app.descanso.recuperar()
        app.avisos.revisar()
        app.pasosYSueno.lanzar { sincronizar() }
    }

    override fun onStop() {
        super.onStop()
        val app = application as AgendaApp
        // Al volver a la pantalla de inicio, los widgets muestran lo que se cambió aquí.
        app.widgets.actualizar()
        // Girar el celular no es salir de la app.
        if (!isChangingConfigurations) app.bloqueo.alSalir()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        destino = destinoDe(intent)
    }

    private fun destinoDe(intent: Intent): Destino? =
        when (TipoAviso.entries.find { it.name == intent.getStringExtra(EXTRA_TIPO) }) {
            null -> Pestana.entries.find { it.name == intent.getStringExtra(EXTRA_PESTANA) }?.let { Destino(it) }
            TipoAviso.EVENTO -> Destino(Pestana.CALENDARIO)
            TipoAviso.PAGO -> Destino(Pestana.FINANZAS, SeccionFinanzas.PLAN)
            TipoAviso.DEUDA -> Destino(Pestana.FINANZAS, SeccionFinanzas.DEUDAS)
            TipoAviso.BIENESTAR -> Destino(Pestana.MAS)
            TipoAviso.CUENTA -> Destino(Pestana.CALENDARIO, cuentas = true)
            TipoAviso.SEMANA -> Destino(Pestana.MAS, resumenSemanal = true)
            TipoAviso.DESCANSO -> Destino(Pestana.MAS, entrenamiento = true)
            TipoAviso.ACTIVIDAD, TipoAviso.PENDIENTES, TipoAviso.TEMPORIZADOR -> Destino(Pestana.ACTIVIDADES)
        }
}
