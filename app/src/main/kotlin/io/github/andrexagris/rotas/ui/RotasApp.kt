package io.github.andrexagris.rotas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.andrexagris.opendesign.OdBarraInferior
import io.github.andrexagris.opendesign.OdDestino
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdVazio
import io.github.andrexagris.opendesign.rememberOdToasts

@Composable
fun RotasApp(prefs: OdPreferencias, aoMudarAparencia: (OdPreferencias) -> Unit) {
    var aba by rememberSaveable { mutableStateOf("inicio") }
    val toasts = rememberOdToasts()
    BackHandler(enabled = aba != "inicio") { aba = "inicio" }
    val barra = @Composable {
        OdBarraInferior(
            listOf(
                OdDestino("inicio", "Início", OdIcones.Inicio, OdIcones.InicioCheio),
                OdDestino("lugares", "Lugares", OdIcones.Estrela, OdIcones.EstrelaCheia),
                OdDestino("mais", "Mais", OdIcones.Configuracoes, OdIcones.ConfiguracoesCheio),
            ),
            aba, { aba = it },
        )
    }
    when (aba) {
        "mais" -> TelaConfiguracoes(prefs, aoMudarAparencia, toasts, barra)
        "lugares" -> OdTelaApp("Lugares salvos", toasts = toasts, barraInferior = barra) {
            OdVazio(OdIcones.Estrela, "Nenhum lugar salvo", "Salve uma parada para usá-la de novo com um toque.")
        }
        else -> OdTelaApp("Rotas", toasts = toasts, barraInferior = barra) {
            OdVazio(OdIcones.Inicio, "Rotas", "Em construção.")
        }
    }
}
