package com.agenda.personal.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.datos.AjustesBienestar
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.datos.TipoRegistro
import com.agenda.personal.enTexto
import com.agenda.personal.exportar
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val TipoRegistro.nombre: Int
    get() = when (this) {
        TipoRegistro.SUENO -> R.string.sueno
        TipoRegistro.AGUA -> R.string.agua
        TipoRegistro.COMIDAS -> R.string.comidas
        TipoRegistro.ANIMO -> R.string.animo
        TipoRegistro.MEDIDAS -> R.string.peso_y_medidas
        TipoRegistro.PASOS -> R.string.dias_con_pasos
    }

private enum class EditandoAjuste { OBJETIVO, ESCALA }

/** El objetivo de agua, la escala del ánimo, qué se ve fuera del módulo, exportar y borrar. */
@Composable
internal fun PantallaAjustesBienestar(
    almacen: AlmacenBienestar,
    bloqueo: Bloqueo,
    ajustes: AjustesBienestar,
    hoy: LocalDate,
    alCerrar: () -> Unit,
) {
    var editando by rememberSaveable { mutableStateOf<EditandoAjuste?>(null) }
    val terminar = { editando = null }
    when (editando) {
        EditandoAjuste.OBJETIVO -> return FormularioObjetivo(ajustes, { almacen.guardar(it); terminar() }, terminar)
        EditandoAjuste.ESCALA -> return FormularioEscalaAnimo(
            ajustes.escala, { almacen.guardar(ajustes.copy(escala = it)); terminar() }, terminar,
        )
        null -> Unit
    }
    SubPantalla(R.string.ajustes_bienestar, alCerrar) {
        TarjetaTocable({ editando = EditandoAjuste.OBJETIVO }) {
            Titulo(R.string.objetivo_agua)
            Nota(ajustes.enTexto(ajustes.objetivoMl))
        }
        TarjetaTocable({ editando = EditandoAjuste.ESCALA }) {
            Titulo(R.string.escala_animo)
            Nota(ajustes.escala.reversed().joinToString())
        }
        Tarjeta {
            Titulo(R.string.que_se_ve_fuera)
            Interruptor(R.string.ver_en_mi_dia, ajustes.enMiDia) { almacen.guardar(ajustes.copy(enMiDia = it)) }
            Interruptor(R.string.sueno_en_estadisticas, ajustes.suenoEnEstadisticas) {
                almacen.guardar(ajustes.copy(suenoEnEstadisticas = it))
            }
            Interruptor(R.string.ejercicio_en_estadisticas, ajustes.ejercicioEnEstadisticas) {
                almacen.guardar(ajustes.copy(ejercicioEnEstadisticas = it))
            }
            Ayuda(R.string.ayuda_que_se_ve)
        }
        Exportar(almacen, bloqueo, hoy)
        Borrar(almacen)
    }
}

@Composable
private fun Exportar(almacen: AlmacenBienestar, bloqueo: Bloqueo, hoy: LocalDate) {
    val contexto = LocalContext.current
    val alcance = rememberCoroutineScope()
    var exportando by remember { mutableStateOf(false) }
    var resultado by remember { mutableStateOf<Int?>(null) }
    val elegirDestino = rememberLauncherForActivityResult(CreateDocument("application/zip")) { destino ->
        if (destino == null) return@rememberLauncherForActivityResult // Volvió sin elegir dónde.
        alcance.launch {
            exportando = true
            resultado = try {
                withContext(Dispatchers.IO) {
                    val salida = contexto.contentResolver.openOutputStream(destino, "wt") ?: throw IOException()
                    almacen.exportar(salida)
                }
                R.string.exportado
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { // El destino es de otra app, que puede fallar de cualquier forma.
                R.string.error_exportar
            } finally {
                exportando = false
            }
        }
    }
    Tarjeta {
        Titulo(R.string.exportar)
        Ayuda(R.string.ayuda_exportar)
        OutlinedButton(
            onClick = {
                bloqueo.esperarRegreso()
                resultado = null
                try {
                    elegirDestino.launch("bienestar-$hoy.zip")
                } catch (_: ActivityNotFoundException) {
                    resultado = R.string.error_exportar
                }
            },
            enabled = !exportando,
            modifier = Modifier.padding(top = 8.dp),
        ) { Text(stringResource(R.string.exportar_registros)) }
        if (exportando) LinearProgressIndicator()
        resultado?.let { Nota(stringResource(it)) }
    }
}

@Composable
private fun Borrar(almacen: AlmacenBienestar) {
    val cantidades = remember(almacen.version) {
        TipoRegistro.entries.associateWith(almacen::cuantos).filterValues { it > 0 }
    }
    var porBorrar by remember { mutableStateOf<Set<TipoRegistro>?>(null) }
    Tarjeta {
        Titulo(R.string.borrar_registros)
        if (cantidades.isEmpty()) {
            Nota(stringResource(R.string.nada_que_borrar))
        } else {
            Ayuda(R.string.ayuda_borrar_registros)
            cantidades.forEach { (tipo, cantidad) ->
                TextButton(onClick = { porBorrar = setOf(tipo) }) {
                    Text(stringResource(R.string.borrar_tipo, stringResource(tipo.nombre), cantidad))
                }
            }
            TextButton(onClick = { porBorrar = TipoRegistro.entries.toSet() }) {
                Text(stringResource(R.string.borrar_todo_bienestar), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    porBorrar?.let { tipos ->
        ConfirmarBorrado(
            stringResource(R.string.confirmar_borrar_bienestar, tipos.sumOf { cantidades[it] ?: 0 }),
            stringResource(R.string.no_se_deshace),
            {
                almacen.borrarTodo(tipos)
                porBorrar = null
            },
        ) { porBorrar = null }
    }
}
