package io.github.andrexagris.rotas.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import io.github.andrexagris.opendesign.odClicavel
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdGrupoConfig
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdLinhaInterruptor
import io.github.andrexagris.opendesign.OdRaios
import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.rotas.Calculo
import io.github.andrexagris.rotas.CidadeAberta
import io.github.andrexagris.rotas.Modelo
import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.mapa.CameraMapa
import io.github.andrexagris.rotas.mapa.Linha
import io.github.andrexagris.rotas.mapa.Mapa
import io.github.andrexagris.rotas.mapa.Marcador
import io.github.andrexagris.rotas.nucleo.RotaCarro
import io.github.andrexagris.rotas.nucleo.Solucao
import io.github.andrexagris.rotas.nucleo.Texto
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
    var alt by remember(calculo) { mutableIntStateOf(0) }
    val solucoes = calculo.resultado.solucoes
    val sol = solucoes[alt.coerceIn(0, solucoes.lastIndex)]
    val camera = remember { CameraMapa() }
    val folha = rememberEstadoFolha()
    val dens = LocalDensity.current
    var folhaPx by remember { mutableFloatStateOf(0f) }
    val topoStatus = WindowInsets.statusBars.getTop(dens).toFloat()
    var selecionada by remember { mutableStateOf<Long?>(null) }
    BackHandler(enabled = selecionada != null) { selecionada = null }

    // travas atuais (podem ter mudado desde o cálculo)
    val atual = todas.orEmpty().associateBy { it.id }
    fun travaDe(p: Parada) = atual[p.id]?.trava ?: p.trava
    fun ultimaDe(p: Parada) = atual[p.id]?.ultima ?: p.ultima
    val travasMudaram = calculo.paradas.any { travaDe(it) != it.trava || ultimaDe(it) != it.ultima }

    // onde está cada parada nesta alternativa: carro e posição
    val posicao = HashMap<Long, Pair<RotaCarro, Int>>()
    for (r in sol.rotas) r.paradas.forEachIndexed { k, i -> posicao[calculo.paradas[i].id] = r to k }
    val sel = calculo.paradas.firstOrNull { it.id == selecionada }
    fun selecionar(p: Parada) { selecionada = p.id; escopo.launch { folha.abrirAte(EstadoFolha.MEIO) } }

    val cores = sol.rotas.associate { it.carro to corCarro(it.carro) }
    val linhas = sol.rotas.mapIndexed { i, r -> Linha(calculo.trajetos[alt][i], cores[r.carro]!!) }
    val pontos = ArrayList<Parada?>()
    val marcadores = buildList {
        for (r in sol.rotas) r.paradas.forEachIndexed { k, i ->
            val p = calculo.paradas[i]
            pontos.add(p)
            add(Marcador(aberta.x(p.lon), aberta.y(p.lat), "${k + 1}", cores[r.carro]!!, destaque = p.id == selecionada, ultima = ultimaDe(p) && !modo.destino))
        }
        pontos.add(null)
        add(Marcador(aberta.x(calculo.partida.lon), aberta.y(calculo.partida.lat), modo.letraPonto, OdTema.cores.texto, partida = true))
    }
    fun enquadrar() {
        val xs = marcadores.map { it.x } + linhas.flatMap { l -> l.pontos.filterIndexed { k, _ -> k % 2 == 0 } }
        val ys = marcadores.map { it.y } + linhas.flatMap { l -> l.pontos.filterIndexed { k, _ -> k % 2 == 1 } }
        camera.enquadrar(
            xs.min() - 100, ys.min() - 100, xs.max() + 100, ys.max() + 100,
            margem = with(dens) { 24.dp.toPx() }, cima = with(dens) { 72.dp.toPx() } + topoStatus, baixo = folhaPx,
        )
    }
    LaunchedEffect(calculo, alt, folhaPx > 0f) { if (folhaPx > 0f) enquadrar() }

    fun copiarParada(p: Parada) {
        val (r, k) = posicao[p.id] ?: return
        copiar(contexto, enderecoParaColar(aberta, p))
        modelo.marcarCopiada(p.id)
        toasts.mostrar(if (sol.rotas.size > 1) "Carro ${r.carro}: parada ${k + 1} copiada" else "Parada ${k + 1} copiada")
    }

    fun mudarTravas(p: Parada, trava: Int? = null, ultima: Boolean? = null) {
        escopo.launch { modelo.mudarTravas(p, trava, ultima)?.let { toasts.mostrar(it, OdTipoToast.Erro) } }
    }

    TelaMapaFolha(
        folha, toasts,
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
                BotaoMapa(Icones.Compartilhar, "Compartilhar o resumo", { compartilhar(contexto, resumo(aberta, calculo, sol)) })
            }
        },
        cabecalho = {
            if (sel != null) {
                val (r, k) = posicao[sel.id] ?: return@TelaMapaFolha
                CabecalhoDetalhes("${k + 1}", cores[r.carro]!!, false, sel.titulo, sel.endereco.takeIf { sel.nome.isNotBlank() }) { selecionada = null }
            } else CabecalhoResultado(calculo, sol, solucoes, alt) { alt = it }
        },
        rodape = if (travasMudaram) ({
            OdBotao("Recalcular", {
                escopo.launch { modelo.calcular()?.let { toasts.mostrar(it, OdTipoToast.Erro) } }
            }, Modifier.fillMaxWidth(), OdTipoBotao.Primario, icone = OdIcones.Refazer, carregando = calculando)
        }) else null,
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
                    if (modo.comCarros || !modo.destino) OdGrupoConfig("Travas") {
                        if (modo.comCarros) OdLinhaInterruptor(
                            "Travar no carro ${r.carro}", travaDe(sel) == r.carro, { mudarTravas(sel, trava = if (it) r.carro else 0) },
                            descricao = when (val t = travaDe(sel)) {
                                0, r.carro -> "Nos próximos cálculos, a parada fica neste carro"
                                else -> "Hoje está travada no carro $t"
                            },
                            icone = OdIcones.Cadeado,
                        )
                        if (!modo.destino) OdLinhaInterruptor(
                            "Travar como última parada", ultimaDe(sel), { mudarTravas(sel, ultima = it) },
                            descricao = "O carro que tiver esta parada termina nela", icone = Icones.Bandeira,
                        )
                    }
                    Text("Ao travar ou destravar, o cálculo é refeito na hora.", style = OdTema.tipografia.bodySm, color = c.texto3)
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
                travaDe = ::travaDe, ultimaDe = ::ultimaDe, aoTocar = { selecionar(it) },
                copiadas = copiadas, aoCopiar = { copiarParada(it) },
            )
        }
    }
}

/** Cabeçalho do resultado: distância total em destaque e as alternativas, fáceis de alternar. */
@Composable
private fun CabecalhoResultado(calculo: Calculo, sol: Solucao, solucoes: List<Solucao>, alt: Int, aoEscolher: (Int) -> Unit) {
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
                    calculo.entrega -> "${calculo.paradas.size} paradas"
                    calculo.modo.destino -> "$n ${if (n == 1) "carro" else "carros"} até ${calculo.partida.titulo}"
                    else -> "$n ${if (n == 1) "carro" else "carros"} saindo de ${calculo.partida.titulo}"
                },
                style = OdTema.tipografia.bodySm, color = c.texto2, maxLines = 2,
                modifier = Modifier.weight(1f).padding(bottom = 4.dp),
            )
        }
        if (solucoes.size > 1) OdSegmentado(
            solucoes.indices.map { i -> i to if (i == 0) "Melhor" else "${i + 1}ª +${Texto.distancia(solucoes[i].metros - solucoes[0].metros)}" },
            alt, aoEscolher,
        )
    }
}

/** Cartão de um carro: cor, número, pessoas e a distância em destaque, com as paradas em trajeto. */
@Composable
private fun CartaoCarro(
    r: RotaCarro, cor: Color, paradas: List<Parada>, calculo: Calculo, mostrarCarro: Boolean,
    travaDe: (Parada) -> Int, ultimaDe: (Parada) -> Boolean, aoTocar: (Parada) -> Unit,
    copiadas: Set<Long>, aoCopiar: (Parada) -> Unit,
) {
    val c = OdTema.cores
    val modo = calculo.modo
    Column(
        Modifier.fillMaxWidth().background(c.superficieAlta, RoundedCornerShape(OdRaios.painel)).padding(vertical = OdEspacos.e3),
        verticalArrangement = Arrangement.spacedBy(OdEspacos.e1),
    ) {
        Row(Modifier.padding(horizontal = OdEspacos.e4), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OdEspacos.e3)) {
            Box(Modifier.size(40.dp).background(cor, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(Icones.Carro, null, Modifier.size(22.dp), tint = io.github.andrexagris.opendesign.odTextoSobre(cor))
            }
            Column(Modifier.weight(1f)) {
                Text(if (mostrarCarro) "Carro ${r.carro}" else "Entrega", style = OdTema.tipografia.titleMd, color = c.texto)
                Text(
                    if (modo.comCarros) "${pessoas(paradas.sumOf { it.pessoas })} · ${paradas.size} ${if (paradas.size == 1) "parada" else "paradas"}"
                    else "${paradas.size} ${if (paradas.size == 1) "parada" else "paradas"}",
                    style = OdTema.tipografia.bodySm, color = c.texto2,
                )
            }
            Text(Texto.distancia(r.metros), style = OdTema.tipografia.titleLg.copy(fontWeight = FontWeight.Bold), color = c.texto)
        }
        Column(Modifier.padding(horizontal = OdEspacos.e2)) {
            val linha = cor.copy(alpha = 0.7f)
            val total = paradas.size + 1
            var k = 0
            if (!modo.destino) {
                ItemTrajeto(true, false, linha, vao = 0.dp, marcador = { NumeroParada(modo.letraPonto, OdTema.cores.texto, tamanho = 28.dp, quadrado = true) }) {
                    TextosParada(calculo.partida.titulo, "Partida")
                }
                k++
            }
            // a próxima a copiar, para seguir a ordem: copia, cola no Uber, volta e copia a seguinte
            val proxima = paradas.firstOrNull { it.id !in copiadas }?.id
            paradas.forEachIndexed { i, p ->
                val copiada = p.id in copiadas
                val sub = buildList {
                    if (copiada) add("copiada")
                    if (p.nome.isNotBlank()) add(p.endereco)
                    if (modo.comCarros) add(modo.pessoasNaParada(p.pessoas))
                }.joinToString(" · ").ifBlank { null }
                ItemTrajeto(
                    k == 0, k == total - 1, linha, vao = 0.dp,
                    marcador = { NumeroParada("${i + 1}", if (copiada) cor.copy(alpha = 0.45f) else cor) },
                    aoClicar = { aoTocar(p) }, rotulo = "Parada ${i + 1}: ${p.titulo}",
                    fim = {
                        SelosTrava(p, modo, travaDe(p), ultimaDe(p))
                        BotaoCopiar(copiada, p.id == proxima, "Copiar o endereço da parada ${i + 1}") { aoCopiar(p) }
                    },
                ) { TextosParada(p.titulo, sub, apagado = copiada) }
                k++
            }
            if (modo.destino) {
                ItemTrajeto(false, true, linha, vao = 0.dp, marcador = { NumeroParada(modo.letraPonto, OdTema.cores.texto, tamanho = 28.dp, quadrado = true) }) {
                    TextosParada(calculo.partida.titulo, "Destino")
                }
            }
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
        Modifier.size(44.dp).clip(CircleShape)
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

/** Endereço no formato para colar no Uber: "Rua X, 123 - Bairro, Cidade". */
fun enderecoParaColar(aberta: CidadeAberta, p: Parada): String = "${p.endereco}, ${aberta.salva.nome}"

private fun resumo(aberta: CidadeAberta, calculo: Calculo, s: Solucao): String = buildString {
    appendLine("Rotas · ${aberta.salva.nome}")
    appendLine("${calculo.modo.tituloPonto}: ${calculo.partida.titulo}")
    for (r in s.rotas) {
        appendLine()
        appendLine(if (calculo.entrega) "Entrega (${Texto.distancia(r.metros)}):" else "Carro ${r.carro} (${Texto.distancia(r.metros)}):")
        r.paradas.forEachIndexed { k, i ->
            val p = calculo.paradas[i]
            val nome = if (p.nome.isNotBlank()) "${p.nome} – ${p.endereco}" else p.endereco
            appendLine("${k + 1}. $nome")
        }
        if (calculo.modo.destino) appendLine("→ ${calculo.partida.titulo}")
    }
    appendLine()
    append("Total: ${Texto.distancia(s.metros)}")
}

fun copiar(contexto: Context, texto: String, rotulo: String = "Endereço") {
    val cm = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(rotulo, texto))
}

private fun compartilhar(contexto: Context, texto: String) {
    val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, texto) }
    contexto.startActivity(Intent.createChooser(i, "Compartilhar resumo"))
}

