package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate

/** Lee y guarda los eventos con hora fija. */
class AlmacenEventos(private val base: BaseDatos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    /** Eventos entre [desde] y [hasta], ambos incluidos. */
    fun entre(desde: LocalDate, hasta: LocalDate): List<Evento> =
        leer("fecha BETWEEN ${desde.toEpochDay()} AND ${hasta.toEpochDay()}")

    /** Eventos de [desde] en adelante que tienen alarma, encendida o no. */
    fun conAlarma(desde: LocalDate): List<Evento> =
        leer("fecha >= ${desde.toEpochDay()} AND alarma_min IS NOT NULL")

    fun desde(dia: LocalDate): List<Evento> = leer("fecha >= ${dia.toEpochDay()}")

    fun conId(id: Long): Evento? = leer("id = $id").singleOrNull()

    /** Los que son la fecha de una evaluación de la universidad. */
    fun deEvaluaciones(): List<Evento> = leer("id IN (SELECT evento_id FROM evaluaciones)")

    private fun leer(condicion: String): List<Evento> =
        base.readableDatabase.query(
            "eventos",
            arrayOf(
                "id", "titulo", "fecha", "inicio", "fin", "todo_el_dia", "color", "notas",
                "alarma_min", "alarma_activa", "categoria", "omitido",
                "id IN (SELECT evento_id FROM cuentas)",
            ),
            condicion,
            null, null, null, "fecha, inicio, id",
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Evento(
                            id = c.getLong(0),
                            titulo = c.getString(1),
                            fecha = LocalDate.ofEpochDay(c.getLong(2)),
                            inicio = c.getInt(3),
                            fin = c.getInt(4),
                            todoElDia = c.getInt(5) != 0,
                            color = ColorEvento.valueOf(c.getString(6)),
                            notas = c.getString(7),
                            alarma = c.alarma(8),
                            categoria = c.categoria(10),
                            omitido = c.getInt(11) != 0,
                            cuentaRegresiva = c.getInt(12) != 0,
                        ),
                    )
                }
            }
        }

    /**
     * Crea el evento si es nuevo o cambia el que ya existía. Si pasa a otra fecha vuelve a estar
     * pendiente, y lo que se hubiera hecho en la anterior queda allí como un registro suelto.
     * Devuelve su id.
     */
    fun guardar(evento: Evento): Long {
        val valores = ContentValues().apply {
            put("titulo", evento.titulo)
            put("fecha", evento.fecha.toEpochDay())
            put("inicio", evento.inicio)
            put("fin", evento.fin)
            put("todo_el_dia", if (evento.todoElDia) 1 else 0)
            put("color", evento.color.name)
            put("notas", evento.notas)
            put(evento.alarma)
            put("categoria", evento.categoria?.name)
        }
        val db = base.writableDatabase
        db.beginTransaction()
        val id = try {
            val guardado = if (evento.id == 0L) {
                db.insertOrThrow("eventos", null, valores)
            } else {
                val dia = evento.fecha.toEpochDay()
                db.execSQL("UPDATE registros_tiempo SET evento_id = NULL WHERE evento_id = ${evento.id} AND dia <> $dia")
                db.execSQL("UPDATE eventos SET omitido = 0 WHERE id = ${evento.id} AND fecha <> $dia")
                // Sin REPLACE: borraría la fila anterior y soltaría su registro.
                db.update("eventos", valores, "id = ${evento.id}", null)
                evento.id
            }
            db.setTransactionSuccessful()
            guardado
        } finally {
            db.endTransaction()
        }
        version++
        return id
    }

    fun marcarOmitido(id: Long, omitido: Boolean) {
        val fila = ContentValues().apply { put("omitido", if (omitido) 1 else 0) }
        base.writableDatabase.update("eventos", fila, "id = $id", null)
        version++
    }

    /** Empieza o deja de contar los días que faltan para el evento. Si ya se contaban, no cambia nada. */
    fun contarDias(id: Long, contar: Boolean, hoy: LocalDate = LocalDate.now()) {
        val db = base.writableDatabase
        if (contar) {
            val esExamen = "EXISTS (SELECT 1 FROM evaluaciones WHERE evento_id = $id)"
            val inicial = Cuenta(titulo = "", fecha = hoy, desde = hoy)
            db.execSQL(
                """
                INSERT OR IGNORE INTO cuentas (evento_id, tipo, desde, avisar, dias_aviso, minuto_aviso)
                VALUES ($id, CASE WHEN $esExamen THEN '${TipoCuenta.EXAMEN}' ELSE '${TipoCuenta.OTRO}' END,
                    ${hoy.toEpochDay()}, 1, '${inicial.diasDeAviso.joinToString(",")}', ${inicial.minutoDeAviso})
                """.trimIndent(),
            )
        } else {
            db.delete("cuentas", "evento_id = $id", null)
        }
        version++
    }

    fun borrar(id: Long) {
        base.writableDatabase.delete("eventos", "id = $id", null)
        version++
    }
}

/** Lee la alarma de dos columnas seguidas: los minutos y si está activa. */
internal fun Cursor.alarma(columna: Int): Alarma? =
    if (isNull(columna)) null else Alarma(getInt(columna), getInt(columna + 1) != 0)

internal fun Cursor.categoria(columna: Int): CategoriaTiempo? =
    if (isNull(columna)) null else CategoriaTiempo.valueOf(getString(columna))

internal fun ContentValues.put(alarma: Alarma?) {
    put("alarma_min", alarma?.minutos)
    put("alarma_activa", if (alarma?.activa == true) 1 else 0)
}
