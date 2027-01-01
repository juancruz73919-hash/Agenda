package com.agenda.personal

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import com.agenda.personal.ui.AgendaTheme
import com.agenda.personal.ui.SubPantalla

/** Para qué se usan los datos de salud. La abre Health Connect desde su pantalla de permisos, que la exige. */
class PrivacidadActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val barras = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = barras, navigationBarStyle = barras)
        setContent {
            AgendaTheme((application as AgendaApp).apariencia.paleta) {
                SubPantalla(R.string.tus_datos_de_salud, ::finish) {
                    Text(stringResource(R.string.ayuda_health_connect))
                    Text(stringResource(R.string.privacidad_salud))
                }
            }
        }
    }
}
