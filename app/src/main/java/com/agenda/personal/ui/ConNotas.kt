package com.agenda.personal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.R
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.AlmacenEstudio
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.datos.Proyecto
import com.agenda.personal.datos.TipoVinculo
import com.agenda.personal.datos.Vinculo

/** Lo que una pestaña puede pedir sobre las notas. */
internal class AbrirNotas(
    val abrir: (notaId: Long) -> Unit,
    val elegir: (Vinculo) -> Unit,
    val crear: (coleccionId: Long?) -> Unit,
)

/**
 * Muestra [contenido] y, encima, la nota que se abra desde él. Al cerrarla, [contenido] sigue como
 * estaba. [lugar] es lo que la pestaña tiene abierto: si cambia, porque se llegó desde otra parte,
 * la nota se quita.
 */
@Composable
internal fun ConNotas(
    almacen: AlmacenConocimiento,
    bloqueo: Bloqueo,
    actividades: List<Actividad>,
    proyectos: List<Proyecto>,
    lugar: Long?,
    campana: @Composable () -> Unit,
    estudio: AlmacenEstudio,
    contenido: @Composable (AbrirNotas) -> Unit,
) {
    // Las notas por las que se ha pasado; la última es la que se ve.
    var camino by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var eligiendo by rememberSaveable { mutableStateOf<Vinculo?>(null) }
    var enFormulario by rememberSaveable { mutableStateOf<Long?>(null) } // 0 es una nueva.
    var coleccionInicial by rememberSaveable { mutableStateOf<Long?>(null) }
    var lugarAlAbrir by rememberSaveable { mutableStateOf(lugar) }
    val estados = rememberSaveableStateHolder()

    fun cerrarTodo() {
        camino = emptyList()
        eligiendo = null
        enFormulario = null
    }

    fun crear(coleccionId: Long?) {
        lugarAlAbrir = lugar
        coleccionInicial = coleccionId
        enFormulario = 0
    }

    AlLlegar(TipoHallazgo.NOTA) {
        cerrarTodo()
        lugarAlAbrir = lugar
        camino = listOf(it.id)
    }

    // Una nota pudo borrarse desde otra pestaña.
    val vivas = remember(camino, almacen.version) { camino.filter(almacen::existe) }
    val vinculo = eligiendo?.takeIf { it.tipo != TipoVinculo.NOTA || it.id in vivas }
    val enOtroLugar = lugar != lugarAlAbrir
    val formulario = enFormulario

    if (formulario == null && (enOtroLugar || (vinculo == null && vivas.isEmpty()))) {
        estados.SaveableStateProvider("contenido") {
            contenido(
                AbrirNotas(
                    abrir = {
                        cerrarTodo()
                        lugarAlAbrir = lugar
                        camino = listOf(it)
                    },
                    elegir = {
                        cerrarTodo()
                        lugarAlAbrir = lugar
                        eligiendo = it
                    },
                    crear = {
                        cerrarTodo()
                        crear(it)
                    },
                ),
            )
        }
        return
    }

    BackHandler(onBack = ::cerrarTodo) // Con las notas bloqueadas; abiertas, cada pantalla pone el suyo.
    Protegido(bloqueo, R.string.conocimiento, campana) {
        val abierta = vivas.lastOrNull()
        when {
            formulario != null -> FormularioNota(
                almacen = almacen,
                bloqueo = bloqueo,
                nota = remember(formulario) { almacen.nota(formulario) },
                coleccionInicial = coleccionInicial,
                alGuardar = {
                    val id = almacen.guardar(it)
                    enFormulario = null
                    if (vinculo != null) almacen.vincular(id, vinculo, true) else if (id !in vivas) camino = vivas + id
                },
                alBorrar = {
                    almacen.borrar(formulario)
                    enFormulario = null
                },
                alCerrar = { enFormulario = null },
            )
            vinculo != null -> ElegirNotas(
                almacen = almacen,
                vinculo = vinculo,
                alCrear = { crear(null) },
                alCerrar = { eligiendo = null },
            )
            abierta != null -> DetalleNota(
                almacen = almacen,
                estudio = estudio,
                notaId = abierta,
                actividades = actividades,
                proyectos = proyectos,
                // Volver a una por la que ya se pasó retrocede hasta ella, para no dar vueltas.
                alAbrir = { camino = if (it in vivas) vivas.take(vivas.indexOf(it) + 1) else vivas + it },
                alRelacionar = { eligiendo = Vinculo(TipoVinculo.NOTA, abierta) },
                alEditar = { enFormulario = abierta },
                alCerrar = { camino = vivas.dropLast(1) },
            )
        }
    }
}

/** Las notas de una actividad o un proyecto, dentro de su detalle. */
@Composable
internal fun SeccionNotas(almacen: AlmacenConocimiento, bloqueo: Bloqueo, vinculo: Vinculo, notas: AbrirNotas) {
    val suyas = remember(vinculo, almacen.version) { almacen.vinculadas(vinculo) }
    // Con el bloqueo encendido los títulos son tan privados como las notas.
    if (bloqueo.activo && suyas.isNotEmpty()) OcultarEnCapturas()
    Tarjeta {
        Titulo(R.string.notas)
        if (suyas.isNotEmpty() && bloqueo.cerrado) {
            val confirmar = recordarConfirmacion(
                bloqueo,
                stringResource(R.string.desbloquear_seccion, stringResource(R.string.conocimiento)),
                alFallar = {},
                alConfirmar = bloqueo::abrir,
            )
            Nota(pluralStringResource(R.plurals.cantidad_notas, suyas.size, suyas.size))
            Nota(stringResource(R.string.notas_protegidas))
            TextButton(onClick = confirmar) { Text(stringResource(R.string.desbloquear)) }
        } else {
            if (suyas.isEmpty()) Nota(stringResource(R.string.sin_notas_vinculadas))
            suyas.forEach { EnlaceANota(it.titulo) { notas.abrir(it.id) } }
            TextButton(onClick = { notas.elegir(vinculo) }) { Text(stringResource(R.string.vincular_notas)) }
        }
    }
}

@Composable
internal fun EnlaceANota(titulo: String, alTocar: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = alTocar)
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) { Text(titulo, color = MaterialTheme.colorScheme.primary) }
}
