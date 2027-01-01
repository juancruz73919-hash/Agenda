package com.agenda.personal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FichasDeNotaTest {
    private fun de(cuerpo: String, titulo: String = "Nota") =
        sugerenciasDe(titulo, cuerpo.trimIndent()).map { it.pregunta to it.respuesta }

    @Test
    fun preguntasConSuRespuesta() {
        assertEquals(
            listOf(
                "¿Qué es un ion?" to "Un átomo con carga.",
                "¿Y un catión?" to "Uno con carga positiva.\nPierde electrones.",
                "¿Cuáles hay?" to "- Cationes\n- Aniones",
                "**¿Dónde están?**" to "En las sales.",
            ),
            de(
                """
                ¿Qué es un ion? Un átomo con carga.
                ¿Y un catión?
                Uno con carga positiva.
                Pierde electrones.
                ¿Cuáles hay?
                - Cationes
                - Aniones

                **¿Dónde están?**

                En las sales.
                """,
            ),
        )
    }

    @Test
    fun terminosConSuDefinicion() {
        assertEquals(
            listOf(
                "Mitosis" to "división de una célula en **dos**",
                "Meiosis" to "produce gametos",
                "Ribosoma" to "hace proteínas",
                "Fases" to "1. Profase\n2. Metafase",
                "Derivada de x^2" to "`2x`",
            ),
            de(
                """
                # Biología
                **Mitosis:** división de una célula en **dos**
                - **Meiosis**: produce gametos
                - Ribosoma – hace proteínas

                Fases:
                1. Profase
                2. Metafase

                Derivada de x^2: `2x`
                """,
            ),
        )
    }

    @Test
    fun negritasComoHuecos() {
        assertEquals(
            listOf(
                "La _____ da energía a la **célula** viva." to "mitocondria",
                "La **mitocondria** da energía a la _____ viva." to "célula",
            ),
            de("# Célula\nLa **mitocondria** da energía a la **célula** viva."),
        )
    }

    @Test
    fun unTituloRespondeConLoQueTieneDebajo() {
        assertEquals(
            listOf("Causas" to "Hubo hambre.\n\n- Deudas\n  - Del rey", "¿Cuándo fue?" to "```\n1789\n```"),
            de(
                """
                # Revolución
                ## Causas
                Hubo hambre.
                - Deudas
                  - Del rey
                ![foto](a.jpg)
                ## ¿Cuándo fue?
                ```
                1789
                ```
                ## Vacío
                """,
            ),
        )
    }

    @Test
    fun sinTitulosLaNotaEnteraRespondePorElSuyo() {
        assertEquals(listOf("Ley de Ohm" to "El voltaje es corriente por resistencia."), de("El voltaje es corriente por resistencia.", "Ley de Ohm"))
        assertTrue(de("").isEmpty())
        assertTrue(de("![foto](a.jpg)").isEmpty())
        assertTrue(sugerenciasDe("Larga", "palabra ".repeat(100)).single().larga)
    }

    @Test
    fun noConfundeHorasDireccionesNiNumeros() {
        assertEquals(
            listOf("Nota" to "Ver https://a.com a las 8:30\n2026 - 2027"),
            de("Ver https://a.com a las 8:30\n2026 - 2027"),
        )
    }

    @Test
    fun noRepiteUnaPregunta() = assertEquals(listOf("Ion" to "uno"), de("Ion: uno\n\nIÓN: dos"))
}
