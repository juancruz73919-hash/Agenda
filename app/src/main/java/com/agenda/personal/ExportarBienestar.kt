package com.agenda.personal

import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.Medida
import com.agenda.personal.datos.Nutrientes
import com.agenda.personal.datos.total
import java.io.OutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Escribe todos los registros en un ZIP: una tabla CSV por cada clase y las fotos de las comidas.
 * Las tablas van como las espera Excel en español: punto y coma, y coma decimal.
 * Puede tardar: no llamarlo desde la pantalla.
 */
fun AlmacenBienestar.exportar(salida: OutputStream) {
    val desde = LocalDate.ofEpochDay(-100_000)
    val hasta = LocalDate.ofEpochDay(1_000_000)
    val ajustes = ajustes()
    val comidas = comidas(desde, hasta)
    ZipOutputStream(salida).use { zip ->
        fun tabla(nombre: String, titulos: List<String>, filas: List<List<Any?>>) {
            zip.putNextEntry(ZipEntry("$nombre.csv"))
            val texto = (listOf(titulos) + filas).joinToString("\r\n", postfix = "\r\n") { fila ->
                fila.joinToString(";") { enCelda(it) }
            }
            // La marca del principio le dice a Excel que lea bien las tildes.
            zip.write("\uFEFF$texto".toByteArray())
            zip.closeEntry()
        }
        tabla(
            "sueno",
            listOf("Día", "Se acostó", "Despertó", "Minutos", "Calidad (1 a 5)", "Notas"),
            suenos(desde, hasta).map {
                listOf(
                    it.despertar, "${it.inicioLocal}".replace('T', ' '), "${it.finLocal}".replace('T', ' '),
                    it.actualDurationSeconds / 60, it.calidad, it.notas,
                )
            },
        )
        tabla("agua", listOf("Día", "Hora", "Mililitros"), agua(desde, hasta).map { listOf(it.dia, hora(it.minuto), it.ml) })
        val deNutrientes = listOf("Calorías", "Proteína (g)", "Carbohidratos (g)", "Grasa (g)")
        tabla(
            "comidas",
            listOf("Día", "Hora", "Tipo", "Nombre", "Descripción", "Notas", "Fotos") + deNutrientes,
            comidas.map { comida ->
                val valores = comida.ingredientes.takeIf { it.isNotEmpty() }?.total()?.enColumnas() ?: List(4) { null }
                listOf(comida.dia, hora(comida.minuto), comida.tipo.name.lowercase(), comida.nombre) +
                    listOf(comida.descripcion, comida.notas, comida.fotos.joinToString { it.archivo }) + valores
            },
        )
        tabla(
            "alimentos_comidos",
            listOf("Día", "Hora", "Comida", "Alimento", "Gramos") + deNutrientes,
            comidas.flatMap { comida ->
                comida.ingredientes.map {
                    listOf(comida.dia, hora(comida.minuto), comida.nombre, it.nombre, it.gramos) + it.aporte.enColumnas()
                }
            },
        )
        tabla(
            "mis_alimentos",
            listOf("Alimento (por 100 g)") + deNutrientes,
            alimentos().map { listOf(it.nombre) + it.por100.enColumnas() },
        )
        tabla(
            "comidas_frecuentes",
            listOf("Comida", "Alimento", "Gramos") + deNutrientes,
            frecuentes().flatMap { una ->
                una.ingredientes.map { listOf(una.nombre, it.nombre, it.gramos) + it.aporte.enColumnas() }
            },
        )
        tabla(
            "animo",
            listOf("Día", "Valor (0 a 100)", "Ánimo", "Notas"),
            animos(desde, hasta).map { listOf(it.dia, it.valor, ajustes.escala[ajustes.escala.nivelDe(it.valor)], it.notas) },
        )
        tabla("pasos", listOf("Día", "Pasos"), pasos(desde, hasta).map { (dia, pasos) -> listOf(dia, pasos) })
        tabla(
            "medidas",
            listOf("Día") + Medida.entries.map { "${it.name.lowercase()} (${it.unidad})" } + "Notas",
            mediciones(desde, hasta).map { m ->
                listOf(m.dia) + Medida.entries.map { medida -> m.valores[medida]?.let { enDecimal(it.toLong()) } } + m.notas
            },
        )
        comidas.flatMap { it.fotos }.map { fotos.archivo(it) }.filter { it.exists() }.forEach { foto ->
            zip.putNextEntry(ZipEntry("fotos/${foto.name}"))
            foto.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
}

private fun Nutrientes.enColumnas() =
    listOf(kcal, proteina, carbohidratos, grasa).map { enDecimal(it.toLong()) }

private fun hora(minuto: Int) = "%02d:%02d".format(minuto / 60, minuto % 60)

private fun enCelda(valor: Any?): String {
    val texto = valor?.toString().orEmpty()
    return if (texto.any { it in ";\"\r\n" }) "\"${texto.replace("\"", "\"\"")}\"" else texto
}
