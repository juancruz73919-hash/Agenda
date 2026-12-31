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

class MainActivity : ComponentActivity() {
    /** De qué habla la notificación que se tocó, hasta que la pantalla lo muestra. */
    private var destino: TipoAviso? by mutableStateOf(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val barras = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = barras, navigationBarStyle = barras)
        // Al girar el celular el intent es el mismo, pero ya se atendió.
        if (savedInstanceState == null) destino = tipoDe(intent)
        val app = application as AgendaApp
        setContent {
            AgendaTheme {
                PantallaPrincipal(
                    eventos = app.eventos,
                    almacen = app.actividades,
                    registros = app.registros,
                    finanzas = app.finanzas,
                    logros = app.logros,
                    bloqueo = app.bloqueo,
                    control = app.temporizador,
                    avisos = app.avisos,
                    historial = app.historial,
                    ajustes = app.ajustesAvisos,
                    destino = destino,
                    alLlegar = { destino = null },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Por si el sistema borró las alarmas, por ejemplo al forzar el cierre de la app.
        val app = application as AgendaApp
        app.temporizador.recuperar()
        app.avisos.revisar()
    }

    override fun onStop() {
        super.onStop()
        // Girar el celular no es salir de la app.
        if (!isChangingConfigurations) (application as AgendaApp).bloqueo.cerrar()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        destino = tipoDe(intent)
    }

    private fun tipoDe(intent: Intent): TipoAviso? =
        TipoAviso.entries.find { it.name == intent.getStringExtra(EXTRA_TIPO) }
}
