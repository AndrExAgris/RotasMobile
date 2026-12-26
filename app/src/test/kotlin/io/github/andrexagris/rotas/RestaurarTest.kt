package io.github.andrexagris.rotas

import androidx.compose.ui.test.junit4.StateRestorationTester
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OpenDesignTema
import io.github.andrexagris.rotas.ui.RotasApp
import org.junit.Assert.assertTrue
import org.junit.Test

/** Girar a tela no meio: o que a pessoa já fez continua lá. */
class RestaurarTest : BaseTelas() {
    private val girar by lazy { StateRestorationTester(tela) }
    private fun comecar(n: Int) {
        prepararCidade(); ajustes.modo = "entrega"
        gravar(listOf(parada(-1, "Loja", 0.0, 0.0)) + (0 until n).map { parada(it, "P$it", 300.0 + it * 160, 200.0) })
        girar.setContent { OpenDesignTema(OdPreferencias()) { RotasApp(OdPreferencias(), aoMudarAparencia = {}) } }
        esperarTexto("Calcular")
    }

    @Test fun listaColada() {
        comecar(1); tocar("Adicionar parada", parte = true); tocar("Colar uma lista", parte = true)
        digitar("Endereços", "Rua Blumenau, 500\nzzzz 9"); girar.emulateSavedInstanceStateRestore(); esperarTexto("zzzz 9")
        tocar("Procurar endereços"); esperarTexto("1 não encontrado")
        girar.emulateSavedInstanceStateRestore(); esperarTexto("1 não encontrado")
        tocar("Não encontrado", parte = true); tocar("Marcar no mapa", parte = true)
        girar.emulateSavedInstanceStateRestore(); esperarTexto("Toque no mapa onde fica")
    }

    @Test fun partesDoMapsENomeDoGrupo() {
        comecar(9); tocarAcao("Ajustar a volta"); tocar("Salvar como grupo"); digitar("Nome do grupo", "Segunda")
        girar.emulateSavedInstanceStateRestore(); esperarTexto("Segunda"); tocar("Salvar")
        esperar("aviso sumir") { !existe("salvo em Lugares") }
        tocar("Calcular"); esperarTexto("Distância total"); tocar("Google Maps", parte = true); tocar("Parte 1", parte = true); esperarTexto("já aberta")
        girar.emulateSavedInstanceStateRestore(); esperarTexto("já aberta"); assertTrue(existe("Parte 2"))
    }
}
