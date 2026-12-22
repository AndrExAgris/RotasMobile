package io.github.andrexagris.rotas.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdBotaoIcone
import io.github.andrexagris.opendesign.OdDialogo
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdFolhaInferior
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdItemFolha
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.opendesign.OdVazio
import io.github.andrexagris.rotas.Modelo
import io.github.andrexagris.rotas.dados.Lugar

@Composable
fun TelaLugares(modelo: Modelo, temCidade: Boolean, toasts: OdToasts, barra: @Composable () -> Unit, aoEscolher: (Objetivo) -> Unit) {
    val lugares by modelo.lugares.collectAsState()
    var folha by remember { mutableStateOf<Lugar?>(null) }
    var renomear by remember { mutableStateOf<Lugar?>(null) }

    OdTelaApp(
        "Lugares salvos", toasts = toasts, barraInferior = barra,
        acoes = { if (temCidade && lugares.isNotEmpty()) OdBotaoIcone(OdIcones.Somar, "Adicionar lugar", { aoEscolher(Objetivo.NovoLugar) }) },
    ) { padding ->
        if (lugares.isEmpty()) {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(padding).padding(OdEspacos.e4)) {
                OdVazio(
                    OdIcones.Estrela, "Nenhum lugar salvo",
                    "Salve casas, a faculdade ou o trabalho para escolher como partida ou parada com um toque.",
                    acao = if (temCidade) "Adicionar lugar" else null, aoAgir = { aoEscolher(Objetivo.NovoLugar) },
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(OdEspacos.e4)) {
                item {
                    Bloco {
                        lugares.forEach { l ->
                            LinhaLista(l.nome, subtitulo = l.endereco, aoClicar = { folha = l }, inicio = { Icon(OdIcones.Estrela, null, Modifier.size(22.dp)) })
                        }
                    }
                }
            }
        }
    }

    folha?.let { l ->
        OdFolhaInferior({ folha = null }, titulo = l.nome, descricao = l.endereco) {
            OdItemFolha("Renomear", Icones.Lapis) { folha = null; renomear = l }
            if (temCidade) OdItemFolha("Ajustar no mapa", Icones.Pino) { folha = null; aoEscolher(Objetivo.PosicaoLugar(l)) }
            OdItemFolha("Apagar", OdIcones.Lixeira) {
                folha = null
                modelo.apagarLugar(l)
                toasts.mostrar("\"${l.nome}\" apagado.", acao = "Desfazer", aoAgir = { modelo.restaurarLugar(l) })
            }
        }
    }

    renomear?.let { l ->
        var nome by remember(l) { mutableStateOf(l.nome) }
        var erro by remember(l) { mutableStateOf<String?>(null) }
        OdDialogo(
            "Renomear lugar", null, "Salvar",
            aoConfirmar = {
                if (nome.isBlank()) erro = "Dê um nome ao lugar."
                else { modelo.atualizarLugar(l.copy(nome = nome.trim())); renomear = null }
            },
            aoFechar = { renomear = null },
        ) {
            CampoTexto(nome, { nome = it; erro = null }, "Nome", erro = erro)
        }
    }
}
