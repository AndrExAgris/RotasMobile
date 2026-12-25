package io.github.andrexagris.rotas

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
}
