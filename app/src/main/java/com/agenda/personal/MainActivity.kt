package com.agenda.personal

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.agenda.personal.datos.TipoAviso
import com.agenda.personal.ui.AgendaTheme
import com.agenda.personal.ui.PantallaPrincipal
import com.agenda.personal.ui.Pestana

class MainActivity : ComponentActivity() {
    /** Lo que abre la notificación o el widget que se tocó, hasta que la pantalla lo muestra. */
    private var destino: Pestana? by mutableStateOf(null)

    /** Si [destino] es Finanzas por el aviso de una deuda, y no por el de un cobro. */
    private var aDeudas by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val barras = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = barras, navigationBarStyle = barras)
        // Al girar el celular el intent es el mismo, pero ya se atendió.
        if (savedInstanceState == null) irA(intent)
        val app = application as AgendaApp
        setContent {
            AgendaTheme {
                PantallaPrincipal(
                    eventos = app.eventos,
                    almacen = app.actividades,
                    registros = app.registros,
                    finanzas = app.finanzas,
                    logros = app.logros,
                    proyectos = app.proyectos,
                    universidad = app.universidad,
                    conocimiento = app.conocimiento,
                    bienestar = app.bienestar,
                    bloqueo = app.bloqueo,
                    control = app.temporizador,
                    avisos = app.avisos,
                    historial = app.historial,
                    ajustes = app.ajustesAvisos,
                    destino = destino,
                    aDeudas = aDeudas,
                    alLlegar = { destino = null },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Por si el sistema borró las alarmas, por ejemplo al forzar el cierre de la app.
        val app = application as AgendaApp
        app.bloqueo.alVolver()
        app.temporizador.recuperar()
        app.avisos.revisar()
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
        irA(intent)
    }

    private fun irA(intent: Intent) {
        aDeudas = intent.getStringExtra(EXTRA_TIPO) == TipoAviso.DEUDA.name
        destino = destinoDe(intent)
    }

    private fun destinoDe(intent: Intent): Pestana? =
        when (TipoAviso.entries.find { it.name == intent.getStringExtra(EXTRA_TIPO) }) {
            null -> Pestana.entries.find { it.name == intent.getStringExtra(EXTRA_PESTANA) }
            TipoAviso.EVENTO -> Pestana.CALENDARIO
            TipoAviso.PAGO, TipoAviso.DEUDA -> Pestana.FINANZAS
            TipoAviso.BIENESTAR -> Pestana.MAS
            TipoAviso.ACTIVIDAD, TipoAviso.PENDIENTES, TipoAviso.TEMPORIZADOR -> Pestana.ACTIVIDADES
        }
}
