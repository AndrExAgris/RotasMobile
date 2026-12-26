package io.github.andrexagris.rotas

import io.github.andrexagris.rotas.rede.DownloadOverpass
import io.github.andrexagris.rotas.rede.EstadoDownload
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** As telas da 0.4.0 em situações apertadas: tudo que é preciso tocar continua ao alcance. */
abstract class TelasNovas(private val nome: String, private val letra: Float) : BaseTelas() {
    private fun preparar(n: Int = 5, travas: Boolean = true) {
        RuntimeEnvironment.setFontScale(letra)
        prepararCidade(); ajustes.modo = "entrega"; ajustes.voltar = true
        gravar(
            listOf(parada(-1, "Depósito da Zona Industrial", 0.0, 0.0, "Rua Paulo Malschitzki, 200 - Zona Industrial Norte")) +
                (0 until n).map { parada(it, if (it % 2 == 0) "Mercado São João $it" else "", 300.0 + it * 160, 200.0 + (it % 3) * 170, "Rua Presidente Getúlio Vargas, ${it}10 - Bucarein", posicao = if (travas && it == 1) 2 else 0, ultima = travas && it == 2) },
        )
        abrir(); esperarTexto("Calcular")
    }

    @After fun devolver() { Preparador.baixar = { a, f, av -> DownloadOverpass.baixar(a, f, aoAvancar = av) } }

    @Test fun listaEResultado() {
        preparar(); foto("$nome-1-lista")
        tocarAcao("Ajustar a volta"); foto("$nome-2-volta")
        tocar("Calcular"); esperarTexto("Distância total"); foto("$nome-3-resultado")
        tocarAcao("Abrir ou recolher a lista"); tocar("Google Maps", parte = true); esperarTexto("Parte 1"); foto("$nome-4-partes")
        tocar("Parte 2", parte = true)
    }

    @Test fun ordemManual() {
        preparar(travas = false); tocar("Calcular"); esperarTexto("Distância total"); tocarAcao("Abrir ou recolher a lista")
        // move paradas até sair das três soluções calculadas (as travas recusam algumas trocas)
        val acoes = androidx.compose.ui.semantics.SemanticsActions.CustomActions
        val m = androidx.compose.ui.test.SemanticsMatcher("movível") { n -> n.config.getOrElse(acoes) { emptyList() }.any { it.label == "Mover para baixo" } }
        for (i in listOf(2, 0, 2, 0, 2, 0)) if (!existe("Sua ordem")) {
            val a = tela.onAllNodes(m).fetchSemanticsNodes(false)[i].config[acoes].first { it.label == "Mover para baixo" }
            tela.runOnUiThread { a.action() }; tela.waitForIdle()
        }
        esperarTexto("Sua ordem"); foto("$nome-5-manual")
        tocarAcao("Parada 2", parte = true); esperarTexto("Travar na posição 2"); foto("$nome-5b-detalhes")
        tocar("Travar na posição 2", parte = true); esperar("trava") { runBlocking { banco.paradas().lista() }.any { it.posicao == 2 } }
    }

    @Test fun grupos() {
        preparar(); tocarAcao("Ajustar a volta"); tocar("Salvar como grupo"); digitar("Nome do grupo", "Entregas de segunda"); foto("$nome-6-salvar"); tocar("Salvar")
        esperar("gravado") { runBlocking { banco.grupos().lista() }.size == 1 }
        tocar("Lugares"); tocar("Entregas de segunda", parte = true); foto("$nome-7-grupo"); tocar("Usar na lista"); foto("$nome-8-usar"); tocar("Trocar a lista", parte = true)
    }

    @Test fun colar() {
        preparar(1); tocar("Adicionar parada", parte = true); tocar("Colar uma lista", parte = true); foto("$nome-9-colar")
        digitar("Endereços", "Rua Blumenau, 500 - Centro\nblumenau 700\nxyzwk qqq 12, apartamento 301 do bloco B, portão azul"); tocar("Procurar endereços"); esperarTexto("Conferir os endereços"); foto("$nome-10-conferir")
        tocar("Não encontrado", parte = true); foto("$nome-11-corrigir"); tocar("Marcar no mapa", parte = true); foto("$nome-12-mapa"); tocar("Voltar"); tocar("Voltar")
        tocar("Adicionar 2 paradas")
    }

    @Test fun preparo() {
        Preparador.baixar = { _, _, av -> av(EstadoDownload.Esperando(28, true)); awaitCancellation() }
        RuntimeEnvironment.setFontScale(letra); abrir(); esperarTexto("Bem-vindo")
        Preparador.de(app).iniciar(PedidoPreparo("São José dos Pinhais", "Paraná", 1, -25.7, -49.2, -25.4, -49.0, -25.5, -49.1, false))
        esperarTexto("servidor reserva"); foto("$nome-13-preparo"); tocar("Cancelar"); esperarTexto("Bem-vindo")
    }
}

@Config(qualifiers = "w320dp-h640dp-xhdpi")
class TelasNovasPequenaTest : TelasNovas("60-peq", 1.3f)

@Config(qualifiers = "w780dp-h360dp-land-xhdpi")
class TelasNovasDeitadaTest : TelasNovas("70-deit", 1f)

@Config(qualifiers = TELA_A24)
class TelasNovasLetraEnormeTest : TelasNovas("80-letra", 2f)
