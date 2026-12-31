package com.agenda.personal.datos

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDateTime

/** Cuántas notificaciones se conservan en el historial. */
const val MAXIMO_AVISOS = 100

/** Lee y guarda el historial de notificaciones. */
class AlmacenAvisos(private val base: BaseDatos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    /** Del más reciente al más antiguo. */
    fun todos(): List<Aviso> = base.readableDatabase.rawQuery(
        "SELECT tipo, origen, momento, titulo, texto, leido FROM avisos ORDER BY id DESC",
        null,
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    Aviso(
                        tipo = TipoAviso.valueOf(c.getString(0)),
                        origen = c.getLong(1),
                        momento = LocalDateTime.parse(c.getString(2)),
                        titulo = c.getString(3),
                        texto = c.getString(4),
                        leido = c.getInt(5) != 0,
                    ),
                )
            }
        }
    }

    /** Añade el aviso y dice si era nuevo. Si ya estaba, no cambia nada. */
    fun agregar(aviso: Aviso): Boolean {
        val fila = ContentValues().apply {
            put("tipo", aviso.tipo.name)
            put("origen", aviso.origen)
            put("momento", aviso.momento.toString())
            put("titulo", aviso.titulo)
            put("texto", aviso.texto)
            put("leido", if (aviso.leido) 1 else 0)
        }
        val db = base.writableDatabase
        val id = db.insertWithOnConflict("avisos", null, fila, SQLiteDatabase.CONFLICT_IGNORE)
        if (id == -1L) return false
        db.delete(
            "avisos",
            "id NOT IN (SELECT id FROM avisos ORDER BY id DESC LIMIT $MAXIMO_AVISOS)",
            null,
        )
        version++
        return true
    }

    fun marcarLeidos() {
        val fila = ContentValues().apply { put("leido", 1) }
        if (base.writableDatabase.update("avisos", fila, "leido = 0", null) > 0) version++
    }

    fun borrarTodos() {
        base.writableDatabase.delete("avisos", null, null)
        version++
    }
}
