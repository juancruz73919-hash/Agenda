package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.agenda.personal.sinTildes

/** Lee y guarda las listas rápidas con sus artículos. */
class AlmacenListas(private val base: BaseDatos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    fun listas(): List<Lista> =
        base.readableDatabase.leer("SELECT id, nombre, color FROM listas ORDER BY id") {
            Lista(it.getLong(0), it.getString(1), ColorEvento.valueOf(it.getString(2)))
        }

    /** Crea la lista o cambia la que ya existía. Devuelve su id. */
    fun guardar(lista: Lista): Long = escribir { db ->
        val fila = ContentValues().apply {
            put("nombre", lista.nombre)
            put("color", lista.color.name)
        }
        db.guardarFila("listas", lista.id, fila)
    }

    /** Borra la lista con todo lo que tiene. */
    fun borrar(id: Long) = escribir { it.delete("listas", "id = $id", null) }

    /** Lo de todas las listas, en el orden en que se escribió. */
    fun articulos(): List<Articulo> = base.readableDatabase.articulos()

    /**
     * Agrega algo a la lista y devuelve su id. Si ya estaba, sin importar tildes ni mayúsculas, no lo
     * repite: solo lo deja pendiente otra vez.
     */
    fun agregar(listaId: Long, nombre: String): Long = escribir { db ->
        val igual = db.articulos("WHERE lista_id = $listaId").find { it.nombre.sinTildes() == nombre.sinTildes() }
        if (igual != null) db.marcar("id = ${igual.id}", false)
        igual?.id ?: db.guardarFila("articulos", 0, fila(Articulo(listaId = listaId, nombre = nombre)))
    }

    fun guardarArticulo(articulo: Articulo): Long =
        escribir { it.guardarFila("articulos", articulo.id, fila(articulo)) }

    fun marcar(articuloId: Long, marcado: Boolean) = escribir { it.marcar("id = $articuloId", marcado) }

    /** Deja toda la lista pendiente, para usarla otra vez. */
    fun desmarcarTodo(listaId: Long) = escribir { it.marcar("lista_id = $listaId", false) }

    fun borrarArticulo(id: Long) = escribir { it.delete("articulos", "id = $id", null) }

    fun borrarMarcados(listaId: Long) =
        escribir { it.delete("articulos", "lista_id = $listaId AND marcado = 1", null) }

    private fun fila(articulo: Articulo) = ContentValues().apply {
        put("lista_id", articulo.listaId)
        put("nombre", articulo.nombre)
        put("marcado", if (articulo.marcado) 1 else 0)
    }

    private fun SQLiteDatabase.articulos(donde: String = ""): List<Articulo> =
        leer("SELECT id, lista_id, nombre, marcado FROM articulos $donde ORDER BY id") {
            Articulo(it.getLong(0), it.getLong(1), it.getString(2), it.getInt(3) == 1)
        }

    private fun SQLiteDatabase.marcar(donde: String, marcado: Boolean) {
        update("articulos", ContentValues().apply { put("marcado", if (marcado) 1 else 0) }, donde, null)
    }

    // Sin REPLACE: borraría la fila anterior y, en cascada, sus artículos.
    private fun SQLiteDatabase.guardarFila(tabla: String, id: Long, fila: ContentValues): Long {
        if (id == 0L) return insertOrThrow(tabla, null, fila)
        update(tabla, fila, "id = $id", null)
        return id
    }

    private fun <T> SQLiteDatabase.leer(sql: String, fila: (Cursor) -> T): List<T> =
        rawQuery(sql, null).use { c -> buildList { while (c.moveToNext()) add(fila(c)) } }

    private fun <T> escribir(cambio: (SQLiteDatabase) -> T): T {
        val db = base.writableDatabase
        db.beginTransaction()
        val resultado = try {
            cambio(db).also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
        version++
        return resultado
    }
}
