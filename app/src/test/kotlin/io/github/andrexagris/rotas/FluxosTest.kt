package io.github.andrexagris.rotas

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** O que a pessoa faz de ponta a ponta, tocando na tela. */
class FluxosTest : BaseTelas() {
    private fun paradas() = runBlocking { banco.paradas().lista() }

    private fun comLugares() {
        prepararCidade()
        gravar(
            listOf(parada(-1, "UDESC", 0.0, 900.0)),
            listOf(lugar("Casa da Maria", -600.0, 300.0, "Rua Otto Boehm, 48"), lugar("Casa do João", 700.0, 500.0, "Rua Iririú, 1250")),
        )
        ajustes.modo = "partida"
        abrir()
    }

    @Test fun lugaresSalvosEntramESaemComUmToque() {
        comLugares()
        tocar("Adicionar parada", parte = true)
        tocar("Casa da Maria", parte = true); esperar("1 parada") { paradas().count { !it.partida } == 1 }
        tocar("Casa do João", parte = true); esperar("2 paradas") { paradas().count { !it.partida } == 2 }
        esperarTexto("Pronto: 2 paradas")
        tocar("Casa da Maria", parte = true); esperar("tirou") { paradas().count { !it.partida } == 1 }
        tocar("Pronto", parte = true)
        esperarTexto("UDESC")
        assertEquals(listOf("Casa do João"), paradas().filter { !it.partida }.map { it.nome })
    }

    @Test fun enderecoComNumeroVaiDiretoAoPino() {
        comLugares()
        tocar("Adicionar parada", parte = true)
        digitar("Rua e número", "blumenau 500")
        esperar("resultado") { existe("Blumenau, 500") }
        tocar("Blumenau, 500", parte = true)
        esperarTexto("rraste o pino")
        digitar("Nome", "Padaria")
        tocar("Salvar nos lugares", parte = true)
        tocar("Adicionar parada")
        esperar("gravada") { paradas().any { it.nome == "Padaria" } }
        assertTrue(paradas().first { it.nome == "Padaria" }.endereco.contains("Blumenau"))
        esperar("lugar salvo") { runBlocking { banco.lugares().lista() }.any { it.nome == "Padaria" } }
    }

    @Test fun novoCalculoRecomecaTudoEDesfazVolta() {
        prepararCidade()
        gravar(listOf(parada(-1, "UDESC", 0.0, 900.0), parada(0, "João", 700.0, 500.0), parada(1, "Maria", -600.0, 300.0)))
        ajustes.modo = "partida"; ajustes.lotacao = 2; ajustes.carros = 2
        abrir(); esperarTexto("2 carros")
        tocar("Novo cálculo", parte = true); tocar("Começar")
        esperarTexto("Que tipo de rota?")
        assertEquals(0 to 0, ajustes.lotacao to ajustes.carros)
        tocar("Desfazer")
        esperarTexto("2 carros"); esperarTexto("UDESC")
        assertEquals(3, paradas().size)
        assertEquals(2 to 2, ajustes.lotacao to ajustes.carros)
    }

    @Test fun oBotaoPrincipalMostraOProximoPasso() {
        prepararCidade(); ajustes.modo = "partida"
        gravar(listOf(parada(-1, "UDESC", 0.0, 900.0)))
        abrir(); esperarTexto("UDESC")
        assertTrue(existe("Adicionar parada")); assertTrue(!existe("Calcular"))
    }

    @Test fun segurarNoMapaMarcaUmaParada() {
        prepararCidade(); ajustes.modo = "partida"
        gravar(listOf(parada(-1, "UDESC", 0.0, 900.0)))
        abrir(); esperarTexto("UDESC")
        tela.onNode(hasContentDescription("Mapa de Joinville", substring = true)).performTouchInput { longClick(percentOffset(0.6f, 0.2f)) }
        esperarTexto("Nova parada"); esperarTexto("rraste o pino")
        tocar("Adicionar parada")
        esperar("gravada") { paradas().size == 2 }
    }

    @Test fun avisaAntesDeCalcularQueOGrupoNaoCabe() {
        prepararCidade(); ajustes.modo = "partida"; ajustes.lotacao = 4; ajustes.carros = 2
        gravar(listOf(parada(-1, "UDESC", 0.0, 900.0), parada(0, "A", 700.0, 500.0, pessoas = 3), parada(1, "B", -600.0, 300.0, pessoas = 3), parada(2, "C", 300.0, -300.0, pessoas = 2)))
        abrir(); esperarTexto("Não dá para dividir em 2 carros")
        foto("17-aviso")
        tocarAcao("Ajustar carros e lugares"); esperarTexto("Lugares por carro"); foto("18-carros")
    }

    @Test fun travas() {
        prepararCidade(); ajustes.modo = "partida"; ajustes.lotacao = 4; ajustes.carros = 2
        gravar(listOf(parada(-1, "UDESC", 0.0, 900.0), parada(0, "A", 700.0, 500.0, trava = 3), parada(1, "B", -600.0, 300.0, ultima = true), parada(2, "C", 300.0, -300.0)))
        abrir(); esperarTexto("travada num carro que não existe mais")
        tocarAcao("Abrir ou recolher a lista"); tocarAcao("Parada 1: A"); esperarTexto("travada no carro 3")
        foto("19-trava")
        tocar("Fechar os detalhes", parte = true)
        tocarAcao("Ajustar carros e lugares"); tocar("Soltar as 2 travas")
        esperar("soltas") { paradas().none { it.trava > 0 || it.ultima } }
        tocar("Desfazer")
        esperar("de volta") { paradas().first { it.nome == "A" }.trava == 3 && paradas().first { it.nome == "B" }.ultima }
    }

    @Test fun travarNoResultadoRecalculaNaHora() {
        prepararCidade(); ajustes.modo = "partida"; ajustes.lotacao = 4; ajustes.carros = 2
        gravar(listOf(parada(-1, "UDESC", 0.0, 900.0), parada(0, "A", 700.0, 500.0), parada(1, "B", 800.0, 300.0), parada(2, "C", -900.0, -300.0)))
        abrir(); tocar("Calcular"); esperarTexto("Distância total")
        // qual parada vem primeiro depende do mapa usado no teste
        tocarAcao(if (tela.onAllNodes(hasText("1") and hasText("B")).fetchSemanticsNodes(false).isNotEmpty()) "Parada 1: B" else "Parada 1: A")
        tocar("Travar como última parada", parte = true)
        esperar("trava gravada") { paradas().count { it.ultima } == 1 }
        esperarTexto("Travar como última parada")
        assertTrue(!existe("Recalcular"))
    }

    private fun resultado(modo: String) {
        prepararCidade(); ajustes.modo = modo; ajustes.lotacao = 4; ajustes.carros = 2
        gravar(listOf(
            parada(-1, "UDESC", 0.0, 900.0, "Rua Paulo Malschitzki, 200"), parada(0, "A", 700.0, 500.0, "Rua A, 1"),
            parada(1, "B", 800.0, 300.0, "Rua B, 2"), parada(2, "C", -900.0, -300.0, "Rua C, 3"),
        ))
        abrir(); tocar("Calcular"); esperarTexto("Distância total")
    }

    @Test fun copiarUmPorUmNoMesmoBotao() {
        resultado("destino")
        val copiados = ArrayList<String>()
        repeat(5) { tocar("Copiar carro", parte = true); copiados.add(copiado()!!) }
        // cada carro termina no destino, que também precisa ir para o Uber
        assertEquals("Rua Paulo Malschitzki, 200, Joinville", copiados.last())
        assertEquals(2, copiados.count { it.startsWith("Rua Paulo") })
        assertEquals(setOf("Rua A, 1, Joinville", "Rua B, 2, Joinville", "Rua C, 3, Joinville"), copiados.filter { !it.startsWith("Rua Paulo") }.toSet())
        esperarTexto("Todos os endereços foram copiados")
        assertTrue(!existe("Copiar carro"))
    }

    @Test fun umCarroEmDestaque() {
        resultado("partida")
        tocar("Carro 1"); esperarTexto("Só este carro no mapa"); foto("20-foco")
        tocar("Copiar carro 1, parada 1"); foto("21-copiada")
    }

    /** Copiou, foi para o Uber e o Android fechou o Rotas: ao abrir de novo, está tudo como estava. */
    @Test fun voltarDoUberRetomaOResultado() {
        prepararCidade(); ajustes.modo = "partida"; ajustes.lotacao = 4; ajustes.carros = 2
        gravar(listOf(parada(-1, "UDESC", 0.0, 900.0), parada(0, "A", 700.0, 500.0), parada(1, "B", 800.0, 300.0), parada(2, "C", -900.0, -300.0)))
        ajustes.resultadoEm = System.currentTimeMillis() - 60_000; ajustes.alternativa = 1
        ajustes.copiadas = setOf(paradas().first { it.nome == "C" }.id)
        abrir(); esperarTexto("Distância total"); esperarTexto("Copiar carro 1, parada 1")
        tocarAcao("Abrir ou recolher a lista"); esperarTexto("copiada")
        assertEquals(1, ajustes.alternativa)
        assertEquals(1, ajustes.copiadas.size)
        tocar("Voltar para a lista", parte = true); esperarTexto("Calcular")
        assertEquals(0L, ajustes.resultadoEm)
    }
}
