package com.agenda.personal.datos

import android.content.ContentValues
import android.content.SharedPreferences
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.agenda.personal.Moneda
import java.time.LocalDate

/** Lee y guarda los movimientos de dinero y sus categorías. El saldo no se guarda: se calcula. */
class AlmacenFinanzas(private val base: BaseDatos, private val ajustes: SharedPreferences) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    private var monedaElegida by mutableStateOf(
        Moneda.entries.find { it.name == ajustes.getString(MONEDA, null) } ?: Moneda.COP,
    )

    /** Con qué moneda se muestran las cantidades. Cambiarla no convierte lo ya guardado. */
    var moneda: Moneda
        get() = monedaElegida
        set(valor) {
            ajustes.edit().putString(MONEDA, valor.name).apply()
            monedaElegida = valor
        }

    /** Las categorías en el orden en que se crearon, con la fija de cada tipo al final. */
    fun categorias(): List<Categoria> =
        leer("SELECT id, tipo, nombre, fija FROM categorias ORDER BY fija, id") {
            Categoria(it.getLong(0), TipoMovimiento.valueOf(it.getString(1)), it.getString(2), it.getInt(3) != 0)
        }

    /** Todos los movimientos, del más reciente al más antiguo. */
    fun movimientos(): List<Movimiento> {
        val categorias = categorias().associateBy { it.id }
        return leer(
            "SELECT id, operacion, centavos, concepto, categoria_id, fecha, minuto, notas " +
                "FROM movimientos ORDER BY fecha DESC, minuto DESC, id DESC",
        ) {
            Movimiento(
                id = it.getLong(0),
                operacion = it.getString(1),
                centavos = it.getLong(2),
                concepto = it.getString(3),
                categoria = categorias.getValue(it.getLong(4)),
                fecha = LocalDate.ofEpochDay(it.getLong(5)),
                minuto = it.getInt(6),
                notas = it.getString(7),
            )
        }
    }

    /** Crea el movimiento o cambia el que ya existía. Repetir la misma operación no lo duplica. */
    fun guardar(movimiento: Movimiento) = escribir { db ->
        val valores = ContentValues().apply {
            put("operacion", movimiento.operacion)
            put("tipo", movimiento.tipo.name)
            put("centavos", movimiento.centavos)
            put("concepto", movimiento.concepto)
            put("categoria_id", movimiento.categoria.id)
            put("fecha", movimiento.fecha.toEpochDay())
            put("minuto", movimiento.minuto)
            put("notas", movimiento.notas)
        }
        val cambiados = db.update("movimientos", valores, "operacion = ?", arrayOf(movimiento.operacion))
        if (cambiados == 0) db.insertOrThrow("movimientos", null, valores)
    }

    fun borrar(id: Long) {
        escribir { it.delete("movimientos", "id = $id", null) }
    }

    /** Crea la categoría o cambia el nombre de la que ya existía, y devuelve su id. */
    fun guardarCategoria(categoria: Categoria): Long = escribir { db ->
        val valores = ContentValues().apply { put("nombre", categoria.nombre) }
        if (categoria.id == 0L) {
            valores.put("tipo", categoria.tipo.name)
            valores.put("fija", 0)
            db.insertOrThrow("categorias", null, valores)
        } else {
            db.update("categorias", valores, "id = ${categoria.id}", null)
            categoria.id
        }
    }

    /** Borra la categoría y pasa sus movimientos a la fija de su tipo, para que el saldo no cambie. */
    fun borrarCategoria(categoria: Categoria) {
        require(!categoria.fija) { "La categoría fija no se puede borrar" }
        escribir { db ->
            db.execSQL(
                "UPDATE movimientos SET categoria_id = " +
                    "(SELECT id FROM categorias WHERE tipo = ? AND fija = 1) WHERE categoria_id = ?",
                arrayOf<Any>(categoria.tipo.name, categoria.id),
            )
            db.delete("categorias", "id = ${categoria.id}", null)
        }
    }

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

private const val MONEDA = "moneda"
