package io.github.andrexagris.rotas.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListaEnderecosTest {
    private val c = Grade4.montar().preparar(centro = Ponto(Grade4.lat(0.0), Grade4.lon(0.0)))
    private val busca = BuscaEndereco(c)
    private fun achar(linha: String) = ListaEnderecos.localizar(linha, busca, "Joinville", "Santa Catarina")
    private fun limpar(linha: String) = ListaEnderecos.limpar(linha, "Joinville", "Santa Catarina")

    @Test fun separaAsLinhas() {
        assertEquals(
            listOf("Rua A, 10", "Rua B, 20", "Rua C, 30", "Rua D, 40", "Rua E, 50", "Rua F, 60", "7 de Setembro, 70"),
            ListaEnderecos.linhas("1. Rua A, 10\r\n\n2) Rua B, 20\n- Rua C, 30\n• Rua D, 40\n   \n5 - Rua E, 50\n[10:32, 25/12/2026] Ana Maria: Rua F, 60\n7 de Setembro, 70\n---\n12345"),
        )
        assertTrue(ListaEnderecos.linhas("  \n\n").isEmpty())
    }

    @Test fun tiraOQueNaoAjuda() {
        assertEquals("Rua Blumenau, 500, Centro", limpar("Rua Blumenau, 500 - Centro, Joinville - SC, 89201-000, Brasil"))
        assertEquals("Rua Blumenau, 500, Centro", limpar("Rua Blumenau, 500 - Centro, Joinville"))
        assertEquals("Rua Blumenau, 1250", limpar("Rua Blumenau, 1.250, apto 302 bloco B"))
        assertEquals("Rua Casa Grande, 12", limpar("Rua Casa Grande, 12"))
        // a rua com o nome da cidade não some
        assertEquals("Joinville", limpar("Joinville")); assertEquals("Rua Joinville, 80", limpar("Rua Joinville, 80, Joinville/SC"))
    }

    @Test fun achaConfereOuNaoAcha() {
        val certo = achar("Rua H0, 210 - Centro, Joinville - SC")
        assertEquals("${certo.nota}", Achado.Certo, certo.achado)
        assertEquals("Rua H0, 210 - Centro", certo.endereco)
        assertEquals(Achado.Conferir, achar("Rua H0").achado)
        val outroBairro = achar("Rua H0, 210 - Vila Inexistente")
        assertEquals(Achado.Conferir, outroBairro.achado); assertTrue(outroBairro.nota!!.contains("bairro"))
        assertEquals(Achado.Nada, achar("Travessa Qualquer Coisa, 9").achado)
        assertEquals("o texto original volta inteiro", "Travessa Qualquer Coisa, 9", achar("Travessa Qualquer Coisa, 9").linha)
    }

    @Test fun textoCorridoOuEstranhoNaoTrava() {
        val inicio = System.nanoTime()
        for (t in listOf("a".repeat(20_000), "rua ".repeat(5_000), "🙂 ,;-/() ".repeat(400) + "x", "Rua H0, " + "9".repeat(400), "-", ", , , a", "Rua H0, 0", "CEP 89201-000 x")) {
            ListaEnderecos.linhas(t).forEach { assertEquals(it, achar(it).linha) }
        }
        assertTrue((System.nanoTime() - inicio) / 1e9 < 5)
    }
}
