package com.agenda.personal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownTest {
    @Test
    fun separaTitulosListasCodigoEImagenes() {
        val nota = """
            # Decoradores
            Una función que recibe
            otra función.

            ## Pasos
            - Definir
              - Envolver
            2. Usar
            ```python
            # esto no es un título
            - ni esto una lista

            ```
            Antes ![Mi foto](ab12.jpg) después
            #sin espacio no es título
        """.trimIndent()
        assertEquals(
            listOf(
                BloqueNota.Titulo(1, "Decoradores"),
                BloqueNota.Parrafo("Una función que recibe\notra función."),
                BloqueNota.Titulo(2, "Pasos"),
                BloqueNota.Punto(0, "•", "Definir"),
                BloqueNota.Punto(1, "•", "Envolver"),
                BloqueNota.Punto(0, "2.", "Usar"),
                BloqueNota.Codigo("# esto no es un título\n- ni esto una lista\n"),
                BloqueNota.Parrafo("Antes"),
                BloqueNota.Imagen("Mi foto", "ab12.jpg"),
                BloqueNota.Parrafo(" después\n#sin espacio no es título"),
            ),
            bloquesDe(nota),
        )
    }

    @Test
    fun loVacioYLoSinCerrarNoSePierde() {
        assertTrue(bloquesDe("").isEmpty())
        assertTrue(bloquesDe("\n  \n").isEmpty())
        assertEquals(listOf(BloqueNota.Codigo("a = 1")), bloquesDe("```\na = 1"))
        assertEquals(listOf(Parte("2 * 3 * 4 y **sin cerrar")), partesDe("2 * 3 * 4 y **sin cerrar"))
        assertEquals("[x](javascript:alert)", partesDe("[x](javascript:alert)").joinToString("") { it.texto })
        assertTrue(partesDe("[x](javascript:alert) [y](file:///a) [z](intent://a)").all { it.enlace == null })
    }

    @Test
    fun reconoceEstilosYEnlaces() {
        assertEquals(
            listOf(
                Parte("Usa "),
                Parte("def", codigo = true),
                Parte(" "),
                Parte("muy ", negrita = true),
                Parte("bien", negrita = true, cursiva = true),
                Parte(" ", negrita = true),
                Parte("."),
            ),
            partesDe("Usa `def` **muy *bien* **."),
        )
        assertEquals(
            listOf(
                Parte("Mira "),
                Parte("vectores", enlace = "https://es.wikipedia.org/wiki/Vector_(física)"),
                Parte(" y ("),
                Parte("www.python.org/doc", enlace = "https://www.python.org/doc"),
                Parte(")."),
            ),
            partesDe("Mira [vectores](https://es.wikipedia.org/wiki/Vector_(física)) y (www.python.org/doc)."),
        )
    }

    @Test
    fun elResumenNoTieneMarcas() {
        assertEquals("Título uno dos sitio x = 1", textoPlano("# Título\n- **uno**\n- dos\n![f](a.jpg)\n[sitio](https://a.co)\n```\nx = 1\n```"))
    }

    @Test
    fun unTextoLargoYRaroNoSeTraba() {
        val inicio = System.nanoTime()
        for (trozo in listOf("[", "*a", "**", "`", "![", "(", "[a](", "www.", "- ", "* ")) {
            val texto = trozo.repeat(100_000 / trozo.length)
            bloquesDe(texto)
            partesDe(texto)
        }
        assertTrue((System.nanoTime() - inicio) / 1_000_000_000 < 10)
    }

    @Test
    fun losBotonesDanFormato() {
        assertEquals(Seleccion("uno\n# dos", 9), Seleccion("uno\ndos", 7).con(Formato.TITULO))
        assertEquals(Seleccion("uno\ndos", 7), Seleccion("uno\n# dos", 9).con(Formato.TITULO))
        assertEquals(Seleccion("## dos", 6), Seleccion("# dos", 5).con(Formato.SUBTITULO))
        assertEquals(Seleccion("- a\n- b", 0, 7), Seleccion("a\nb", 0, 3).con(Formato.LISTA))
        assertEquals(Seleccion("- ", 2), Seleccion("", 0).con(Formato.LISTA))
        assertEquals(Seleccion("un **gran** día", 5, 9), Seleccion("un gran día", 3, 7).con(Formato.NEGRITA))
        assertEquals(Seleccion("[aquí](https://)", 15), Seleccion("aquí", 0, 4).con(Formato.ENLACE))
        assertEquals(Seleccion("[](https://)", 1), Seleccion("", 0).con(Formato.ENLACE))
        assertEquals(Seleccion("usa `def`", 5, 8), Seleccion("usa def", 4, 7).con(Formato.CODIGO))
        assertEquals(Seleccion("```\n\n```", 4), Seleccion("", 0).con(Formato.CODIGO))
        assertEquals(Seleccion("```\na\nb\n```", 4, 7), Seleccion("a\nb", 0, 3).con(Formato.CODIGO))
        // Quitar el título con el cursor al principio no lo deja en la línea de antes.
        assertEquals(Seleccion("uno\ndos", 4), Seleccion("uno\n# dos", 4).con(Formato.TITULO))
    }

    @Test
    fun ponerYQuitarUnaImagen() {
        val marca = marcaDeImagen("foto [1].jpg", "ab.jpg")
        assertEquals("![foto  1 .jpg](ab.jpg)", marca)
        val con = Seleccion("hola", 4).insertar(marca)
        assertEquals(Seleccion("hola\n$marca\n", 6 + marca.length), con)
        assertEquals("hola\n\n![x](otra.jpg)", sinImagen(con.texto + "![x](otra.jpg)", "ab.jpg"))
    }
}
