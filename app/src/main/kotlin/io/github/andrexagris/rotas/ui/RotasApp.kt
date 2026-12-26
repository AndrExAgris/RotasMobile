package io.github.andrexagris.rotas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.andrexagris.opendesign.OdBarraInferior
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdDestino
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.rememberOdToasts
import io.github.andrexagris.rotas.Modelo
import io.github.andrexagris.rotas.Preparo

@Composable
fun RotasApp(prefs: OdPreferencias, aoMudarAparencia: (OdPreferencias) -> Unit) {
    val modelo: Modelo = viewModel()
    val toasts = rememberOdToasts()
    val cidades by modelo.cidades.collectAsState()
    val aberta by modelo.aberta.collectAsState()
    val abrindo by modelo.abrindo.collectAsState()
    val erroAbrir by modelo.erroAbrir.collectAsState()
    val preparo by modelo.preparo.collectAsState()
    val vendoPreparo by modelo.vendoPreparo.collectAsState()
    val avisoPronta by modelo.avisoPronta.collectAsState()
    val calculo by modelo.calculo.collectAsState()

    var aba by rememberSaveable { mutableStateOf("inicio") }
    var objetivoChave by rememberSaveable { mutableStateOf<String?>(null) }
    val verResultado by modelo.vendoResultado.collectAsState()
    var novaCidade by rememberSaveable { mutableStateOf(false) }
    val todas by modelo.paradasTodas.collectAsState()
    val lugares by modelo.lugares.collectAsState()
    val config by modelo.config.collectAsState()
    /** Escolha do tipo de cálculo: "novo" (lista vazia ou cálculo novo), "trocar" ou null. */
    var escolhaModo by rememberSaveable { mutableStateOf<String?>(null) }
    var conferiuLista by rememberSaveable { mutableStateOf(false) }
    // ao abrir o app com a lista vazia, começa pela escolha do tipo
    LaunchedEffect(todas) {
        val t = todas ?: return@LaunchedEffect
        if (!conferiuLista) { conferiuLista = true; if (t.isEmpty()) escolhaModo = "novo" }
    }

    // ao terminar a preparação, volta para o Início
    LaunchedEffect(aberta?.salva?.id) { if (aberta != null) { novaCidade = false; aba = "inicio" } }

    // a cidade ficou pronta (ou deu erro) com a pessoa em outra tela
    LaunchedEffect(avisoPronta) {
        val c = avisoPronta ?: return@LaunchedEffect
        if (aberta?.salva?.id == c.id) toasts.mostrar("Mapa de ${c.nome} atualizado.")
        else toasts.mostrar("Mapa de ${c.nome} pronto.", acao = "Usar agora", aoAgir = { modelo.abrir(c) })
        modelo.vistoAviso()
    }
    LaunchedEffect(preparo is Preparo.Erro) {
        val e = preparo as? Preparo.Erro ?: return@LaunchedEffect
        if (!vendoPreparo) toasts.mostrar("Não foi possível preparar ${e.nome}.", OdTipoToast.Erro, acao = "Ver", aoAgir = { modelo.verPreparo(true) })
    }

    val barra = @Composable {
        OdBarraInferior(
            listOf(
                OdDestino("lugares", "Lugares", OdIcones.Estrela, OdIcones.EstrelaCheia),
                OdDestino("inicio", "Início", OdIcones.Inicio, OdIcones.InicioCheio),
                OdDestino("mais", "Configurações", OdIcones.Configuracoes, OdIcones.ConfiguracoesCheio),
            ),
            aba, { aba = it },
        )
    }

    val lista = cidades ?: return // ainda lendo o banco
    val p = preparo
    val ab = aberta
    val obj = remember(objetivoChave, todas != null, lugares.isNotEmpty()) { Objetivo.de(objetivoChave, todas.orEmpty(), lugares) }
    val calc = calculo
    when {
        p != null && (vendoPreparo || lista.isEmpty()) -> TelaPreparo(p, modelo, toasts, podeSair = ab != null) { novaCidade = false; modelo.verPreparo(false) }
        lista.isEmpty() || novaCidade -> TelaCidade(modelo, toasts, primeira = lista.isEmpty(), aoVoltar = { novaCidade = false })
        obj == Objetivo.VariasParadas && ab != null -> ColarLista(modelo, ab, toasts) { objetivoChave = null }
        obj != null && ab != null -> FluxoLocal(obj, modelo, ab, toasts, aoColarLista = { objetivoChave = Objetivo.VariasParadas.chave }) { objetivoChave = null }
        verResultado && calc != null && ab != null -> {
            BackHandler { modelo.fecharResultado() }
            TelaResultado(modelo, ab, calc, toasts) { modelo.fecharResultado() }
        }
        else -> {
            BackHandler(enabled = aba != "inicio") { aba = "inicio" }
            when (aba) {
                "mais" -> TelaConfiguracoes(modelo, prefs, aoMudarAparencia, toasts, barra, aoNovaCidade = { novaCidade = true })
                "lugares" -> TelaLugares(modelo, ab != null, toasts, barra, aoUsarGrupo = { aba = "inicio"; escolhaModo = null }) { objetivoChave = it.chave }
                else -> if (ab != null && escolhaModo != null) {
                    val trocando = escolhaModo == "trocar"
                    if (trocando) BackHandler { escolhaModo = null }
                    TelaModo(
                        if (trocando) config.modo else null, toasts, barra,
                        aoVoltar = if (trocando) ({ escolhaModo = null }) else null,
                        ultimo = modelo.ultimoModo,
                    ) { m -> modelo.mudarConfig(config.copy(modo = m)); escolhaModo = null }
                } else if (ab != null) {
                    TelaInicio(
                        modelo, ab, toasts, barra, aoEscolher = { objetivoChave = it.chave }, aoVerResultado = { modelo.abrirResultado() },
                        aoNovoCalculo = { escolhaModo = "novo" }, aoDesfazerNovo = { escolhaModo = null }, aoTrocarModo = { escolhaModo = "trocar" }, aoVerGrupos = { aba = "lugares" },
                    )
                } else OdTelaApp("Rotas", toasts = toasts, barraInferior = barra) { padding ->
                    Column(
                        Modifier.fillMaxSize().padding(padding).padding(OdEspacos.e5),
                        verticalArrangement = Arrangement.spacedBy(OdEspacos.e4, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val erro = erroAbrir
                        if (erro != null) {
                            Text(erro, style = OdTema.tipografia.bodyLg)
                            OdBotao("Ir para as Configurações", { aba = "mais" }, tipo = OdTipoBotao.Primario)
                        } else if (abrindo) {
                            CircularProgressIndicator(color = OdTema.cores.primaria.cor)
                            Text("Abrindo o mapa…", style = OdTema.tipografia.bodyLg)
                        } else {
                            Text("Escolha a cidade em uso nas Configurações.", style = OdTema.tipografia.bodyLg)
                            OdBotao("Ir para as Configurações", { aba = "mais" }, tipo = OdTipoBotao.Primario)
                        }
                    }
                }
            }
        }
    }
}
