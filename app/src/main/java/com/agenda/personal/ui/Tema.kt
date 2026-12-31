package com.agenda.personal.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.agenda.personal.datos.ColorEvento
import com.agenda.personal.datos.Paleta

private fun esquema(
    fondo: Long,
    tarjeta: Long,
    tarjetaAlta: Long,
    tarjetaMasAlta: Long,
    contorno: Long,
    contornoSuave: Long,
    texto: Long,
    textoSuave: Long,
    principal: Long,
    sobrePrincipal: Long,
    contenedor: Long,
    sobreContenedor: Long,
) = darkColorScheme(
    primary = Color(principal),
    onPrimary = Color(sobrePrincipal),
    primaryContainer = Color(contenedor),
    onPrimaryContainer = Color(sobreContenedor),
    secondary = Color(principal),
    onSecondary = Color(sobrePrincipal),
    secondaryContainer = Color(contenedor),
    onSecondaryContainer = Color(sobreContenedor),
    // Lo usa el selector de hora para a. m. y p. m.
    tertiary = Color(principal),
    onTertiary = Color(sobrePrincipal),
    tertiaryContainer = Color(contenedor),
    onTertiaryContainer = Color(sobreContenedor),
    background = Color(fondo),
    onBackground = Color(texto),
    surface = Color(fondo),
    onSurface = Color(texto),
    onSurfaceVariant = Color(textoSuave),
    surfaceContainer = Color(tarjeta),
    surfaceContainerHigh = Color(tarjetaAlta),
    surfaceContainerHighest = Color(tarjetaMasAlta),
    outline = Color(contorno),
    outlineVariant = Color(contornoSuave),
    error = Color(0xFFF08A73),
)

private val esquemas = Paleta.entries.associateWith(::crearEsquema)

/** Los colores de cada paleta. Los de eventos y gráficas no cambian: identifican algo. */
val Paleta.colores: ColorScheme
    get() = esquemas.getValue(this)

private fun crearEsquema(paleta: Paleta) = when (paleta) {
    Paleta.AZUL -> esquema(
        fondo = 0xFF101215,
        tarjeta = 0xFF1B1E22,
        tarjetaAlta = 0xFF212529,
        tarjetaMasAlta = 0xFF2A2E33,
        contorno = 0xFF50565E,
        contornoSuave = 0xFF262A2F,
        texto = 0xFFE3E5E8,
        textoSuave = 0xFF9DA3AB,
        principal = 0xFF8AB8E6,
        sobrePrincipal = 0xFF0B2239,
        contenedor = 0xFF1D4467,
        sobreContenedor = 0xFFD5E8FA,
    )
    Paleta.NEGRO -> esquema(
        fondo = 0xFF000000,
        tarjeta = 0xFF121212,
        tarjetaAlta = 0xFF1A1A1A,
        tarjetaMasAlta = 0xFF242424,
        contorno = 0xFF555555,
        contornoSuave = 0xFF222222,
        texto = 0xFFE6E6E6,
        textoSuave = 0xFFA3A3A3,
        principal = 0xFFD6D6D6,
        sobrePrincipal = 0xFF1A1A1A,
        contenedor = 0xFF3A3A3A,
        sobreContenedor = 0xFFF0F0F0,
    )
    Paleta.BOSQUE -> esquema(
        fondo = 0xFF0D1511,
        tarjeta = 0xFF17221C,
        tarjetaAlta = 0xFF1D2A23,
        tarjetaMasAlta = 0xFF26352D,
        contorno = 0xFF4C6156,
        contornoSuave = 0xFF22302A,
        texto = 0xFFE0E8E3,
        textoSuave = 0xFF98AAA0,
        principal = 0xFF8CCFA5,
        sobrePrincipal = 0xFF0B2C19,
        contenedor = 0xFF1F5035,
        sobreContenedor = 0xFFD0F0DC,
    )
    Paleta.VIOLETA -> esquema(
        fondo = 0xFF13101A,
        tarjeta = 0xFF1F1A29,
        tarjetaAlta = 0xFF262032,
        tarjetaMasAlta = 0xFF30293E,
        contorno = 0xFF5D5470,
        contornoSuave = 0xFF2B2438,
        texto = 0xFFE7E3EE,
        textoSuave = 0xFFA69FB4,
        principal = 0xFFBBA6EE,
        sobrePrincipal = 0xFF23143F,
        contenedor = 0xFF45327A,
        sobreContenedor = 0xFFE8DEFF,
    )
    Paleta.VINO -> esquema(
        fondo = 0xFF180F12,
        tarjeta = 0xFF26191E,
        tarjetaAlta = 0xFF2E1F25,
        tarjetaMasAlta = 0xFF3A2830,
        contorno = 0xFF6B515B,
        contornoSuave = 0xFF35232A,
        texto = 0xFFEEE3E6,
        textoSuave = 0xFFB49EA5,
        principal = 0xFFE89BB1,
        sobrePrincipal = 0xFF3D0F1F,
        contenedor = 0xFF6A2A40,
        sobreContenedor = 0xFFFFDCE5,
    )
    Paleta.CAFE -> esquema(
        fondo = 0xFF16110C,
        tarjeta = 0xFF231C15,
        tarjetaAlta = 0xFF2B231A,
        tarjetaMasAlta = 0xFF372D22,
        contorno = 0xFF665848,
        contornoSuave = 0xFF31281E,
        texto = 0xFFECE5DC,
        textoSuave = 0xFFAFA394,
        principal = 0xFFDDB583,
        sobrePrincipal = 0xFF33200A,
        contenedor = 0xFF5A3F20,
        sobreContenedor = 0xFFFBE3C6,
    )
}

/** Color de fondo del bloque; todos admiten texto blanco encima. */
val ColorEvento.fondo: Color
    get() = when (this) {
        ColorEvento.AZUL -> Color(0xFF0A639C)
        ColorEvento.ROJO -> Color(0xFFA8321A)
        ColorEvento.AMARILLO -> Color(0xFF8F6508)
        ColorEvento.LAVANDA -> Color(0xFF575A9C)
        ColorEvento.VERDE -> Color(0xFF17663F)
    }

/** El mismo tono, más claro, para contornos finos sobre el fondo oscuro. */
val ColorEvento.borde: Color
    get() = lerp(fondo, Color.White, 0.3f)

/** La llama de las rachas. */
val colorRacha = Color(0xFFF2A65A)

/** Marcas de ingresos, gastos y saldo; se distinguen también con daltonismo. */
val colorIngreso = Color(0xFF00A888)
val colorGasto = Color(0xFFE76624)
val colorSaldo = Color(0xFF338CED)

/** El periodo con el que se compara, al lado de [colorSaldo]. */
val colorAnterior = Color(0xFF7C838C)

/** Tema de la app: siempre oscuro, sin importar el modo del celular. */
@Composable
fun AgendaTheme(paleta: Paleta = Paleta.AZUL, contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = paleta.colores, content = contenido)
}
