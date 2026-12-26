package io.github.andrexagris.rotas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdAjuda
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdBotaoIcone
import io.github.andrexagris.opendesign.OdDialogo
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdGrupoConfig
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdLinhaAcao
import io.github.andrexagris.opendesign.OdLinhaContador
import io.github.andrexagris.opendesign.OdLinhaEmpilhada
import io.github.andrexagris.opendesign.OdLinhaInterruptor
import io.github.andrexagris.opendesign.OdQuadroIcone
import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.OdTituloSecao
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.opendesign.odClicavel
import io.github.andrexagris.rotas.CidadeAberta
import io.github.andrexagris.rotas.Configuracao
import io.github.andrexagris.rotas.Modelo
import io.github.andrexagris.rotas.Modo
import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.mapa.CameraMapa
import io.github.andrexagris.rotas.mapa.Mapa
import io.github.andrexagris.rotas.mapa.Marcador
import kotlinx.coroutines.launch

/** Cor do ponto fixo (partida ou destino) e das paradas antes do cálculo. */
@Composable fun corPonto(): Color = OdTema.cores.primaria.cor
@Composable fun corParadaLivre(): Color = OdTema.cores.secundaria.cor

/** Letra do ponto fixo: P (partida) ou D (destino). */
val Modo.letraPonto get() = if (destino) "D" else "P"

@Composable
fun TelaInicio(
    modelo: Modelo,
    aberta: CidadeAberta,
    toasts: OdToasts,
    barra: @Composable () -> Unit,
    aoEscolher: (Objetivo) -> Unit,
    aoVerResultado: () -> Unit,
    aoNovoCalculo: () -> Unit,
    aoDesfazerNovo: () -> Unit,
    aoTrocarModo: () -> Unit,
    aoVerGrupos: () -> Unit,
) {
    val c = OdTema.cores
    val todas by modelo.paradasTodas.collectAsState()
    val config by modelo.config.collectAsState()
    val calculando by modelo.calculando.collectAsState()
    val modo = config.modo
    val partida = todas?.firstOrNull { it.partida }
    val paradas = todas.orEmpty().filter { !it.partida }
    val escopo = rememberCoroutineScope()
    val camera = remember(aberta) { CameraMapa() }
    val folha = rememberEstadoFolha()
    var selecionada by remember { mutableStateOf<Long?>(null) }
    var editar by remember { mutableStateOf<Parada?>(null) }
    var salvarGrupo by rememberSaveable { mutableStateOf(false) }
    var confirmarLimpar by remember { mutableStateOf(false) }
    var confirmarNovo by remember { mutableStateOf(false) }
    val dens = LocalDensity.current
    var folhaPx by remember { mutableFloatStateOf(0f) }
    val topoStatus = WindowInsets.statusBars.getTop(dens).toFloat()

    val sel = todas?.firstOrNull { it.id == selecionada }
    LaunchedEffect(sel == null) { if (sel == null) selecionada = null }
    BackHandler(enabled = sel != null) { selecionada = null }

    fun selecionar(p: Parada) {
        selecionada = p.id
        escopo.launch { folha.abrirAte() }
    }

    val pontos = listOfNotNull(partida) + paradas
    val marcadores = pontos.map { p ->
        if (p.partida) Marcador(aberta.x(p.lon), aberta.y(p.lat), modo.letraPonto, corPonto(), partida = true, destaque = p.id == selecionada)
        else Marcador(
            aberta.x(p.lon), aberta.y(p.lat), "${paradas.indexOf(p) + 1}", corParadaLivre(),
            destaque = p.id == selecionada, ultima = p.ultima && !modo.destino,
        )
    }

    fun enquadrar() {
        val cima = with(dens) { 72.dp.toPx() } + topoStatus
        if (marcadores.isEmpty()) {
            val u = aberta.desenho.urbana
            camera.enquadrar(u.left, u.top, u.right, u.bottom, margem = 8f, cima = cima, baixo = folhaPx)
        } else {
            camera.enquadrar(
                marcadores.minOf { it.x } - 150, marcadores.minOf { it.y } - 150, marcadores.maxOf { it.x } + 150, marcadores.maxOf { it.y } + 150,
                margem = with(dens) { 28.dp.toPx() }, cima = cima, baixo = folhaPx,
            )
        }
    }
    // enquadra ao abrir e quando muda o número de pontos
    LaunchedEffect(aberta, marcadores.size, todas != null, folhaPx.toInt()) { if (todas != null && folhaPx > 0f) enquadrar() }

    val lista = rememberLazyListState()
    val aviso = remember(paradas, config) { modelo.avisoDosCarros(paradas, config) }

    TelaMapaFolha(
        folha, toasts, barra, lista = lista,
        mapa = { alturaMeio, alturaFolha ->
            // enquadra pela folha no meio, para os pontos não ficarem por baixo dela
            SideEffect { folhaPx = alturaMeio }
            Mapa(
                camera, aberta.desenho, Modifier.fillMaxSize(), marcadores = marcadores,
                aoTocarMarcador = { i -> selecionar(pontos[i]) },
                aoTocar = { _, _ -> selecionada = null },
                aoSegurar = { x, y -> aberta.cidade.ponto(x, y).let { aoEscolher(Objetivo.ParadaEm(it.lat, it.lon)) } },
                creditoBaixo = alturaFolha,
                descricao = "Mapa de ${aberta.salva.nome} com ${paradas.size} paradas",
            )
        },
        sobreMapa = {
            EtiquetaMapa(aberta.salva.nome, Modifier.align(Alignment.TopStart).padding(OdEspacos.e3), icone = Icones.Mapa)
            Row(Modifier.align(Alignment.TopEnd).padding(OdEspacos.e3), horizontalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
                BotaoMapa(Icones.Enquadrar, "Enquadrar as paradas", { enquadrar() })
                BotaoMapa(OdIcones.Somar, "Novo cálculo", { if (partida == null && paradas.isEmpty()) aoNovoCalculo() else confirmarNovo = true })
            }
        },
        cabecalho = {
            if (sel != null) CabecalhoDetalhes(
                if (sel.partida) modo.letraPonto else "${paradas.indexOf(sel) + 1}",
                if (sel.partida) corPonto() else corParadaLivre(), sel.partida,
                sel.titulo, sel.endereco.takeIf { sel.nome.isNotBlank() },
            ) { selecionada = null }
            else CabecalhoLista(modo, config.volta, paradas, modelo.carrosEmUso(paradas, config), aoTrocarModo) {
                escopo.launch {
                    folha.abrirAte(EstadoFolha.ABERTA)
                    lista.animateScrollToItem((lista.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
                }
            }
        },
        // o botão principal é sempre o próximo passo; com tudo pronto, calcular fica ao lado de adicionar mais uma
        rodape = {
            when {
                partida == null -> OdBotao(modo.botaoEscolherPonto, { aoEscolher(Objetivo.Partida) }, Modifier.fillMaxWidth(), OdTipoBotao.Primario, icone = Icones.Bandeira)
                paradas.isEmpty() -> OdBotao("Adicionar parada", { aoEscolher(Objetivo.NovaParada) }, Modifier.fillMaxWidth(), OdTipoBotao.Primario, icone = OdIcones.Somar)
                else -> Row(horizontalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
                    OdBotao("Parada", { aoEscolher(Objetivo.NovaParada) }, Modifier.semantics { contentDescription = "Adicionar parada" }, icone = OdIcones.Somar)
                    OdBotao(
                        "Calcular", {
                            escopo.launch {
                                val erro = modelo.calcular()
                                if (erro != null) toasts.mostrar(erro, OdTipoToast.Erro) else aoVerResultado()
                            }
                        },
                        Modifier.weight(1f), OdTipoBotao.Primario, icone = Icones.Rota, carregando = calculando,
                    )
                }
            }
        },
    ) {
        if (sel != null) {
            item("detalhes-${sel.id}") {
                DetalhesNoInicio(
                    sel, modo, config, modelo.carrosEmUso(paradas, config), paradas.size,
                    aoTrocarPonto = { selecionada = null; aoEscolher(Objetivo.Partida) },
                    aoAjustar = { selecionada = null; aoEscolher(Objetivo.PosicaoParada(sel)) },
                    aoEditar = { editar = sel },
                    aoMudar = { modelo.atualizarParada(it) },
                    aoSalvarLugar = {
                        modelo.salvarLugar(sel.titulo, sel.lat, sel.lon, sel.endereco)
                        toasts.mostrar("\"${sel.titulo}\" salvo nos lugares.")
                    },
                    aoApagar = {
                        selecionada = null
                        modelo.removerParada(sel)
                        toasts.mostrar("Parada removida.", acao = "Desfazer", aoAgir = { modelo.restaurarParada(sel) })
                    },
                )
            }
            return@TelaMapaFolha
        }

        if (aviso != null) item("aviso") { Aviso(aviso, OdIcones.Aviso) }

        // lista em trajeto: partida no topo (ou destino no fim), paradas numeradas e o "Adicionar parada"
        val linha = c.bordaControle
        val itens = buildList<Pair<String, Parada?>> {
            if (!modo.destino) add("ponto" to partida)
            paradas.forEach { add("parada" to it) }
            add("adicionar" to null)
            if (modo.destino) add("ponto" to partida)
        }
        itens.forEachIndexed { k, (tipo, p) ->
            val primeiro = k == 0
            val ultimo = k == itens.lastIndex
            item(if (p != null) "p-${p.id}" else tipo) {
                when (tipo) {
                    "ponto" -> if (p == null) ItemTrajeto(
                        primeiro, ultimo, linha, tracejadoAcima = true, tracejadoAbaixo = true,
                        marcador = { MarcadorVazio(modo.letraPonto, quadrado = true) },
                        aoClicar = { aoEscolher(Objetivo.Partida) },
                    ) {
                        Text(modo.botaoEscolherPonto, style = OdTema.tipografia.titleSm, color = c.primaria.texto)
                        Text(modo.perguntaPonto, style = OdTema.tipografia.bodySm, color = c.texto2)
                    } else ItemTrajeto(
                        primeiro, ultimo, linha, tracejadoAcima = modo.destino,
                        marcador = { NumeroParada(modo.letraPonto, corPonto(), quadrado = true) },
                        aoClicar = { selecionar(p) }, rotulo = "${modo.tituloPonto}: ${p.titulo}",
                    ) {
                        Text(modo.tituloPonto.uppercase(), style = OdTema.tipografia.labelSm, color = c.primaria.texto)
                        TextosParada(p.titulo, p.endereco.takeIf { p.nome.isNotBlank() }, destaque = true)
                    }
                    "parada" -> {
                        val i = paradas.indexOf(p!!)
                        val sub = buildList {
                            if (modo.comCarros && p.pessoas != 1) add(pessoas(p.pessoas))
                            if (p.nome.isNotBlank()) add(p.endereco)
                        }.joinToString(" · ").ifBlank { null }
                        ItemTrajeto(
                            primeiro, ultimo, linha,
                            marcador = { NumeroParada("${i + 1}", corParadaLivre()) },
                            aoClicar = { selecionar(p) }, rotulo = "Parada ${i + 1}: ${p.titulo}",
                            fim = { SelosTrava(p, modo) },
                        ) { TextosParada(p.titulo, sub, linhasTitulo = if (p.nome.isBlank()) 2 else 1) }
                    }
                    else -> ItemTrajeto(
                        primeiro, ultimo, linha, tracejadoAcima = true, tracejadoAbaixo = modo.destino,
                        marcador = { MarcadorVazio(null) },
                        aoClicar = { aoEscolher(Objetivo.NovaParada) },
                    ) {
                        Text("Adicionar parada", style = OdTema.tipografia.titleSm, color = c.primaria.texto)
                        if (paradas.isEmpty()) Text("Endereço, lugar salvo ou tocar e segurar no mapa", style = OdTema.tipografia.bodySm, color = c.texto2)
                    }
                }
            }
        }
        if (paradas.isNotEmpty() && modo.comCarros) item("carros") { ControlesCarros(modelo, paradas) }
        if (modo.entrega && paradas.isNotEmpty()) item("volta") {
            OdGrupoConfig(null) {
                OdLinhaInterruptor(
                    "Voltar ao ponto de partida", config.voltar, { modelo.mudarConfig(config.copy(voltar = it)) },
                    descricao = "A distância da volta entra na escolha da melhor ordem", icone = Icones.VoltarPartida,
                )
            }
        }
        val travadas = paradas.count { (it.trava > 0 && modo.comCarros) || (it.ultima && !modo.destino) || it.posicao > 0 }
        if (paradas.isNotEmpty()) item("limpar") {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (travadas > 0) OdBotao(if (travadas == 1) "Soltar a trava" else "Soltar as $travadas travas", {
                    val antes = modelo.destravarTodas()
                    toasts.mostrar("Travas soltas.", acao = "Desfazer", aoAgir = { modelo.restaurarTravas(antes) })
                }, tipo = OdTipoBotao.Terciario, icone = OdIcones.Cadeado)
                OdBotao("Salvar como grupo", { salvarGrupo = true }, tipo = OdTipoBotao.Terciario, icone = Icones.Pessoas)
                OdBotao("Limpar paradas", { confirmarLimpar = true }, tipo = OdTipoBotao.Terciario, icone = OdIcones.Lixeira)
            }
        }
    }

    editar?.let { p -> DialogoEditarParada(p, modo, aoFechar = { editar = null }) { modelo.atualizarParada(it); editar = null } }

    if (salvarGrupo) DialogoSalvarGrupo(modelo, paradas, aoFechar = { salvarGrupo = false }) { nome ->
        toasts.mostrar("Grupo \"$nome\" salvo.", acao = "Ver", aoAgir = aoVerGrupos, duracaoMs = 6000)
    }

    if (confirmarNovo) OdDialogo(
        "Começar um cálculo novo?", "${modo.tituloPonto} e paradas saem da lista. Você pode desfazer logo em seguida.", "Começar",
        aoConfirmar = {
            confirmarNovo = false
            val antes = modelo.novoCalculo()
            toasts.mostrar("Lista apagada.", acao = "Desfazer", aoAgir = { modelo.desfazer(antes); aoDesfazerNovo() })
            aoNovoCalculo()
        },
        aoFechar = { confirmarNovo = false },
    )

    if (confirmarLimpar) OdDialogo(
        "Limpar as ${paradas.size} paradas?", "${modo.tituloPonto} continua. Você pode desfazer logo em seguida.", "Limpar",
        aoConfirmar = {
            confirmarLimpar = false
            val antes = modelo.limparParadas()
            toasts.mostrar("Paradas apagadas.", acao = "Desfazer", aoAgir = { modelo.desfazer(antes) })
        },
        aoFechar = { confirmarLimpar = false }, destrutivo = true,
    )
}

/** Cabeçalho da folha com a lista: tipo de cálculo, resumo e o Trocar. */
@Composable
private fun CabecalhoLista(modo: Modo, volta: Boolean, paradas: List<Parada>, carros: Int, aoTrocar: () -> Unit, aoAjustarCarros: () -> Unit) {
    val c = OdTema.cores
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OdEspacos.e3)) {
        OdQuadroIcone(modo.icone, modo.cor(), 44.dp)
        Column(Modifier.weight(1f)) {
            Text(modo.nome, style = OdTema.tipografia.titleMd, color = c.texto)
            val n = paradas.size
            val resumo = when {
                n == 0 -> "Nenhuma parada ainda"
                modo.entrega -> "$n ${if (n == 1) "parada" else "paradas"} · ${if (volta) "com volta" else "sem volta"}"
                else -> "$n ${if (n == 1) "parada" else "paradas"} · ${pessoas(paradas.sumOf { it.pessoas })} · $carros ${if (carros == 1) "carro" else "carros"}"
            }
            // o resumo leva direto aos lugares por carro e ao número de carros (ou à volta, na entrega), no fim da lista
            if (n == 0) Text(resumo, style = OdTema.tipografia.bodySm, color = c.texto2)
            else Text(
                resumo, Modifier.odClicavel(aoAjustarCarros, rotulo = if (modo.entrega) "Ajustar a volta" else "Ajustar carros e lugares", linha = false).padding(vertical = OdEspacos.e1),
                style = OdTema.tipografia.bodySm, color = c.primaria.texto,
            )
        }
        OdBotao("Trocar", aoTrocar, tipo = OdTipoBotao.Terciario, icone = Icones.Trocar)
    }
}

/** Cabeçalho da folha com os detalhes de uma parada: número, nome, endereço e fechar. */
@Composable
fun CabecalhoDetalhes(rotulo: String, cor: Color, quadrado: Boolean, titulo: String, subtitulo: String?, aoFechar: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OdEspacos.e3)) {
        NumeroParada(rotulo, cor, tamanho = 44.dp, quadrado = quadrado)
        Column(Modifier.weight(1f)) { TextosParada(titulo, subtitulo, destaque = true, linhasTitulo = if (subtitulo == null) 2 else 1) }
        OdBotaoIcone(OdIcones.Fechar, "Fechar os detalhes", aoFechar)
    }
}

/** Selos de trava à direita da parada: cadeado (carro), alfinete (posição) e bandeira (última parada). */
@Composable
fun SelosTrava(p: Parada, modo: Modo) {
    val c = OdTema.cores
    Row(horizontalArrangement = Arrangement.spacedBy(OdEspacos.e1), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun selo(icone: ImageVector, numero: Int, descricao: String) = Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icone, descricao, Modifier.size(20.dp), tint = c.primaria.texto)
            Text("$numero", style = OdTema.tipografia.labelLg, color = c.primaria.texto)
        }
        if (p.ultima && !modo.destino) Icon(Icones.Bandeira, "Última parada", Modifier.size(20.dp), tint = c.primaria.texto)
        if (p.posicao > 0) selo(Icones.Fixar, p.posicao, "Travada na posição ${p.posicao}")
        if (p.trava > 0 && modo.comCarros) selo(OdIcones.Cadeado, p.trava, "Travada no carro ${p.trava}")
    }
}

/** Marcador vazio do trajeto: contorno com uma letra (ponto ainda não escolhido) ou um "+". */
@Composable
private fun MarcadorVazio(letra: String?, quadrado: Boolean = false) {
    val c = OdTema.cores
    val forma = if (quadrado) RoundedCornerShape(10.dp) else CircleShape
    Box(Modifier.size(34.dp).background(c.superficie, forma).border(2.dp, c.primaria.texto, forma), contentAlignment = Alignment.Center) {
        if (letra != null) Text(letra, style = OdTema.tipografia.labelLg, color = c.primaria.texto)
        else Icon(OdIcones.Somar, null, Modifier.size(18.dp), tint = c.primaria.texto)
    }
}

/** Ações de uma parada (ou do ponto fixo) antes do cálculo, dentro da folha. */
@Composable
private fun DetalhesNoInicio(
    p: Parada, modo: Modo, config: Configuracao, carros: Int, total: Int,
    aoTrocarPonto: () -> Unit, aoAjustar: () -> Unit, aoEditar: () -> Unit, aoMudar: (Parada) -> Unit,
    aoSalvarLugar: () -> Unit, aoApagar: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e3)) {
        if (!p.partida && modo.comCarros) {
            Text(modo.pessoasNaParada(p.pessoas).replaceFirstChar { it.uppercase() }, style = OdTema.tipografia.bodyMd, color = OdTema.cores.texto2)
        }
        if (!p.partida && (total > 1 || p.posicao > 0 || p.trava > 0 || !modo.destino)) OdGrupoConfig("Travas") {
            // com um carro só não há o que escolher (a menos que a parada esteja presa num carro que não existe mais)
            if (modo.comCarros && (carros > 1 || p.trava > 0)) TravaNoCarro(p.trava, carros) { aoMudar(p.copy(trava = it)) }
            if (total > 1 || p.posicao > 0) Box(Modifier.background(OdTema.cores.superficie).padding(horizontal = OdEspacos.e4, vertical = OdEspacos.e2)) {
                OdLinhaContador(
                    "Travar na posição", p.posicao, { aoMudar(p.copy(posicao = it)) }, min = 0, max = maxOf(total, p.posicao), passoSegurar = 1, icone = Icones.Fixar,
                    descricao = when { p.posicao == 0 -> "Livre"; modo.entrega -> "É sempre a ${p.posicao}ª parada"; else -> "É sempre a ${p.posicao}ª parada do carro" },
                )
            }
            if (!modo.destino) OdLinhaInterruptor(
                "Travar como última parada", p.ultima, { aoMudar(p.copy(ultima = it)) },
                descricao = if (config.volta) "É a última antes de voltar à partida" else if (modo.entrega) "A entrega termina nela" else "O carro que tiver esta parada termina nela", icone = Icones.Bandeira,
            )
        }
        OdGrupoConfig(null) {
            if (p.partida) OdLinhaAcao("Trocar ${modo.tituloPonto.lowercase()}", aoTrocarPonto, icone = Icones.Bandeira)
            OdLinhaAcao(if (p.partida || !modo.comCarros) "Mudar o nome" else "Mudar nome e pessoas", aoEditar, icone = Icones.Lapis)
            OdLinhaAcao("Ajustar no mapa", aoAjustar, icone = Icones.Pino)
            OdLinhaAcao("Salvar nos lugares", aoSalvarLugar, icone = OdIcones.Estrela)
            if (!p.partida) OdLinhaAcao("Apagar parada", aoApagar, icone = OdIcones.Lixeira, perigo = true)
        }
        if (!p.partida && modo.comCarros && p.trava > carros) {
            OdAjuda("Esta parada está travada no carro ${p.trava}, mas a lista agora usa $carros ${if (carros == 1) "carro" else "carros"}.")
        }
    }
}

/** Escolha do carro em que a parada fica travada: Livre, 1, 2… */
@Composable
fun TravaNoCarro(trava: Int, carros: Int, aoMudar: (Int) -> Unit) {
    // travada num carro que não existe mais: mostra o número de verdade, e não outro
    val ate = maxOf(carros, trava)
    if (ate <= 5) OdLinhaEmpilhada("Travar no carro", "A parada vai sempre nesse carro", icone = OdIcones.Cadeado) {
        OdSegmentado(listOf(0 to "Livre") + (1..ate).map { it to "$it" }, trava, aoMudar)
    } else OdLinhaContador(
        "Travar no carro", trava, aoMudar, min = 0, max = ate, passoSegurar = 1, icone = OdIcones.Cadeado,
        descricao = if (trava == 0) "Livre" else "Sempre no carro $trava",
    )
}

@Composable
private fun DialogoEditarParada(p: Parada, modo: Modo, aoFechar: () -> Unit, aoSalvar: (Parada) -> Unit) {
    var nome by remember { mutableStateOf(p.nome) }
    var n by remember { mutableIntStateOf(p.pessoas) }
    OdDialogo(
        if (p.partida) "Nome ${if (modo.destino) "do destino" else "da partida"}" else "Parada", null, "Salvar",
        aoConfirmar = { aoSalvar(p.copy(nome = nome.trim(), pessoas = n)) }, aoFechar = aoFechar,
    ) {
        CampoTexto(nome, { nome = it }, "Nome (opcional)", exemplo = p.endereco)
        if (!p.partida && !modo.entrega) OdLinhaContador(modo.pessoasAqui, n, { n = it }, min = 1, max = 20, passoSegurar = 1)
    }
}

/** Lotação e número de carros. Só aparece depois que há paradas, e não na entrega. */
@Composable
private fun ControlesCarros(modelo: Modelo, paradas: List<Parada>) {
    val cfg by modelo.config.collectAsState()
    val total = paradas.sumOf { it.pessoas }
    val auto = modelo.carrosAutomaticos(paradas, cfg)
    val carros = modelo.carrosEmUso(paradas, cfg)
    Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
        OdTituloSecao("Carros")
        OdGrupoConfig(null) { Column(Modifier.padding(horizontal = OdEspacos.e3, vertical = OdEspacos.e2), verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
            OdLinhaContador(
                "Lugares por carro", cfg.lotacaoAtual, { modelo.mudarConfig(cfg.copy(lotacao = it)) }, min = 1, max = 20, passoSegurar = 1,
                descricao = "${pessoas(total)} no total", icone = Icones.Pessoas,
            )
            OdLinhaContador(
                "Carros", carros, { v -> modelo.mudarConfig(cfg.copy(carrosManual = if (v == auto) 0 else v)) }, min = 1, max = paradas.size, passoSegurar = 1,
                descricao = if (cfg.carrosManual == 0) "Calculado pela lotação" else "Escolhido por você (pela lotação: $auto)", icone = Icones.Carro,
            )
        } }
    }
}
