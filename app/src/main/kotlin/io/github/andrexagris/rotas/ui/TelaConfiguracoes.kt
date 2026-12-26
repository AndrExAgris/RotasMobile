package io.github.andrexagris.rotas.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.andrexagris.opendesign.OdConteudoAparencia
import io.github.andrexagris.opendesign.OdDialogo
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdFolhaInferior
import io.github.andrexagris.opendesign.OdGrupoConfig
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdItemFolha
import io.github.andrexagris.opendesign.OdLinhaAcao
import io.github.andrexagris.opendesign.OdLinhaAparencia
import io.github.andrexagris.opendesign.OdLinhaConfig
import io.github.andrexagris.opendesign.OdLinhaContador
import io.github.andrexagris.opendesign.OdLinhaValor
import io.github.andrexagris.opendesign.OdMedidas
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.opendesign.odClicavel
import io.github.andrexagris.rotas.Backup
import io.github.andrexagris.rotas.BuildConfig
import io.github.andrexagris.rotas.Modelo
import io.github.andrexagris.rotas.Preparo
import io.github.andrexagris.rotas.dados.CidadeSalva
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.launch

@Composable
fun TelaConfiguracoes(
    modelo: Modelo,
    prefs: OdPreferencias,
    aoMudar: (OdPreferencias) -> Unit,
    toasts: OdToasts,
    barra: @Composable () -> Unit,
    aoNovaCidade: () -> Unit,
) {
    var subtela by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = subtela != null) { subtela = null }
    val cidades by modelo.cidades.collectAsState()
    val aberta by modelo.aberta.collectAsState()
    val cfg by modelo.config.collectAsState()
    val preparo by modelo.preparo.collectAsState()
    val preparar = rememberPreparar(modelo, toasts)
    val escopo = rememberCoroutineScope()
    var folha by remember { mutableStateOf<CidadeSalva?>(null) }
    var apagar by remember { mutableStateOf<CidadeSalva?>(null) }

    var backup by remember { mutableStateOf<Backup?>(null) }

    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) escopo.launch {
            try { modelo.exportar(uri); toasts.mostrar("Backup salvo.") } catch (e: Exception) { toasts.mostrar(e.message ?: "Não foi possível salvar o backup.", OdTipoToast.Erro) }
        }
    }
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) escopo.launch {
            try {
                val b = modelo.lerBackup(uri)
                // trocar a lista atual só com a pessoa sabendo
                if (b.paradas.isNotEmpty() && modelo.paradasTodas.value.orEmpty().isNotEmpty()) backup = b
                else toasts.mostrar(modelo.importar(b, comParadas = true))
            } catch (e: Exception) { toasts.mostrar(e.message ?: "Não foi possível ler o backup.", OdTipoToast.Erro) }
        }
    }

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
                    OdGrupoConfig("Cidades preparadas") {
                        cidades.orEmpty().forEach { c ->
                            val emUso = aberta?.salva?.id == c.id
                            OdLinhaConfig(
                                c.nome, Modifier.odClicavel({ folha = c }),
                                descricao = "${c.descricao.ifBlank { "Município" }} · ${megabytes(c.bytes)} · ${dataBr(c.preparadaEm)}",
                                icone = Icones.Mapa,
                            ) { if (emUso) Text("Em uso", style = OdTema.tipografia.uiPequeno, color = OdTema.cores.primaria.texto) }
                        }
                        val p = preparo
                        if (p != null) OdLinhaValor(
                            if (p is Preparo.Erro) "${p.nome}: o preparo falhou" else "Preparando ${p.nome}", p.parte?.let { "${(it * 100).toInt()}%" }, { modelo.verPreparo(true) },
                            descricao = p.texto, icone = if (p is Preparo.Erro) OdIcones.Erro else Icones.Baixar,
                        )
                        if (p == null || p is Preparo.Erro) OdLinhaAcao("Preparar outra cidade", aoNovaCidade, OdIcones.Somar)
                    }
                    OdGrupoConfig("Carros") {
                        Box(Modifier.padding(horizontal = OdEspacos.e4, vertical = OdEspacos.e2)) {
                            OdLinhaContador(
                                "Lotação padrão", cfg.lotacaoPadrao, { modelo.mudarConfig(cfg.copy(lotacaoPadrao = it, lotacao = 0)) },
                                descricao = "Em cada lista nova", icone = Icones.Pessoas, min = 1, max = 20, passoSegurar = 1,
                            )
                        }
                    }
                    OdGrupoConfig("Backup") {
                        OdLinhaAcao("Exportar backup", {
                            exportar.launch("rotas-backup-${SimpleDateFormat("yyyy-MM-dd", LOCALE_BR).format(Date())}.json")
                        }, Icones.Enviar, descricao = "Lugares, grupos, lista de paradas e ajustes")
                        OdLinhaAcao("Importar backup", { importar.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, Icones.Baixar, descricao = "Junta os lugares e os grupos aos que já existem")
                    }
                    OdGrupoConfig(null) { OdLinhaValor("Sobre o Rotas", BuildConfig.VERSION_NAME, { subtela = "sobre" }, icone = OdIcones.Info) }
                }
            }
        }
    }

    folha?.let { c ->
        val emUso = aberta?.salva?.id == c.id
        OdFolhaInferior({ folha = null }, titulo = c.nome, descricao = "Preparada em ${dataBr(c.preparadaEm)} · ${megabytes(c.bytes)}") {
            if (!emUso) OdItemFolha("Usar esta cidade", Icones.Mapa) { folha = null; modelo.abrir(c) }
            if (preparo == null || preparo is Preparo.Erro) OdItemFolha("Atualizar (baixar de novo)", OdIcones.Refazer) { folha = null; preparar(modelo.pedidoAtualizar(c)) }
            OdItemFolha("Apagar", OdIcones.Lixeira) { folha = null; apagar = c }
        }
    }
    backup?.let { b ->
        val n = b.paradas.count { !it.partida }
        fun importar(comParadas: Boolean) {
            backup = null
            escopo.launch {
                try { toasts.mostrar(modelo.importar(b, comParadas)) } catch (e: Exception) { toasts.mostrar("Não foi possível importar o backup.", OdTipoToast.Erro) }
            }
        }
        OdFolhaInferior({ backup = null }, titulo = "Importar backup", descricao = "O arquivo tem uma lista com $n ${if (n == 1) "parada" else "paradas"}, e você já tem uma lista no app.") {
            OdItemFolha("Só os lugares e grupos (manter a minha lista)", OdIcones.Estrela) { importar(false) }
            OdItemFolha("Tudo (trocar a minha lista pela do arquivo)", Icones.Trocar) { importar(true) }
        }
    }
    apagar?.let { c ->
        OdDialogo(
            "Apagar o mapa de ${c.nome}?", "Para usar a cidade de novo, será preciso baixar o mapa outra vez. Lugares e paradas continuam salvos.",
            "Apagar", aoConfirmar = { apagar = null; modelo.apagarCidade(c) }, aoFechar = { apagar = null }, destrutivo = true,
        )
    }
}
