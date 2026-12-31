package com.agenda.personal

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class CifradoTest {
    private val clave = "mi clave ñandú"

    private fun cifrar(datos: ByteArray, terminar: Boolean = true) = ByteArrayOutputStream().also { salida ->
        SalidaCifrada(salida, clave).use {
            it.write(datos)
            if (terminar) it.terminar()
        }
    }.toByteArray()

    private fun descifrar(datos: ByteArray, con: String = clave) =
        EntradaCifrada(ByteArrayInputStream(datos), con).use { it.readBytes() }

    @Test
    fun devuelveLoMismoDeCualquierTamano() {
        listOf(0, 1, 65_535, 65_536, 65_537, 131_072, 200_000).forEach {
            val datos = Random(it).nextBytes(it)
            assertArrayEquals("$it bytes", datos, descifrar(cifrar(datos)))
        }
    }

    @Test
    fun noDejaVerElContenidoNiSeRepite() {
        val datos = "secreto secreto secreto".toByteArray()
        assertFalse("secreto" in String(cifrar(datos), Charsets.ISO_8859_1))
        assertFalse(cifrar(datos).contentEquals(cifrar(datos)))
    }

    @Test
    fun laClaveTieneQueSerLaMisma() {
        val cifrado = cifrar(ByteArray(10))
        assertThrows(ClaveIncorrecta::class.java) { descifrar(cifrado, "otra clave") }
        // La ñ y la ú escritas como letra y tilde aparte.
        descifrar(cifrado, "mi clave n\u0303andu\u0301")
    }

    @Test
    fun notaCualquierCambioOFalta() {
        val cifrado = cifrar(ByteArray(200_000))
        val cabecera = 27
        val trozo = 65_536 + 16
        listOf(cifrado.size - 1, cabecera + trozo * 2, cabecera + trozo + 5).forEach { hasta ->
            assertThrows(CopiaDanada::class.java) { descifrar(cifrado.copyOf(hasta)) }
        }
        assertThrows(ClaveIncorrecta::class.java) { descifrar(cifrado.copyOf(cabecera + 5)) }
        val cambiado = cifrado.copyOf().also { it[cabecera + trozo + 9] = (it[cabecera + trozo + 9] + 1).toByte() }
        assertThrows(CopiaDanada::class.java) { descifrar(cambiado) }
        // Dos trozos intercambiados.
        val movido = cifrado.copyOf()
        cifrado.copyInto(movido, cabecera, cabecera + trozo, cabecera + trozo * 2)
        cifrado.copyInto(movido, cabecera + trozo, cabecera, cabecera + trozo)
        assertThrows(ClaveIncorrecta::class.java) { descifrar(movido) }
        assertThrows(CopiaDanada::class.java) { descifrar(cifrar(ByteArray(200_000), terminar = false)) }
    }

    @Test
    fun reconoceLoQueNoEsUnaCopia() {
        assertThrows(NoEsUnaCopia::class.java) { descifrar(ByteArray(0)) }
        assertThrows(NoEsUnaCopia::class.java) { descifrar(ByteArray(500)) }
        val nueva = cifrar(ByteArray(3)).also { it[6] = 2 }
        assertThrows(CopiaMasNueva::class.java) { descifrar(nueva) }
    }
}
