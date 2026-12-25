package io.github.andrexagris.rotas

import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Celular pequeno com letra grande: tudo que é preciso para calcular e copiar continua ao alcance. */
@Config(qualifiers = "w320dp-h640dp-xhdpi")
class TelaPequenaTest : BaseTelas() {
    private fun comLista(paradas: Int = 4) {
        RuntimeEnvironment.setFontScale(1.3f)
        prepararCidade(); ajustes.modo = "partida"; ajustes.lotacao = 4; ajustes.carros = 2
        gravar(
            listOf(parada(-1, "UDESC", 0.0, 900.0, "Rua Paulo Malschitzki, 200 - Zona Industrial Norte")) +
                (0 until paradas).map { parada(it, if (it % 2 == 0) "Casa do João $it" else "", 700.0 - it * 400, 500.0 - it * 300) },
            listOf(lugar("Casa da Maria", -600.0, 300.0, "Rua Otto Boehm, 48 - América")),
        )
        abrir(); esperarTexto("Mesma partida")
    }

    @Test fun calcularECopiar() {
        comLista(); foto("30-pequena-lista")
        tocar("Calcular"); esperarTexto("Distância total"); foto("31-pequena-resultado")
        tocar("Copiar carro 1, parada 1"); esperarTexto("Copiado:")
    }

    @Test fun adicionar() {
        comLista(); tocar("Adicionar parada", parte = true); esperarTexto("Lugares salvos"); foto("32-pequena-nova")
        digitar("Rua e número", "blumenau 500"); esperar("rua") { existe("Blumenau, 500") }; tocar("Blumenau, 500", parte = true)
        esperarTexto("rraste o pino"); digitar("Nome", "Padaria"); foto("33-pequena-pino")
        tocar("Adicionar parada"); esperar("voltou") { existe("Calcular") }
    }
}
