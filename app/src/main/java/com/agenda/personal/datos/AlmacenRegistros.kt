package com.agenda.personal.datos

import android.content.ContentValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Lee y guarda lo que se hizo en los eventos y fuera del plan. */
class AlmacenRegistros(private val base: BaseDatos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    /** Los registros que empezaron entre [desde] y [hasta], ambos incluidos. */
    fun entre(desde: LocalDate, hasta: LocalDate): List<RegistroTiempo> =
        base.readableDatabase.rawQuery(
            "SELECT id, evento_id, nombre, categoria, color, notas, dia, zona, start_time, end_time " +
                "FROM registros_tiempo WHERE dia BETWEEN ${desde.toEpochDay()} AND ${hasta.toEpochDay()} " +
                "ORDER BY start_time, id",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        RegistroTiempo(
                            id = c.getLong(0),
                            eventoId = if (c.isNull(1)) null else c.getLong(1),
                            nombre = c.getString(2),
                            categoria = c.categoria(3),
                            color = ColorEvento.valueOf(c.getString(4)),
                            notas = c.getString(5),
                            dia = LocalDate.ofEpochDay(c.getLong(6)),
                            zona = ZoneId.of(c.getString(7)),
                            startTime = Instant.ofEpochMilli(c.getLong(8)),
                            endTime = Instant.ofEpochMilli(c.getLong(9)),
                        ),
                    )
                }
            }
        }

    /** Crea el registro o cambia el que ya existía. Un evento solo puede tener uno. */
    fun guardar(registro: RegistroTiempo) {
        val fila = ContentValues().apply {
            put("evento_id", registro.eventoId)
            put("nombre", registro.nombre)
            put("categoria", registro.categoria?.name)
            put("color", registro.color.name)
            put("notas", registro.notas)
            put("dia", registro.dia.toEpochDay())
            put("zona", registro.zona.id)
            put("start_time", registro.startTime.toEpochMilli())
            put("end_time", registro.endTime.toEpochMilli())
        }
        if (registro.id == 0L) {
            base.writableDatabase.insertOrThrow("registros_tiempo", null, fila)
        } else {
            base.writableDatabase.update("registros_tiempo", fila, "id = ${registro.id}", null)
        }
        version++
    }

    fun borrar(id: Long) {
        base.writableDatabase.delete("registros_tiempo", "id = $id", null)
        version++
    }
}
