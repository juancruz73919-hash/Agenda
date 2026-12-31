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

/**
 * Lee y guarda los movimientos de dinero, sus categorías, los límites y los pagos fijos. El saldo no
 * se guarda: se calcula.
 */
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
    fun guardar(movimiento: Movimiento) {
        escribir { guardar(it, movimiento) }
    }

    private fun guardar(db: SQLiteDatabase, movimiento: Movimiento) {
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

    /**
     * Borra la categoría y pasa sus movimientos y pagos fijos a la fija de su tipo, para que el saldo
     * no cambie. Su límite se borra con ella.
     */
    fun borrarCategoria(categoria: Categoria) {
        require(!categoria.fija) { "La categoría fija no se puede borrar" }
        escribir { db ->
            for (tabla in listOf("movimientos", "pagos_fijos")) {
                db.execSQL(
                    "UPDATE $tabla SET categoria_id = " +
                        "(SELECT id FROM categorias WHERE tipo = ? AND fija = 1) WHERE categoria_id = ?",
                    arrayOf<Any>(categoria.tipo.name, categoria.id),
                )
            }
            db.delete("categorias", "id = ${categoria.id}", null)
        }
    }

    fun presupuestos(): List<Presupuesto> {
        val categorias = categorias().associateBy { it.id }
        return leer("SELECT categoria_id, centavos FROM presupuestos ORDER BY categoria_id") {
            Presupuesto(categorias.getValue(it.getLong(0)), it.getLong(1))
        }
    }

    /** Pone el límite de su categoría o cambia el que ya tenía. */
    fun guardarPresupuesto(presupuesto: Presupuesto) {
        require(presupuesto.categoria.tipo == TipoMovimiento.GASTO) { "Solo los gastos tienen límite" }
        escribir {
            it.execSQL(
                "INSERT OR REPLACE INTO presupuestos (categoria_id, centavos) VALUES (?, ?)",
                arrayOf<Any>(presupuesto.categoria.id, presupuesto.centavos),
            )
        }
    }

    fun borrarPresupuesto(categoriaId: Long) {
        escribir { it.delete("presupuestos", "categoria_id = $categoriaId", null) }
    }

    fun pagosFijos(): List<PagoFijo> {
        val categorias = categorias().associateBy { it.id }
        return leer(
            "SELECT id, nombre, centavos, categoria_id, frecuencia, desde, dias_antes, alarma_min, " +
                "alarma_activa FROM pagos_fijos ORDER BY id",
        ) {
            PagoFijo(
                id = it.getLong(0),
                nombre = it.getString(1),
                centavos = it.getLong(2),
                categoria = categorias.getValue(it.getLong(3)),
                frecuencia = Frecuencia.valueOf(it.getString(4)),
                desde = LocalDate.ofEpochDay(it.getLong(5)),
                diasAntes = it.getInt(6),
                alarma = if (it.isNull(7)) null else Alarma(it.getInt(7), it.getInt(8) != 0),
            )
        }
    }

    /** Crea el pago fijo o cambia el que ya existía. Lo ya pagado no cambia. */
    fun guardarPagoFijo(pago: PagoFijo) {
        require(pago.categoria.tipo == TipoMovimiento.GASTO) { "Un pago fijo es un gasto" }
        val valores = ContentValues().apply {
            put("nombre", pago.nombre)
            put("centavos", pago.centavos)
            put("categoria_id", pago.categoria.id)
            put("frecuencia", pago.frecuencia.name)
            put("desde", pago.desde.toEpochDay())
            put("dias_antes", pago.diasAntes)
            put("alarma_min", pago.alarma?.minutos)
            put("alarma_activa", if (pago.alarma?.activa == true) 1 else 0)
        }
        escribir { db ->
            if (pago.id == 0L) {
                db.insertOrThrow("pagos_fijos", null, valores)
            } else {
                db.update("pagos_fijos", valores, "id = ${pago.id}", null)
            }
        }
    }

    /** Borra el pago fijo. Los gastos que ya se registraron se quedan en el historial. */
    fun borrarPagoFijo(id: Long) {
        escribir { it.delete("pagos_fijos", "id = $id", null) }
    }

    /** Las fechas ya pagadas u omitidas de cada pago fijo, por su id. */
    fun cobrosResueltos(): Map<Long, Set<LocalDate>> =
        leer("SELECT pago_id, fecha FROM cobros") { it.getLong(0) to LocalDate.ofEpochDay(it.getLong(1)) }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toSet() }

    /** Registra el gasto y da por pagado ese [cobro], todo o nada. */
    fun pagar(pagoId: Long, cobro: LocalDate, movimiento: Movimiento) {
        escribir { db ->
            guardar(db, movimiento)
            db.execSQL(
                "INSERT OR REPLACE INTO cobros (pago_id, fecha, movimiento_id) " +
                    "SELECT ?, ?, id FROM movimientos WHERE operacion = ?",
                arrayOf<Any>(pagoId, cobro.toEpochDay(), movimiento.operacion),
            )
        }
    }

    /** Da el [cobro] por resuelto sin registrar ningún gasto. */
    fun omitir(pagoId: Long, cobro: LocalDate) {
        escribir {
            it.execSQL(
                "INSERT OR IGNORE INTO cobros (pago_id, fecha) VALUES (?, ?)",
                arrayOf<Any>(pagoId, cobro.toEpochDay()),
            )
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
