package io.github.andrexagris.rotas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.andrexagris.opendesign.OdConteudoAparencia
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdGrupoConfig
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdLinhaAparencia
import io.github.andrexagris.opendesign.OdLinhaValor
import io.github.andrexagris.opendesign.OdMedidas
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.rotas.BuildConfig

@Composable
fun TelaConfiguracoes(prefs: OdPreferencias, aoMudar: (OdPreferencias) -> Unit, toasts: OdToasts, barra: @Composable () -> Unit) {
    var subtela by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = subtela != null) { subtela = null }
    val titulo = when (subtela) { "aparencia" -> "Aparência"; "sobre" -> "Sobre o Rotas"; else -> "Configurações" }
    OdTelaApp(titulo, aoVoltar = subtela?.let { { subtela = null } }, toasts = toasts, barraInferior = barra) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)
                .padding(PaddingValues(horizontal = OdMedidas.gradeMargemCompacta, vertical = OdEspacos.e4)),
            verticalArrangement = Arrangement.spacedBy(OdEspacos.e5),
        ) {
            when (subtela) {
                "aparencia" -> OdConteudoAparencia(prefs, aoMudar, toasts)
                "sobre" -> ConteudoSobre()
                else -> {
                    OdGrupoConfig(null) { OdLinhaAparencia(prefs) { subtela = "aparencia" } }
                    OdGrupoConfig(null) { OdLinhaValor("Sobre o Rotas", BuildConfig.VERSION_NAME, { subtela = "sobre" }, icone = OdIcones.Info) }
                }
            }
        }
    }
}
