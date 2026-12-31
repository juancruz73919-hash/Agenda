package com.agenda.personal

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.agenda.personal.ui.AgendaTheme
import com.agenda.personal.ui.PantallaPrincipal

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val barras = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = barras, navigationBarStyle = barras)
        val app = application as AgendaApp
        setContent {
            AgendaTheme {
                PantallaPrincipal(app.eventos, app.actividades, app.finanzas, app.temporizador)
            }
        }
    }
}
