package com.agenda.personal.datos

import java.time.LocalDate

/** Los nombres se guardan en la base de datos: no renombrarlos. */
enum class TipoMovimiento { INGRESO, GASTO }

/** Una categoría de ingresos o de gastos. La [fija] recibe lo de las que se borran. */
data class Categoria(
    val id: Long = 0,
    val tipo: TipoMovimiento,
    val nombre: String,
    val fija: Boolean = false,
)

/**
 * Un ingreso o un gasto. [centavos] siempre es positivo: el signo lo pone la categoría, que es
 * de ingresos o de gastos. [fecha] y [minuto] son los del lugar donde se hizo, así que no cambian
 * con la zona horaria.
 * [deudaId] es la deuda de la que sale, si es dinero prestado o devuelto: mueve el saldo, pero no cuenta
 * como ingreso ni como gasto.
 * [cuentaId] es la cuenta de donde salió o a donde entró, o null si no está en ninguna.
 * [operacion] identifica el registro desde que se abre el formulario, para no guardarlo dos veces.
 */
data class Movimiento(
    val id: Long = 0,
    val operacion: String,
    val centavos: Long,
    val concepto: String,
    val categoria: Categoria,
    val fecha: LocalDate,
    val minuto: Int,
    val notas: String = "",
    val deudaId: Long? = null,
    val cuentaId: Long? = null,
) {
    val tipo: TipoMovimiento get() = categoria.tipo

    /** Lo que suma o resta al saldo. */
    val efecto: Long get() = if (tipo == TipoMovimiento.INGRESO) centavos else -centavos
}
