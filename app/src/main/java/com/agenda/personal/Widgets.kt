package com.agenda.personal

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.agenda.personal.datos.Actividad
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.TipoAviso
import com.agenda.personal.ui.Pestana
import com.agenda.personal.ui.borde
import com.agenda.personal.ui.colores
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** En el intent que abre la app desde un widget: el nombre de la [Pestana]. */
const val EXTRA_PESTANA = "pestana"

private const val ACCION_INICIAR = "com.agenda.personal.widget.INICIAR"
private const val ACCION_PAUSAR = "com.agenda.personal.widget.PAUSAR"
private const val ACCION_REANUDAR = "com.agenda.personal.widget.REANUDAR"
private const val ACCION_EMPEZAR_BLOQUE = "com.agenda.personal.widget.EMPEZAR_BLOQUE"
private const val ACCION_TERMINAR = "com.agenda.personal.widget.TERMINAR"
private const val ACCION_ACTUALIZAR = "com.agenda.personal.widget.ACTUALIZAR"

// Las medidas de los layouts, en dp, para saber cuántas filas caben.
private const val ALTO_FILA = 44
private const val ALTO_FIJO_DIA = 58 // Los márgenes y la fecha.
private const val ALTO_FIJO_CUENTA = 100 // Los márgenes y la principal.
private const val ALTO_FIJO_TEMPORIZADOR = 24
private const val ALTO_MARCHA = 56
private const val ALTO_MARCHA_GRANDE = 165
private const val ALTO_MAS = 22
private const val ALTO_INICIAL = 180 // Si la pantalla de inicio no dice cuánto mide.

/** El widget con lo que hay para hoy. */
class WidgetDia : ProveedorWidget()

/** El widget con los días que faltan para lo que se espera. */
class WidgetCuenta : ProveedorWidget()

/** El widget para iniciar una actividad y ver cuánto lleva. */
class WidgetTemporizador : ProveedorWidget()

abstract class ProveedorWidget : AppWidgetProvider() {
    override fun onUpdate(contexto: Context, manager: AppWidgetManager, ids: IntArray) = actualizar(contexto)

    override fun onAppWidgetOptionsChanged(contexto: Context, manager: AppWidgetManager, id: Int, opciones: Bundle) =
        actualizar(contexto)

    /** Al quitar el último ya no hace falta despertar la app. */
    override fun onDisabled(contexto: Context) = actualizar(contexto)

    private fun actualizar(contexto: Context) = (contexto.applicationContext as AgendaApp).widgets.actualizar()
}

/**
 * Dibuja los widgets con lo guardado. Se llama después de cada cambio que se pueda ver en la pantalla
 * de inicio: al salir de la app, con cada paso del temporizador y con cada aviso. Entre un cambio y
 * otro el reloj lo mueve el sistema, sin despertar la app.
 */
class Widgets(private val app: AgendaApp) {
    private val manager = AppWidgetManager.getInstance(app)
    private val colores get() = app.apariencia.paleta.colores
    private val alarmas = app.getSystemService(AlarmManager::class.java)

    fun actualizar() {
        val deDia = idsDe(WidgetDia::class.java)
        val deTemporizador = idsDe(WidgetTemporizador::class.java)
        val deCuentas = idsDe(WidgetCuenta::class.java)
        if (deCuentas.isEmpty() && deDia.isEmpty() && deTemporizador.isEmpty()) {
            alarmas.cancel(alCambiar)
            return
        }
        val control = app.temporizador
        val instante = control.ahora()
        val ahora = LocalDateTime.ofInstant(instante, ZoneId.systemDefault())
        val hoy = ahora.toLocalDate()
        val actividades = app.actividades.todas()
        val jornadas = Jornadas(
            eventos = app.eventos.entre(hoy, hoy),
            actividades = actividades,
            registrosDeActividades = app.actividades.registros(),
            registros = app.registros.entre(hoy, hoy),
            enMarcha = control.activo?.finalizar(instante),
            ahora = ahora,
            horario = app.horario.horario(),
        )
        val elementos = jornadas.elementos(hoy)
        val resumen = ResumenDeHoy(jornadas.conClases(hoy), ahora)
        val enMarcha = actividades.find { it.id == control.actividadId }

        for (id in deDia) dibujar(id) { alto -> dia(resumen, elementos.resumen(), ahora, enMarcha, instante, alto) }
        for (id in deTemporizador) {
            dibujar(id) { alto -> temporizador(resumen.paraIniciar(actividades), enMarcha, instante, alto) }
        }
        if (deCuentas.isNotEmpty()) {
            val cuentas = app.cuentas.todas().estados(hoy)
            for (id in deCuentas) dibujar(id) { alto -> cuenta(cuentas, alto) }
        }
        alarmas.programarSinDespertar(resumen.proximoCambio.instante(ZoneId.systemDefault(), instante), alCambiar)
    }

    private fun idsDe(clase: Class<out ProveedorWidget>) = manager.getAppWidgetIds(ComponentName(app, clase))

    /** Una versión para cada orientación, porque el alto cambia y con él lo que cabe. */
    private fun dibujar(id: Int, contenido: (alto: Int) -> RemoteViews) {
        val opciones = manager.getAppWidgetOptions(id)
        fun alto(opcion: String) = opciones.getInt(opcion).takeIf { it > 0 } ?: ALTO_INICIAL
        val horizontal = contenido(alto(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT))
        val vertical = contenido(alto(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT))
        manager.updateAppWidget(id, RemoteViews(horizontal, vertical))
    }

    private fun dia(
        resumen: ResumenDeHoy,
        plan: ResumenPlan,
        ahora: LocalDateTime,
        enMarcha: Actividad?,
        instante: Instant,
        alto: Int,
    ) = vista(R.layout.widget_dia).apply {
        pintar(R.id.fondo, colores.background)
        setTextViewText(R.id.fecha, ahora.toLocalDate().enEspanol().substringBeforeLast(" de "))
        setTextViewText(R.id.cumplidos, app.getString(R.string.cumplidos_de, plan.cumplidos, plan.planeados))
        setContentDescription(
            R.id.cumplidos,
            "${app.getString(R.string.cumplidos)}: ${app.getString(R.string.cumplidos_de, plan.cumplidos, plan.planeados)}",
        )
        setViewVisibility(R.id.cumplidos, if (plan.planeados > 0) View.VISIBLE else View.GONE)
        setOnClickPendingIntent(android.R.id.background, abrir(Pestana.MI_DIA))

        val marcha = enMarcha?.let { marcha(R.layout.widget_marcha, it, instante) }
        marcha?.pintar(R.id.tarjeta, colores.surfaceContainerHighest)
        removeAllViews(R.id.marcha)
        if (marcha != null) addView(R.id.marcha, marcha)

        val fijo = ALTO_FIJO_DIA + if (marcha != null) ALTO_MARCHA else 0
        filas(resumen.enOrden, alto - fijo) { fila(it, resumen, conBoton = enMarcha == null) }
        vacio(resumen.enOrden.isEmpty() && marcha == null, R.string.widget_dia_vacio)
    }

    /** La principal en grande y, si caben, las que siguen. */
    private fun cuenta(cuentas: Cuentas, alto: Int) = vista(R.layout.widget_cuenta).apply {
        pintar(R.id.fondo, colores.background)
        setOnClickPendingIntent(android.R.id.background, abrirCuentas())
        val principal = cuentas.principal
        setViewVisibility(R.id.cabecera, if (principal == null) View.GONE else View.VISIBLE)
        if (principal != null) {
            val enNumero = principal.faltan > 1
            setTextViewText(R.id.numero, if (enNumero) "${principal.faltan}" else app.resources.cuantoFalta(principal.faltan))
            setTextColor(R.id.numero, principal.cuenta.color.borde.toArgb())
            setTextViewText(R.id.unidad, app.resources.getQuantityString(R.plurals.dias_sin_numero, principal.faltan))
            setViewVisibility(R.id.unidad, if (enNumero) View.VISIBLE else View.GONE)
            setTextViewText(R.id.nombre, principal.cuenta.titulo)
            setTextViewText(R.id.detalle, principal.cuando())
        }
        val siguientes = cuentas.enOrden.drop(1)
        val libre = alto - ALTO_FIJO_CUENTA
        filas(if (libre >= ALTO_FILA) siguientes else emptyList(), libre) {
            fila(
                it.cuenta.titulo,
                "${app.resources.cuantoFalta(it.faltan)} · ${it.cuando()}",
                it.cuenta.color,
                atenuada = false,
            )
        }
        vacio(principal == null, R.string.widget_cuenta_vacio)
    }

    private fun temporizador(actividades: List<Actividad>, enMarcha: Actividad?, instante: Instant, alto: Int): RemoteViews {
        val layout = if (alto < ALTO_MARCHA_GRANDE) R.layout.widget_marcha_baja else R.layout.widget_marcha_grande
        val marcha = enMarcha?.let { marcha(layout, it, instante) }
        return vista(R.layout.widget_temporizador).apply {
            pintar(R.id.fondo, colores.background)
            setOnClickPendingIntent(android.R.id.background, abrir(Pestana.ACTIVIDADES))
            removeAllViews(R.id.marcha)
            if (marcha != null) addView(R.id.marcha, marcha)
            setViewVisibility(R.id.marcha, if (marcha != null) View.VISIBLE else View.GONE)
            filas(if (marcha != null) emptyList() else actividades, alto - ALTO_FIJO_TEMPORIZADOR) { filaDeInicio(it) }
            vacio(actividades.isEmpty(), R.string.widget_temporizador_vacio)
        }
    }

    /** Pone las que caben en [alto] y, si sobran, cuántas son. */
    private fun <T> RemoteViews.filas(todas: List<T>, alto: Int, fila: (T) -> RemoteViews) {
        // Con la letra del celular más grande, cada fila ocupa más.
        val letra = maxOf(1f, app.resources.configuration.fontScale)
        fun caben(libre: Int) = (libre / (ALTO_FILA * letra)).toInt().coerceAtLeast(1)
        val visibles = if (todas.size <= caben(alto)) todas.size else caben(alto - (ALTO_MAS * letra).toInt())
        removeAllViews(R.id.filas)
        todas.take(visibles).forEach { addView(R.id.filas, fila(it)) }
        val ocultas = todas.size - visibles
        setTextViewText(R.id.mas, app.getString(R.string.widget_y_mas, ocultas))
        setViewVisibility(R.id.mas, if (ocultas > 0) View.VISIBLE else View.GONE)
    }

    private fun RemoteViews.vacio(esta: Boolean, texto: Int) {
        setTextViewText(R.id.vacio, app.getString(texto))
        setViewVisibility(R.id.vacio, if (esta) View.VISIBLE else View.GONE)
    }

    private fun fila(elemento: Elemento, resumen: ResumenDeHoy, conBoton: Boolean): RemoteViews {
        val pendiente = elemento in resumen.faltan
        val esActividad = elemento.clave.tipo == TipoElemento.ACTIVIDAD
        return fila(elemento.nombre, detalle(elemento, resumen), elemento.color, atenuada = !pendiente).apply {
            if (pendiente && esActividad && conBoton) botonIniciar(elemento.clave.id, elemento.nombre)
        }
    }

    private fun filaDeInicio(actividad: Actividad) = fila(
        actividad.nombre,
        actividad.duracionMinutos?.let { duracionCorta(it * 60L) } ?: app.getString(R.string.cronometro),
        actividad.color,
        atenuada = false,
    ).apply { botonIniciar(actividad.id, actividad.nombre) }

    private fun fila(nombre: String, detalle: String, color: ColorEvento, atenuada: Boolean) =
        vista(R.layout.widget_fila).apply {
            setTextViewText(R.id.nombre, nombre)
            setTextViewText(R.id.detalle, detalle)
            setTextColor(R.id.nombre, app.getColor(if (atenuada) R.color.texto_suave else R.color.texto))
            pintar(R.id.punto, color.borde)
            setInt(R.id.punto, "setImageAlpha", if (atenuada) 110 else 255)
            setViewVisibility(R.id.iniciar, View.GONE)
        }

    private fun RemoteViews.botonIniciar(id: Long, nombre: String) {
        setViewVisibility(R.id.iniciar, View.VISIBLE)
        pintar(R.id.iniciar, colores.primary)
        setContentDescription(R.id.iniciar, app.getString(R.string.iniciar_actividad, nombre))
        setOnClickPendingIntent(R.id.iniciar, accion(ACCION_INICIAR, id))
    }

    private fun detalle(elemento: Elemento, resumen: ResumenDeHoy): String {
        val horas = elemento.programado?.let { rangoCorto(it.inicio, it.fin) }
            ?: app.getString(R.string.todo_el_dia).takeIf { elemento.clave.tipo == TipoElemento.EVENTO }
        val estado = when (elemento.estado) {
            EstadoElemento.PENDIENTE -> when {
                resumen.esAhora(elemento) -> app.getString(R.string.widget_ahora)
                horas != null -> null
                else -> elemento.estimadoSegundos?.let(::duracionCorta) ?: app.getString(R.string.sin_hora_fija)
            }
            EstadoElemento.PARCIAL -> app.getString(R.string.hoy_total, duracionCorta(elemento.realSegundos))
            EstadoElemento.OMITIDO -> app.getString(R.string.estado_omitido)
            EstadoElemento.SIN_REGISTRAR -> app.getString(R.string.estado_sin_registrar)
            else -> app.getString(R.string.hecho)
        }
        return listOfNotNull(estado, horas).joinToString(" · ")
    }

    /** El reloj con sus botones, o null si no hay nada en marcha. Un [layout] puede no tener detalle. */
    private fun marcha(layout: Int, actividad: Actividad, instante: Instant): RemoteViews? {
        val control = app.temporizador
        val activo = control.activo
        val enfoque = control.enfoque
        val vista = vista(layout)
        vista.setTextViewText(R.id.nombre, actividad.nombre)
        vista.pintar(R.id.punto, actividad.color.borde)
        vista.boton(R.id.terminar, ACCION_TERMINAR)
        if (activo != null) {
            val texto = when {
                enfoque != null -> app.getString(
                    if (activo.corriendo) R.string.bloque_de else R.string.bloque_en_pausa,
                    enfoque.posicion,
                    enfoque.ritmo.bloques,
                )
                activo.corriendo -> app.getString(R.string.estado_en_curso)
                else -> app.getString(R.string.en_pausa)
            }
            vista.setTextViewText(R.id.detalle, texto)
            vista.reloj(activo.visible(instante), corre = activo.corriendo, haciaAtras = activo.objetivo != null)
            if (activo.corriendo) {
                vista.principal(R.drawable.ic_pausar, R.string.pausar, ACCION_PAUSAR)
            } else {
                vista.principal(R.drawable.ic_iniciar, R.string.reanudar, ACCION_REANUDAR)
            }
            return vista
        }
        if (enfoque?.descansoDesde == null) return null
        val restante = enfoque.restante(instante)
        val siguiente = enfoque.siguienteBloque()
        vista.setTextViewText(
            R.id.detalle,
            app.getString(
                if (restante > Duration.ZERO) R.string.descanso_sigue else R.string.sigue_bloque,
                siguiente.posicion,
                siguiente.ritmo.bloques,
            ),
        )
        vista.reloj(restante, corre = restante > Duration.ZERO, haciaAtras = true)
        vista.principal(R.drawable.ic_iniciar, R.string.empezar_bloque, ACCION_EMPEZAR_BLOQUE)
        vista.setContentDescription(R.id.terminar, app.getString(R.string.terminar_enfoque))
        return vista
    }

    /** Corriendo lo mueve el sistema; detenido es un texto, porque un cronómetro parado se desajusta. */
    private fun RemoteViews.reloj(valor: Duration, corre: Boolean, haciaAtras: Boolean) {
        setViewVisibility(R.id.reloj, if (corre) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.reloj_quieto, if (corre) View.GONE else View.VISIBLE)
        if (corre) {
            val signo = if (haciaAtras) 1 else -1
            setChronometerCountDown(R.id.reloj, haciaAtras)
            setChronometer(R.id.reloj, SystemClock.elapsedRealtime() + signo * valor.toMillis(), null, true)
        } else {
            setTextViewText(R.id.reloj_quieto, formatoReloj(valor.seconds))
        }
    }

    private fun RemoteViews.principal(icono: Int, nombre: Int, accion: String) {
        setImageViewResource(R.id.principal, icono)
        setContentDescription(R.id.principal, app.getString(nombre))
        boton(R.id.principal, accion)
    }

    private fun RemoteViews.boton(vista: Int, accion: String) = setOnClickPendingIntent(vista, accion(accion))

    /** Solo para imágenes: es lo único que Android 8 deja teñir desde aquí. */
    private fun RemoteViews.pintar(imagen: Int, color: Color) = setInt(imagen, "setColorFilter", color.toArgb())

    private fun vista(layout: Int) = RemoteViews(app.packageName, layout)

    private fun abrir(pestana: Pestana): PendingIntent = PendingIntent.getActivity(
        app,
        0,
        Intent(app, MainActivity::class.java)
            // Los extras no distinguen un PendingIntent de otro; la acción sí.
            .setAction("com.agenda.personal.ABRIR_${pestana.name}")
            .putExtra(EXTRA_PESTANA, pestana.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Como al tocar uno de sus avisos. */
    private fun abrirCuentas(): PendingIntent = PendingIntent.getActivity(
        app,
        0,
        Intent(app, MainActivity::class.java)
            .setAction("com.agenda.personal.ABRIR_CUENTAS")
            .putExtra(EXTRA_TIPO, TipoAviso.CUENTA.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun accion(accion: String, actividadId: Long? = null): PendingIntent = PendingIntent.getBroadcast(
        app,
        0,
        Intent(app, ReceptorWidgets::class.java)
            .setAction(accion)
            .setData(actividadId?.let { Uri.parse("agenda:$it") }),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private val alCambiar by lazy { accion(ACCION_ACTUALIZAR) }
}

/** Atiende los botones de los widgets y los pone al día cuando algo empieza, termina o cambia el día. */
class ReceptorWidgets : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val app = contexto.applicationContext as AgendaApp
        val control = app.temporizador
        when (intent.action) {
            ACCION_INICIAR -> {
                control.recuperar() // Por si una cuenta ya venció y falta guardarla.
                val id = intent.data?.schemeSpecificPart?.toLongOrNull()
                val actividad = app.actividades.todas().find { it.id == id }
                // Con otra en marcha el botón no está: si llega un toque es de un widget atrasado.
                if (actividad != null && control.actividadId == null) {
                    control.iniciar(actividad, cuentaRegresiva = actividad.duracionMinutos != null)
                }
            }
            ACCION_PAUSAR -> control.pausar()
            ACCION_REANUDAR -> control.reanudar()
            ACCION_EMPEZAR_BLOQUE -> control.empezarBloque()
            ACCION_TERMINAR -> control.finalizar()
        }
        app.widgets.actualizar()
    }
}
