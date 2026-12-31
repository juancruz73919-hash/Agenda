package com.agenda.personal

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.ui.AgendaTheme
import com.agenda.personal.ui.PantallaAgenda

class MainActivity : ComponentActivity() {
    private val almacen by lazy { AlmacenEventos(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val barras = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = barras, navigationBarStyle = barras)
        setContent {
            AgendaTheme {
                PantallaAgenda(almacen)
            }
        }
    }

    override fun onDestroy() {
        almacen.close()
        super.onDestroy()
    }
}
