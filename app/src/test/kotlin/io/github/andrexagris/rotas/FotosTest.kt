package io.github.andrexagris.rotas

import org.junit.Test

/** Uma imagem de cada tela (com -Pfotos=<pasta>); sem a opção, confere que todas abrem e desenham. */
class FotosTest : BaseTelas() {

    private fun amigos(modo: String = "partida") {
        prepararCidade()
        gravar(
            listOf(
                parada(-1, "UDESC", -300.0, 1900.0, "Rua Paulo Malschitzki, 200 - Zona Industrial Norte"),
                parada(0, "Casa do João", 1500.0, 900.0, "Rua Iririú, 1250 - Iririú"),
                parada(1, "Casa da Maria", -1400.0, 500.0, "Rua Otto Boehm, 48 - América"),
                parada(2, "", 700.0, -1100.0, "Rua Inácio Bastos, 610 - Bucarein"),
                parada(3, "Pedro e Ana", 1900.0, -300.0, "Rua Albano Schmidt, 3333 - Boa Vista", pessoas = 2),
                parada(4, "Trabalho da Carla", -1100.0, -1500.0, "Rua São Paulo, 1777 - Floresta"),
            ),
            listOf(
                lugar("Casa da Maria", -1400.0, 500.0, "Rua Otto Boehm, 48 - América"), lugar("Casa do João", 1500.0, 900.0, "Rua Iririú, 1250 - Iririú"),
                lugar("UDESC", -300.0, 1900.0, "Rua Paulo Malschitzki, 200 - Zona Industrial Norte"),
            ),
        )
        ajustes.modo = modo
        abrir()
        esperarTexto("Casa do João")
    }

    @Test fun bemVindo() { abrir(); esperarTexto("Bem-vindo"); foto("01-bem-vindo") }

    @Test fun listaVazia() {
        prepararCidade(); abrir(); esperarTexto("Que tipo de rota?"); foto("02-modo")
        tocar("Mesma partida", parte = true); esperarTexto("Escolher ponto de partida"); foto("03-inicio-vazio")
    }

    @Test fun listaEResultado() {
        amigos(); foto("04-inicio")
        tocarAcao("Abrir ou recolher a lista"); foto("05-inicio-aberta")
        tocar("Calcular"); esperarTexto("Distância total"); foto("06-resultado")
        tocarAcao("Abrir ou recolher a lista"); foto("07-resultado-aberta")
    }

    @Test fun detalhes() {
        amigos(); tocar("Casa do João", parte = true); foto("08-detalhes")
        tocarAcao("Abrir ou recolher a lista"); foto("09-detalhes-aberta")
    }

    @Test fun destino() { amigos("destino"); esperarTexto("Mesmo destino"); tocar("Calcular"); esperarTexto("Distância total"); foto("10-destino") }

    @Test fun entrega() { amigos("entrega"); esperarTexto("Entrega"); foto("11-entrega"); tocar("Calcular"); esperarTexto("Distância total"); foto("12-entrega-resultado") }

    @Test fun novaParada() {
        amigos(); tocarAcao("Abrir ou recolher a lista"); tocar("Adicionar parada", parte = true); foto("13-nova-parada")
        digitar("Rua e número", "blumenau 500"); esperar("resultado") { existe("Rua Blumenau, 500") || existe("Avenida Blumenau, 500") }; foto("14-busca")
        tocar("Blumenau, 500", parte = true); esperarTexto("rraste o pino"); foto("14b-confirmar")
    }

    @Test fun lugaresEConfiguracoes() {
        amigos(); tocar("Lugares"); esperarTexto("Lugares salvos"); foto("15-lugares")
        tocar("Configurações"); esperarTexto("Cidades preparadas"); foto("16-configuracoes")
    }
}
