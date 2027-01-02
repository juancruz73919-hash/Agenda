package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.agenda.personal.ControlAvisos
import com.agenda.personal.Estadisticas
import com.agenda.personal.PasosYSueno
import com.agenda.personal.Periodo
import com.agenda.personal.R
import com.agenda.personal.Rango
import com.agenda.personal.TipoHallazgo
import com.agenda.personal.datos.Agua
import com.agenda.personal.datos.AjustesBienestar
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.Animo
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.datos.CALIDAD_MAXIMA
import com.agenda.personal.datos.Medida
import com.agenda.personal.datos.UnidadAgua
import com.agenda.personal.deEjercicio
import com.agenda.personal.duracionCorta
import com.agenda.personal.enDecimal
import com.agenda.personal.enKcal
import com.agenda.personal.enMiles
import com.agenda.personal.enTexto
import com.agenda.personal.historiaDe
import com.agenda.personal.mlPorDia
import com.agenda.personal.nivelDe
import com.agenda.personal.nutrientesPorDia
import com.agenda.personal.promedio
import com.agenda.personal.resumen
import com.agenda.personal.resumenDeEjercicio
import com.agenda.personal.resumenDePasos
import com.agenda.personal.valorDe
import java.io.Serializable
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.delay

enum class SeccionBienestar { PANEL, PASOS, CONEXIONES, SUENO, AGUA, COMIDAS, EJERCICIO, ANIMO, MEDIDAS, RECORDATORIOS, AJUSTES, ALIMENTOS, FRECUENTES, META_CALORIAS }

/** Qué parte del módulo se ve y de qué fechas. Sin [dia], las de hoy. */
data class LugarBienestar(
    val seccion: SeccionBienestar = SeccionBienestar.PANEL,
    val dia: LocalDate? = null,
    val periodo: Periodo = Periodo.DIA,
) : Serializable

/** El panel de bienestar y todo lo que se abre desde él. [estadisticas] trae el ejercicio de la agenda. */
@Composable
internal fun PantallaBienestar(
    almacen: AlmacenBienestar,
    automaticos: PasosYSueno,
    bloqueo: Bloqueo,
    avisos: ControlAvisos,
    estadisticas: Estadisticas,
    lugar: LugarBienestar,
    alIr: (LugarBienestar) -> Unit,
    pedirPermiso: () -> Unit,
    alAbrirActividad: (Long) -> Unit,
    alCerrar: () -> Unit,
) {
    val hoy = estadisticas.hoy
    val dia = minOf(lugar.dia ?: hoy, hoy)
    // El id del registro que se edita; 0 es uno nuevo.
    var enFormulario by rememberSaveable(lugar.seccion) { mutableStateOf<Long?>(null) }
    val volver = { alIr(lugar.copy(seccion = SeccionBienestar.PANEL)) }
    val volverAComidas = { alIr(lugar.copy(seccion = SeccionBienestar.COMIDAS)) }
    val rango = lugar.periodo.rango(lugar.periodo.inicio(dia), hoy)
    val ajustes = remember(almacen.version) { almacen.ajustes() }

    // Con esto a la vista, los pasos suben solos.
    val ciclo = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(ajustes.pasosEncendidos) {
        if (!ajustes.pasosEncendidos) return@LaunchedEffect
        ciclo.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                automaticos.sincronizar()
                delay(60_000)
            }
        }
    }

    AlLlegar(TipoHallazgo.FRECUENTE) { enFormulario = it.id }
    enFormulario?.let { id ->
        FormularioDe(almacen, bloqueo, ajustes, lugar.seccion, id, rango, hoy) { enFormulario = null }
        return
    }

    val selector = @Composable {
        SelectorDePeriodo(Periodo.entries, lugar.periodo, lugar.periodo.inicio(dia), null, hoy) { periodo, inicio ->
            alIr(lugar.copy(periodo = periodo, dia = inicio))
        }
    }
    val abrir = { id: Long -> enFormulario = id }
    val crear = { enFormulario = 0 }
    when (lugar.seccion) {
        SeccionBienestar.PANEL -> SubPantalla(R.string.bienestar, alCerrar) {
            selector()
            val ir = { seccion: SeccionBienestar -> alIr(lugar.copy(seccion = seccion)) }
            if (lugar.periodo == Periodo.DIA) {
                PanelDelDia(almacen, ajustes, estadisticas, rango.desde, hoy, ir)
            } else {
                PanelDelPeriodo(almacen, ajustes, estadisticas, lugar.periodo, rango, ir)
            }
            TarjetaTocable({ ir(SeccionBienestar.MEDIDAS) }) { ResumenMedidas(almacen, hoy) }
            TarjetaTocable({ ir(SeccionBienestar.RECORDATORIOS) }) {
                Titulo(R.string.recordatorios)
                val activos = remember(almacen.version) { almacen.recordatorios().count { it.activo } }
                Nota(
                    if (activos == 0) {
                        stringResource(R.string.sin_recordatorios)
                    } else {
                        pluralStringResource(R.plurals.recordatorios_activos, activos, activos)
                    },
                )
            }
            TarjetaTocable({ ir(SeccionBienestar.AJUSTES) }) {
                Titulo(R.string.ajustes_bienestar)
                Nota(stringResource(R.string.ajustes_bienestar_resumen))
            }
            Nota(stringResource(R.string.no_es_diagnostico), Modifier.padding(4.dp))
        }
        SeccionBienestar.PASOS -> SubPantalla(R.string.pasos, volver) {
            selector()
            val conectar = { alIr(lugar.copy(seccion = SeccionBienestar.CONEXIONES)) }
            SeccionPasos(almacen, ajustes, rango, hoy, conectar, alCambiarMeta = crear)
        }
        SeccionBienestar.CONEXIONES -> SubPantalla(R.string.automaticos, volver) {
            SeccionConexiones(automaticos, ajustes, bloqueo)
        }
        SeccionBienestar.SUENO -> SubPantalla(R.string.sueno, volver, R.string.registrar_sueno, crear) {
            selector()
            SeccionSueno(almacen, rango, { alIr(lugar.copy(seccion = SeccionBienestar.CONEXIONES)) }, abrir)
        }
        SeccionBienestar.AGUA -> SubPantalla(R.string.agua, volver, R.string.registrar_agua, crear) {
            selector()
            SeccionAgua(almacen, ajustes, rango, hoy, abrir)
        }
        SeccionBienestar.COMIDAS -> SubPantalla(R.string.comidas, volver, R.string.registrar_comida, crear) {
            selector()
            SeccionComidas(almacen, ajustes, rango, hoy, { alIr(lugar.copy(seccion = it)) }, abrir)
        }
        SeccionBienestar.ALIMENTOS -> SeccionAlimentos(almacen, abrir, crear, volverAComidas)
        SeccionBienestar.FRECUENTES -> SubPantalla(R.string.comidas_frecuentes, volverAComidas, R.string.nueva_frecuente, crear) {
            SeccionFrecuentes(almacen, abrir)
        }
        SeccionBienestar.META_CALORIAS -> FormularioMetaCalorias(almacen, ajustes, hoy, volverAComidas)
        SeccionBienestar.EJERCICIO -> SubPantalla(R.string.actividad_fisica, volver) {
            selector()
            SeccionEjercicio(estadisticas, rango, alAbrirActividad)
        }
        SeccionBienestar.ANIMO -> SubPantalla(R.string.animo, volver, R.string.registrar_animo, crear) {
            selector()
            SeccionAnimo(almacen, ajustes.escala, rango) { abrir(it.toEpochDay()) }
        }
        SeccionBienestar.MEDIDAS -> SubPantalla(R.string.peso_y_medidas, volver, R.string.registrar_medidas, crear) {
            SeccionMedidas(almacen, hoy, abrir)
        }
        SeccionBienestar.RECORDATORIOS -> SubPantalla(R.string.recordatorios, volver) {
            SeccionRecordatorios(almacen, avisos, pedirPermiso)
        }
        SeccionBienestar.AJUSTES -> PantallaAjustesBienestar(almacen, bloqueo, ajustes, hoy, volver)
    }
}

/** El formulario de la sección, con el registro [id] o vacío. */
@Composable
private fun FormularioDe(
    almacen: AlmacenBienestar,
    bloqueo: Bloqueo,
    ajustes: AjustesBienestar,
    seccion: SeccionBienestar,
    id: Long,
    rango: Rango,
    hoy: LocalDate,
    alCerrar: () -> Unit,
) {
    val dia = rango.hasta
    when (seccion) {
        SeccionBienestar.PASOS -> FormularioMetaPasos(ajustes, { almacen.guardar(it); alCerrar() }, alCerrar)
        SeccionBienestar.SUENO -> FormularioSueno(
            sueno = remember(id) { almacen.suenos(rango.desde, rango.hasta).find { it.id == id } },
            diaInicial = dia,
            hoy = hoy,
            seCruza = almacen::seCruza,
            alGuardar = { almacen.guardar(it); alCerrar() },
            alBorrar = { almacen.borrarSueno(id); alCerrar() },
            alCerrar = alCerrar,
        )
        SeccionBienestar.AGUA -> FormularioAgua(
            agua = remember(id) { almacen.agua(rango.desde, rango.hasta).find { it.id == id } },
            ajustes = ajustes,
            diaInicial = dia,
            hoy = hoy,
            alGuardar = { almacen.guardar(it); alCerrar() },
            alBorrar = { almacen.borrarAgua(id); alCerrar() },
            alCerrar = alCerrar,
        )
        SeccionBienestar.COMIDAS -> FormularioComida(
            comida = remember(id) { almacen.comidas(rango.desde, rango.hasta).find { it.id == id } },
            almacen = almacen,
            bloqueo = bloqueo,
            diaInicial = dia,
            hoy = hoy,
            alGuardar = { almacen.guardar(it); alCerrar() },
            alBorrar = { almacen.borrarComida(id); alCerrar() },
            alCerrar = alCerrar,
        )
        SeccionBienestar.ALIMENTOS -> FormularioAlimento(
            alimento = remember(id) { almacen.alimentos().find { it.id == id } },
            alGuardar = { almacen.guardar(it); alCerrar() },
            alCerrar = alCerrar,
            alBorrar = { almacen.borrarAlimento(id); alCerrar() }.takeIf { id != 0L },
        )
        SeccionBienestar.FRECUENTES -> FormularioFrecuente(
            frecuente = remember(id) { almacen.frecuentes().find { it.id == id } },
            almacen = almacen,
            alGuardar = { almacen.guardar(it); alCerrar() },
            alBorrar = { almacen.borrarFrecuente(id); alCerrar() },
            alCerrar = alCerrar,
        )
        SeccionBienestar.ANIMO -> FormularioAnimo(
            animoDe = { fecha -> almacen.animos(fecha, fecha).singleOrNull() },
            escala = ajustes.escala,
            diaInicial = if (id == 0L) dia else LocalDate.ofEpochDay(id),
            hoy = hoy,
            alGuardar = { almacen.guardar(it); alCerrar() },
            alBorrar = { almacen.borrarAnimo(it); alCerrar() },
            alCerrar = alCerrar,
        )
        SeccionBienestar.MEDIDAS -> FormularioMedicion(
            medicion = remember(id) { almacen.mediciones(LocalDate.ofEpochDay(0), hoy).find { it.id == id } },
            hoy = hoy,
            alGuardar = { almacen.guardar(it); alCerrar() },
            alBorrar = { almacen.borrarMedicion(id); alCerrar() },
            alCerrar = alCerrar,
        )
        else -> alCerrar() // Las demás no crean registros.
    }
}

@Composable
private fun PanelDelDia(
    almacen: AlmacenBienestar,
    ajustes: AjustesBienestar,
    estadisticas: Estadisticas,
    dia: LocalDate,
    hoy: LocalDate,
    alIr: (SeccionBienestar) -> Unit,
) {
    val sinRegistro = stringResource(R.string.sin_registro)
    val pasos = remember(almacen.version, dia) { almacen.pasos(dia, dia)[dia] }
    Resumen(R.string.pasos, { alIr(SeccionBienestar.PASOS) }) {
        if (pasos != null || (dia == hoy && ajustes.pasosEncendidos)) {
            Text(avanceDePasos(pasos ?: 0, ajustes.objetivoPasos))
            Barra(((pasos ?: 0).toFloat() / ajustes.objetivoPasos).coerceAtMost(1f), colorSaldo)
        } else if (ajustes.pasosEncendidos) {
            Text(sinRegistro)
        } else {
            Nota(stringResource(R.string.pasos_apagados))
            Button(onClick = { alIr(SeccionBienestar.CONEXIONES) }) { Text(stringResource(R.string.contar_mis_pasos)) }
        }
    }
    val suenos = remember(almacen.version, dia) { almacen.suenos(dia, dia) }
    Resumen(R.string.sueno, { alIr(SeccionBienestar.SUENO) }) {
        val resumen = suenos.resumen()
        Text(if (suenos.isEmpty()) sinRegistro else duracionCorta(resumen.promedioSegundos))
        resumen.calidad?.let { Nota(stringResource(R.string.calidad_de, enDecimal((it * 100).toLong()), CALIDAD_MAXIMA)) }
    }
    val tomado = remember(almacen.version, dia) { almacen.agua(dia, dia).sumOf { it.ml } }
    Resumen(R.string.agua, { alIr(SeccionBienestar.AGUA) }) { AvanceDeAgua(almacen, ajustes, tomado, dia, hoy) }
    val ejercicio = remember(estadisticas, dia) { estadisticas.elementos(Rango(dia, dia)).deEjercicio() }
    Resumen(R.string.actividad_fisica, { alIr(SeccionBienestar.EJERCICIO) }) {
        if (ejercicio.isEmpty()) {
            Text(sinRegistro)
        } else {
            Text(enTiempo(ejercicio.resumenDeEjercicio().segundos))
            Nota(ejercicio.map { it.nombre }.distinct().joinToString())
        }
    }
    val comidas = remember(almacen.version, dia) { almacen.comidas(dia, dia) }
    Resumen(R.string.comidas, { alIr(SeccionBienestar.COMIDAS) }) {
        if (comidas.isEmpty()) Text(sinRegistro)
        comidas.nutrientesPorDia()[dia]?.let { total ->
            val objetivo = ajustes.objetivoKcal
            Text(avanceDeCalorias(total.kcal, objetivo))
            if (objetivo != null) Barra((total.kcal / 100f / objetivo).coerceAtMost(1f), colorSaldo)
        }
        comidas.forEach { Text("${stringResource(it.tipo.nombre)}: ${it.nombre}") }
    }
    val animo = remember(almacen.version, dia) { almacen.animos(dia, dia).singleOrNull() }
    Resumen(R.string.animo, { alIr(SeccionBienestar.ANIMO) }) {
        OpcionesDeAnimo(ajustes.escala, animo?.valor) { valor ->
            almacen.guardar(animo?.copy(valor = valor) ?: Animo(dia, valor))
        }
        if (!animo?.notas.isNullOrEmpty()) Nota(animo.notas)
    }
}

/** Cuánto se ha tomado, cuánto falta y botones para sumar sin escribir. */
@Composable
internal fun AvanceDeAgua(almacen: AlmacenBienestar, ajustes: AjustesBienestar, ml: Int, dia: LocalDate, hoy: LocalDate) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.gastado_de, ajustes.enTexto(ml), ajustes.enTexto(ajustes.objetivoMl)))
        Barra((ml.toFloat() / ajustes.objetivoMl).coerceAtMost(1f), colorSaldo)
        if (ml >= ajustes.objetivoMl) Nota(stringResource(R.string.objetivo_cumplido))
        Row {
            val rapidas = if (ajustes.unidad == UnidadAgua.VASOS) {
                listOf(ajustes.vasoMl, ajustes.vasoMl * 2)
            } else {
                listOf(ajustes.vasoMl, 500).distinct()
            }
            rapidas.forEach { cantidad ->
                TextButton(
                    onClick = {
                        // En un día pasado no se sabe la hora: queda al mediodía.
                        val minuto = if (dia == hoy) LocalTime.now().let { it.hour * 60 + it.minute } else 12 * 60
                        almacen.guardar(Agua(dia = dia, minuto = minuto, ml = cantidad))
                    },
                ) { Text("+ ${ajustes.enTexto(cantidad)}") }
            }
        }
    }
}

@Composable
internal fun OpcionesDeAnimo(escala: List<String>, valor: Int?, alElegir: (Int) -> Unit) {
    val elegido = valor?.let(escala::nivelDe)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        escala.indices.reversed().forEach { nivel ->
            FilterChip(
                selected = nivel == elegido,
                onClick = { alElegir(escala.valorDe(nivel)) },
                label = { Text(escala[nivel]) },
            )
        }
    }
}

@Composable
private fun PanelDelPeriodo(
    almacen: AlmacenBienestar,
    ajustes: AjustesBienestar,
    estadisticas: Estadisticas,
    periodo: Periodo,
    rango: Rango,
    alIr: (SeccionBienestar) -> Unit,
) {
    val anterior = periodo.anterior(rango)
    val ahora = remember(almacen.version, estadisticas, rango) { Habitos(almacen, ajustes, estadisticas, rango) }
    val antes = remember(almacen.version, estadisticas, rango) { Habitos(almacen, ajustes, estadisticas, anterior) }
    val sinRegistro = stringResource(R.string.sin_registro)
    Resumen(R.string.pasos, { alIr(SeccionBienestar.PASOS) }) {
        val pasos = ahora.pasos
        if (pasos.dias == 0) {
            Text(sinRegistro)
        } else {
            Text(stringResource(R.string.en_promedio, stringResource(R.string.pasos_al_dia, enMiles(pasos.promedio.toLong()))))
            Nota(stringResource(R.string.dias_con_meta_pasos, pasos.cumplidos, pasos.dias))
        }
    }
    Resumen(R.string.sueno, { alIr(SeccionBienestar.SUENO) }) {
        if (ahora.sueno.dias == 0) {
            Text(sinRegistro)
        } else {
            Text(stringResource(R.string.en_promedio, duracionCorta(ahora.sueno.promedioSegundos)))
        }
    }
    Resumen(R.string.agua, { alIr(SeccionBienestar.AGUA) }) {
        if (ahora.agua.dias == 0) {
            Text(sinRegistro)
        } else {
            Text(stringResource(R.string.en_promedio, ajustes.enTexto(ahora.agua.promedioMl)))
            Nota(stringResource(R.string.dias_con_objetivo, ahora.agua.cumplidos, ahora.agua.dias))
        }
    }
    Resumen(R.string.actividad_fisica, { alIr(SeccionBienestar.EJERCICIO) }) {
        val ejercicio = ahora.ejercicio
        if (ejercicio.dias == 0) {
            Text(sinRegistro)
        } else {
            val dias = pluralStringResource(R.plurals.dias_racha, ejercicio.dias, ejercicio.dias)
            Text(stringResource(R.string.monto_y_parte, enTiempo(ejercicio.segundos), dias))
        }
    }
    Resumen(R.string.comidas, { alIr(SeccionBienestar.COMIDAS) }) {
        Text(
            if (ahora.comidas == 0) sinRegistro
            else pluralStringResource(R.plurals.comidas_registradas, ahora.comidas, ahora.comidas),
        )
        ahora.calorias?.let { Nota(stringResource(R.string.en_promedio, stringResource(R.string.al_dia, enKcal(it.kcal)))) }
    }
    Resumen(R.string.animo, { alIr(SeccionBienestar.ANIMO) }) {
        val promedio = ahora.animo
        Text(
            if (promedio == null) sinRegistro
            else stringResource(R.string.en_promedio, ajustes.escala[ajustes.escala.nivelDe(promedio)].lowercase()),
        )
    }
    Tarjeta {
        Titulo(R.string.evolucion_habitos)
        val hoy = estadisticas.hoy
        Nota(stringResource(R.string.que_se_compara, rango.enTexto(hoy), anterior.enTexto(hoy)))
        Tabla(
            listOf(R.string.dias_con, R.string.actual, R.string.periodo_anterior, R.string.diferencia).map { stringResource(it) },
            listOf(
                filaDeNumero(R.string.meta_pasos, ahora.pasos.cumplidos, antes.pasos.cumplidos),
                filaDeNumero(R.string.habito_sueno, ahora.sueno.dias, antes.sueno.dias),
                filaDeNumero(R.string.habito_agua, ahora.agua.cumplidos, antes.agua.cumplidos),
                filaDeNumero(R.string.habito_ejercicio, ahora.ejercicio.dias, antes.ejercicio.dias),
                filaDeNumero(R.string.habito_comidas, ahora.diasConComidas, antes.diasConComidas),
                filaDeNumero(R.string.habito_animo, ahora.diasConAnimo, antes.diasConAnimo),
            ),
        )
    }
}

/** Lo que se registró en unas fechas. */
private class Habitos(almacen: AlmacenBienestar, ajustes: AjustesBienestar, estadisticas: Estadisticas, rango: Rango) {
    val pasos = almacen.pasos(rango.desde, rango.hasta).resumenDePasos(ajustes.objetivoPasos)
    val sueno = almacen.suenos(rango.desde, rango.hasta).resumen()
    val agua = almacen.agua(rango.desde, rango.hasta).resumen(ajustes.objetivoMl)
    val ejercicio = estadisticas.elementos(rango).deEjercicio().resumenDeEjercicio()
    private val suyas = almacen.comidas(rango.desde, rango.hasta)
    val comidas = suyas.size
    val calorias = suyas.nutrientesPorDia().promedio()
    val diasConComidas = suyas.distinctBy { it.dia }.size
    private val animos = almacen.animos(rango.desde, rango.hasta)
    val animo = animos.promedio()
    val diasConAnimo = animos.size
}

@Composable
private fun ResumenMedidas(almacen: AlmacenBienestar, hoy: LocalDate) {
    val mediciones = remember(almacen.version, hoy) { almacen.mediciones(LocalDate.ofEpochDay(0), hoy) }
    Titulo(R.string.peso_y_medidas)
    val ultimas = Medida.entries.mapNotNull { medida -> mediciones.historiaDe(medida).lastOrNull()?.let { medida to it } }
    if (ultimas.isEmpty()) Nota(stringResource(R.string.medidas_vacio))
    ultimas.take(3).forEach { (medida, ultima) ->
        val (dia, valor) = ultima
        Nota("${stringResource(medida.nombre)}: ${enDecimal(valor)} ${medida.unidad} · ${dia.corta()}")
    }
}

@Composable
private fun Resumen(titulo: Int, alTocar: () -> Unit, contenido: @Composable () -> Unit) {
    TarjetaTocable(alTocar) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Titulo(titulo)
                contenido()
            }
            Icon(
                painterResource(R.drawable.ic_siguiente),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Lo que dice la tarjeta de la pantalla de inicio. Con el bloqueo encendido no enseña nada. */
@Composable
internal fun ResumenBienestar(almacen: AlmacenBienestar, bloqueo: Bloqueo, hoy: LocalDate) {
    val datos = remember(almacen.version, hoy) {
        Triple(almacen.agua(hoy, hoy).mlPorDia()[hoy], almacen.suenos(hoy, hoy).resumen(), almacen.ajustes())
    }
    val (ml, sueno, ajustes) = datos
    val pasos = remember(almacen.version, hoy) { almacen.pasos(hoy, hoy)[hoy] }
    val comido = remember(almacen.version, hoy) { almacen.comidas(hoy, hoy).nutrientesPorDia()[hoy] }
    if (bloqueo.activo || (pasos == null && ml == null && sueno.dias == 0 && comido == null)) {
        Nota(stringResource(R.string.bienestar_vacio))
        return
    }
    if (pasos != null) Nota(avanceDePasos(pasos, ajustes.objetivoPasos))
    if (sueno.dias > 0) Nota("${stringResource(R.string.sueno)}: ${duracionCorta(sueno.promedioSegundos)}")
    if (ml != null) {
        val avance = stringResource(R.string.gastado_de, ajustes.enTexto(ml), ajustes.enTexto(ajustes.objetivoMl))
        Nota("${stringResource(R.string.agua)}: $avance")
    }
    if (comido != null) Nota("${stringResource(R.string.calorias)}: ${avanceDeCalorias(comido.kcal, ajustes.objetivoKcal)}")
}
