package io.github.andrexagris.rotas

import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.nucleo.Resultado
import io.github.andrexagris.rotas.nucleo.RotaCarro
import io.github.andrexagris.rotas.nucleo.Solucao
import io.github.andrexagris.rotas.ui.resumo
import org.junit.Assert.assertEquals
import org.junit.Test

class ResumoTest {
    private val sol = Solucao(listOf(RotaCarro(1, listOf(1, 0), 9500.0), RotaCarro(2, listOf(2), 5200.0)), 14700.0)
    private fun calculo(modo: Modo) = Calculo(
        Parada(9, -1, "UDESC", 0.0, 0.0, "Rua Paulo, 200"),
        listOf(Parada(1, 0, "João", 0.0, 0.0, "Rua Iririú, 1250"), Parada(2, 1, "", 0.0, 0.0, "Rua Inácio, 610", pessoas = 2), Parada(3, 2, "Maria", 0.0, 0.0, "Rua Otto, 48")),
        Resultado(listOf(sol), true), emptyList(), modo,
    )

    @Test fun mesmaPartida() = assertEquals(
        """
        Caronas saindo de UDESC, Joinville
        Partida: UDESC (Rua Paulo, 200)

        Carro 1 · 3 pessoas · 9,5 km
        1. Rua Inácio, 610 · 2 pessoas
        2. João (Rua Iririú, 1250)

        Carro 2 · 1 pessoa · 5,2 km
        1. Maria (Rua Otto, 48)

        Total: 14,7 km
        """.trimIndent(), resumo("Joinville", calculo(Modo.Partida), sol),
    )

    @Test fun soUmCarroNoMesmoDestino() = assertEquals(
        """
        Caronas para UDESC, Joinville

        Carro 2 · 1 pessoa · 5,2 km
        1. Maria (Rua Otto, 48)
        Destino: UDESC (Rua Paulo, 200)
        """.trimIndent(), resumo("Joinville", calculo(Modo.Destino), sol, carro = 2),
    )
}
