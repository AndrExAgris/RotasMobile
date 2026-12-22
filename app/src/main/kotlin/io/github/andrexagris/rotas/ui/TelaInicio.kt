package io.github.andrexagris.rotas.ui

import androidx.compose.material3.Text

import io.github.andrexagris.opendesign.OdRaios

import io.github.andrexagris.opendesign.OdQuadroIcone

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.foundation.layout.Row

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdAjuda
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdBotaoIcone
import io.github.andrexagris.opendesign.OdDialogo
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdFolhaInferior
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdItemFolha
import io.github.andrexagris.opendesign.OdLinhaContador
import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.opendesign.OdTituloSecao
import io.github.andrexagris.rotas.CidadeAberta
import io.github.andrexagris.rotas.Modelo
import io.github.andrexagris.rotas.Modo
import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.mapa.CameraMapa
import io.github.andrexagris.rotas.mapa.Mapa
import io.github.andrexagris.rotas.mapa.Marcador
import kotlinx.coroutines.launch

@Composable
fun TelaInicio(
    modelo: Modelo,
    aberta: CidadeAberta,
    toasts: OdToasts,
    barra: @Composable () -> Unit,
    aoEscolher: (Objetivo) -> Unit,
    aoVerResultado: () -> Unit,
    aoNovoCalculo: () -> Unit,
    aoTrocarModo: () -> Unit,
) {
    val todas by modelo.paradasTodas.collectAsState()
    val config by modelo.config.collectAsState()
    val calculando by modelo.calculando.collectAsState()
    val partida = todas?.firstOrNull { it.partida }
    val paradas = todas.orEmpty().filter { !it.partida }
    val escopo = rememberCoroutineScope()
    val camera = remember(aberta) { CameraMapa() }
    var folha by remember { mutableStateOf<Parada?>(null) }
    var editar by remember { mutableStateOf<Parada?>(null) }
    var confirmarLimpar by remember { mutableStateOf(false) }
    var confirmarNovo by remember { mutableStateOf(false) }

    val corPartida = OdTema.cores.primaria.cor
    val corParada = OdTema.cores.secundaria.cor
    val marcadores = buildList {
        partida?.let { add(Marcador(aberta.x(it.lon), aberta.y(it.lat), if (config.modo.destino) "D" else "P", corPartida, partida = true)) }
        paradas.forEachIndexed { i, p -> add(Marcador(aberta.x(p.lon), aberta.y(p.lat), "${i + 1}", corParada)) }
    }

    fun enquadrar() {
        if (marcadores.isEmpty()) {
            val d = aberta.desenho
            camera.enquadrar(d.minX, d.minY, d.maxX, d.maxY, margem = 8f)
        } else {
            camera.enquadrar(marcadores.minOf { it.x } - 150, marcadores.minOf { it.y } - 150, marcadores.maxOf { it.x } + 150, marcadores.maxOf { it.y } + 150, margem = 40f)
        }
    }
    // enquadra ao abrir e quando muda o número de pontos
    LaunchedEffect(aberta, marcadores.size, todas != null) { if (todas != null) enquadrar() }

    OdTelaApp(
        aberta.salva.nome, toasts = toasts, barraInferior = barra,
        acoes = {
            if (paradas.isNotEmpty()) OdBotaoIcone(OdIcones.Lixeira, "Limpar paradas", { confirmarLimpar = true })
            OdBotaoIcone(OdIcones.Somar, "Novo cálculo", { if (partida == null && paradas.isEmpty()) aoNovoCalculo() else confirmarNovo = true })
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Mapa(
                camera, aberta.desenho, Modifier.fillMaxWidth().weight(0.42f), marcadores = marcadores,
                descricao = "Mapa de ${aberta.salva.nome} com ${paradas.size} paradas",
            ) {
                OdBotaoIcone(
                    Icones.Enquadrar, "Enquadrar as paradas", { enquadrar() },
                    Modifier.align(Alignment.TopEnd).padding(OdEspacos.e2).clip(CircleShape)
                        .then(Modifier),
                )
            }
            LazyColumn(
                Modifier.fillMaxWidth().weight(0.58f),
                contentPadding = PaddingValues(horizontal = OdEspacos.e4, vertical = OdEspacos.e3),
                verticalArrangement = Arrangement.spacedBy(OdEspacos.e3),
            ) {
                item("modo") {
                    LinhaModo(config.modo, aoTrocarModo)
                }
                item("partida") {
                    Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
                        OdTituloSecao(config.modo.tituloPonto)
                        if (partida == null) {
                            OdBotao(config.modo.botaoEscolherPonto, { aoEscolher(Objetivo.Partida) }, Modifier.fillMaxWidth(), OdTipoBotao.Secundario, icone = Icones.Bandeira)
                        } else Bloco {
                            LinhaLista(
                                partida.titulo, subtitulo = partida.endereco.takeIf { partida.nome.isNotBlank() },
                                aoClicar = { folha = partida }, inicio = { Selo(if (config.modo.destino) "D" else "P", corPartida, quadrado = true) },
                            )
                        }
                    }
                }
                item("paradas") {
                    Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
                        OdTituloSecao(if (paradas.isEmpty()) "Paradas" else "Paradas (${paradas.size})")
                        if (paradas.isNotEmpty()) Bloco {
                            paradas.forEachIndexed { i, p ->
                                val sub = buildList {
                                    if (p.nome.isNotBlank()) add(p.endereco)
                                    if (!config.entrega && p.pessoas != 1) add(pessoas(p.pessoas))
                                    if (p.trava > 0 && !config.entrega) add("travada no carro ${p.trava}")
                                    if (p.ultima && !config.modo.destino) add("última parada")
                                }.joinToString(" · ").ifBlank { null }
                                LinhaLista(p.titulo, subtitulo = sub, aoClicar = { folha = p }, inicio = { Selo("${i + 1}", corParada) }) {
                                    if (p.ultima && !config.modo.destino) Icon(Icones.Bandeira, "Última parada", Modifier.size(18.dp))
                                    if (p.trava > 0 && !config.entrega) Icon(OdIcones.Cadeado, "Travada", Modifier.size(18.dp))
                                }
                            }
                        }
                        OdBotao("Adicionar parada", { aoEscolher(Objetivo.NovaParada) }, Modifier.fillMaxWidth(), if (partida == null) OdTipoBotao.Contornado else OdTipoBotao.Secundario, icone = OdIcones.Somar)
                    }
                }
                if (paradas.isNotEmpty() && !config.entrega) item("carros") {
                    ControlesCarros(modelo, paradas)
                }
            }
            // Calcular fica fixo embaixo, sempre à vista
            Column(
                Modifier.fillMaxWidth().background(OdTema.cores.fundo)
                    .padding(horizontal = OdEspacos.e4, vertical = OdEspacos.e3),
                verticalArrangement = Arrangement.spacedBy(OdEspacos.e2),
            ) {
                val falta = when {
                    partida == null && paradas.isEmpty() -> "Escolha ${config.modo.oPonto} e adicione as paradas."
                    partida == null -> config.modo.faltaPonto
                    paradas.isEmpty() -> "Adicione pelo menos uma parada."
                    else -> null
                }
                OdBotao(
                    "Calcular", {
                        escopo.launch {
                            val erro = modelo.calcular()
                            if (erro != null) toasts.mostrar(erro, OdTipoToast.Erro) else aoVerResultado()
                        }
                    },
                    Modifier.fillMaxWidth(), OdTipoBotao.Primario, icone = Icones.Rota, habilitado = falta == null, carregando = calculando,
                )
                if (falta != null) OdAjuda(falta)
            }
        }
    }

    folha?.let { p ->
        OdFolhaInferior({ folha = null }, titulo = p.titulo, descricao = p.endereco.takeIf { p.nome.isNotBlank() }) {
            if (p.partida) {
                OdItemFolha("Trocar ponto de partida", Icones.Bandeira) { folha = null; aoEscolher(Objetivo.Partida) }
            }
            OdItemFolha("Ajustar no mapa", Icones.Pino) { folha = null; aoEscolher(Objetivo.PosicaoParada(p)) }
            OdItemFolha(if (p.partida) "Mudar o nome" else "Mudar nome e pessoas", Icones.Lapis) { folha = null; editar = p }
            OdItemFolha("Salvar nos lugares", OdIcones.Estrela) {
                folha = null
                modelo.salvarLugar(p.titulo, p.lat, p.lon, p.endereco)
                toasts.mostrar("\"${p.titulo}\" salvo nos lugares.")
            }
            if (p.trava > 0) OdItemFolha("Destravar do carro ${p.trava}", Icones.CadeadoAberto) { folha = null; modelo.atualizarParada(p.copy(trava = 0)) }
            if (!p.partida && !config.modo.destino) {
                if (p.ultima) OdItemFolha("Destravar como última parada", Icones.CadeadoAberto) { folha = null; modelo.atualizarParada(p.copy(ultima = false)) }
                else OdItemFolha("Travar como última parada", Icones.Bandeira) { folha = null; modelo.atualizarParada(p.copy(ultima = true)) }
            }
            if (!p.partida) OdItemFolha("Remover parada", OdIcones.Lixeira) {
                folha = null
                modelo.removerParada(p)
                toasts.mostrar("Parada removida.", acao = "Desfazer", aoAgir = { modelo.restaurarParada(p) })
            }
        }
    }

    editar?.let { p -> DialogoEditarParada(p, config.modo, aoFechar = { editar = null }) { modelo.atualizarParada(it); editar = null } }

    if (confirmarNovo) OdDialogo(
        "Começar um cálculo novo?", "${config.modo.tituloPonto} e paradas saem da lista. Você pode desfazer logo em seguida.", "Começar",
        aoConfirmar = {
            confirmarNovo = false
            val antes = modelo.novoCalculo()
            toasts.mostrar("Lista apagada.", acao = "Desfazer", aoAgir = { modelo.restaurarParadas(antes) })
            aoNovoCalculo()
        },
        aoFechar = { confirmarNovo = false },
    )

    if (confirmarLimpar) OdDialogo(
        "Limpar as ${paradas.size} paradas?", "A partida continua. Você pode desfazer logo em seguida.", "Limpar",
        aoConfirmar = {
            confirmarLimpar = false
            val antes = modelo.limparParadas()
            toasts.mostrar("Paradas apagadas.", acao = "Desfazer", aoAgir = { modelo.restaurarParadas(antes) })
        },
        aoFechar = { confirmarLimpar = false }, destrutivo = true,
    )
}

@Composable
private fun DialogoEditarParada(p: Parada, modo: Modo, aoFechar: () -> Unit, aoSalvar: (Parada) -> Unit) {
    var nome by remember { mutableStateOf(p.nome) }
    var n by remember { mutableIntStateOf(p.pessoas) }
    OdDialogo(
        if (p.partida) "Nome da partida" else "Parada", null, "Salvar",
        aoConfirmar = { aoSalvar(p.copy(nome = nome.trim(), pessoas = n)) }, aoFechar = aoFechar,
    ) {
        CampoTexto(nome, { nome = it }, "Nome (opcional)", exemplo = p.endereco)
        if (!p.partida && !modo.entrega) OdLinhaContador(modo.pessoasAqui, n, { n = it }, min = 1, max = 20, passoSegurar = 1)
    }
}

/** Modo (grupo ou entrega), lotação e número de carros. Só aparece depois que há paradas. */
@Composable
private fun ControlesCarros(modelo: Modelo, paradas: List<Parada>) {
    val cfg by modelo.config.collectAsState()
    val total = paradas.sumOf { it.pessoas }
    Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
        OdTituloSecao("Carros")
        Bloco {
            Column(Modifier.padding(horizontal = OdEspacos.e3), verticalArrangement = Arrangement.spacedBy(OdEspacos.e1)) {
                if (cfg.entrega) {
                    Box(Modifier.padding(vertical = OdEspacos.e2)) {
                        OdAjuda("Um carro só, sem limite de pessoas, passando por todas as paradas na melhor ordem.")
                    }
                } else {
                    val auto = modelo.carrosAutomaticos(paradas, cfg)
                    val carros = modelo.carrosEmUso(paradas, cfg)
                    OdLinhaContador(
                        "Lugares por carro", cfg.lotacaoAtual, { modelo.mudarConfig(cfg.copy(lotacao = it)) }, min = 1, max = 20, passoSegurar = 1,
                        descricao = "$total ${if (total == 1) "pessoa" else "pessoas"} no total",
                    )
                    OdLinhaContador(
                        "Carros", carros, { v -> modelo.mudarConfig(cfg.copy(carrosManual = if (v == auto) 0 else v)) }, min = 1, max = paradas.size, passoSegurar = 1,
                        descricao = if (cfg.carrosManual == 0) "Calculado pela lotação" else "Escolhido por você (pela lotação: $auto)",
                    )
                }
            }
        }
    }
}

/** O tipo de cálculo em uso, no topo da lista, com o botão de trocar. */
@Composable
fun LinhaModo(modo: Modo, aoTrocar: () -> Unit) {
    val c = OdTema.cores
    Row(
        Modifier.fillMaxWidth().background(c.superficie, RoundedCornerShape(OdRaios.painel)).padding(start = OdEspacos.e3, end = OdEspacos.e1, top = OdEspacos.e2, bottom = OdEspacos.e2),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OdEspacos.e3),
    ) {
        OdQuadroIcone(modo.icone, modo.cor(), 36.dp)
        Column(Modifier.weight(1f)) {
            Text("Tipo de cálculo", style = OdTema.tipografia.labelSm, color = c.texto2)
            Text(modo.nome, style = OdTema.tipografia.titleSm, color = c.texto)
        }
        OdBotao("Trocar", aoTrocar, tipo = OdTipoBotao.Terciario, icone = Icones.Trocar)
    }
}
