package io.github.andrexagris.rotas

import io.github.andrexagris.rotas.rede.DownloadOverpass
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** O app do começo ao fim, como quem acabou de instalar: cidade, tipo, partida, lista colada, ordem, grupo e resultado. */
class JornadaTest : BaseTelas() {
    @After fun devolver() { Preparador.baixar = { a, f, av -> DownloadOverpass.baixar(a, f, aoAvancar = av) } }

    @Test fun primeiraEntrega() {
        Preparador.baixar = { _, f, _ -> f.writeText(CidadeInventada.json()) }
        abrir(); esperarTexto("Bem-vindo")
        // a busca da cidade usa a internet; daqui para a frente é tudo de verdade
        Preparador.de(app).iniciar(PedidoPreparo("Joinville", "Santa Catarina", 296650, -26.4, -49.0, -26.2, -48.8, -26.3045, -48.8487, false))
        esperarTexto("Que tipo de rota?"); tocar("Entrega", parte = true)
        tocar("Escolher ponto de partida", parte = true)
        digitar("Rua e número", "blumenau 500"); esperar("rua") { existe("Blumenau, 500") }; tocar("Blumenau, 500", parte = true)
        esperarTexto("rraste o pino"); digitar("Nome", "Loja"); foto("90-partida"); tocar("Usar como partida", parte = true)
        tocar("Adicionar parada", parte = true); tocar("Colar uma lista", parte = true)
        digitar("Endereços", "Rua São Paulo, 1200\nRua João Colin 800\nRua do Príncipe, 300\nAvenida Getúlio Vargas, 900"); tocar("Procurar endereços")
        esperarTexto("Conferir os endereços"); foto("91-conferir"); tocar("Adicionar 4 paradas")
        tocarAcao("Ajustar a volta"); tocar("Voltar ao ponto de partida", parte = true); esperarTexto("com volta")
        tocar("Salvar como grupo"); digitar("Nome do grupo", "Clientes"); tocar("Salvar")
        esperar("grupo") { runBlocking { banco.grupos().lista() }.size == 1 }
        tocar("Calcular"); esperarTexto("4 paradas e a volta à partida"); foto("92-resultado")
        repeat(4) { tocar("Copiar parada ${it + 1}") }; tocar("Copiar volta"); esperarTexto("Todos os endereços foram copiados")
        tocar("Voltar para a lista", parte = true); esperarTexto("Calcular")
        assertEquals(5, runBlocking { banco.paradas().lista() }.size)
    }
}
