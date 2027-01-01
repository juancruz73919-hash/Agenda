package com.agenda.personal.datos

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Lee y guarda los ejercicios y los entrenamientos. Los récords y la experiencia se calculan. */
class AlmacenEntrenamientos(private val base: BaseDatos, private val actividades: AlmacenActividades) {
    /** Sube con cada cambio, para que las pantallas vuelvan a leer. */
    var version by mutableIntStateOf(0)
        private set

    fun ejercicios(): List<Ejercicio> =
        leer("SELECT id, nombre, musculo, tipo, unidad FROM ejercicios ORDER BY id") {
            Ejercicio(
                id = it.getLong(0),
                nombre = it.getString(1),
                musculo = Musculo.valueOf(it.getString(2)),
                tipo = TipoEjercicio.valueOf(it.getString(3)),
                unidad = UnidadPeso.valueOf(it.getString(4)),
            )
        }

    /** Crea el ejercicio o cambia el que ya existía. Devuelve su id. */
    fun guardar(ejercicio: Ejercicio): Long = escribir { db ->
        val fila = filaDe(ejercicio)
        // Sin REPLACE: borraría la fila anterior y, en cascada, sus series.
        if (ejercicio.id == 0L) {
            db.insertOrThrow("ejercicios", null, fila)
        } else {
            db.update("ejercicios", fila, "id = ${ejercicio.id}", null)
            ejercicio.id
        }
    }

    /** Borra también todas sus series. */
    fun borrarEjercicio(id: Long) = escribir { it.delete("ejercicios", "id = $id", null) }

    /** Del más nuevo al más antiguo. Las horas son las de su sesión, que se puede corregir en la actividad. */
    fun entrenamientos(): List<Entrenamiento> {
        val series = leer("SELECT entrenamiento_id, ejercicio_id, id, gramos, cantidad FROM series ORDER BY id") {
            (it.getLong(0) to it.getLong(1)) to Serie(it.getLong(2), it.getInt(3), it.getInt(4))
        }.groupBy({ it.first }, { it.second })
        val ejercicios = leer(
            "SELECT entrenamiento_id, ejercicio_id FROM entrenamiento_ejercicio ORDER BY orden",
        ) { it.getLong(0) to it.getLong(1) }.groupBy({ it.first }) { EjercicioHecho(it.second, series[it].orEmpty()) }
        return leer(
            """
            SELECT e.id, e.nombre, e.actividad_id, COALESCE(s.dia, e.dia), COALESCE(s.zona, e.zona),
                COALESCE(s.start_time, e.inicio) AS empezo, COALESCE(s.actual_duration_seconds, e.segundos),
                e.notas, e.sesion_id
            FROM entrenamientos e LEFT JOIN timer_session s ON s.id = e.sesion_id
            ORDER BY empezo DESC, e.id DESC
            """.trimIndent(),
        ) {
            Entrenamiento(
                id = it.getLong(0),
                nombre = it.getString(1),
                actividadId = it.largoONull(2),
                dia = LocalDate.ofEpochDay(it.getLong(3)),
                zona = ZoneId.of(it.getString(4)),
                inicio = Instant.ofEpochMilli(it.getLong(5)),
                segundos = it.largoONull(6),
                notas = it.getString(7),
                sesionId = it.largoONull(8),
                ejercicios = ejercicios[it.getLong(0)].orEmpty(),
            )
        }
    }

    /**
     * Crea el entrenamiento, con sus ejercicios pero sin series, o cambia los datos del que ya existía.
     * Al terminarlo, guarda su tiempo como una sesión de su actividad, salvo que ese rato ya esté
     * registrado o lo esté midiendo el temporizador: así no cuenta dos veces.
     */
    fun guardar(entrenamiento: Entrenamiento): Long = escribir { db ->
        val sesionId = guardarSesion(entrenamiento)
        val fila = ContentValues().apply {
            put("nombre", entrenamiento.nombre)
            put("actividad_id", entrenamiento.actividadId)
            put("dia", entrenamiento.dia.toEpochDay())
            put("zona", entrenamiento.zona.id)
            put("inicio", entrenamiento.inicio.toEpochMilli())
            put("segundos", entrenamiento.segundos)
            put("notas", entrenamiento.notas)
            put("sesion_id", sesionId)
        }
        if (entrenamiento.id != 0L) {
            db.update("entrenamientos", fila, "id = ${entrenamiento.id}", null)
            return@escribir entrenamiento.id
        }
        val id = db.insertOrThrow("entrenamientos", null, fila)
        entrenamiento.ejercicios.forEach { db.ponerEjercicio(id, it.ejercicioId) }
        id
    }

    /** La sesión que queda con el tiempo del entrenamiento, o null si no le toca ninguna. */
    private fun guardarSesion(nuevo: Entrenamiento): Long? {
        val anterior = nuevo.sesionId?.let { id ->
            actividades.registros().values.flatten().flatMap { it.sesiones }.find { it.id == id }
        }
        val actividadId = nuevo.actividadId
        val segundos = nuevo.segundos
        val sesion = if (actividadId == null || segundos == null) {
            null
        } else {
            TimerSession(
                id = anterior?.id ?: 0,
                actividadId = actividadId,
                dia = nuevo.dia,
                zona = nuevo.zona,
                startTime = nuevo.inicio,
                endTime = nuevo.inicio.plusSeconds(segundos),
                actualDurationSeconds = segundos,
            )
        }
        if (sesion == null || sesion.yaRegistrada()) {
            anterior?.let { actividades.borrarSesion(it.id) }
            return null
        }
        if (anterior == null) return actividades.guardarSesion(sesion)
        // Si no cambió el tiempo, conserva la hora de fin, que puede incluir pausas.
        val igual = anterior.startTime == sesion.startTime && anterior.actualDurationSeconds == segundos
        val corregida = if (igual) sesion.copy(endTime = anterior.endTime) else sesion
        if (corregida != anterior) actividades.guardarSesion(corregida)
        return anterior.id
    }

    private fun TimerSession.yaRegistrada(): Boolean {
        val midiendo = actividades.temporizador()
        if (midiendo != null && midiendo.actividadId == actividadId && midiendo.startedAt < endTime) return true
        return actividades.registros()[actividadId].orEmpty().flatMap { it.sesiones }
            .any { it.id != id && it.startTime < endTime && startTime < it.endTime }
    }

    /** Borra el entrenamiento con sus series y el tiempo que sumó a su actividad. */
    fun borrar(entrenamiento: Entrenamiento) = escribir { db ->
        entrenamiento.sesionId?.let { actividades.borrarSesion(it) }
        db.delete("entrenamientos", "id = ${entrenamiento.id}", null)
    }

    fun agregarEjercicio(entrenamientoId: Long, ejercicioId: Long) =
        escribir { it.ponerEjercicio(entrenamientoId, ejercicioId) }

    /** Quita el ejercicio de ese entrenamiento, con sus series. */
    fun quitarEjercicio(entrenamientoId: Long, ejercicioId: Long) = escribir {
        it.delete(
            "entrenamiento_ejercicio", "entrenamiento_id = $entrenamientoId AND ejercicio_id = $ejercicioId", null,
        )
    }

    fun agregarSerie(entrenamientoId: Long, ejercicioId: Long, serie: Serie): Long = escribir { db ->
        val fila = ContentValues().apply {
            put("entrenamiento_id", entrenamientoId)
            put("ejercicio_id", ejercicioId)
            put("gramos", serie.gramos)
            put("cantidad", serie.cantidad)
        }
        db.insertOrThrow("series", null, fila)
    }

    fun cambiarSerie(serie: Serie) = escribir { db ->
        val fila = ContentValues().apply {
            put("gramos", serie.gramos)
            put("cantidad", serie.cantidad)
        }
        db.update("series", fila, "id = ${serie.id}", null)
    }

    fun borrarSerie(id: Long) = escribir { it.delete("series", "id = $id", null) }

    /** Al final de los que ya tiene. Si ya estaba, no lo repite. */
    private fun SQLiteDatabase.ponerEjercicio(entrenamientoId: Long, ejercicioId: Long) = execSQL(
        """
        INSERT OR IGNORE INTO entrenamiento_ejercicio (entrenamiento_id, ejercicio_id, orden)
        SELECT $entrenamientoId, $ejercicioId, COALESCE(MAX(orden), 0) + 1
        FROM entrenamiento_ejercicio WHERE entrenamiento_id = $entrenamientoId
        """.trimIndent(),
    )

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

private fun Cursor.largoONull(columna: Int): Long? = if (isNull(columna)) null else getLong(columna)

internal fun filaDe(ejercicio: Ejercicio) = ContentValues().apply {
    put("nombre", ejercicio.nombre)
    put("musculo", ejercicio.musculo.name)
    put("tipo", ejercicio.tipo.name)
    put("unidad", ejercicio.unidad.name)
}
