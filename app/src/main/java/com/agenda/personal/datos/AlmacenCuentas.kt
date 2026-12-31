package com.agenda.personal.datos

import android.content.ContentValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate

/**
 * Lee y guarda las cuentas regresivas. Las de un evento se crean con [AlmacenEventos.contarDias] y se
 * van con él. Quien cambie algo aquí debe hacerlo dentro de `avisos.cambiar`, por los recordatorios.
 */
class AlmacenCuentas(private val base: BaseDatos, private val eventos: AlmacenEventos) {
    private var cambios by mutableIntStateOf(0)

    /** Sube con cada cambio, también al mover o borrar un evento en el calendario. */
    val version: Int get() = cambios + eventos.version

    /** Todas, sin orden. Para mostrarlas, `estados(hoy)` calcula lo que falta y las ordena. */
    fun todas(): List<Cuenta> = base.readableDatabase.rawQuery(
        """
        SELECT c.id, c.evento_id, COALESCE(e.titulo, c.titulo), COALESCE(e.fecha, c.fecha),
            CASE WHEN e.id IS NULL THEN c.minuto WHEN e.todo_el_dia = 0 THEN e.inicio END,
            COALESCE(e.color, c.color), c.tipo, c.anual, c.destacada, c.desde, c.avisar, c.dias_aviso, c.minuto_aviso
        FROM cuentas c LEFT JOIN eventos e ON e.id = c.evento_id
        """.trimIndent(),
        null,
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    Cuenta(
                        id = c.getLong(0),
                        eventoId = if (c.isNull(1)) null else c.getLong(1),
                        titulo = c.getString(2),
                        fecha = LocalDate.ofEpochDay(c.getLong(3)),
                        minuto = if (c.isNull(4)) null else c.getInt(4),
                        color = ColorEvento.valueOf(c.getString(5)),
                        tipo = TipoCuenta.valueOf(c.getString(6)),
                        anual = c.getInt(7) != 0,
                        destacada = c.getInt(8) != 0,
                        desde = LocalDate.ofEpochDay(c.getLong(9)),
                        avisar = c.getInt(10) != 0,
                        diasDeAviso = c.getString(11).split(',').mapNotNullTo(LinkedHashSet()) { it.toIntOrNull() },
                        minutoDeAviso = c.getInt(12),
                    ),
                )
            }
        }
    }

    /** Crea la cuenta o cambia una que ya existía. Solo una puede estar destacada: la última. */
    fun guardar(cuenta: Cuenta) {
        val fila = ContentValues().apply {
            if (cuenta.eventoId == null) {
                put("titulo", cuenta.titulo)
                put("fecha", cuenta.fecha.toEpochDay())
                put("minuto", cuenta.minuto)
                put("color", cuenta.color.name)
                put("anual", if (cuenta.anual) 1 else 0)
            }
            put("tipo", cuenta.tipo.name)
            put("destacada", if (cuenta.destacada) 1 else 0)
            put("desde", cuenta.desde.toEpochDay())
            put("avisar", if (cuenta.avisar) 1 else 0)
            put("dias_aviso", cuenta.diasDeAviso.joinToString(","))
            put("minuto_aviso", cuenta.minutoDeAviso)
        }
        val db = base.writableDatabase
        db.beginTransaction()
        try {
            if (cuenta.destacada) db.execSQL("UPDATE cuentas SET destacada = 0")
            if (cuenta.id == 0L) {
                db.insertOrThrow("cuentas", null, fila)
            } else {
                db.update("cuentas", fila, "id = ${cuenta.id}", null)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        cambios++
    }

    /** Deja de contar. Si era la de un evento, el evento sigue en el calendario. */
    fun borrar(id: Long) {
        base.writableDatabase.delete("cuentas", "id = $id", null)
        cambios++
    }
}
