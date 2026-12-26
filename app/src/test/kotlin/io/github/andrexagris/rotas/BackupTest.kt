package io.github.andrexagris.rotas

import io.github.andrexagris.rotas.dados.Lugar
import io.github.andrexagris.rotas.dados.ParadaGrupo
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest : BaseTelas() {
    private val bom = """{"app":"Rotas","versao":1,"lugares":[{"nome":"Casa","lat":-26.3,"lon":-48.8,"endereco":"Rua A, 1"},{"nome":"UDESC","lat":-26.2,"lon":-48.9,"endereco":"Rua B, 2"}],
        "paradas":[{"ordem":-1,"nome":"UDESC","lat":-26.2,"lon":-48.9,"endereco":"Rua B, 2"},{"ordem":0,"nome":"Ana","lat":-26.3,"lon":-48.8,"endereco":"Rua A, 1","pessoas":2,"trava":1}],
        "ajustes":{"lotacaoPadrao":6,"modo":"destino"}}"""

    @Test fun leOBackup() {
        val b = Backup.ler(bom)
        assertEquals(2, b.lugares.size); assertEquals(2, b.paradas.size)
        assertEquals(2, b.paradas[1].pessoas); assertEquals(1, b.paradas[1].trava)
    }

    @Test fun recusaArquivoErradoOuEstragado() {
        for (t in listOf("oi", "{}", """{"app":"Outro"}""")) assertTrue(assertThrows(IOException::class.java) { Backup.ler(t) }.message!!.contains("não é um backup"))
        for (t in listOf(bom.replace("\"lat\":-26.3", "\"lat\":-226.3"), bom.replace("\"nome\":\"Casa\",", ""), bom.replace("\"ordem\":0", "\"ordem\":-1"))) {
            assertTrue(assertThrows(IOException::class.java) { Backup.ler(t) }.message!!.contains("Nada foi mudado"))
        }
    }

    @Test fun soOsLugaresMantemALista() {
        prepararCidade()
        gravar(listOf(parada(-1, "Minha partida", 0.0, 0.0)), listOf(Lugar(nome = "Casa", lat = -26.3, lon = -48.8, endereco = "Rua A, 1")))
        val m = Modelo(app)
        runBlocking {
            assertEquals("Backup importado: 1 lugar novo.", m.importar(Backup.ler(bom), comParadas = false))
            assertEquals(listOf("Minha partida"), banco.paradas().lista().map { it.nome })
            assertEquals(4, ajustes.lotacaoPadrao)
            assertEquals("Backup importado: 0 lugares novos e 1 parada.", m.importar(Backup.ler(bom), comParadas = true))
            assertEquals(listOf("UDESC", "Ana"), banco.paradas().lista().map { it.nome })
            assertEquals(6, ajustes.lotacaoPadrao)
            assertEquals(2, banco.lugares().lista().size)
        }
    }

    @Test fun gruposEstragadosNaoEntramPelaMetade() {
        fun com(g: String) = bom.replace("\"paradas\":[", "\"grupos\":$g,\"paradas\":[")
        for (g in listOf("""[{"paradas":[]}]""", """[{"nome":"A","paradas":[{"nome":"x"}]}]""", """[{"nome":"A","paradas":[{"lat":-999,"lon":0}]}]""", "[3]")) {
            assertTrue(g, assertThrows(IOException::class.java) { Backup.ler(com(g)) }.message!!.contains("Nada foi mudado"))
        }
        // valores fora da faixa são acertados, e um grupo vazio não entra
        val b = Backup.ler(com("""[{"nome":"Vazio","paradas":[]},{"nome":"A","paradas":[{"nome":"x","lat":-26.3,"lon":-48.8,"endereco":"","pessoas":900}]}]""").replace("\"trava\":1", "\"trava\":1,\"posicao\":9999"))
        assertEquals(20, b.grupos.single().pessoas); assertEquals(40, b.paradas.last().posicao)
    }

    @Test fun backupComGruposPosicaoEVolta() {
        prepararCidade()
        ajustes.voltar = true
        gravar(listOf(parada(-1, "Loja", 0.0, 0.0), parada(0, "A", 100.0, 0.0, posicao = 1)))
        runBlocking { banco.grupos().gravar("Amigos", listOf(ParadaGrupo(grupoId = 0, ordem = 0, nome = "Ana", lat = -26.3, lon = -48.8, endereco = "Rua A, 1", pessoas = 3))) }
        val m = Modelo(app)
        runBlocking {
            val texto = m.textoBackup()
            val b = Backup.ler(texto)
            assertEquals(1, b.paradas.last().posicao); assertEquals(3, b.grupos.single().pessoas)
            // o mesmo backup de novo não repete o grupo
            assertEquals("Backup importado: 0 lugares novos, 0 grupos novos.", m.importar(b, comParadas = false))
            val g = banco.grupos().lista().single()
            banco.grupos().apagar(g.grupo.id); ajustes.voltar = false
            m.importar(b, comParadas = true)
            assertEquals("Amigos", banco.grupos().lista().single().nome)
            assertTrue(ajustes.voltar); assertEquals(1, banco.paradas().lista().last().posicao)
        }
    }
}
