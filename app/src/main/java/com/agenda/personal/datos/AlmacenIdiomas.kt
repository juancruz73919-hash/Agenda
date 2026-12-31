package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** Lee y guarda las tarjetas y los temas de cada idioma. */
class AlmacenIdiomas(private val base: BaseDatos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    /** Primero las más usadas y luego las que agregó la persona, en el orden en que lo hizo. */
    fun tarjetas(idioma: Idioma): List<Tarjeta> = leer(
        "SELECT id, palabra, significado, aciertos, fallos FROM tarjetas WHERE idioma = ? ORDER BY id",
        idioma,
    ) { Tarjeta(it.getLong(0), it.getString(1), it.getString(2), it.getInt(3), it.getInt(4), idioma) }

    /** Crea la tarjeta o cambia sus textos. Los aciertos y los fallos solo los cambia [anotar]. */
    fun guardar(tarjeta: Tarjeta): Long = guardarFila(
        "tarjetas",
        tarjeta.id,
        ContentValues().apply {
            put("idioma", tarjeta.idioma.name)
            put("palabra", tarjeta.palabra)
            put("significado", tarjeta.significado)
        },
    )

    fun borrarTarjeta(id: Long) = escribir { it.delete("tarjetas", "id = $id", null) }

    /** Suma lo que pasó al practicar una tarjeta. */
    fun anotar(tarjetaId: Long, acierto: Boolean) {
        val columna = if (acierto) "aciertos" else "fallos"
        escribir { it.execSQL("UPDATE tarjetas SET $columna = $columna + 1 WHERE id = $tarjetaId") }
    }

    fun temas(idioma: Idioma): List<Tema> = leer(
        "SELECT id, titulo, descripcion, reglas, ejemplo1, ejemplo2 FROM temas WHERE idioma = ? ORDER BY id",
        idioma,
    ) {
        Tema(it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getString(5), idioma)
    }

    /** Crea el tema o cambia el que ya existía. Devuelve su id. */
    fun guardar(tema: Tema): Long = guardarFila(
        "temas",
        tema.id,
        ContentValues().apply {
            put("idioma", tema.idioma.name)
            put("titulo", tema.titulo)
            put("descripcion", tema.descripcion)
            put("reglas", tema.reglas)
            put("ejemplo1", tema.ejemplo1)
            put("ejemplo2", tema.ejemplo2)
        },
    )

    fun borrarTema(id: Long) = escribir { it.delete("temas", "id = $id", null) }

    private fun guardarFila(tabla: String, id: Long, fila: ContentValues): Long = escribir { db ->
        if (id == 0L) {
            db.insertOrThrow(tabla, null, fila)
        } else {
            db.update(tabla, fila, "id = $id", null)
            id
        }
    }

    private fun <T> leer(sql: String, idioma: Idioma, fila: (Cursor) -> T): List<T> =
        base.readableDatabase.rawQuery(sql, arrayOf(idioma.name)).use { c ->
            buildList { while (c.moveToNext()) add(fila(c)) }
        }

    private fun <T> escribir(cambio: (SQLiteDatabase) -> T): T = cambio(base.writableDatabase).also { version++ }
}
