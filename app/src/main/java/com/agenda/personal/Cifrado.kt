package com.agenda.personal

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/*
 * El archivo empieza con MARCA, la versión del formato, la sal y las vueltas de PBKDF2. Sigue el
 * contenido en trozos de AES-GCM: así se puede leer sin tenerlo entero en la memoria. El número de cada
 * trozo y si es el último van en su nonce, de modo que cambiar, mover o cortar el archivo se nota. La
 * clave no se repite entre archivos, porque la sal es nueva cada vez.
 */
private val MARCA = "AGENDA".toByteArray()
private const val FORMATO = 1
private const val SAL = 16
private const val VUELTAS = 600_000
private const val VUELTAS_MAXIMAS = 10_000_000
private const val TROZO = 64 * 1024
private const val SELLO = 16

/** El archivo no es una copia de la Agenda. */
class NoEsUnaCopia : IOException()

/** La copia, o su base de datos, es de una versión de la app más nueva que esta. */
class CopiaMasNueva : IOException()

/** La contraseña no es la de la copia. También puede ser que el archivo esté dañado desde el principio. */
class ClaveIncorrecta : IOException()

/** Al archivo le falta o le cambiaron algo. */
class CopiaDanada : IOException()

private fun claveDe(clave: String, sal: ByteArray, vueltas: Int): SecretKey {
    // Una misma tilde se puede escribir de dos formas, según el teclado.
    val letras = Normalizer.normalize(clave, Normalizer.Form.NFC).toCharArray()
    val datos = PBEKeySpec(letras, sal, vueltas, 256)
    val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(datos).encoded
    datos.clearPassword()
    return SecretKeySpec(bytes, "AES")
}

private fun nonce(trozo: Long, ultimo: Boolean) =
    GCMParameterSpec(SELLO * 8, ByteBuffer.allocate(12).putLong(trozo).putInt(if (ultimo) 1 else 0).array())

/**
 * Cifra con [clave] lo que se escribe. Hay que llamar a [terminar] al final: cerrar sin hacerlo, por
 * ejemplo tras un error, deja un archivo que no se puede restaurar, en vez de una copia a medias.
 */
class SalidaCifrada(private val salida: OutputStream, clave: String) : OutputStream() {
    private val sal = ByteArray(SAL).also(SecureRandom()::nextBytes)
    private val cabecera = ByteBuffer.allocate(MARCA.size + 1 + SAL + 4)
        .put(MARCA).put(FORMATO.toByte()).put(sal).putInt(VUELTAS).array()
    private val secreta = claveDe(clave, sal, VUELTAS)
    private val cifrado = Cipher.getInstance("AES/GCM/NoPadding")
    private val pendiente = ByteArray(TROZO)
    private var lleno = 0
    private var trozo = 0L

    init {
        salida.write(cabecera)
    }

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
        var desde = off
        val hasta = off + len
        while (desde < hasta) {
            // Un trozo lleno espera a que llegue algo más, porque podría ser el último.
            if (lleno == TROZO) escribir(ultimo = false)
            val cuantos = minOf(TROZO - lleno, hasta - desde)
            b.copyInto(pendiente, lleno, desde, desde + cuantos)
            lleno += cuantos
            desde += cuantos
        }
    }

    private fun escribir(ultimo: Boolean) {
        cifrado.init(Cipher.ENCRYPT_MODE, secreta, nonce(trozo++, ultimo))
        cifrado.updateAAD(cabecera)
        salida.write(cifrado.doFinal(pendiente, 0, lleno))
        lleno = 0
    }

    fun terminar() {
        escribir(ultimo = true)
        salida.flush()
    }

    override fun close() = salida.close()
}

/** Descifra lo que escribió [SalidaCifrada]. Falla al crearla si la [clave] no es. */
class EntradaCifrada(entrada: InputStream, clave: String) : InputStream() {
    private val entrada = entrada.buffered()
    private val cabecera: ByteArray
    private val secreta: SecretKey
    private val cifrado = Cipher.getInstance("AES/GCM/NoPadding")
    private var abierto = ByteArray(0)
    private var leido = 0
    private var trozo = 0L
    private var termino = false

    init {
        cabecera = ByteArray(MARCA.size + 1 + SAL + 4)
        try {
            DataInputStream(this.entrada).readFully(cabecera)
        } catch (_: EOFException) {
            throw NoEsUnaCopia()
        }
        val datos = ByteBuffer.wrap(cabecera)
        if (!ByteArray(MARCA.size).also(datos::get).contentEquals(MARCA)) throw NoEsUnaCopia()
        if (datos.get().toInt() != FORMATO) throw CopiaMasNueva()
        val sal = ByteArray(SAL).also(datos::get)
        val vueltas = datos.getInt()
        if (vueltas !in 1..VUELTAS_MAXIMAS) throw CopiaDanada()
        secreta = claveDe(clave, sal, vueltas)
        abrir()
    }

    private fun abrir() {
        val cerrado = ByteArrayOutputStream(TROZO + SELLO)
        val parte = ByteArray(8 * 1024)
        while (cerrado.size() < TROZO + SELLO) {
            val leidos = entrada.read(parte, 0, minOf(parte.size, TROZO + SELLO - cerrado.size()))
            if (leidos == -1) break
            cerrado.write(parte, 0, leidos)
        }
        entrada.mark(1)
        termino = entrada.read() == -1
        if (!termino) entrada.reset()
        try {
            cifrado.init(Cipher.DECRYPT_MODE, secreta, nonce(trozo, termino))
            cifrado.updateAAD(cabecera)
            abierto = cifrado.doFinal(cerrado.toByteArray())
        } catch (_: GeneralSecurityException) {
            throw if (trozo == 0L) ClaveIncorrecta() else CopiaDanada()
        }
        leido = 0
        trozo++
    }

    override fun read(): Int {
        val uno = ByteArray(1)
        return if (read(uno, 0, 1) == -1) -1 else uno[0].toInt() and 0xFF
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        while (leido == abierto.size) {
            if (termino) return -1
            abrir()
        }
        val cuantos = minOf(len, abierto.size - leido)
        abierto.copyInto(b, off, leido, leido + cuantos)
        leido += cuantos
        return cuantos
    }

    override fun close() = entrada.close()
}
