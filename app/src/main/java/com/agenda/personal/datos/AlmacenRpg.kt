package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate

/** Lee y guarda el personaje, sus habilidades y atributos, y la tienda. Niveles, monedas y vida se calculan. */
class AlmacenRpg(private val base: BaseDatos) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    fun personaje(): Personaje = leer("SELECT nombre, avatar, sonido, vida_desde, dano FROM personaje") {
        Personaje(it.getString(0), it.getString(1), it.getInt(2) != 0, it.fechaONull(3), it.getInt(4))
    }.singleOrNull() ?: Personaje()

    fun guardar(personaje: Personaje) {
        escribir { db ->
            val fila = ContentValues().apply {
                put("id", 1)
                put("nombre", personaje.nombre)
                put("avatar", personaje.avatar)
                put("sonido", if (personaje.sonido) 1 else 0)
                put("vida_desde", personaje.vidaDesde?.toEpochDay())
                put("dano", personaje.dano)
            }
            db.replaceOrThrow("personaje", null, fila)
        }
    }

    fun habilidades(): List<Habilidad> {
        val actividades = pares("SELECT habilidad_id, actividad_id FROM habilidad_actividad")
        val atributos = pares("SELECT habilidad_id, atributo_id FROM habilidad_atributo")
        val rangos = leer("SELECT habilidad_id, nivel, nombre FROM rangos ORDER BY nivel") {
            it.getLong(0) to Rango(it.getInt(1), it.getString(2))
        }.groupBy({ it.first }, { it.second })
        return leer("SELECT id, nombre, icono, color, costo, aumento FROM habilidades ORDER BY id") {
            val id = it.getLong(0)
            Habilidad(
                id = id,
                nombre = it.getString(1),
                icono = it.getString(2),
                color = ColorEvento.valueOf(it.getString(3)),
                actividades = actividades[id].orEmpty(),
                atributos = atributos[id].orEmpty(),
                costo = it.getInt(4),
                aumento = it.getInt(5),
                rangos = rangos[id].orEmpty(),
            )
        }
    }

    fun guardar(habilidad: Habilidad): Long = escribir { db ->
        val id = db.guardarFila("habilidades", habilidad.id) {
            put("nombre", habilidad.nombre)
            put("icono", habilidad.icono)
            put("color", habilidad.color.name)
            put("costo", habilidad.costo)
            put("aumento", habilidad.aumento)
        }
        db.relacionar("habilidad_actividad", "habilidad_id", id, "actividad_id", habilidad.actividades)
        db.relacionar("habilidad_atributo", "habilidad_id", id, "atributo_id", habilidad.atributos)
        db.delete("rangos", "habilidad_id = $id", null)
        habilidad.rangos.forEach {
            val fila = ContentValues().apply {
                put("habilidad_id", id)
                put("nivel", it.nivel)
                put("nombre", it.nombre)
            }
            db.insertOrThrow("rangos", null, fila)
        }
        id
    }

    fun borrarHabilidad(id: Long) = escribir { it.delete("habilidades", "id = $id", null) }

    fun atributos(): List<Atributo> = leer("SELECT id, nombre, icono FROM atributos ORDER BY id") {
        Atributo(it.getLong(0), it.getString(1), it.getString(2))
    }

    /** Guarda el atributo y cuáles [habilidades] lo suben. */
    fun guardar(atributo: Atributo, habilidades: Set<Long>): Long = escribir { db ->
        val id = db.guardarFila("atributos", atributo.id) {
            put("nombre", atributo.nombre)
            put("icono", atributo.icono)
        }
        db.relacionar("habilidad_atributo", "atributo_id", id, "habilidad_id", habilidades)
        id
    }

    fun borrarAtributo(id: Long) = escribir { it.delete("atributos", "id = $id", null) }

    fun premios(): List<Premio> = leer("SELECT id, nombre, icono, precio FROM premios ORDER BY precio, id") {
        Premio(it.getLong(0), it.getString(1), it.getString(2), it.getInt(3))
    }

    fun guardar(premio: Premio): Long = escribir { db ->
        db.guardarFila("premios", premio.id) {
            put("nombre", premio.nombre)
            put("icono", premio.icono)
            put("precio", premio.precio)
        }
    }

    fun borrarPremio(id: Long) = escribir { it.delete("premios", "id = $id", null) }

    /** De la más nueva a la más antigua. */
    fun compras(): List<Compra> =
        leer("SELECT id, nombre, icono, precio, dia FROM compras ORDER BY dia DESC, id DESC") {
            Compra(it.getLong(0), it.getString(1), it.getString(2), it.getInt(3), LocalDate.ofEpochDay(it.getLong(4)))
        }

    fun canjear(premio: Premio, dia: LocalDate): Long = escribir { db ->
        db.guardarFila("compras", 0) {
            put("nombre", premio.nombre)
            put("icono", premio.icono)
            put("precio", premio.precio)
            put("dia", dia.toEpochDay())
        }
    }

    /** Deshace un canje: sus monedas vuelven. */
    fun borrarCompra(id: Long) = escribir { it.delete("compras", "id = $id", null) }

    /** Sin REPLACE: borraría la fila anterior y, en cascada, sus relaciones. */
    private fun SQLiteDatabase.guardarFila(tabla: String, id: Long, valores: ContentValues.() -> Unit): Long {
        val fila = ContentValues().apply(valores)
        if (id == 0L) return insertOrThrow(tabla, null, fila)
        update(tabla, fila, "id = $id", null)
        return id
    }

    private fun SQLiteDatabase.relacionar(tabla: String, columna: String, id: Long, otra: String, otros: Set<Long>) {
        delete(tabla, "$columna = $id", null)
        otros.forEach {
            val fila = ContentValues().apply {
                put(columna, id)
                put(otra, it)
            }
            insertOrThrow(tabla, null, fila)
        }
    }

    private fun pares(sql: String): Map<Long, Set<Long>> =
        leer(sql) { it.getLong(0) to it.getLong(1) }.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }

    private fun <T> leer(sql: String, fila: (Cursor) -> T): List<T> =
        base.readableDatabase.rawQuery(sql, null).use { c ->
            buildList { while (c.moveToNext()) add(fila(c)) }
        }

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
