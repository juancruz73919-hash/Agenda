package com.agenda.personal

import com.agenda.personal.datos.Sueno
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

/** Un celular con sensor. Como el de verdad, sin haber empezado no deja leer. */
class ContadorDePrueba(var permiso: Boolean = true) : ContadorDePasos {
    val horas = HashMap<Instant, Int>()
    var empezo: Instant? = null
    val contando get() = empezo != null
    var veces = 0
    var desde: Instant? = null

    override fun disponible() = true
    override fun tienePermiso() = permiso
    override suspend fun empezar() {
        empezo = Instant.now()
        veces++
    }

    override suspend fun parar() {
        empezo = null
    }

    override fun empezoEn() = empezo

    override suspend fun leer(desde: Instant): Map<Instant, Int> {
        if (!contando) throw IOException("Sin suscripción")
        this.desde = desde
        return horas.filterKeys { it >= desde }
    }
}

class SaludDePrueba(var dados: Set<String> = permisosDeSalud) : FuenteDeSalud {
    val pasos = HashMap<LocalDate, Int>()
    var suenos = emptyList<Sueno>()
    var falla = false

    override fun estado() = EstadoHealthConnect.LISTO
    override suspend fun permisos(): Set<String> = if (falla) throw IllegalStateException("No responde") else dados
    override suspend fun pasos(desde: LocalDate, hasta: LocalDate) = pasos.filterKeys { it in desde..hasta }
    override suspend fun suenos(desde: Instant) = suenos.filter { it.startTime >= desde }
}
