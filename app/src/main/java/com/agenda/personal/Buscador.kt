package com.agenda.personal

import android.content.res.Resources
import com.agenda.personal.datos.AlmacenActividades
import com.agenda.personal.datos.AlmacenBienestar
import com.agenda.personal.datos.AlmacenConocimiento
import com.agenda.personal.datos.AlmacenCuentas
import com.agenda.personal.datos.AlmacenEntrenamientos
import com.agenda.personal.datos.AlmacenEstudio
import com.agenda.personal.datos.AlmacenEventos
import com.agenda.personal.datos.AlmacenFinanzas
import com.agenda.personal.datos.AlmacenHorario
import com.agenda.personal.datos.AlmacenIdiomas
import com.agenda.personal.datos.AlmacenListas
import com.agenda.personal.datos.AlmacenLogros
import com.agenda.personal.datos.AlmacenProyectos
import com.agenda.personal.datos.AlmacenRegistros
import com.agenda.personal.datos.AlmacenRpg
import com.agenda.personal.datos.AlmacenRutinas
import com.agenda.personal.datos.AlmacenUniversidad
import com.agenda.personal.datos.FiltroNotas
import com.agenda.personal.datos.Idioma
import com.agenda.personal.ui.Modulo
import com.agenda.personal.ui.nombre
import java.time.LocalDate

/** Junta lo que se puede buscar de toda la agenda. */
class Buscador(
    private val recursos: Resources,
    private val eventos: AlmacenEventos,
    private val registros: AlmacenRegistros,
    private val actividades: AlmacenActividades,
    private val finanzas: AlmacenFinanzas,
    private val cuentas: AlmacenCuentas,
    private val proyectos: AlmacenProyectos,
    private val rutinas: AlmacenRutinas,
    private val listas: AlmacenListas,
    private val conocimiento: AlmacenConocimiento,
    private val bienestar: AlmacenBienestar,
    private val universidad: AlmacenUniversidad,
    private val horario: AlmacenHorario,
    private val idiomas: AlmacenIdiomas,
    private val logros: AlmacenLogros,
    private val rpg: AlmacenRpg,
    private val entrenamientos: AlmacenEntrenamientos,
    private val estudio: AlmacenEstudio,
) {
    /**
     * De dónde sale cada grupo, en el orden en que se muestran. Para buscar en un módulo nuevo se añade aquí,
     * con su [TipoHallazgo], y su pantalla lo abre con `AlLlegar`. Las notas se leen al buscar, en [buscar].
     */
    private val fuentes: List<Pair<Modulo?, () -> List<Hallazgo>>> = listOf(
        null to ::losModulos,
        Modulo.CALENDARIO to ::deEventos,
        Modulo.ACTIVIDADES to ::deActividades,
        Modulo.MI_DIA to ::deRegistros,
        Modulo.CUENTAS to ::deCuentas,
        Modulo.PROYECTOS to ::deProyectos,
        Modulo.UNIVERSIDAD to ::deUniversidad,
        Modulo.CONOCIMIENTO to { emptyList() },
        Modulo.ESTUDIO to ::deEstudio,
        Modulo.FINANZAS to ::deFinanzas,
        Modulo.AHORRO to ::deAhorro,
        Modulo.DEUDAS to ::deDeudas,
        Modulo.LISTAS to ::deListas,
        Modulo.RUTINAS to ::deRutinas,
        Modulo.ENTRENAMIENTOS to ::deEntrenamientos,
        Modulo.BIENESTAR to ::deBienestar,
        Modulo.LOGROS to ::deLogros,
        Modulo.PERSONAJE to ::dePersonaje,
        Modulo.IDIOMAS to ::deIdiomas,
    )

    /** Lee todo, así que no debe llamarse en el hilo principal. Sin [conProtegidos], lo que pide la huella ni se lee. */
    fun leer(conProtegidos: Boolean): List<Grupo> = fuentes
        .filter { (modulo, _) -> conProtegidos || modulo?.protegido != true }
        .map { (modulo, leer) -> Grupo(modulo, leer()) }

    /** Lo que coincide con [texto] de lo que devolvió [leer]. */
    fun buscar(texto: String, leido: List<Grupo>, hoy: LocalDate): List<Grupo> =
        leido.map { if (it.modulo == Modulo.CONOCIMIENTO) notas(texto) else it }.buscar(palabrasDe(texto), hoy)

    /** Su almacén tiene un índice propio, que evita cargarlas completas. */
    private fun notas(texto: String): Grupo = Grupo(
        Modulo.CONOCIMIENTO,
        conocimiento.notas(FiltroNotas(texto)).map { nota ->
            Hallazgo(
                Pedido(TipoHallazgo.NOTA, nota.id),
                nota.titulo,
                (listOf(nota.extracto) + nota.etiquetas.map { "#$it" }).filter { it.isNotEmpty() }.joinToString(" "),
            )
        },
        filtrado = true,
    )

    private fun losModulos() = Modulo.entries.map {
        Hallazgo(Pedido(TipoHallazgo.MODULO, it.ordinal.toLong()), recursos.getString(it.titulo))
    }

    private fun deEventos() = eventos.desde(SIEMPRE).map {
        Hallazgo(
            Pedido(TipoHallazgo.EVENTO, it.id),
            it.titulo,
            if (it.todoElDia) recursos.getString(R.string.todo_el_dia) else rangoCorto(it.inicio, it.fin),
            it.fecha,
            listOf(it.notas),
        )
    }

    private fun deActividades() = actividades.todas().map {
        Hallazgo(Pedido(TipoHallazgo.ACTIVIDAD, it.id), it.nombre)
    }

    /** Lo que se hizo fuera del plan y las notas de lo que sí estaba: el evento ya sale en el calendario. */
    private fun deRegistros() = registros.entre(SIEMPRE, SIN_FIN)
        .filter { it.eventoId == null || it.notas.isNotBlank() }
        .map { Hallazgo(Pedido(TipoHallazgo.REGISTRO, it.id, it.dia), it.nombre, fecha = it.dia, textos = listOf(it.notas)) }

    /** Las de un evento no: salen con él en el calendario. */
    private fun deCuentas() = cuentas.todas().filter { it.eventoId == null }.map {
        Hallazgo(Pedido(TipoHallazgo.CUENTA, it.id), it.titulo, fecha = it.fecha)
    }

    private fun deProyectos(): List<Hallazgo> {
        val todos = proyectos.proyectos()
        val nombres = todos.associate { it.id to it.nombre }
        return todos.map {
            Hallazgo(Pedido(TipoHallazgo.PROYECTO, it.id), it.nombre, fecha = it.limite, textos = listOf(it.notas))
        } + proyectos.tareas().map {
            Hallazgo(Pedido(TipoHallazgo.PROYECTO, it.proyectoId), it.nombre, nombres[it.proyectoId].orEmpty(), it.limite)
        }
    }

    private fun deUniversidad(): List<Hallazgo> {
        val materias = universidad.materias()
        val nombres = materias.associate { it.id to it.nombre }
        val salones = horario.horario().clases.groupBy({ it.materiaId }, { it.salon })
        return materias.map {
            val suyos = salones[it.id].orEmpty().filter(String::isNotEmpty).distinct()
            Hallazgo(Pedido(TipoHallazgo.MATERIA, it.id), it.nombre, suyos.joinToString())
        } +
            universidad.evaluaciones().map {
                Hallazgo(
                    Pedido(TipoHallazgo.MATERIA, it.materiaId),
                    it.nombre,
                    "${recursos.getString(it.tipo.nombre)} · ${nombres[it.materiaId].orEmpty()}",
                    it.evento?.fecha,
                )
            }
    }

    private fun dinero(centavos: Long) = finanzas.moneda.formato(centavos)

    private fun deFinanzas() = finanzas.movimientos().map {
        Hallazgo(
            Pedido(TipoHallazgo.MOVIMIENTO, it.id),
            it.concepto.ifEmpty { it.categoria.nombre },
            "${recursos.getString(it.tipo.nombre)} · ${dinero(it.centavos)} · ${it.categoria.nombre}",
            it.fecha,
            listOf(it.notas),
            listOf(aCantidad(it.centavos)),
        )
    } + finanzas.pagosFijos().map {
        Hallazgo(
            Pedido(TipoHallazgo.PAGO_FIJO, it.id),
            it.nombre,
            "${recursos.getString(R.string.pago_fijo)} · ${dinero(it.centavos)} · ${it.categoria.nombre}",
            claves = listOf(aCantidad(it.centavos)),
        )
    }

    private fun deAhorro() = finanzas.metas().map {
        Hallazgo(Pedido(TipoHallazgo.META, it.id), it.nombre, dinero(it.centavos), it.fecha, claves = listOf(aCantidad(it.centavos)))
    }

    private fun deDeudas() = finanzas.deudas().map {
        Hallazgo(
            Pedido(TipoHallazgo.DEUDA, it.id),
            it.persona,
            "${recursos.getString(it.sentido.nombre)} · ${dinero(it.centavos)}",
            it.vence ?: it.fecha,
            listOf(it.concepto),
            listOf(aCantidad(it.centavos)),
        )
    }

    private fun deListas(): List<Hallazgo> {
        val todas = listas.listas()
        val nombres = todas.associate { it.id to it.nombre }
        return todas.map { Hallazgo(Pedido(TipoHallazgo.LISTA, it.id), it.nombre) } + listas.articulos().map {
            Hallazgo(Pedido(TipoHallazgo.LISTA, it.listaId), it.nombre, nombres[it.listaId].orEmpty())
        }
    }

    private fun deRutinas() = rutinas.todas().map { rutina ->
        Hallazgo(
            Pedido(TipoHallazgo.RUTINA, rutina.id),
            rutina.nombre,
            rutina.eventos.joinToString { it.titulo },
            textos = rutina.eventos.map { it.notas },
        )
    }

    private fun deBienestar(): List<Hallazgo> {
        fun conNotas(tipo: TipoHallazgo, id: Long, titulo: Int, dia: LocalDate, notas: String) =
            if (notas.isBlank()) null else Hallazgo(Pedido(tipo, id, dia), recursos.getString(titulo), fecha = dia, textos = listOf(notas))
        return bienestar.comidas(SIEMPRE, SIN_FIN).map {
            Hallazgo(
                Pedido(TipoHallazgo.COMIDA, it.id, it.dia),
                it.nombre,
                recursos.getString(it.tipo.nombre),
                it.dia,
                listOf(it.descripcion, it.notas, it.ingredientes.joinToString { uno -> uno.nombre }),
            )
        } + bienestar.alimentos().map {
            Hallazgo(
                Pedido(TipoHallazgo.ALIMENTO, it.id),
                it.nombre,
                recursos.getString(R.string.por_100_g, enKcal(it.por100.kcal)),
            )
        } + bienestar.frecuentes().map {
            Hallazgo(
                Pedido(TipoHallazgo.FRECUENTE, it.id),
                it.nombre,
                recursos.getString(R.string.comida_frecuente),
                textos = listOf(it.ingredientes.joinToString { uno -> uno.nombre }),
            )
        } + bienestar.suenos(SIEMPRE, SIN_FIN).mapNotNull {
            conNotas(TipoHallazgo.SUENO, it.id, R.string.sueno, it.despertar, it.notas)
        } + bienestar.animos(SIEMPRE, SIN_FIN).mapNotNull {
            conNotas(TipoHallazgo.ANIMO, it.dia.toEpochDay(), R.string.animo, it.dia, it.notas)
        } + bienestar.mediciones(SIEMPRE, SIN_FIN).mapNotNull {
            conNotas(TipoHallazgo.MEDICION, it.id, R.string.peso_y_medidas, it.dia, it.notas)
        }
    }

    private fun deLogros() = logros.logros().map { Hallazgo(Pedido(TipoHallazgo.LOGRO, it.id), it.nombre) }

    private fun dePersonaje(): List<Hallazgo> {
        fun de(tipo: TipoHallazgo, id: Long, nombre: String, clase: Int) =
            Hallazgo(Pedido(tipo, id), nombre, recursos.getString(clase))
        return rpg.habilidades().map { de(TipoHallazgo.HABILIDAD, it.id, it.nombre, R.string.habilidad) } +
            rpg.atributos().map { de(TipoHallazgo.ATRIBUTO, it.id, it.nombre, R.string.atributo) } +
            rpg.premios().map { de(TipoHallazgo.PREMIO, it.id, it.nombre, R.string.premio) }
    }

    private fun deIdiomas() = Idioma.entries.flatMap { idioma ->
        idiomas.temas(idioma).map {
            Hallazgo(
                Pedido(TipoHallazgo.TEMA, it.id),
                it.titulo,
                recursos.getString(R.string.tema_de, recursos.getString(idioma.nombre)),
                textos = listOf(it.descripcion, it.reglas, it.ejemplo1, it.ejemplo2),
            )
        } + idiomas.tarjetas(idioma).map { Hallazgo(Pedido(TipoHallazgo.TARJETA, it.id), it.palabra, it.significado) }
    }

    private fun deEntrenamientos(): List<Hallazgo> {
        val ejercicios = entrenamientos.ejercicios()
        val nombres = ejercicios.associate { it.id to it.nombre }
        return ejercicios.map {
            Hallazgo(Pedido(TipoHallazgo.EJERCICIO, it.id), it.nombre, recursos.getString(it.musculo.nombre))
        } + entrenamientos.entrenamientos().map { entrenamiento ->
            Hallazgo(
                Pedido(TipoHallazgo.ENTRENAMIENTO, entrenamiento.id),
                entrenamiento.nombre,
                entrenamiento.ejercicios.mapNotNull { nombres[it.ejercicioId] }.joinToString(),
                entrenamiento.dia,
                listOf(entrenamiento.notas),
            )
        }
    }

    private fun deEstudio(): List<Hallazgo> {
        val mazos = estudio.mazos()
        val nombres = mazos.associate { it.id to it.nombre }
        return mazos.map { Hallazgo(Pedido(TipoHallazgo.MAZO, it.id), it.nombre, recursos.getString(R.string.mazo)) } +
            estudio.fichas().map {
                Hallazgo(
                    Pedido(TipoHallazgo.FICHA, it.id),
                    textoPlano(it.pregunta),
                    nombres[it.mazoId].orEmpty(),
                    textos = listOf(textoPlano(it.respuesta)),
                )
            }
    }

    private companion object {
        val SIEMPRE: LocalDate = LocalDate.of(1900, 1, 1)
        val SIN_FIN: LocalDate = LocalDate.of(2200, 1, 1)
    }
}
