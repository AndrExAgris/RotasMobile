package io.github.andrexagris.rotas.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.andrexagris.opendesign.OdAjuda
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdFolhaInferior
import io.github.andrexagris.opendesign.OdGrupoConfig
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdLinhaInterruptor
import io.github.andrexagris.opendesign.OdRaios
import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.opendesign.odClicavel
import io.github.andrexagris.rotas.Calculo
import io.github.andrexagris.rotas.CidadeAberta
import io.github.andrexagris.rotas.Modelo
import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.mapa.CameraMapa
import io.github.andrexagris.rotas.mapa.Linha
import io.github.andrexagris.rotas.mapa.Mapa
import io.github.andrexagris.rotas.mapa.Marcador
import io.github.andrexagris.rotas.nucleo.Links
import io.github.andrexagris.rotas.nucleo.OrdemManual
import io.github.andrexagris.rotas.nucleo.PontoLink
import io.github.andrexagris.rotas.nucleo.RotaCarro
import io.github.andrexagris.rotas.nucleo.Solucao
import io.github.andrexagris.rotas.nucleo.Texto
import io.github.andrexagris.rotas.pontosDoCarro
import kotlinx.coroutines.launch

@Composable
fun TelaResultado(modelo: Modelo, aberta: CidadeAberta, calculo: Calculo, toasts: OdToasts, aoVoltar: () -> Unit) {
    val c = OdTema.cores
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    val todas by modelo.paradasTodas.collectAsState()
    val calculando by modelo.calculando.collectAsState()
    val copiadas by modelo.copiadas.collectAsState()
    val modo = calculo.modo
    val escolhida by modelo.alternativa.collectAsState()
    val solucoes = calculo.resultado.solucoes
    val alt = escolhida.coerceIn(0, solucoes.lastIndex)
    /** A ordem que a pessoa montou arrastando, se houver: é ela que vale na tela, no mapa e ao copiar. */
    val feita by modelo.ordemFeita.collectAsState()
    val sol = feita?.solucao ?: solucoes[alt]
    val trajetos = feita?.trajetos ?: calculo.trajetos[alt]
    val lista = rememberLazyListState()
    var partes by rememberSaveable { mutableStateOf<Int?>(null) }
    /** Carro em destaque no mapa (os outros ficam apagados), ou null. */
    var foco by remember(calculo, alt) { mutableStateOf<Int?>(null) }
    val camera = remember { CameraMapa() }
    val folha = rememberEstadoFolha()
    val grupo = remember { GrupoArrasto() }
    val dens = LocalDensity.current
    var folhaPx by remember { mutableFloatStateOf(0f) }
    val topoStatus = WindowInsets.statusBars.getTop(dens).toFloat()
    var selecionada by remember { mutableStateOf<Long?>(null) }
    BackHandler(enabled = selecionada != null || foco != null) { if (selecionada != null) selecionada = null else foco = null }

    // travas atuais (podem ter mudado desde o cálculo)
    val atual = todas.orEmpty().associateBy { it.id }
    fun agora(p: Parada) = atual[p.id] ?: p
    val travasMudaram = calculo.paradas.any { p -> agora(p).let { it.trava != p.trava || it.ultima != p.ultima || it.posicao != p.posicao } }

    // onde está cada parada nesta alternativa: carro e posição
    val posicao = HashMap<Long, Pair<RotaCarro, Int>>()
    for (r in sol.rotas) r.paradas.forEachIndexed { k, i -> posicao[calculo.paradas[i].id] = r to k }
    val sel = calculo.paradas.firstOrNull { it.id == selecionada }
    fun selecionar(p: Parada) { selecionada = p.id; escopo.launch { folha.abrirAte() } }

    val cores = sol.rotas.associate { it.carro to corCarro(it.carro) }
    val linhas = remember(calculo, alt, feita, foco, cores) { sol.rotas.mapIndexed { i, r -> Linha(trajetos[i], cores[r.carro]!!, apagada = foco != null && foco != r.carro) } }
    val pontos = ArrayList<Parada?>()
    val marcadores = buildList {
        for (r in sol.rotas) r.paradas.forEachIndexed { k, i ->
            val p = calculo.paradas[i]
            pontos.add(p)
            add(Marcador(aberta.x(p.lon), aberta.y(p.lat), "${k + 1}", cores[r.carro]!!, destaque = p.id == selecionada, apagado = foco != null && foco != r.carro, ultima = agora(p).ultima && !modo.destino))
        }
        pontos.add(null)
        add(Marcador(aberta.x(calculo.partida.lon), aberta.y(calculo.partida.lat), modo.letraPonto, OdTema.cores.texto, partida = true))
    }
    fun enquadrar() {
        val vistas = linhas.filter { !it.apagada }
        val marcas = marcadores.filter { !it.apagado }
        val xs = marcas.map { it.x } + vistas.flatMap { l -> l.pontos.filterIndexed { k, _ -> k % 2 == 0 } }
        val ys = marcas.map { it.y } + vistas.flatMap { l -> l.pontos.filterIndexed { k, _ -> k % 2 == 1 } }
        camera.enquadrar(
            xs.min() - 100, ys.min() - 100, xs.max() + 100, ys.max() + 100,
            margem = with(dens) { 24.dp.toPx() }, cima = with(dens) { 72.dp.toPx() } + topoStatus, baixo = folhaPx,
        )
    }
    LaunchedEffect(calculo, alt, foco, folhaPx.toInt()) { if (folhaPx > 0f) enquadrar() }

    // a ordem de copiar: as paradas de cada carro e, no mesmo destino, o destino no fim (cada carro tem o seu); com a volta, a partida
    class Passo(val chave: Long, val parada: Parada, val carro: Int, val rotulo: String)
    val passos = sol.rotas.flatMap { r ->
        r.paradas.mapIndexed { k, i -> Passo(calculo.paradas[i].id, calculo.paradas[i], r.carro, "parada ${k + 1}") } +
            if (modo.destino) listOf(Passo(chaveDestino(r.carro), calculo.partida, r.carro, "destino"))
            else if (calculo.volta) listOf(Passo(chaveDestino(r.carro), calculo.partida, r.carro, "volta")) else emptyList()
    }
    val proximo = passos.firstOrNull { it.chave !in copiadas && (foco == null || it.carro == foco) }

    var ultimoCopiado by rememberSaveable { mutableStateOf<String?>(null) }
    fun copiarPasso(p: Passo) {
        copiar(contexto, enderecoParaColar(aberta, p.parada))
        modelo.marcarCopiada(p.chave)
        ultimoCopiado = p.parada.titulo
    }
    fun copiarParada(p: Parada) { passos.firstOrNull { it.chave == p.id }?.let { copiarPasso(it) } }

    fun mudarTravas(p: Parada, trava: Int? = null, ultima: Boolean? = null, posicao: Int? = null) {
        escopo.launch { modelo.mudarTravas(p, trava, ultima, posicao)?.let { toasts.mostrar(it, OdTipoToast.Erro) } }
    }

    fun abrirNoMaps(r: RotaCarro) {
        val links = Links.googleMaps(calculo.pontosDoCarro(r), paradasNoMaps(contexto))
        if (links.size > 1) partes = r.carro
        else if (!abrirLink(contexto, links[0].url, PACOTE_MAPS)) toasts.mostrar("Nenhum app do celular abriu o link.", OdTipoToast.Erro)
    }
    fun abrirNoUber(r: RotaCarro) {
        if (!abrirLink(contexto, Links.uber(calculo.pontosDoCarro(r)), PACOTE_UBER)) toasts.mostrar("Nenhum app do celular abriu o link.", OdTipoToast.Erro)
    }

    TelaMapaFolha(
        folha, toasts, lista = lista,
        barraInferior = { EspacoNavegacao() },
        mapa = { alturaMeio, alturaFolha ->
            // enquadra pela folha no meio, para os pontos não ficarem por baixo dela
            SideEffect { folhaPx = alturaMeio }
            Mapa(
                camera, aberta.desenho, Modifier.fillMaxSize(), marcadores = marcadores, linhas = linhas,
                aoTocarMarcador = { i -> pontos[i]?.let { selecionar(it) } },
                aoTocar = { _, _ -> selecionada = null },
                creditoBaixo = alturaFolha, descricao = "Trajeto de cada carro",
            )
        },
        sobreMapa = {
            BotaoMapa(OdIcones.Voltar, "Voltar para a lista", aoVoltar, Modifier.align(Alignment.TopStart).padding(OdEspacos.e3))
            Row(Modifier.align(Alignment.TopEnd).padding(OdEspacos.e3), horizontalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
                BotaoMapa(Icones.Enquadrar, "Enquadrar os trajetos", { enquadrar() })
                BotaoMapa(
                    Icones.Compartilhar, if (foco == null) "Compartilhar o resumo" else "Compartilhar o carro $foco",
                    { compartilhar(contexto, resumo(aberta.salva.nome, calculo, sol, foco)) },
                )
            }
        },
        cabecalho = {
            if (sel != null) {
                val (r, k) = posicao[sel.id] ?: return@TelaMapaFolha
                CabecalhoDetalhes("${k + 1}", cores[r.carro]!!, false, sel.titulo, sel.endereco.takeIf { sel.nome.isNotBlank() }) { selecionada = null }
            } else CabecalhoResultado(calculo, sol, solucoes, alt, manual = feita != null, aoMelhor = { modelo.voltarAMelhorOrdem() }) { modelo.escolherAlternativa(it) }
        },
        rodape = if (travasMudaram) ({
            OdBotao("Recalcular", {
                escopo.launch { modelo.calcular()?.let { toasts.mostrar(it, OdTipoToast.Erro) } }
            }, Modifier.fillMaxWidth(), OdTipoBotao.Primario, icone = OdIcones.Refazer, carregando = calculando)
        }) else if (sel != null) null else ({
            // copia, cola no Uber, volta e copia a seguinte: sempre no mesmo botão, sem procurar na lista
            if (proximo != null) {
                val onde = if (sol.rotas.size > 1) "carro ${proximo.carro}, ${proximo.rotulo}" else proximo.rotulo
                OdBotao("Copiar $onde", { copiarPasso(proximo) }, Modifier.fillMaxWidth(), OdTipoBotao.Primario, icone = OdIcones.Copiar)
            }
            OdAjuda(
                when {
                    proximo == null -> if (foco == null) "Todos os endereços foram copiados." else "Os endereços deste carro foram copiados."
                    ultimoCopiado != null -> "Copiado: $ultimoCopiado"
                    else -> "Copie, cole no Uber e volte para copiar o seguinte."
                },
            )
        }),
    ) {
        if (sel != null) {
            val (r, k) = posicao[sel.id] ?: return@TelaMapaFolha
            item("detalhes-${sel.id}") {
                Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e3)) {
                    Text(
                        (if (modo.entrega) "Parada ${k + 1} da entrega" else "Parada ${k + 1} do carro ${r.carro}") +
                            (if (modo.comCarros) " · ${modo.pessoasNaParada(sel.pessoas)}" else ""),
                        style = OdTema.tipografia.bodyMd, color = c.texto2,
                    )
                    OdGrupoConfig("Travas") {
                        val eu = agora(sel)
                        if (modo.comCarros) OdLinhaInterruptor(
                            "Travar no carro ${r.carro}", eu.trava == r.carro, { mudarTravas(sel, trava = if (it) r.carro else 0) },
                            descricao = when (val t = eu.trava) {
                                0, r.carro -> "Nos próximos cálculos, a parada fica neste carro"
                                else -> "Hoje está travada no carro $t"
                            },
                            icone = OdIcones.Cadeado,
                        )
                        OdLinhaInterruptor(
                            "Travar na posição ${k + 1}", eu.posicao == k + 1, { mudarTravas(sel, posicao = if (it) k + 1 else 0) },
                            descricao = when (val t = eu.posicao) {
                                0, k + 1 -> if (modo.entrega) "É sempre a ${k + 1}ª parada; o resto é recalculado" else "É sempre a ${k + 1}ª parada do carro; o resto é recalculado"
                                else -> "Hoje está travada na posição $t"
                            },
                            icone = Icones.Fixar,
                        )
                        if (!modo.destino) OdLinhaInterruptor(
                            "Travar como última parada", eu.ultima, { mudarTravas(sel, ultima = it) },
                            descricao = if (calculo.volta) "É a última antes de voltar à partida" else if (modo.entrega) "A entrega termina nela" else "O carro que tiver esta parada termina nela", icone = Icones.Bandeira,
                        )
                    }
                    Text("Ao travar ou destravar, o cálculo é refeito na hora" + if (feita != null) ", e a sua ordem dá lugar à calculada." else ".", style = OdTema.tipografia.bodySm, color = c.texto3)
                    OdBotao(
                        if (sel.id in copiadas) "Copiar o endereço de novo" else "Copiar o endereço", { copiarParada(sel) },
                        Modifier.fillMaxWidth(), OdTipoBotao.Secundario, icone = OdIcones.Copiar,
                    )
                }
            }
            return@TelaMapaFolha
        }
        if (!calculo.resultado.exato) item("aviso") {
            Aviso("Com mais de 15 paradas, o resultado é uma aproximação: bom, mas pode não ser o melhor possível.", OdIcones.Aviso)
        }
        for (r in sol.rotas) item("carro-${r.carro}-$alt") {
            CartaoCarro(
                r, cores[r.carro]!!, r.paradas.map { calculo.paradas[it] }, calculo, mostrarCarro = !modo.entrega,
                agora = ::agora, aoTocar = { selecionar(it) },
                copiadas = copiadas, proxima = proximo?.chave, aoCopiar = { copiarParada(it) },
                aoCopiarPonto = {
                    copiar(contexto, enderecoParaColar(aberta, calculo.partida)); toasts.mostrar("Partida copiada")
                },
                aoCopiarFim = {
                    passos.firstOrNull { it.chave == chaveDestino(r.carro) }?.let { copiarPasso(it) }
                },
                emFoco = foco == r.carro, aoFocar = if (sol.rotas.size > 1) ({ foco = if (foco == r.carro) null else r.carro }) else null,
                folha = folha, lista = lista,
                aoMover = { de, para -> modelo.moverParada(r.carro, de, para)?.let { toasts.mostrar(it, OdTipoToast.Aviso) } },
                grupo = grupo, outrosCarros = sol.rotas.map { it.carro } - r.carro,
                aoTrocar = { de, carro, lugar -> modelo.moverParaCarro(r.carro, de, carro, lugar)?.let { toasts.mostrar(it, OdTipoToast.Aviso) } },
                aoMaps = { abrirNoMaps(r) }, aoUber = { abrirNoUber(r) },
            )
        }
        item("ajuda-uber") {
            OdAjuda("No Uber, confira se todas as paradas entraram na ordem. Se faltar alguma, use o botão de copiar cada endereço.")
        }
    }

    partes?.let { carro ->
        val r = sol.rotas.firstOrNull { it.carro == carro }
        if (r == null) partes = null else FolhaPartes(calculo.pontosDoCarro(r), paradasNoMaps(contexto), aoFechar = { partes = null }) { url ->
            if (!abrirLink(contexto, url, PACOTE_MAPS)) toasts.mostrar("Nenhum app do celular abriu o link.", OdTipoToast.Erro)
        }
    }
}

/** O trajeto não cabe num link só: as partes, em ordem, com as já abertas marcadas. */
@Composable
private fun FolhaPartes(pontos: List<PontoLink>, maximo: Int, aoFechar: () -> Unit, aoAbrir: (String) -> Unit) {
    val links = remember(pontos, maximo) { Links.googleMaps(pontos, maximo) }
    var abertas by rememberSaveable { mutableStateOf(listOf<Int>()) }
    OdFolhaInferior(
        aoFechar, titulo = "Abrir no Google Maps em ${links.size} partes",
        descricao = (if (maximo == Links.PARADAS_MAPS_APP) "O Google Maps aceita até $maximo paradas entre o começo e o fim."
        else "No navegador, o Google Maps aceita até $maximo paradas entre o começo e o fim.") +
            " Ao chegar ao fim de uma parte, volte aqui e abra a seguinte.",
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            links.forEachIndexed { i, l ->
                LinhaLista(
                    "Parte ${i + 1}" + if (i in abertas) " (já aberta)" else "", subtitulo = "De ${pontos[l.de].nome} até ${pontos[l.ate].nome}",
                    aoClicar = { abertas = (abertas + i).distinct(); aoAbrir(l.url) },
                    inicio = { Icon(if (i in abertas) Icones.Conferido else Icones.Rota, null, Modifier.size(22.dp)) },
                ) { Icon(OdIcones.Seta, null, Modifier.size(18.dp)) }
            }
        }
    }
}

/** Cabeçalho do resultado: distância total em destaque e as alternativas, fáceis de alternar. */
@Composable
private fun CabecalhoResultado(calculo: Calculo, sol: Solucao, solucoes: List<Solucao>, alt: Int, manual: Boolean, aoMelhor: () -> Unit, aoEscolher: (Int) -> Unit) {
    val c = OdTema.cores
    Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(OdEspacos.e3)) {
            Column(Modifier.weight(1f)) {
                Text("Distância total", style = OdTema.tipografia.labelSm, color = c.texto2)
                Text(Texto.distancia(sol.metros), style = OdTema.tipografia.headlineMd, color = c.texto)
            }
            val n = sol.rotas.size
            Text(
                when {
                    calculo.entrega -> "${calculo.paradas.size} ${if (calculo.paradas.size == 1) "parada" else "paradas"}" + if (calculo.volta) " e a volta à partida" else ""
                    calculo.modo.destino -> "$n ${if (n == 1) "carro" else "carros"} até ${calculo.partida.titulo}"
                    else -> "$n ${if (n == 1) "carro" else "carros"} saindo de ${calculo.partida.titulo}"
                },
                style = OdTema.tipografia.bodySm, color = c.texto2, maxLines = 2,
                modifier = Modifier.weight(1f).padding(bottom = 4.dp),
            )
        }
        if (manual) {
            val texto = @Composable { m: Modifier ->
                Column(m.semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text("Sua ordem", style = OdTema.tipografia.uiMedio, color = c.primaria.texto)
                    Text(OrdemManual.diferenca(sol.metros, solucoes[0].metros), style = OdTema.tipografia.bodySm, color = c.texto)
                }
            }
            val botao = @Composable { m: Modifier -> OdBotao("Voltar à melhor", aoMelhor, m.semantics { contentDescription = "Voltar à melhor ordem" }, icone = OdIcones.Restaurar) }
            // com letra grande não cabem lado a lado
            if (LocalDensity.current.fontScale > 1.15f) { texto(Modifier); botao(Modifier.fillMaxWidth()) }
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OdEspacos.e2)) { texto(Modifier.weight(1f)); botao(Modifier) }
        } else if (solucoes.size > 1) OdSegmentado(
            solucoes.indices.map { i -> i to if (i == 0) "Melhor" else "${i + 1}ª +${Texto.distancia(solucoes[i].metros - solucoes[0].metros)}" },
            alt, aoEscolher,
        )
    }
}

/** Cartão de um carro: cor, número, pessoas e a distância em destaque, com as paradas em trajeto. */
@Composable
private fun CartaoCarro(
    r: RotaCarro, cor: Color, paradas: List<Parada>, calculo: Calculo, mostrarCarro: Boolean,
    agora: (Parada) -> Parada, aoTocar: (Parada) -> Unit,
    copiadas: Set<Long>, proxima: Long?, aoCopiar: (Parada) -> Unit, aoCopiarPonto: () -> Unit, aoCopiarFim: () -> Unit,
    emFoco: Boolean, aoFocar: (() -> Unit)?,
    folha: EstadoFolha, lista: LazyListState, aoMover: (de: Int, para: Int) -> Unit,
    grupo: GrupoArrasto, outrosCarros: List<Int>, aoTrocar: (de: Int, carro: Int, lugar: Int?) -> Unit, aoMaps: () -> Unit, aoUber: () -> Unit,
) {
    val c = OdTema.cores
    val modo = calculo.modo
    Column(
        Modifier.cartaoDoGrupo(grupo, r.carro).fillMaxWidth().background(c.superficieAlta, RoundedCornerShape(OdRaios.painel))
            .then(if (grupo.recebe(r.carro)) Modifier.border(2.dp, c.primaria.cor, RoundedCornerShape(OdRaios.painel)) else Modifier)
            .padding(vertical = OdEspacos.e3),
        verticalArrangement = Arrangement.spacedBy(OdEspacos.e1),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .then(if (aoFocar != null) Modifier.odClicavel(aoFocar, rotulo = if (emFoco) "Mostrar todos os carros no mapa" else "Mostrar só este carro no mapa") else Modifier)
                .padding(horizontal = OdEspacos.e4),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OdEspacos.e3),
        ) {
            Box(Modifier.size(40.dp).background(cor, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(Icones.Carro, null, Modifier.size(22.dp), tint = io.github.andrexagris.opendesign.odTextoSobre(cor))
            }
            Column(Modifier.weight(1f)) {
                Text(if (mostrarCarro) "Carro ${r.carro}" else "Entrega", style = OdTema.tipografia.titleMd, color = c.texto)
                if (emFoco) Text("Só este carro no mapa", style = OdTema.tipografia.bodySm, color = c.primaria.texto)
                else Text(
                    if (modo.comCarros) "${pessoas(paradas.sumOf { it.pessoas })} · ${paradas.size} ${if (paradas.size == 1) "parada" else "paradas"}"
                    else "${paradas.size} ${if (paradas.size == 1) "parada" else "paradas"}",
                    style = OdTema.tipografia.bodySm, color = c.texto2,
                )
            }
            Text(Texto.distancia(r.metros), style = OdTema.tipografia.titleLg.copy(fontWeight = FontWeight.Bold), color = c.texto)
        }
        Column(Modifier.padding(horizontal = OdEspacos.e2)) {
            val linha = cor.copy(alpha = 0.7f)
            val total = paradas.size + if (calculo.volta) 2 else 1
            if (!modo.destino) {
                ItemTrajeto(true, false, linha, vao = 0.dp, marcador = { NumeroParada(modo.letraPonto, OdTema.cores.texto, tamanho = 28.dp, quadrado = true) },
                    fim = { BotaoCopiar(false, false, "Copiar o endereço da partida", aoCopiarPonto) },
                ) {
                    TextosParada(calculo.partida.titulo, "Partida")
                }
            }
            ListaArrastavel(paradas.size, folha, lista, aoMover, grupo, r.carro, outrosCarros, aoTrocar) { i, arrastar ->
                val p = paradas[i]
                val k = i + if (modo.destino) 0 else 1
                val copiada = p.id in copiadas
                val sub = buildList {
                    if (copiada) add("copiada")
                    if (modo.comCarros && p.pessoas != 1) add(modo.pessoasNaParada(p.pessoas))
                    if (p.nome.isNotBlank()) add(p.endereco)
                }.joinToString(" · ").ifBlank { null }
                ItemTrajeto(
                    k == 0, k == total - 1, linha, modifier = arrastar, vao = 0.dp,
                    marcador = { NumeroParada("${i + 1}", if (copiada) cor.copy(alpha = 0.45f) else cor) },
                    aoClicar = { aoTocar(p) }, rotulo = "Parada ${i + 1}: ${p.titulo}",
                    fim = {
                        SelosTrava(agora(p), modo)
                        BotaoCopiar(copiada, p.id == proxima, "Copiar o endereço da parada ${i + 1}") { aoCopiar(p) }
                    },
                ) { TextosParada(p.titulo, sub, apagado = copiada, linhasTitulo = if (p.nome.isBlank()) 2 else 1) }
            }
            if (calculo.volta) ItemTrajeto(
                false, true, linha, vao = 0.dp, marcador = { NumeroParada(modo.letraPonto, OdTema.cores.texto, tamanho = 28.dp, quadrado = true) },
                fim = { chaveDestino(r.carro).let { BotaoCopiar(it in copiadas, it == proxima, "Copiar o endereço da volta", aoCopiarFim) } },
            ) { TextosParada(calculo.partida.titulo, "Volta à partida") }
            if (modo.destino) {
                ItemTrajeto(false, true, linha, vao = 0.dp, marcador = { NumeroParada(modo.letraPonto, OdTema.cores.texto, tamanho = 28.dp, quadrado = true) },
                    fim = { chaveDestino(r.carro).let { BotaoCopiar(it in copiadas, it == proxima, "Copiar o endereço do destino", aoCopiarFim) } },
                ) {
                    TextosParada(calculo.partida.titulo, "Destino")
                }
            }
        }
        if (paradas.size > 1) OdAjuda(if (outrosCarros.isEmpty()) "Para mudar a ordem, segure uma parada e arraste." else "Segure uma parada e arraste para mudar a ordem ou levar para outro carro.", Modifier.padding(horizontal = OdEspacos.e4))
        Row(Modifier.padding(horizontal = OdEspacos.e4).padding(top = OdEspacos.e2), horizontalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
            val oQue = if (mostrarCarro) "o carro ${r.carro}" else "a entrega"
            OdBotao("Google Maps", aoMaps, Modifier.weight(1.5f).semantics { contentDescription = "Abrir $oQue no Google Maps" }, OdTipoBotao.Contornado)
            OdBotao("Uber", aoUber, Modifier.weight(1f).semantics { contentDescription = "Abrir $oQue no Uber" }, OdTipoBotao.Contornado)
        }
    }
}

/**
 * Copiar o endereço de uma parada. A próxima da ordem fica destacada; as já copiadas mostram o visto (e
 * continuam tocáveis, para copiar de novo).
 */
@Composable
private fun BotaoCopiar(copiada: Boolean, proxima: Boolean, descricao: String, aoClicar: () -> Unit) {
    val c = OdTema.cores
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .background(if (proxima) c.primaria.cor else androidx.compose.ui.graphics.Color.Transparent)
            .odClicavel(aoClicar, linha = false).semantics { contentDescription = if (copiada) "$descricao (já copiada)" else descricao },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (copiada) Icones.Conferido else OdIcones.Copiar, null, Modifier.size(22.dp),
            tint = when { proxima -> c.primaria.sobre; copiada -> c.primaria.texto; else -> c.texto2 },
        )
    }
}

/** Chave do destino de um carro entre as copiadas: negativa, para não se confundir com o id de uma parada. */
private fun chaveDestino(carro: Int) = -carro.toLong()

/** Endereço no formato para colar no Uber: "Rua X, 123 - Bairro, Cidade". */
fun enderecoParaColar(aberta: CidadeAberta, p: Parada): String = "${p.endereco}, ${aberta.salva.nome}"

/**
 * Texto para mandar no grupo: cada carro com as paradas em ordem, prontas para ler no WhatsApp. Com [carro], só ele
 * (para mandar a quem vai naquele carro). Sem marcas de negrito, que apareceriam como asteriscos em outros apps.
 */
internal fun resumo(cidade: String, calculo: Calculo, s: Solucao, carro: Int? = null): String = buildString {
    val modo = calculo.modo
    fun nome(p: Parada) = if (p.nome.isNotBlank()) "${p.nome} (${p.endereco})" else p.endereco
    val rotas = s.rotas.filter { carro == null || it.carro == carro }
    appendLine(if (modo.entrega) "Entrega em $cidade" else if (modo.destino) "Caronas para ${calculo.partida.titulo}, $cidade" else "Caronas saindo de ${calculo.partida.titulo}, $cidade")
    if (!modo.destino) appendLine("Partida: ${nome(calculo.partida)}")
    for (r in rotas) {
        val paradas = r.paradas.map { calculo.paradas[it] }
        appendLine()
        if (modo.comCarros) appendLine("Carro ${r.carro} · ${pessoas(paradas.sumOf { it.pessoas })} · ${Texto.distancia(r.metros)}")
        paradas.forEachIndexed { k, p -> appendLine("${k + 1}. ${nome(p)}${if (modo.comCarros && p.pessoas > 1) " · ${pessoas(p.pessoas)}" else ""}") }
        if (modo.destino) appendLine("Destino: ${nome(calculo.partida)}")
        if (calculo.volta) appendLine("Volta à partida")
    }
    if (rotas.size > 1 || modo.entrega) { appendLine(); append("Total: ${Texto.distancia(s.metros)}") }
}.trimEnd()

const val PACOTE_MAPS = "com.google.android.apps.maps"
const val PACOTE_UBER = "com.ubercab"

/** Quantas paradas no meio cabem num link do Google Maps neste celular: menos quando ele abre no navegador. */
fun paradasNoMaps(contexto: Context): Int {
    val temApp = runCatching { contexto.packageManager.getApplicationInfo(PACOTE_MAPS, 0).enabled }.getOrDefault(false)
    return if (temApp) Links.PARADAS_MAPS_APP else Links.PARADAS_MAPS_NAVEGADOR
}

/** Abre o link no app dele ou, sem o app, no navegador; false se nada abriu. */
fun abrirLink(contexto: Context, url: String, pacote: String): Boolean = listOf(pacote, null).any { p ->
    try { contexto.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).setPackage(p)); true } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }
}

fun copiar(contexto: Context, texto: String, rotulo: String = "Endereço") {
    val cm = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(rotulo, texto))
}

private fun compartilhar(contexto: Context, texto: String) {
    val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, texto) }
    contexto.startActivity(Intent.createChooser(i, "Compartilhar resumo"))
}

