package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.Moneda
import com.agenda.personal.Proyeccion
import com.agenda.personal.R
import com.agenda.personal.aCentavos
import com.agenda.personal.formato
import com.agenda.personal.mesCorto
import java.time.LocalDate

/** Con cuánto se terminaría el mes y de dónde sale. Lo que se escribe aquí no se guarda. */
@Composable
internal fun PantallaProyeccion(proyeccion: Proyeccion, moneda: Moneda, hoy: LocalDate, alCerrar: () -> Unit) {
    var esperado by rememberSaveable { mutableStateOf("") }
    val entra = aCentavos(esperado)
    val final = proyeccion.final(entra)
    val libre = proyeccion.libre(entra)
    val dias = proyeccion.dias + 1
    SubPantalla(R.string.proyeccion_del_mes, alCerrar) {
        SobreColor(MaterialTheme.colorScheme.primaryContainer) {
            Tarjeta {
                Text(stringResource(R.string.terminarias_con, hoy.mesCorto()))
                Text(moneda.formato(final), style = MaterialTheme.typography.displaySmall)
                if (final < 0) Text(stringResource(R.string.no_alcanzaria, moneda.formato(-final)))
                if (proyeccion.pocosDatos) Ayuda(R.string.ayuda_pocos_datos)
            }
        }
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (libre >= 0) {
                    Text(stringResource(R.string.puedes_gastar), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        stringResource(R.string.al_dia, moneda.formato(proyeccion.puedeGastar(entra))),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Nota(pluralStringResource(R.plurals.para_no_pasarte, dias, dias))
                } else {
                    Alerta(stringResource(R.string.faltan_para_pendientes, moneda.formato(-libre)))
                }
                Nota(stringResource(R.string.tu_ritmo, moneda.formato(proyeccion.porDia)))
            }
        }
        Tarjeta {
            Titulo(R.string.como_se_calcula)
            Renglon(stringResource(R.string.disponible_hoy), moneda.formato(proyeccion.disponible))
            if (entra > 0) Renglon(stringResource(R.string.ingresos_que_esperas), "+" + moneda.formato(entra))
            Renglon(stringResource(R.string.pagos_fijos_pendientes), moneda.formato(-proyeccion.fijos))
            if (proyeccion.deudas > 0) {
                Renglon(stringResource(R.string.deudas_de_este_mes), moneda.formato(-proyeccion.deudas))
            }
            Renglon(
                pluralStringResource(R.plurals.gasto_diario_estimado, proyeccion.dias, proyeccion.dias),
                moneda.formato(-proyeccion.ritmo),
            )
        }
        Tarjeta {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoCantidad(R.string.ingresos_que_esperas, esperado, moneda, null) { esperado = it }
                Ayuda(R.string.ayuda_proyeccion)
            }
        }
    }
}
