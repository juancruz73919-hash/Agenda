package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.Analisis
import com.agenda.personal.CompletionRate
import com.agenda.personal.Costumbre
import com.agenda.personal.Elemento
import com.agenda.personal.Estadisticas
import com.agenda.personal.Estimacion
import com.agenda.personal.Generales
import com.agenda.personal.Jornadas
import com.agenda.personal.Periodo
import com.agenda.personal.R
import com.agenda.personal.Rango
import com.agenda.personal.SEMANAS_DE_ANALISIS
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenRegistros
import com.agenda.personal.datos.CategoriaTiempo
import com.agenda.personal.duracionCorta
import com.agenda.personal.estimaciones
import com.agenda.personal.fechaCorta
import com.agenda.personal.marcasDeTiempo
import com.agenda.personal.mesCorto
import com.agenda.personal.porCategoria
import com.agenda.personal.segundosPorDia
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private enum class SeccionEstadisticas(val nombre: Int) {
    RESUMEN(R.string.resumen),
    CATEGORIAS(R.string.categorias),
    COMPARAR(R.string.comparar),
    TENDENCIAS(R.string.tendencias),
}

/** Cuántas filas se muestran de una lista que puede ser larga. */
private const val MAXIMO_FILAS = 5

/** Las estadísticas de todo el historial, al día con cada cambio. */
@Composable
internal fun recordarEstadisticas(
    eventos: AlmacenEventos,
    almacen: AlmacenActividades,
    registros: AlmacenRegistros,
    actividades: List<Actividad>,
): Estadisticas {
    val ahora = horaActual()
    val hoy = ahora.toLocalDate()
    val inicio = LocalDate.ofEpochDay(0)
    val deEventos = remember(eventos.version, hoy) { eventos.entre(inicio, hoy) }
    // Mover un evento de fecha puede soltar su registro.
    val sueltos = remember(registros.version, eventos.version, hoy) { registros.entre(inicio, hoy) }
    val deActividades = remember(almacen.version) { almacen.registros() }
    return remember(deEventos, sueltos, deActividades, actividades, ahora) {
        val primerDia = listOfNotNull(
            deEventos.minOfOrNull { it.fecha },
            sueltos.minOfOrNull { it.dia },
            actividades.minOfOrNull { it.creada },
            deActividades.values.flatten().minOfOrNull { it.dia },
        ).minOrNull()?.takeIf { it <= hoy }
        // Lo que está en marcha cuenta cuando se guarda.
        Estadisticas(Jornadas(deEventos, actividades, deActividades, sueltos, null, ahora), primerDia, hoy)
    }
}

/** En qué se va el tiempo y cómo va el cumplimiento, por semana o por mes. */
@Composable
internal fun PantallaEstadisticas(estadisticas: Estadisticas, alCerrar: () -> Unit) {
    var seccion by rememberSaveable { mutableStateOf(SeccionEstadisticas.RESUMEN) }
    var periodo by rememberSaveable { mutableStateOf(Periodo.SEMANA) }
    var elegido by rememberSaveable { mutableStateOf<LocalDate?>(null) } // Null es el periodo actual.
    val hoy = estadisticas.hoy
    val primerDia = estadisticas.primerDia

    SubPantalla(
        R.string.estadisticas,
        alCerrar,
        // Cada sección empieza arriba.
        desplazamiento = key(seccion) { rememberScrollState() },
        debajoDelTitulo = {
            SecondaryTabRow(selectedTabIndex = seccion.ordinal) {
                SeccionEstadisticas.entries.forEach {
                    // Sin los márgenes de "text", con los que "Tendencias" no cabe.
                    Tab(selected = it == seccion, onClick = { seccion = it }) {
                        Text(
                            stringResource(it.nombre),
                            Modifier.padding(vertical = 14.dp),
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        },
    ) {
        if (primerDia == null) {
            Nota(stringResource(R.string.estadisticas_sin_datos), Modifier.padding(20.dp))
            return@SubPantalla
        }
        if (seccion == SeccionEstadisticas.TENDENCIAS) {
            Tendencias(remember(estadisticas) { estadisticas.analisis() })
            return@SubPantalla
        }
        val inicio = elegido ?: periodo.inicio(hoy)
        val rango = periodo.rango(inicio, hoy)
        SelectorDePeriodo(listOf(Periodo.SEMANA, Periodo.MES), periodo, inicio, primerDia, hoy) { opcion, nuevo ->
            periodo = opcion
            elegido = nuevo
        }
        val elementos = remember(estadisticas, rango) { estadisticas.elementos(rango) }
        val generales = remember(estadisticas, rango) { estadisticas.generales(rango) }
        when (seccion) {
            SeccionEstadisticas.RESUMEN -> Resumen(generales, elementos, rango, hoy)
            SeccionEstadisticas.CATEGORIAS -> Categorias(elementos, rango)
            else -> Comparacion(estadisticas, periodo, rango, generales, elementos)
        }
    }
}

/**
 * Para elegir entre las [opciones] y moverse en el tiempo, sin pasar de hoy ni, si se da, de
 * [primerDia]. A [alCambiar] le llega dónde empieza el periodo nuevo, o null si es el actual.
 */
@Composable
internal fun SelectorDePeriodo(
    opciones: List<Periodo>,
    periodo: Periodo,
    inicio: LocalDate,
    primerDia: LocalDate?,
    hoy: LocalDate,
    alCambiar: (Periodo, LocalDate?) -> Unit,
) {
    fun ir(opcion: Periodo, nuevo: LocalDate) = alCambiar(opcion, nuevo.takeIf { it != opcion.inicio(hoy) })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opciones.forEach { opcion ->
            FilterChip(
                selected = opcion == periodo,
                // Sigue en las mismas fechas: de una semana a su mes, y al revés.
                onClick = { ir(opcion, opcion.inicio(periodo.rango(inicio, hoy).hasta)) },
                label = {
                    Text(
                        stringResource(
                            when (opcion) {
                                Periodo.DIA -> R.string.vista_dia
                                Periodo.SEMANA -> R.string.vista_semana
                                Periodo.MES -> R.string.mes
                            },
                        ),
                    )
                },
            )
        }
    }
    Navegador(
        titulo = when (periodo) {
            Periodo.DIA -> if (inicio == hoy) stringResource(R.string.hoy) else inicio.fechaCorta()
            Periodo.SEMANA -> Rango(inicio, inicio.plusDays(6)).enTexto(hoy)
            Periodo.MES -> inicio.mesCorto()
        },
        hayAnterior = primerDia == null || inicio > periodo.inicio(primerDia),
        haySiguiente = inicio < periodo.inicio(hoy),
        alMover = { ir(periodo, periodo.mover(inicio, it)) },
    )
}

@Composable
private fun Resumen(generales: Generales, elementos: List<Elemento>, rango: Rango, hoy: LocalDate) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Cifra(R.string.tiempo_total, enTiempo(generales.segundos), Modifier.weight(1f))
        Cifra(R.string.cumplimiento_titulo, generales.cumplimiento.conCasos(), Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Cifra(R.string.promedio_diario, enTiempo(generales.promedioDiario), Modifier.weight(1f))
        Cifra(R.string.sesiones_registradas, "${generales.sesiones}", Modifier.weight(1f))
    }
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Titulo(R.string.actividades_y_eventos)
            Linea(R.string.completadas, "${generales.completadas}")
            if (rango.hasta == hoy) Linea(R.string.pendientes_hoy, "${generales.pendientes}")
            Linea(R.string.estado_parcial, "${generales.aMedias}")
            Linea(R.string.omitidas, "${generales.omitidas}")
            Linea(R.string.estado_sin_registrar, "${generales.sinRegistrar}")
        }
    }
    Tarjeta {
        Titulo(R.string.tiempo_por_dia)
        TiempoPorDia(elementos, rango)
    }
    Nota(stringResource(R.string.ayuda_estadisticas), Modifier.padding(4.dp))
}

@Composable
private fun TiempoPorDia(elementos: List<Elemento>, rango: Rango) {
    val dias = remember(elementos, rango) { elementos.segundosPorDia(rango.dias) }
    ColumnasDeTiempo(dias.map { (dia, segundos) -> Triple(dia.enElEje(rango), dia.fechaCorta(), segundos) })
}

/** El nombre de un día en el eje de una gráfica del [rango]. */
internal fun LocalDate.enElEje(rango: Rango): String = when {
    rango.dias.size <= 7 -> fechaCorta().substringBefore(' ')
    // Con todos los números no se leería ninguno.
    dayOfMonth == 1 || dayOfMonth % 5 == 0 -> "$dayOfMonth"
    else -> ""
}

/** Una columna de tiempo por cada (nombre en el eje, nombre completo, segundos). */
@Composable
internal fun ColumnasDeTiempo(datos: List<Triple<String, String, Long>>) {
    ColumnasLegibles(
        grupos = datos.map { (nombre, _, segundos) -> Grupo(nombre, listOf(segundos to colorSaldo)) },
        marcas = marcasDeTiempo(datos.maxOf { it.third }),
        formato = ::enTiempo,
        lecturas = datos.map { (_, completo, segundos) ->
            stringResource(R.string.saldo_del_dia, completo, enTiempo(segundos))
        },
    )
}

/** Una columna de porcentaje por cada (nombre en el eje, nombre completo, cumplimiento). */
@Composable
internal fun ColumnasDeCumplimiento(datos: List<Triple<String, String, CompletionRate>>) {
    ColumnasLegibles(
        grupos = datos.map { (nombre, _, tasa) ->
            Grupo(nombre, listOf((tasa.porcentaje ?: 0).toLong() to colorSaldo))
        },
        marcas = listOf(0, 25, 50, 75, 100),
        formato = { "$it %" },
        lecturas = datos.map { (_, completo, tasa) ->
            stringResource(R.string.saldo_del_dia, completo, tasa.conCasos())
        },
    )
}

/** Unas columnas que dicen su valor exacto al tocarlas. */
@Composable
internal fun ColumnasLegibles(
    grupos: List<Grupo>,
    marcas: List<Long>,
    formato: (Long) -> String,
    lecturas: List<String>,
) {
    var tocado by remember(lecturas) { mutableStateOf<Int?>(null) }
    Text(
        tocado?.let { lecturas[it] } ?: stringResource(R.string.toca_columna),
        Modifier.padding(top = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Columnas(
        grupos = grupos,
        marcas = marcas,
        formato = formato,
        // Quien no ve la gráfica oye todos sus valores.
        descripcion = lecturas.joinToString(". "),
        tocado = tocado,
        alTocar = { tocado = it.takeIf { nuevo -> nuevo != tocado } },
    )
}

@Composable
private fun Categorias(elementos: List<Elemento>, rango: Rango) {
    val categorias = remember(elementos) { elementos.porCategoria() }
    if (categorias.isEmpty()) {
        Nota(stringResource(R.string.sin_tiempo_periodo), Modifier.padding(20.dp))
        return
    }
    val total = categorias.sumOf { it.second }
    Tarjeta {
        Titulo(R.string.tiempo_por_categoria)
        categorias.forEach { (categoria, segundos) ->
            BarraConDato(
                nombre = stringResource(categoria.nombre),
                dato = stringResource(R.string.monto_y_parte, enTiempo(segundos), parteDe(segundos, total)),
                barras = listOf(segundos.toFloat() / categorias.first().second to colorSaldo),
            )
        }
        if (categorias.any { it.first == null }) {
            Nota(stringResource(R.string.ayuda_sin_categoria), Modifier.padding(top = 12.dp))
        }
    }
    Tarjeta {
        // Null es todas; "sin categoría" no se puede elegir sola.
        var elegida by rememberSaveable { mutableStateOf<CategoriaTiempo?>(null) }
        val filtro = elegida?.takeIf { c -> categorias.any { it.first == c } }
        Titulo(R.string.distribucion_por_dia)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(filtro == null, { elegida = null }, { Text(stringResource(R.string.todas)) })
            categorias.mapNotNull { it.first }.forEach {
                FilterChip(filtro == it, { elegida = it }, { Text(stringResource(it.nombre)) })
            }
        }
        val suyos = remember(elementos, filtro) { elementos.filter { filtro == null || it.categoria == filtro } }
        TiempoPorDia(suyos, rango)
    }
}

@Composable
private fun Comparacion(
    estadisticas: Estadisticas,
    periodo: Periodo,
    rango: Rango,
    actual: Generales,
    elementos: List<Elemento>,
) {
    val hoy = estadisticas.hoy
    val previo = periodo.anterior(rango)
    val primerDia = estadisticas.primerDia ?: return
    if (previo.hasta < primerDia) {
        Nota(stringResource(R.string.sin_periodo_anterior), Modifier.padding(8.dp))
    } else {
        val deAntes = remember(estadisticas, previo) { estadisticas.elementos(previo) }
        val antes = remember(estadisticas, previo) { estadisticas.generales(previo) }
        val titulos = listOf("", stringResource(R.string.actual), stringResource(R.string.periodo_anterior), stringResource(R.string.diferencia))
        Nota(stringResource(R.string.que_se_compara, rango.enTexto(hoy), previo.enTexto(hoy)), Modifier.padding(4.dp))
        if (previo.desde < primerDia) {
            Nota(stringResource(R.string.anterior_incompleto, primerDia.fechaCorta()), Modifier.padding(4.dp))
        }
        Tarjeta {
            Tabla(
                titulos,
                listOf(
                    filaDeTiempo(R.string.tiempo_total, actual.segundos, antes.segundos),
                    filaDeTiempo(R.string.promedio_diario, actual.promedioDiario, antes.promedioDiario),
                    filaDeNumero(R.string.completadas, actual.completadas, antes.completadas),
                    filaDeNumero(R.string.sesiones_registradas, actual.sesiones, antes.sesiones),
                    listOf(
                        stringResource(R.string.cumplimiento_titulo),
                        actual.cumplimiento.corto(),
                        antes.cumplimiento.corto(),
                        actual.cumplimiento.porcentaje?.let { a ->
                            antes.cumplimiento.porcentaje?.let { stringResource(R.string.puntos, conSigno(a - it)) }
                        } ?: SIN_VALOR,
                    ),
                ),
            )
        }
        val ahoraPor = elementos.porCategoria().toMap()
        val antesPor = deAntes.porCategoria().toMap()
        if (ahoraPor.isNotEmpty() || antesPor.isNotEmpty()) {
            Tarjeta {
                Titulo(R.string.distribucion_categorias)
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Leyenda(R.string.actual, colorSaldo)
                    Leyenda(R.string.periodo_anterior, colorAnterior)
                }
                val categorias = (ahoraPor.keys + antesPor.keys).sortedByDescending { ahoraPor[it] ?: 0 }
                categorias.forEach {
                    val a = ahoraPor[it] ?: 0
                    val b = antesPor[it] ?: 0
                    BarraConDato(
                        nombre = stringResource(it.nombre),
                        dato = stringResource(R.string.parte_y_antes, parte(a, actual.segundos), parte(b, antes.segundos)),
                        barras = listOf(
                            fraccion(a, actual.segundos) to colorSaldo,
                            fraccion(b, antes.segundos) to colorAnterior,
                        ),
                    )
                }
                Tabla(titulos, categorias.map { filaDeTiempo(it.nombre, ahoraPor[it] ?: 0, antesPor[it] ?: 0) })
            }
        }
    }
    EstimadoContraReal(remember(elementos) { elementos.estimaciones() })
}

@Composable
private fun EstimadoContraReal(estimaciones: List<Estimacion>) {
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Titulo(R.string.estimado_contra_real)
            if (estimaciones.isEmpty()) {
                Nota(stringResource(R.string.sin_estimaciones))
                return@Column
            }
            val estimado = estimaciones.sumOf { it.estimado }
            val real = estimaciones.sumOf { it.real }
            Linea(R.string.estimado, enTiempo(estimado))
            Linea(R.string.real, enTiempo(real))
            Linea(R.string.diferencia, textoDiferencia(estimado, real))
            Nota(stringResource(R.string.ayuda_estimado, estimaciones.sumOf { it.veces }))
        }
        if (estimaciones.isNotEmpty()) {
            Tabla(
                listOf("", stringResource(R.string.estimado), stringResource(R.string.real), stringResource(R.string.diferencia)),
                estimaciones.sortedByDescending { it.real }.take(MAXIMO_FILAS).map {
                    listOf(it.nombre, enTiempo(it.estimado), enTiempo(it.real), conSigno(it.real - it.estimado, ::enTiempo))
                },
            )
        }
    }
}

@Composable
private fun Tendencias(analisis: Analisis) {
    Nota(stringResource(R.string.ayuda_tendencias, SEMANAS_DE_ANALISIS), Modifier.padding(4.dp))
    Tendencia(R.string.donde_va_tu_tiempo, analisis.categorias, R.string.falta_categoria) { categorias ->
        val (primera, segundos) = categorias.first()
        Text(
            stringResource(
                R.string.categoria_principal, stringResource(primera.nombre),
                enTiempo(segundos), parteDe(segundos, analisis.segundos),
            ),
        )
    }
    val costumbres = analisis.takeIf { it.hayCostumbres }
    Tendencia(R.string.sueles_completar, costumbres?.sueleCompletar, R.string.falta_costumbre) {
        Costumbres(it, R.string.ninguna_completa)
    }
    Tendencia(R.string.sueles_dejar, costumbres?.sueleFaltar, R.string.falta_costumbre) {
        Costumbres(it, R.string.ninguna_falta)
    }
    Tendencia(R.string.dias_con_mas_actividad, analisis.porDiaDeSemana, R.string.falta_dias) { dias ->
        // Dos días que se leen iguales son un empate.
        val mayor = dias.maxOf { it.second / 60 }
        dias.singleOrNull { it.second / 60 == mayor }?.let { (dia, segundos) ->
            Text(stringResource(R.string.dia_con_mas, dia.enEspanol(), enTiempo(segundos)))
        }
        ColumnasDeTiempo(dias.map { (dia, segundos) -> Triple(dia.enEspanol().take(3), dia.enEspanol(), segundos) })
    }
    Tendencia(R.string.constancia, analisis.mitades, R.string.falta_constancia) { (antes, ahora) ->
        val mitad = SEMANAS_DE_ANALISIS / 2
        Text(stringResource(R.string.constancia_mitades, mitad, ahora.conCasos(), antes.conCasos()))
        ColumnasDeCumplimiento(
            analisis.constancia.map { (domingo, tasa) ->
                Triple("${domingo.dayOfMonth}/${domingo.monthValue}", stringResource(R.string.semana_del, domingo.corta()), tasa)
            },
        )
    }
    Tendencia(R.string.plan_contra_realidad, analisis.estimaciones.ifEmpty { null }, R.string.falta_estimacion) { todas ->
        todas.take(MAXIMO_FILAS).forEach {
            Column {
                Text(it.nombre)
                Nota(
                    stringResource(
                        R.string.estimacion_media,
                        enTiempo(it.estimado / it.veces), enTiempo(it.real / it.veces), it.veces,
                    ),
                )
            }
        }
    }
}

/** Una tarjeta con lo que muestran los [datos] o, si son null, con lo que [falta] para saberlo. */
@Composable
private fun <T : Any> Tendencia(titulo: Int, datos: T?, falta: Int, contenido: @Composable (T) -> Unit) {
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Titulo(titulo)
            if (datos == null) Nota(stringResource(falta)) else contenido(datos)
        }
    }
}

@Composable
private fun Costumbres(costumbres: List<Costumbre>, ninguna: Int) {
    if (costumbres.isEmpty()) Nota(stringResource(ninguna))
    costumbres.take(MAXIMO_FILAS).forEach {
        BarraConDato(
            nombre = it.nombre,
            dato = it.cumplimiento.conCasos(),
            barras = listOf((it.cumplimiento.porcentaje ?: 0) / 100f to colorSaldo),
        )
    }
}

@Composable
internal fun Tabla(titulos: List<String>, filas: List<List<String>>) {
    Column(Modifier.padding(top = 12.dp)) {
        FilaDeTabla(titulos, MaterialTheme.colorScheme.onSurfaceVariant, ANCHO_NOMBRES)
        filas.forEach {
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHighest)
            FilaDeTabla(it, MaterialTheme.colorScheme.onSurface, ANCHO_NOMBRES)
        }
    }
}

/** La primera columna, frente a las demás: lo justo para "Entretenimiento". */
private const val ANCHO_NOMBRES = 1.3f

private const val SIN_VALOR = "–"

@Composable
private fun filaDeTiempo(nombre: Int, ahora: Long, antes: Long) =
    listOf(stringResource(nombre), enTiempo(ahora), enTiempo(antes), conSigno(ahora - antes, ::enTiempo))

@Composable
internal fun filaDeNumero(nombre: Int, ahora: Int, antes: Int) =
    listOf(stringResource(nombre), "$ahora", "$antes", conSigno(ahora - antes))

private fun conSigno(numero: Int) = conSigno(numero.toLong()) { "$it" }

internal fun conSigno(cantidad: Long, formato: (Long) -> String): String = when {
    cantidad > 0 -> "+${formato(cantidad)}"
    cantidad < 0 -> "−${formato(-cantidad)}"
    else -> formato(0)
}

private fun fraccion(parte: Long, total: Long) = if (total == 0L) 0f else parte.toFloat() / total

private fun parte(parte: Long, total: Long) = if (parte == 0L) "0 %" else parteDe(parte, total)

/** Como [duracionCorta], pero sin contar segundos cuando no hay nada. */
internal fun enTiempo(segundos: Long): String = if (segundos == 0L) "0 min" else duracionCorta(segundos)

private fun CompletionRate.corto(): String = porcentaje?.let { "$it %" } ?: SIN_VALOR

/** Por ejemplo "72 % (18 de 25)". */
@Composable
private fun CompletionRate.conCasos(): String =
    porcentaje?.let { stringResource(R.string.porcentaje_y_casos, it, hechos, total) }
        ?: stringResource(R.string.sin_datos)

/** Por ejemplo "27 dic – 2 ene 2027": el año solo se escribe si no es el de [hoy]. */
internal fun Rango.enTexto(hoy: LocalDate): String {
    fun LocalDate.breve() = corta().removeSuffix(" ${hoy.year}")
    return if (desde == hasta) desde.breve() else "${desde.breve()} – ${hasta.breve()}"
}

private fun DayOfWeek.enEspanol(): String =
    getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es")).replaceFirstChar { it.uppercase() }
