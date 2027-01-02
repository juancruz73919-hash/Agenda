package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.ControlAvisos
import com.agenda.personal.Elemento
import com.agenda.personal.Estadisticas
import com.agenda.personal.R
import com.agenda.personal.Rango
import com.agenda.personal.SEMANAS_DE_ANALISIS
import com.agenda.personal.TipoElemento
import com.agenda.personal.datos.AjustesBienestar
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.CALIDAD_MAXIMA
import com.agenda.personal.datos.Comida
import com.agenda.personal.datos.Medida
import com.agenda.personal.datos.Recordatorio
import com.agenda.personal.datos.TipoComida
import com.agenda.personal.datos.TipoRecordatorio
import com.agenda.personal.datos.total
import com.agenda.personal.deEjercicio
import com.agenda.personal.duracionCorta
import com.agenda.personal.enDecimal
import com.agenda.personal.enKcal
import com.agenda.personal.enTexto
import com.agenda.personal.enUnidad
import com.agenda.personal.fechaCorta
import com.agenda.personal.historiaDe
import com.agenda.personal.horaCorta
import com.agenda.personal.marcasDeEje
import com.agenda.personal.marcasDeTiempo
import com.agenda.personal.marcasEntre
import com.agenda.personal.masaCorporal
import com.agenda.personal.mlPorDia
import com.agenda.personal.nivelDe
import com.agenda.personal.porDia
import com.agenda.personal.promedio
import com.agenda.personal.resumen
import com.agenda.personal.resumenDeEjercicio
import com.agenda.personal.semanasDeEjercicio
import com.agenda.personal.valorDe
import java.time.LocalDate

internal val TipoComida.nombre: Int
    get() = when (this) {
        TipoComida.DESAYUNO -> R.string.desayuno
        TipoComida.ALMUERZO -> R.string.almuerzo
        TipoComida.CENA -> R.string.cena
        TipoComida.MERIENDA -> R.string.merienda
    }

internal val Medida.nombre: Int
    get() = when (this) {
        Medida.PESO -> R.string.peso
        Medida.ALTURA -> R.string.altura
        Medida.CINTURA -> R.string.cintura
        Medida.CADERA -> R.string.cadera
        Medida.PECHO -> R.string.pecho
        Medida.BRAZO -> R.string.brazo
        Medida.PIERNA -> R.string.pierna
    }

internal val TipoRecordatorio.nombre: Int
    get() = when (this) {
        TipoRecordatorio.AGUA -> R.string.recordatorio_agua
        TipoRecordatorio.SUENO -> R.string.recordatorio_sueno
        TipoRecordatorio.EJERCICIO -> R.string.recordatorio_ejercicio
        TipoRecordatorio.DESAYUNO -> R.string.recordatorio_desayuno
        TipoRecordatorio.ALMUERZO -> R.string.recordatorio_almuerzo
        TipoRecordatorio.CENA -> R.string.recordatorio_cena
    }

/** Una columna por día. Un día sin registro no es un cero: al tocarlo lo dice. */
@Composable
internal fun ColumnasPorDia(
    rango: Rango,
    valores: Map<LocalDate, Long>,
    marcas: List<Long>,
    formato: (Long) -> String,
    color: (Long) -> Color = { colorSaldo },
) {
    val sinRegistro = stringResource(R.string.sin_registro)
    ColumnasLegibles(
        grupos = rango.dias.map { dia ->
            val valor = valores[dia] ?: 0
            Grupo(dia.enElEje(rango), listOf(valor to color(valor)))
        },
        marcas = marcas,
        formato = formato,
        lecturas = rango.dias.map { dia ->
            stringResource(R.string.saldo_del_dia, dia.fechaCorta(), valores[dia]?.let(formato) ?: sinRegistro)
        },
    )
}

@Composable
private fun SinRegistros(texto: Int) = Nota(stringResource(texto), Modifier.padding(20.dp))

/** Un registro de una lista. */
@Composable
private fun Fila(titulo: String, detalles: List<String>, alTocar: () -> Unit) {
    TarjetaTocable(alTocar) {
        Text(titulo, style = MaterialTheme.typography.titleSmall)
        detalles.filter { it.isNotEmpty() }.forEach { Nota(it) }
    }
}

@Composable
internal fun SeccionSueno(almacen: AlmacenBienestar, rango: Rango, alConectar: () -> Unit, alAbrir: (Long) -> Unit) {
    val suenos = remember(almacen.version, rango) { almacen.suenos(rango.desde, rango.hasta) }
    if (suenos.isEmpty()) {
        SinRegistros(R.string.sueno_vacio)
        val ajustes = remember(almacen.version) { almacen.ajustes() }
        // Ya conectado, se administra desde los pasos.
        if (!ajustes.healthConnect) {
            TarjetaTocable(alConectar) {
                Titulo(R.string.automaticos)
                Nota(stringResource(R.string.sueno_automatico_apagado))
            }
        }
        return
    }
    val resumen = suenos.resumen()
    val sinDato = stringResource(R.string.sin_dato)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val variosDias = rango.dias.size > 1
        Cifra(
            if (variosDias) R.string.promedio_diario else R.string.tiempo_total,
            duracionCorta(resumen.promedioSegundos),
            Modifier.weight(1f),
        )
        Cifra(
            R.string.calidad,
            resumen.calidad?.let { stringResource(R.string.progreso_de, enDecimal((it * 10).toLong() * 10), "$CALIDAD_MAXIMA") }
                ?: sinDato,
            Modifier.weight(1f),
        )
    }
    if (rango.dias.size > 1) {
        Tarjeta {
            Titulo(R.string.sueno_por_dia)
            val porDia = suenos.porDia()
            ColumnasPorDia(rango, porDia, marcasDeTiempo(porDia.values.max()), ::enTiempo)
        }
        Nota(stringResource(R.string.ayuda_promedios), Modifier.padding(4.dp))
    }
    suenos.reversed().forEach {
        val calidad = it.calidad?.let { c -> stringResource(nombreDeCalidad(c)) }.orEmpty()
        Fila(
            "${duracionCorta(it.actualDurationSeconds)} · ${it.enHoras()}",
            listOf(
                it.despertar.fechaCorta(),
                if (it.externo == null) "" else stringResource(R.string.de_health_connect),
                calidad,
                it.notas,
            ),
        ) { alAbrir(it.id) }
    }
}

internal fun nombreDeCalidad(calidad: Int): Int = when (calidad) {
    1 -> R.string.calidad_1
    2 -> R.string.calidad_2
    3 -> R.string.calidad_3
    4 -> R.string.calidad_4
    else -> R.string.calidad_5
}

@Composable
internal fun SeccionAgua(
    almacen: AlmacenBienestar,
    ajustes: AjustesBienestar,
    rango: Rango,
    hoy: LocalDate,
    alAbrir: (Long) -> Unit,
) {
    val agua = remember(almacen.version, rango) { almacen.agua(rango.desde, rango.hasta) }
    if (rango.dias.size == 1) Tarjeta { AvanceDeAgua(almacen, ajustes, agua.sumOf { it.ml }, rango.desde, hoy) }
    if (agua.isEmpty()) return SinRegistros(R.string.agua_vacio)
    if (rango.dias.size > 1) {
        val resumen = agua.resumen(ajustes.objetivoMl)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Cifra(R.string.promedio_diario, ajustes.enTexto(resumen.promedioMl), Modifier.weight(1f))
            Cifra(
                R.string.dias_objetivo,
                stringResource(R.string.cumplidos_de, resumen.cumplidos, resumen.dias),
                Modifier.weight(1f),
            )
        }
        Tarjeta {
            Titulo(R.string.agua_por_dia)
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Leyenda(R.string.con_objetivo, colorSaldo)
                Leyenda(R.string.sin_objetivo, colorAnterior)
            }
            val porDia = agua.mlPorDia().mapValues { (_, ml) -> ajustes.enUnidad(ml) }
            val objetivo = ajustes.enUnidad(ajustes.objetivoMl)
            ColumnasPorDia(rango, porDia, marcasDeEje(0, porDia.values.max()), ::enDecimal) {
                if (it >= objetivo) colorSaldo else colorAnterior
            }
        }
        Nota(stringResource(R.string.ayuda_promedios), Modifier.padding(4.dp))
    }
    agua.reversed().forEach {
        Fila(ajustes.enTexto(it.ml), listOf("${it.dia.fechaCorta()}, ${horaCorta(it.minuto)}")) { alAbrir(it.id) }
    }
}

@Composable
internal fun SeccionComidas(
    almacen: AlmacenBienestar,
    ajustes: AjustesBienestar,
    rango: Rango,
    hoy: LocalDate,
    alIr: (SeccionBienestar) -> Unit,
    alAbrir: (Long) -> Unit,
) {
    val comidas = remember(almacen.version, rango) { almacen.comidas(rango.desde, rango.hasta) }
    ResumenDeCalorias(comidas, ajustes.objetivoKcal, rango)
    if (rango.dias.size == 1) AnotarFrecuente(almacen, rango.desde, hoy)
    Registradas(comidas, rango, alAbrir)
    TarjetaTocable({ alIr(SeccionBienestar.ALIMENTOS) }) {
        Titulo(R.string.tabla_de_alimentos)
        Nota(stringResource(R.string.tabla_de_alimentos_resumen))
    }
    TarjetaTocable({ alIr(SeccionBienestar.META_CALORIAS) }) {
        Titulo(R.string.meta_calorias)
        Nota(ajustes.objetivoKcal?.let { enKcal(it * 100) } ?: stringResource(R.string.sin_meta_calorias))
    }
    TarjetaTocable({ alIr(SeccionBienestar.FRECUENTES) }) {
        Titulo(R.string.comidas_frecuentes)
        Nota(stringResource(R.string.comidas_frecuentes_resumen))
    }
}

@Composable
private fun Registradas(comidas: List<Comida>, rango: Rango, alAbrir: (Long) -> Unit) {
    if (comidas.isEmpty()) return SinRegistros(R.string.comidas_vacio)
    comidas.groupBy { it.dia }.toSortedMap(reverseOrder()).forEach { (dia, suyas) ->
        if (rango.dias.size > 1) Nota(dia.fechaCorta(), Modifier.padding(start = 4.dp, top = 8.dp))
        suyas.forEach {
            val fotos = it.fotos.size
            Fila(
                it.nombre,
                listOf(
                    "${stringResource(it.tipo.nombre)} · ${horaCorta(it.minuto)}",
                    if (it.ingredientes.isEmpty()) "" else enKcal(it.ingredientes.total().kcal),
                    it.ingredientes.joinToString { uno -> uno.nombre }.takeIf { lista -> lista != it.nombre }.orEmpty(),
                    it.descripcion,
                    if (fotos == 0) "" else pluralStringResource(R.plurals.fotos, fotos, fotos),
                ),
            ) { alAbrir(it.id) }
        }
    }
}

/** Sale de la agenda: aquí no se crea ni se copia nada. */
@Composable
internal fun SeccionEjercicio(estadisticas: Estadisticas, rango: Rango, alAbrirActividad: (Long) -> Unit) {
    val sesiones = remember(estadisticas, rango) { estadisticas.elementos(rango).deEjercicio() }
    if (sesiones.isEmpty()) {
        SinRegistros(R.string.ejercicio_vacio)
    } else {
        val resumen = sesiones.resumenDeEjercicio()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Cifra(R.string.tiempo_total, enTiempo(resumen.segundos), Modifier.weight(1f))
            Cifra(R.string.sesiones_registradas, "${resumen.sesiones}", Modifier.weight(1f))
            Cifra(R.string.dias_ejercicio, "${resumen.dias}", Modifier.weight(1f))
        }
        if (rango.dias.size > 1 && resumen.segundos > 0) {
            Tarjeta {
                Titulo(R.string.tiempo_por_dia)
                val porDia = sesiones.groupBy { it.dia }.mapValues { (_, suyas) -> suyas.sumOf { it.realSegundos } }
                ColumnasPorDia(rango, porDia, marcasDeTiempo(porDia.values.max()), ::enTiempo)
            }
        }
        PorTipo(sesiones)
    }
    Constancia(estadisticas)
    sesiones.reversed().forEach { sesion ->
        val horas = sesion.tiempos.joinToString { it.enHoras() }
        Fila(
            sesion.nombre,
            listOf(
                sesion.dia.fechaCorta(),
                if (horas.isEmpty()) stringResource(R.string.hecho_sin_tiempo) else "$horas · ${enTiempo(sesion.realSegundos)}",
            ),
        ) { if (sesion.clave.tipo == TipoElemento.ACTIVIDAD) alAbrirActividad(sesion.clave.id) }
    }
    if (sesiones.isNotEmpty()) Nota(stringResource(R.string.ayuda_ejercicio), Modifier.padding(4.dp))
}

@Composable
private fun PorTipo(sesiones: List<Elemento>) {
    val porNombre = sesiones.groupBy { it.nombre }.mapValues { (_, suyas) -> suyas.resumenDeEjercicio() }
    if (porNombre.size < 2) return
    val mayor = porNombre.values.maxOf { it.segundos }.coerceAtLeast(1)
    Tarjeta {
        Titulo(R.string.por_actividad)
        porNombre.entries.sortedByDescending { it.value.segundos }.forEach { (nombre, resumen) ->
            BarraConDato(nombre, enTiempo(resumen.segundos), listOf(resumen.segundos.toFloat() / mayor to colorSaldo))
        }
    }
}

@Composable
private fun Constancia(estadisticas: Estadisticas) {
    val semanas = remember(estadisticas) { estadisticas.semanasDeEjercicio() }
    if (semanas.all { it.second == 0 }) return
    Tarjeta {
        Titulo(R.string.constancia_ejercicio)
        Nota(stringResource(R.string.ultimas_semanas, SEMANAS_DE_ANALISIS))
        ColumnasLegibles(
            grupos = semanas.map { (domingo, dias) ->
                Grupo("${domingo.dayOfMonth}/${domingo.monthValue}", listOf(dias.toLong() to colorSaldo))
            },
            marcas = listOf(0, 2, 4, 7),
            formato = { "$it" },
            lecturas = semanas.map { (domingo, dias) ->
                stringResource(
                    R.string.saldo_del_dia,
                    stringResource(R.string.semana_del, domingo.corta()),
                    pluralStringResource(R.plurals.dias_racha, dias, dias),
                )
            },
        )
    }
}

@Composable
internal fun SeccionAnimo(almacen: AlmacenBienestar, escala: List<String>, rango: Rango, alAbrir: (LocalDate) -> Unit) {
    val animos = remember(almacen.version, rango) { almacen.animos(rango.desde, rango.hasta) }
    val promedio = animos.promedio() ?: return SinRegistros(R.string.animo_vacio)
    if (rango.dias.size > 1) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Cifra(R.string.promedio, escala[escala.nivelDe(promedio)], Modifier.weight(1f))
            Cifra(R.string.dias_registrados, "${animos.size}", Modifier.weight(1f))
        }
        Tarjeta {
            Titulo(R.string.animo_por_dia)
            LineaDePuntos(
                puntos = animos.map { it.dia to it.valor.toLong() },
                marcas = escala.indices.map { escala.valorDe(it).toLong() },
                formato = { escala[escala.nivelDe(it.toInt())] },
            )
        }
        Tarjeta {
            Titulo(R.string.cuantos_dias)
            val porNivel = animos.groupingBy { escala.nivelDe(it.valor) }.eachCount()
            escala.indices.reversed().forEach { nivel ->
                val dias = porNivel[nivel] ?: 0
                BarraConDato(escala[nivel], "$dias", listOf(dias.toFloat() / porNivel.values.max() to colorSaldo))
            }
        }
    }
    animos.reversed().forEach {
        Fila(escala[escala.nivelDe(it.valor)], listOf(it.dia.fechaCorta(), it.notas)) { alAbrir(it.dia) }
    }
}

@Composable
internal fun SeccionMedidas(almacen: AlmacenBienestar, hoy: LocalDate, alAbrir: (Long) -> Unit) {
    val mediciones = remember(almacen.version, hoy) { almacen.mediciones(LocalDate.ofEpochDay(0), hoy) }
    var elegida by rememberSaveable { mutableStateOf(Medida.PESO) }
    val usadas = Medida.entries.filter { medida -> mediciones.any { medida in it.valores } }
    if (usadas.isEmpty()) return SinRegistros(R.string.medidas_vacio)
    val medida = elegida.takeIf { it in usadas } ?: usadas.first()
    if (usadas.size > 1) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            usadas.forEach {
                FilterChip(it == medida, { elegida = it }, { Text(stringResource(it.nombre)) })
            }
        }
    }
    val historia = remember(mediciones, medida) { mediciones.historiaDe(medida) }
    Tarjeta {
        Titulo(medida.nombre)
        val ultima = historia.last()
        Text("${enDecimal(ultima.second)} ${medida.unidad}", style = MaterialTheme.typography.headlineSmall)
        if (historia.size > 1) {
            val cambio = ultima.second - historia.first().second
            val conSigno = conSigno(cambio) { "${enDecimal(it)} ${medida.unidad}" }
            Nota(stringResource(R.string.cambio_desde, conSigno, historia.first().first.corta()))
            LineaDePuntos(
                puntos = historia,
                marcas = marcasEntre(historia.minOf { it.second }, historia.maxOf { it.second }),
                formato = { enDecimal(it) },
            )
        } else {
            Nota(stringResource(R.string.falta_medicion))
        }
        if (medida == Medida.PESO || medida == Medida.ALTURA) {
            fun ultima(cual: Medida) = mediciones.historiaDe(cual).lastOrNull()?.second
            masaCorporal(ultima(Medida.PESO), ultima(Medida.ALTURA))?.let {
                Nota(stringResource(R.string.masa_corporal, enDecimal(it / 10 * 10)))
            }
        }
    }
    mediciones.reversed().forEach { medicion ->
        val valores = medicion.valores.entries.sortedBy { it.key }.map { (medida, valor) ->
            "${stringResource(medida.nombre)} ${enDecimal(valor.toLong())} ${medida.unidad}"
        }
        Fila(medicion.dia.fechaCorta(), listOf(valores.joinToString(" · "), medicion.notas)) { alAbrir(medicion.id) }
    }
}

private enum class HoraRecordatorio { DESDE, HASTA }

@Composable
internal fun SeccionRecordatorios(almacen: AlmacenBienestar, avisos: ControlAvisos, pedirPermiso: () -> Unit) {
    val recordatorios = remember(almacen.version) { almacen.recordatorios() }
    Nota(stringResource(R.string.ayuda_recordatorios), Modifier.padding(4.dp))
    recordatorios.forEach { recordatorio ->
        Tarjeta {
            CampoRecordatorio(recordatorio) {
                avisos.cambiar { almacen.guardar(it) }
                if (it.activo && !recordatorio.activo) pedirPermiso()
            }
        }
    }
}

@Composable
private fun CampoRecordatorio(recordatorio: Recordatorio, alCambiar: (Recordatorio) -> Unit) {
    var eligiendo by remember { mutableStateOf<HoraRecordatorio?>(null) }
    val esAgua = recordatorio.tipo == TipoRecordatorio.AGUA
    Interruptor(recordatorio.tipo.nombre, recordatorio.activo) { alCambiar(recordatorio.copy(activo = it)) }
    if (!recordatorio.activo) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Dato(if (esAgua) R.string.desde_las else R.string.hora, horaCorta(recordatorio.desde)) {
            eligiendo = HoraRecordatorio.DESDE
        }
        if (esAgua) {
            Dato(R.string.hasta_las, horaCorta(recordatorio.hasta)) { eligiendo = HoraRecordatorio.HASTA }
            TituloCampo(R.string.cada_cuanto)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(60, 90, 120, 180, 240).forEach { minutos ->
                    FilterChip(
                        selected = minutos == recordatorio.cada,
                        onClick = { alCambiar(recordatorio.copy(cada = minutos)) },
                        label = { Text(duracionCorta(minutos * 60L)) },
                    )
                }
            }
        }
        DiasDeLaSemana(recordatorio.dias) {
            // Sin ningún día no sonaría nunca: para eso está el interruptor.
            if (it.isNotEmpty()) alCambiar(recordatorio.copy(dias = it))
        }
    }
    val cerrar = { eligiendo = null }
    when (eligiendo) {
        HoraRecordatorio.DESDE -> ElegirHora(R.string.hora_recordatorio, recordatorio.desde, cerrar) {
            alCambiar(recordatorio.copy(desde = it, hasta = maxOf(it, recordatorio.hasta)))
        }
        HoraRecordatorio.HASTA -> ElegirHora(R.string.hasta_las, recordatorio.hasta, cerrar) {
            alCambiar(recordatorio.copy(hasta = it, desde = minOf(it, recordatorio.desde)))
        }
        null -> Unit
    }
}
