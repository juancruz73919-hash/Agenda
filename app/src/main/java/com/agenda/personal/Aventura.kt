package com.agenda.personal

import com.agenda.personal.datos.Atributo
import com.agenda.personal.datos.Compra
import com.agenda.personal.datos.Habilidad
import com.agenda.personal.datos.Personaje
import com.agenda.personal.datos.Rango

/** Lo que da cada actividad cumplida en un día. Una misión da tantas monedas como experiencia. */
const val MONEDAS_DIA_CUMPLIDO = 10
const val MONEDAS_LOGRO = 50

const val VIDA_MAXIMA = 100

/** La vida que devuelve cada actividad cumplida. Lo que quita un fallo se elige en [Personaje.dano]. */
const val VIDA_POR_CUMPLIR = 10

/** Una habilidad, el nivel que lleva y el rango que le corresponde, si ya tiene uno. */
data class EstadoHabilidad(val habilidad: Habilidad, val nivel: Nivel) {
    val rango: Rango? get() = habilidad.rangos.lastOrNull { it.nivel <= nivel.numero }
    val siguiente: Rango? get() = habilidad.rangos.firstOrNull { it.nivel > nivel.numero }
}

/** [valor] suma los niveles de las [habilidades] que lo suben. */
data class EstadoAtributo(val atributo: Atributo, val habilidades: List<Habilidad>, val valor: Int)

/** El juego encima del [progreso]: como él, se calcula entero del historial y no se guarda. */
class Aventura(
    val progreso: Progreso,
    val personaje: Personaje = Personaje(),
    habilidades: List<Habilidad> = emptyList(),
    atributos: List<Atributo> = emptyList(),
    compras: List<Compra> = emptyList(),
) {
    /** Una actividad puede dar experiencia a varias habilidades; en el nivel general cuenta una sola vez. */
    val habilidades: List<EstadoHabilidad> = habilidades.map { habilidad ->
        val xp = habilidad.actividades.sumOf { progreso.niveles[it]?.xp ?: 0 }
        EstadoHabilidad(habilidad, nivelDe(xp, habilidad.costo, habilidad.aumento))
    }

    val atributos: List<EstadoAtributo> = atributos.map { atributo ->
        val suyas = this.habilidades.filter { atributo.id in it.habilidad.atributos }
        EstadoAtributo(atributo, suyas.map { it.habilidad }, suyas.sumOf { it.nivel.numero })
    }

    val ganadas: Long = progreso.cumplidosPorDia.values.sum() * MONEDAS_DIA_CUMPLIDO.toLong() +
        progreso.premiosDeMisiones + progreso.logros.count { it.conseguido != null } * MONEDAS_LOGRO.toLong()

    /** Puede ser negativo si se corrige el pasado después de gastar. */
    val monedas: Long = ganadas - compras.sumOf { it.precio.toLong() }

    /** De 0 a [VIDA_MAXIMA], o null si está apagada. Empieza llena el día en que se enciende. */
    val vida: Int? = personaje.vidaDesde?.let { desde ->
        (progreso.cumplidosPorDia.keys + progreso.fallosPorDia.keys).filter { it >= desde }.sorted()
            .fold(VIDA_MAXIMA) { vida, dia ->
                val cura = (progreso.cumplidosPorDia[dia] ?: 0) * VIDA_POR_CUMPLIR
                val golpe = (progreso.fallosPorDia[dia] ?: 0) * personaje.dano
                (vida + cura - golpe).coerceIn(0, VIDA_MAXIMA)
            }
    }
}

/** Las habilidades que subieron desde [antes]. Cambiar una habilidad puede moverla de nivel, y eso no cuenta. */
fun Aventura.ascensosDesde(antes: Aventura): List<EstadoHabilidad> = habilidades.filter { ahora ->
    val previa = antes.habilidades.find { it.habilidad == ahora.habilidad }
    previa != null && ahora.nivel.numero > previa.nivel.numero
}
