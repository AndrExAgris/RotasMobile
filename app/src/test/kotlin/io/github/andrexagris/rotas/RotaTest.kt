package io.github.andrexagris.rotas

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTouchInput
import io.github.andrexagris.rotas.dados.GrupoSalvo
import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.nucleo.Links
import io.github.andrexagris.rotas.ui.PACOTE_MAPS
import io.github.andrexagris.rotas.ui.PACOTE_UBER
import io.github.andrexagris.rotas.ui.destinoDoArrasto
import io.github.andrexagris.rotas.ui.resumo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** Volta à partida, posição travada, ordem manual, links, grupos e lista colada, tocando na tela. */
class RotaTest : BaseTelas() {
    private fun paradas() = runBlocking { banco.paradas().lista() }
    private fun grupos() = runBlocking { banco.grupos().lista() }

    private fun entrega(n: Int = 4, volta: Boolean = false, extra: (Parada) -> Parada = { it }) {
        prepararCidade(); ajustes.modo = "entrega"; ajustes.voltar = volta
        gravar(listOf(parada(-1, "Loja", 0.0, 0.0, "Rua da Loja, 1")) + (0 until n).map { extra(parada(it, "P$it", 300.0 + it * 160, 200.0 + (it % 3) * 170, "Rua $it, 10")) })
        abrir(); esperarTexto("Calcular")
    }
    private fun calcular() { tocar("Calcular"); esperarTexto("Distância total") }
    private fun ordemNaTela() = tela.onAllNodes(SemanticsMatcher("parada") { it.config.getOrNull(SemanticsActions.CustomActions).orEmpty().any { a -> a.label.startsWith("Mover") } })
        .fetchSemanticsNodes(false).size
    private fun intencao(): Intent = shadowOf(tela.activity).nextStartedActivity ?: shadowOf(app).nextStartedActivity

    private fun instalarMaps() = shadowOf(app.packageManager).installPackage(
        android.content.pm.PackageInfo().apply { packageName = PACOTE_MAPS; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = PACOTE_MAPS; enabled = true } },
    )

    @Test fun comOAppDoMapsCabemNoveNoMeio() {
        instalarMaps(); entrega(10); calcular(); tocar("Google Maps", parte = true)
        val i = intencao(); assertEquals(PACOTE_MAPS, i.`package`)
        assertEquals(9, i.data!!.getQueryParameter("waypoints")!!.split("|").size)
    }

    @Test fun comOAppDoMapsAcimaDoLimiteDivide() {
        instalarMaps(); entrega(11); calcular(); tocar("Google Maps", parte = true)
        esperarTexto("em 2 partes"); esperarTexto("aceita até 9 paradas")
    }

    @Test fun entregaComVolta() {
        instalarMaps()
        entrega(); esperarTexto("sem volta")
        tocarAcao("Ajustar a volta"); tocar("Voltar ao ponto de partida", parte = true)
        esperarTexto("com volta"); assertTrue(ajustes.voltar); foto("22-entrega-volta")
        calcular(); esperarTexto("a volta à partida"); esperarTexto("Volta à partida"); foto("23-volta-resultado")
        val copiados = (1..5).map { tocar(if (it <= 4) "Copiar parada $it" else "Copiar volta"); copiado()!! }
        assertEquals("Rua da Loja, 1, Joinville", copiados.last())
        assertEquals(5, copiados.toSet().size)
        esperarTexto("Todos os endereços foram copiados")
        tocar("Google Maps", parte = true)
        val q = intencao().data!!
        assertEquals(q.getQueryParameter("origin"), q.getQueryParameter("destination"))
        assertEquals(4, q.getQueryParameter("waypoints")!!.split("|").size)
    }

    @Test fun semVoltaTerminaNaUltimaParada() {
        entrega(); calcular(); assertTrue(!existe("Volta à partida"))
        tocar("Google Maps", parte = true); val q = intencao().data!!
        assertTrue(q.getQueryParameter("origin") != q.getQueryParameter("destination"))
        assertEquals(3, q.getQueryParameter("waypoints")!!.split("|").size)
    }

    @Test fun muitasParadasDividemEmPartes() {
        entrega(12); calcular(); tocar("Google Maps", parte = true)
        esperarTexto("Abrir no Google Maps em 3 partes"); esperarTexto("Parte 1"); foto("24-partes")
        tocar("Parte 1", parte = true); val a = intencao().data!!; esperarTexto("já aberta")
        tocar("Parte 2", parte = true); val b = intencao().data!!
        assertEquals("cada parte começa onde a outra terminou", a.getQueryParameter("destination"), b.getQueryParameter("origin"))
        assertTrue(a.getQueryParameter("waypoints")!!.split("|").size <= Links.PARADAS_MAPS_NAVEGADOR)
    }

    @Test fun uberComPartidaEParadas() {
        entrega(); calcular(); tocar("Uber", parte = true)
        val i = intencao(); assertEquals(PACOTE_UBER, i.`package`)
        val q = i.data!!
        assertNotNull(q.getQueryParameter("pickup"))
        assertEquals(4, q.queryParameterNames.count { it.startsWith("drop") })
        assertTrue("copiar um por um continua lá", existe("Copiar parada 1"))
    }

    @Test fun posicaoTravadaNaLista() {
        entrega(); tocarAcao("Abrir ou recolher a lista"); tocarAcao("Parada 4: P3")
        esperarTexto("Travar na posição"); tocar("Aumentar", parte = true); esperarTexto("É sempre a 1ª parada"); foto("25-posicao")
        esperar("gravada") { paradas().last().posicao == 1 }
        tocar("Fechar os detalhes", parte = true); esperarTexto("Travada na posição 1")
        calcular(); tocarAcao("Parada 1: P3"); esperarTexto("Travar na posição 1"); foto("26-posicao-resultado")
        tocar("Travar na posição 1", parte = true)
        esperar("solta") { paradas().none { it.posicao > 0 } }
    }

    @Test fun travasIncompativeisAvisamNaLista() {
        entrega { if (it.nome in listOf("P0", "P1")) it.copy(posicao = 2) else it }
        esperarTexto("P0"); val aviso = tela.runOnIdle { Modelo(app) }
        esperar("aviso") { aviso.avisoDosCarros(aviso.paradas, aviso.config.value) != null }
        val texto = aviso.avisoDosCarros(aviso.paradas, aviso.config.value)!!
        esperarTexto(texto.take(25)); foto("27-incompativeis")
        assertTrue(texto, "P0" in texto && "P1" in texto)
        tocarAcao("Ajustar a volta"); tocar("Soltar as 2 travas"); esperar("soltas") { paradas().none { it.posicao > 0 } }
        calcular()
    }

    @Test fun ordemManualComDiferencaEVolta() {
        entrega(5); calcular()
        assertEquals(5, ordemNaTela())
        val id = { nome: String -> paradas().first { it.nome == nome }.id }
        fun gravada() = ajustes.ordemManual.substringAfter(':').split(',').map { it.toLong() }
        val m = SemanticsMatcher("primeira") { n -> n.config.getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label } == listOf("Mover para baixo") }
        tela.onNode(m).performScrollTo()
        // arrastar a primeira para depois da terceira
        tela.onNode(m).performTouchInput {
            down(center); advanceEventTime(700); moveBy(androidx.compose.ui.geometry.Offset(0f, height * 1f), 50); moveBy(androidx.compose.ui.geometry.Offset(0f, height * 1.05f), 50); advanceEventTime(50); up()
        }
        esperarTexto("Sua ordem"); esperarTexto("a mais que a melhor"); foto("28-manual")
        assertEquals(5, gravada().toSet().size)
        assertTrue(id("P0") in gravada())
        // o leitor de tela move pela ação
        val antes = gravada()
        tela.runOnUiThread { tela.onNode(m).fetchSemanticsNode().config[SemanticsActions.CustomActions].first().action() }
        esperar("moveu") { gravada() != antes }
        assertEquals(antes[1], gravada()[0]); assertEquals(antes[0], gravada()[1])
        tocar("Voltar à melhor ordem"); esperar("voltou") { ajustes.ordemManual == "" }
        assertTrue(!existe("Sua ordem"))
    }

    @Test fun ordemManualVoltaDepoisDeFechar() {
        prepararCidade(); ajustes.modo = "entrega"
        gravar(listOf(parada(-1, "Loja", 0.0, 0.0)) + (0 until 4).map { parada(it, "P$it", 300.0 + it * 300, 200.0) })
        val ids = paradas().filter { !it.partida }.map { it.id }
        ajustes.resultadoEm = System.currentTimeMillis() - 60_000
        ajustes.ordemManual = "1:${ids[3]},${ids[0]},${ids[2]},${ids[1]}"
        abrir(); esperarTexto("Sua ordem"); esperarTexto("a mais que a melhor")
        assertTrue(ajustes.ordemManual.endsWith("${ids[2]},${ids[1]}"))
    }

    @Test fun ordemGravadaEstragadaEIgnorada() {
        prepararCidade(); ajustes.modo = "entrega"
        gravar(listOf(parada(-1, "Loja", 0.0, 0.0), parada(0, "A", 300.0, 200.0), parada(1, "B", 900.0, 200.0)))
        ajustes.resultadoEm = System.currentTimeMillis() - 60_000; ajustes.ordemManual = "1:99,x;;"
        abrir(); esperarTexto("Distância total"); assertTrue(!existe("Sua ordem"))
    }

    /** Mover uma parada responde na hora, mesmo com a lista cheia (roda na linha principal). */
    @Test fun moverERapidoComALista40() {
        prepararCidade(); ajustes.modo = "entrega"; ajustes.voltar = true
        gravar(listOf(parada(-1, "Loja", 0.0, 0.0)) + (0 until 40).map { parada(it, "P$it", (it * 733 % 5000) - 2500.0, (it * 421 % 4200) - 2100.0) })
        val m = Modelo(app); esperar("cidade") { m.aberta.value != null && m.paradas.size == 40 }
        val calculo = runBlocking { val t = System.nanoTime(); m.calcular(); (System.nanoTime() - t) / 1e6 }
        val tempos = (1..10).map { val t = System.nanoTime(); m.moverParada(1, it, 39 - it); (System.nanoTime() - t) / 1e6 }.sorted()
        println("40 paradas: calcular ${"%.0f".format(calculo)} ms; mover ${"%.1f".format(tempos[5])} ms (pior ${"%.1f".format(tempos.last())})")
        assertTrue("$tempos", tempos[5] < 300)
    }

    @Test fun travaImpedeAOrdemManual() {
        entrega(4) { if (it.nome == "P3") it.copy(posicao = 1) else it }; calcular()
        val m = SemanticsMatcher("primeira") { n -> n.config.getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label } == listOf("Mover para baixo") }
        tela.runOnUiThread { tela.onNode(m).fetchSemanticsNode().config[SemanticsActions.CustomActions].first().action() }
        esperarTexto("travada"); assertEquals("", ajustes.ordemManual)
    }

    /** Dois carros com duas paradas cada, em lados opostos da partida. */
    private fun doisCarros(lugares: Int = 3, extra: (Parada) -> Parada = { it }) {
        prepararCidade(); ajustes.modo = "partida"; ajustes.lotacao = lugares; ajustes.carros = 2
        gravar(listOf(parada(-1, "Escola", 0.0, 0.0), parada(0, "Oeste 1", -400.0, 0.0), parada(1, "Oeste 2", -900.0, 100.0), parada(2, "Leste 1", 400.0, 0.0), parada(3, "Leste 2", 900.0, 100.0)).map(extra))
        abrir(); calcular()
    }
    private fun carrosGravados() = ajustes.ordemManual.split(';').filter { it.isNotEmpty() }.associate { t ->
        t.substringBefore(':').toInt() to t.substringAfter(':').split(',').map { id -> paradas().first { it.id == id.toLong() }.nome }
    }
    private fun linhas() = tela.onAllNodes(SemanticsMatcher("parada") { it.config.getOrNull(SemanticsActions.CustomActions).orEmpty().any { a -> a.label.startsWith("Levar") } })
    private fun acao(linha: Int, nome: String) =
        tela.runOnUiThread { linhas()[linha].fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == nome }.action() }

    @Test fun arrastarParaOutroCarro() {
        doisCarros(); tocarAcao("Abrir", parte = true); esperar("as quatro") { linhas().fetchSemanticsNodes(false).size == 4 }
        // com o item na mão a lista confere a cada quadro se precisa rolar: a tela só fica parada com o relógio na mão
        // pelo nome, e não pela posição: o cartão de onde a parada sai passa por cima e muda a ordem dos elementos
        val nomes = linhas().fetchSemanticsNodes().map { it.config[androidx.compose.ui.semantics.SemanticsProperties.Text][1].text }
        fun linha(k: Int) = tela.onNode(androidx.compose.ui.test.hasText(nomes[k]) and SemanticsMatcher("parada") { SemanticsActions.CustomActions in it.config })
        val item = linha(0); tela.mainClock.autoAdvance = false
        fun quadros(n: Int) = repeat(n) { tela.mainClock.advanceTimeByFrame() }
        fun meio(k: Int) = linha(k).fetchSemanticsNode().let { it.positionInWindow.y + it.size.height / 2f }
        fun descer(dy: Float) = repeat(6) { item.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, dy / 6), 40) }; quadros(1) }
        val antes = meio(3)
        item.performTouchInput { down(center) }; tela.mainClock.advanceTimeBy(700)
        val rodape = tela.onNode(androidx.compose.ui.test.hasText("Copiar carro 1", substring = true)).fetchSemanticsNode().positionInWindow.y
        descer(rodape - 60 - meio(0)); quadros(90)
        assertTrue("a lista rolou sozinha na beirada: $antes, ${meio(3)}", meio(3) < antes - 100)
        descer(meio(3) - 12 - meio(0)); quadros(3); foto("60-arrastando-para-outro-carro")
        item.performTouchInput { up() }; tela.mainClock.autoAdvance = true
        esperarTexto("Sua ordem"); esperar("gravou") { carrosGravados().size == 2 }; foto("61-trocou-de-carro")
        // depois de soltar, o espaço aberto no outro carro fecha: as paradas ficam encostadas
        val (a, b, d) = listOf(2, 0, 3).map { linha(it).fetchSemanticsNode() }
        assertEquals(a.positionInWindow.y + a.size.height, b.positionInWindow.y, 1f); assertEquals(b.positionInWindow.y + b.size.height, d.positionInWindow.y, 1f)
        val c = carrosGravados()
        assertEquals("$c", 1, c[1]!!.size); assertEquals("$c", 3, c[2]!!.size)
        assertTrue("entrou antes da última: $c", c[1]!!.single() == nomes[1] && c[2] == listOf(nomes[2], nomes[0], nomes[3]))
        tocar("Voltar à melhor ordem"); esperar("voltou") { ajustes.ordemManual == "" }
    }

    @Test fun trocaDeCarroPeloLeitorDeTela() {
        doisCarros(); acao(0, "Levar para o carro 2"); esperar("gravou") { carrosGravados()[2]?.size == 3 }
        // a que sobrou não pode sair: o carro ficaria vazio
        val antes = ajustes.ordemManual
        acao(0, "Levar para o carro 2"); esperarTexto("ficaria sem nenhuma parada"); assertEquals(antes, ajustes.ordemManual)
    }

    @Test fun trocaDeCarroNaoPassaDaLotacao() {
        doisCarros(lugares = 2); acao(0, "Levar para o carro 2"); esperarTexto("ele está cheio"); assertEquals("", ajustes.ordemManual)
    }

    @Test fun trocaDeCarroRespeitaATrava() {
        doisCarros { if (it.nome == "Oeste 1" || it.nome == "Oeste 2") it.copy(trava = 1) else it }
        acao(0, "Levar para o carro 2"); esperarTexto("travada no carro 1"); assertEquals("", ajustes.ordemManual)
    }

    @Test fun trocaDeCarroVoltaDepoisDeFechar() {
        prepararCidade(); ajustes.modo = "partida"; ajustes.lotacao = 3; ajustes.carros = 2
        gravar(listOf(parada(-1, "Escola", 0.0, 0.0), parada(0, "A", -400.0, 0.0), parada(1, "B", -900.0, 100.0), parada(2, "C", 400.0, 0.0), parada(3, "D", 900.0, 100.0)))
        val ids = paradas().filter { !it.partida }.map { it.id }
        ajustes.resultadoEm = System.currentTimeMillis() - 60_000
        ajustes.ordemManual = "1:${ids[0]};2:${ids[2]},${ids[1]},${ids[3]}"
        abrir(); esperarTexto("Sua ordem"); assertEquals(listOf("C", "B", "D"), carrosGravados()[2])
    }

    @Test fun trocaGravadaQueNaoCabeMaisEIgnorada() {
        prepararCidade(); ajustes.modo = "partida"; ajustes.lotacao = 2; ajustes.carros = 2
        gravar(listOf(parada(-1, "Escola", 0.0, 0.0), parada(0, "A", -400.0, 0.0), parada(1, "B", -900.0, 100.0), parada(2, "C", 400.0, 0.0), parada(3, "D", 900.0, 100.0)))
        val ids = paradas().filter { !it.partida }.map { it.id }
        ajustes.resultadoEm = System.currentTimeMillis() - 60_000
        ajustes.ordemManual = "1:${ids[0]};2:${ids[2]},${ids[1]},${ids[3]}"
        abrir(); esperarTexto("Distância total"); assertTrue(!existe("Sua ordem"))
    }

    @Test fun lugarDeEntradaNoOutroCarro() {
        val h = intArrayOf(100, 60, 100)
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 3), listOf(-500f, 49f, 51f, 129f, 131f, 209f, 211f, 900f).map { io.github.andrexagris.rotas.ui.lugarDeEntrada(h, it) })
    }

    @Test fun destinoDoArrasto() {
        val h = intArrayOf(100, 60, 100, 100)
        assertEquals(0, destinoDoArrasto(h, 0, 0f)); assertEquals(1, destinoDoArrasto(h, 0, 40f)); assertEquals(3, destinoDoArrasto(h, 0, 260f))
        assertEquals(0, destinoDoArrasto(h, 3, -260f)); assertEquals(2, destinoDoArrasto(h, 3, -90f)); assertEquals(3, destinoDoArrasto(h, 3, 0f))
        assertEquals(0, destinoDoArrasto(intArrayOf(50), 0, 0f))
    }

    @Test fun salvarEUsarGrupo() {
        entrega(3); tocarAcao("Ajustar a volta"); tocar("Salvar como grupo")
        tocar("Salvar"); esperarTexto("Dê um nome ao grupo")
        digitar("Nome do grupo", "Segunda"); foto("50-salvar-grupo"); tocar("Salvar")
        esperar("gravado") { grupos().size == 1 }
        assertEquals(listOf("P0", "P1", "P2"), grupos().single().paradas.map { it.nome })
        tocar("Lugares"); esperarTexto("Grupos de paradas"); esperarTexto("3 paradas"); foto("51-lugares-grupos")
        // com a mesma lista, não há o que juntar: só trocar
        tocar("Segunda", parte = true); tocar("Usar na lista"); esperarTexto("Trocar a lista"); assertTrue(!existe("Juntar"))
        tocar("Trocar a lista", parte = true); esperar("no início") { existe("Calcular") }
        assertEquals(listOf("Loja", "P0", "P1", "P2"), paradas().map { it.nome })
    }

    private fun grupoCom(vararg nomes: String): GrupoSalvo {
        runBlocking { banco.grupos().gravar("Amigos", nomes.mapIndexed { i, n -> parada(i, n, -300.0 - i * 200, 100.0, "Rua $n, 1", pessoas = i + 1).let { io.github.andrexagris.rotas.dados.ParadaGrupo(grupoId = 0, ordem = i, nome = it.nome, lat = it.lat, lon = it.lon, endereco = it.endereco, pessoas = it.pessoas) } }) }
        return grupos().single()
    }

    @Test fun juntarTrocarEDesfazer() {
        entrega(2); grupoCom("Ana", "Bia"); esperarTexto("P0")
        tocar("Adicionar parada", parte = true); esperarTexto("Grupos de paradas"); foto("52-busca-grupos")
        tocar("Amigos", parte = true); tocar("Juntar", parte = true)
        esperar("juntou") { paradas().map { it.nome } == listOf("Loja", "P0", "P1", "Ana", "Bia") }
        assertEquals(2, paradas().last().pessoas)
        tocar("Desfazer"); esperar("desfez") { paradas().map { it.nome } == listOf("Loja", "P0", "P1") }
        tocar("Lugares"); tocar("Amigos", parte = true); tocar("Usar na lista"); tocar("Trocar a lista", parte = true)
        esperar("trocou") { paradas().map { it.nome } == listOf("Loja", "Ana", "Bia") }
        tocar("Desfazer"); esperar("desfez") { paradas().map { it.nome } == listOf("Loja", "P0", "P1") }
    }

    @Test fun renomearEApagarGrupo() {
        entrega(1); grupoCom("Ana"); tocar("Lugares"); tocar("Amigos", parte = true); tocar("Renomear")
        tela.onAllNodes(hasSetTextAction()).onFirst().performTextClearance(); digitar("Nome", "Família"); tocar("Salvar")
        esperar("renomeou") { grupos().single().nome == "Família" }
        tocar("Família", parte = true); tocar("Apagar"); esperar("apagou") { grupos().isEmpty() }
        tocar("Desfazer"); esperar("voltou") { grupos().singleOrNull()?.paradas?.single()?.nome == "Ana" }
    }

    @Test fun grupoNaoPassaDoLimite() {
        entrega(39); grupoCom("Ana", "Bia"); tocar("Lugares"); tocar("Amigos", parte = true); tocar("Usar na lista"); tocar("Juntar", parte = true)
        esperarTexto("O máximo é 40"); assertEquals(40, paradas().size)
    }

    @Test fun colarListaConferirECorrigir() {
        entrega(1); tocar("Adicionar parada", parte = true); tocar("Colar uma lista", parte = true)
        esperarTexto("Um endereço por linha"); foto("53-colar")
        digitar("Endereços", "1) Rua Blumenau, 500\n\nRua São Paulo 1200\nxyzwk qqq 12\n")
        foto("53b-colar-texto"); tocar("Procurar endereços"); esperarTexto("Conferir os endereços"); esperarTexto("não encontrado"); foto("54-conferir")
        tocarAcao("Corrigir"); esperarTexto("Marcar no mapa"); tocar("Voltar", parte = true)
        tocar("Não encontrado", parte = true); esperarTexto("Corrigir endereço")
        tela.onAllNodes(hasSetTextAction()).onFirst().performTextClearance(); digitar("Rua e número", "palmeiras 300")
        esperar("rua") { existe("Palmeiras, 300") }; foto("55-corrigir"); tocar("Palmeiras, 300", parte = true)
        tocar("Adicionar 3 paradas"); esperar("gravou") { paradas().size == 5 }
        assertEquals(listOf(-1, 0, 1, 2, 3), paradas().map { it.ordem })
        assertTrue(paradas().last().endereco, "Palmeiras" in paradas().last().endereco)
        esperarTexto("3 paradas adicionadas")
    }

    @Test fun colarListaMarcandoNoMapaETirandoLinha() {
        entrega(1); tocar("Adicionar parada", parte = true); tocar("Colar uma lista", parte = true)
        digitar("Endereços", "zzzz 1\nyyyy 2"); tocar("Procurar endereços"); esperarTexto("2 não encontrados")
        tocar("Tirar da lista: yyyy 2"); tocar("Não encontrado", parte = true); tocar("Marcar no mapa", parte = true)
        tela.onNode(androidx.compose.ui.test.hasContentDescription("Mapa para marcar o endereço", substring = true)).performTouchInput { down(center); up() }
        tela.mainClock.advanceTimeBy(500); esperarTexto("Usar este ponto"); foto("56-marcar"); tocar("Usar este ponto")
        tocar("Adicionar 1 parada"); esperar("gravou") { paradas().size == 3 }
    }

    @Test fun colarListaGrandeDemaisExplica() {
        entrega(30); tocarAcao("Abrir ou recolher a lista"); tocar("Adicionar parada", parte = true); tocar("Colar uma lista", parte = true)
        digitar("Endereços", (1..11).joinToString("\n") { "Rua Blumenau, $it" }); tocar("Procurar endereços"); esperarTexto("só cabem mais 10")
    }

    @Test fun resumoComVolta() {
        val p = Parada(9, -1, "Loja", 0.0, 0.0, "Rua L, 1")
        val s = io.github.andrexagris.rotas.nucleo.Solucao(listOf(io.github.andrexagris.rotas.nucleo.RotaCarro(1, listOf(0), 2000.0)), 2000.0)
        val c = Calculo(p, listOf(Parada(1, 0, "A", 0.0, 0.0, "Rua A, 1")), io.github.andrexagris.rotas.nucleo.Resultado(listOf(s), true), emptyList(), Modo.Entrega, volta = true)
        assertTrue(resumo("Joinville", c, s).contains("1. A (Rua A, 1)\nVolta à partida"))
    }
}
