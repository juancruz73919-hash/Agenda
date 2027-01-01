package com.agenda.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agenda.personal.Estadisticas
import com.agenda.personal.Periodo
import com.agenda.personal.R
import com.agenda.personal.Rango
import com.agenda.personal.ResumenSemanal
import com.agenda.personal.ResumenesSemanales
import com.agenda.personal.datos.Ajustes
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.Bloqueo
import com.agenda.personal.deEjercicio
import com.agenda.personal.enMiles
import com.agenda.personal.enTexto
import com.agenda.personal.fechaCorta
import com.agenda.personal.formato
import com.agenda.personal.gastosPorCategoria
import com.agenda.personal.horaCorta
import com.agenda.personal.inicioDeSemana
import com.agenda.personal.nivelDe
import com.agenda.personal.promedio
import com.agenda.personal.resumen
import com.agenda.personal.resumenDePasos
import com.agenda.personal.resumenDeEjercicio
import com.agenda.personal.totales
import java.time.LocalDate

private const val MAXIMO_RACHAS = 3

/** Lo de la última semana completa, para la tarjeta de Inicio. */
@Composable
internal fun ResumenSemana(semanas: ResumenesSemanales) {
    val hoy = fechaActual()
    val semana = remember(semanas) { semanas.de(semanas.semanaInicial) }
    Nota(
        if (semana.hayAlgo) {
            stringResource(
                R.string.semana_tarjeta,
                semana.rango.enTexto(hoy), enTiempo(semana.generales.segundos), semana.generales.completadas,
            )
        } else {
            stringResource(R.string.semana_vacio)
        },
    )
}

/**
 * Lo logrado en la semana que empieza el [domingo]. El dinero y la salud solo se ven aquí, no en el aviso,
 * y con el bloqueo encendido hay que desbloquearlos. [estadisticas] son las de toda la agenda.
 */
@Composable
internal fun PantallaSemana(
    semanas: ResumenesSemanales,
    domingo: LocalDate,
    estadisticas: Estadisticas,
    finanzas: AlmacenFinanzas,
    bienestar: AlmacenBienestar,
    bloqueo: Bloqueo,
    aviso: Ajustes,
    alMover: (LocalDate) -> Unit,
    alCerrar: () -> Unit,
) {
    val hoy = estadisticas.hoy
    val semana = remember(semanas, domingo) { semanas.de(domingo) }
    SubPantalla(R.string.resumen_semanal, alCerrar) {
        Navegador(
            titulo = Rango(domingo, domingo.plusDays(6)).enTexto(hoy),
            hayAnterior = estadisticas.primerDia.let { it != null && it < domingo },
            haySiguiente = domingo < hoy.inicioDeSemana(),
            alMover = { alMover(domingo.plusWeeks(it)) },
        )
        if (domingo == hoy.inicioDeSemana()) Nota(stringResource(R.string.semana_en_curso), Modifier.padding(4.dp))
        if (semana.hayAlgo) {
            Logrado(semana)
            if (semana.generales.segundos > 0) {
                Tarjeta {
                    Titulo(R.string.tiempo_por_dia)
                    TiempoPorDia(remember(semanas, domingo) { semanas.elementos(semana.rango) }, semana.rango)
                }
            }
        } else {
            Nota(stringResource(R.string.semana_sin_nada), Modifier.padding(horizontal = 4.dp, vertical = 12.dp))
        }
        if (bloqueo.cerrado) {
            PorDesbloquear(bloqueo)
        } else {
            if (bloqueo.activo) OcultarEnCapturas()
            Dinero(finanzas, semana.rango)
            Salud(bienestar, estadisticas, semana.rango)
        }
        Nota(
            if (aviso.activas && aviso.semanal.activa) {
                stringResource(R.string.aviso_semanal_encendido, horaCorta(aviso.semanal.minutos))
            } else {
                stringResource(R.string.aviso_semanal_apagado)
            },
            Modifier.padding(4.dp),
        )
    }
}

@Composable
private fun Logrado(semana: ResumenSemanal) {
    val generales = semana.generales
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Cifra(R.string.tiempo_total, enTiempo(generales.segundos), Modifier.weight(1f))
        Cifra(R.string.completadas, "${generales.completadas}", Modifier.weight(1f))
        Cifra(R.string.cumplimiento_titulo, generales.cumplimiento.corto(), Modifier.weight(1f))
    }
    semana.anteriores?.let {
        Nota(
            stringResource(R.string.semana_antes, enTiempo(it.segundos), it.completadas, it.cumplimiento.corto()),
            Modifier.padding(4.dp),
        )
    }
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Titulo(R.string.lo_que_lograste)
            semana.mejorDia?.let { (dia, segundos) ->
                Linea(R.string.mejor_dia, stringResource(R.string.valor_y_tiempo, dia.fechaCorta().substringBeforeLast(' '), enTiempo(segundos)))
            }
            semana.categoria?.let { (categoria, segundos) ->
                Linea(
                    R.string.a_lo_que_mas,
                    stringResource(R.string.valor_y_tiempo, stringResource(categoria.nombre), enTiempo(segundos)),
                )
            }
            Linea(
                R.string.nivel_general,
                if (semana.nivelesSubidos > 0) {
                    stringResource(R.string.nivel_y_subidos, semana.nivel, semana.nivelesSubidos)
                } else {
                    "${semana.nivel}"
                },
            )
            if (semana.misiones > 0) {
                Linea(
                    R.string.misiones_cumplidas,
                    stringResource(R.string.cumplidos_de, semana.misionesCumplidas, semana.misiones),
                )
            }
            if (semana.pasos > 0) Linea(R.string.tareas_de_proyectos, "${semana.pasos}")
        }
    }
    Nombres(R.string.logros_conseguidos, semana.logros)
    Nombres(R.string.proyectos_terminados, semana.proyectosTerminados)
    Nombres(
        R.string.rachas_vivas,
        semana.rachas.take(MAXIMO_RACHAS).map {
            stringResource(R.string.valor_y_tiempo, it.nombre, pluralStringResource(R.plurals.dias_racha, it.dias, it.dias))
        },
    )
}

@Composable
private fun Nombres(titulo: Int, nombres: List<String>) {
    if (nombres.isEmpty()) return
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Titulo(titulo)
            nombres.forEach { Text(it) }
        }
    }
}

@Composable
private fun Dinero(almacen: AlmacenFinanzas, rango: Rango) {
    val movimientos = remember(almacen.version) { almacen.movimientos() }
    val suyos = movimientos.filter { it.fecha in rango.desde..rango.hasta }
    if (suyos.isEmpty()) return
    val previo = Periodo.SEMANA.anterior(rango)
    val totales = suyos.totales()
    val antes = movimientos.filter { it.fecha in previo.desde..previo.hasta }
    val moneda = almacen.moneda
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Titulo(R.string.finanzas)
            Linea(R.string.ingresos, moneda.formato(totales.ingresos))
            Linea(R.string.gastos, moneda.formato(totales.gastos))
            suyos.gastosPorCategoria().firstOrNull()?.let { (categoria, centavos) ->
                Linea(
                    R.string.gastaste_mas_en,
                    stringResource(R.string.valor_y_tiempo, categoria.nombre, moneda.formato(centavos)),
                )
            }
            if (antes.isNotEmpty()) Nota(stringResource(R.string.gastos_antes, moneda.formato(antes.totales().gastos)))
        }
    }
}

/** Los promedios salen solo de los días con registro, como en Salud y bienestar. */
@Composable
private fun Salud(almacen: AlmacenBienestar, estadisticas: Estadisticas, rango: Rango) {
    val ajustes = remember(almacen.version) { almacen.ajustes() }
    val sueno = remember(almacen.version, rango) { almacen.suenos(rango.desde, rango.hasta).resumen() }
    val agua = remember(almacen.version, rango) {
        almacen.agua(rango.desde, rango.hasta).resumen(ajustes.objetivoMl)
    }
    val pasos = remember(almacen.version, rango) {
        almacen.pasos(rango.desde, rango.hasta).resumenDePasos(ajustes.objetivoPasos)
    }
    val animo = remember(almacen.version, rango) { almacen.animos(rango.desde, rango.hasta).promedio() }
    val ejercicio = remember(estadisticas, rango) { estadisticas.elementos(rango).deEjercicio().resumenDeEjercicio() }
    if (pasos.dias == 0 && sueno.dias == 0 && agua.dias == 0 && animo == null && ejercicio.dias == 0) return
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Titulo(R.string.bienestar)
            if (pasos.dias > 0) Linea(R.string.pasos_por_dia, enMiles(pasos.promedio.toLong()))
            if (sueno.dias > 0) Linea(R.string.sueno_por_dia, enTiempo(sueno.promedioSegundos))
            if (agua.dias > 0) Linea(R.string.agua_por_dia, ajustes.enTexto(agua.promedioMl))
            if (animo != null) Linea(R.string.animo, ajustes.escala[ajustes.escala.nivelDe(animo)])
            if (ejercicio.dias > 0) Linea(R.string.dias_con_ejercicio, "${ejercicio.dias}")
        }
    }
}

@Composable
private fun PorDesbloquear(bloqueo: Bloqueo) {
    var error by remember { mutableStateOf<String?>(null) }
    val confirmar = recordarConfirmacion(
        bloqueo,
        stringResource(R.string.desbloquear_seccion, stringResource(R.string.finanzas_y_bienestar)),
        alFallar = { error = it },
        alConfirmar = bloqueo::abrir,
    )
    Tarjeta {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Titulo(R.string.finanzas_y_bienestar)
            Nota(stringResource(R.string.protegido))
            Button(onClick = confirmar) { Text(stringResource(R.string.desbloquear)) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
