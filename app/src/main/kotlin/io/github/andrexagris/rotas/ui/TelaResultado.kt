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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import io.github.andrexagris.opendesign.OdAjuda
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
    val escolhida by modelo.alternativa.collectAsState()
    val solucoes = calculo.resultado.solucoes
    val alt = escolhida.coerceIn(0, solucoes.lastIndex)
    val sol = solucoes[alt]
    /** Carro em destaque no mapa (os outros ficam apagados), ou null. */
    var foco by remember(calculo, alt) { mutableStateOf<Int?>(null) }
    val camera = remember { CameraMapa() }
    val folha = rememberEstadoFolha()
    val dens = LocalDensity.current
    var folhaPx by remember { mutableFloatStateOf(0f) }
    val topoStatus = WindowInsets.statusBars.getTop(dens).toFloat()
    var selecionada by remember { mutableStateOf<Long?>(null) }
    BackHandler(enabled = selecionada != null || foco != null) { if (selecionada != null) selecionada = null else foco = null }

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
    val linhas = remember(calculo, alt, foco, cores) { sol.rotas.mapIndexed { i, r -> Linha(calculo.trajetos[alt][i], cores[r.carro]!!, apagada = foco != null && foco != r.carro) } }
    val pontos = ArrayList<Parada?>()
    val marcadores = buildList {
        for (r in sol.rotas) r.paradas.forEachIndexed { k, i ->
            val p = calculo.paradas[i]
            pontos.add(p)
            add(Marcador(aberta.x(p.lon), aberta.y(p.lat), "${k + 1}", cores[r.carro]!!, destaque = p.id == selecionada, apagado = foco != null && foco != r.carro, ultima = ultimaDe(p) && !modo.destino))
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
    LaunchedEffect(calculo, alt, foco, folhaPx > 0f) { if (folhaPx > 0f) enquadrar() }

    // a ordem de copiar: as paradas de cada carro e, no mesmo destino, o destino no fim (cada carro tem o seu)
    class Passo(val chave: Long, val parada: Parada, val carro: Int, val rotulo: String)
    val passos = sol.rotas.flatMap { r ->
        r.paradas.mapIndexed { k, i -> Passo(calculo.paradas[i].id, calculo.paradas[i], r.carro, "parada ${k + 1}") } +
            if (modo.destino) listOf(Passo(chaveDestino(r.carro), calculo.partida, r.carro, "destino")) else emptyList()
    }
    val proximo = passos.firstOrNull { it.chave !in copiadas && (foco == null || it.carro == foco) }

    var ultimoCopiado by rememberSaveable { mutableStateOf<String?>(null) }
    fun copiarPasso(p: Passo) {
        copiar(contexto, enderecoParaColar(aberta, p.parada))
        modelo.marcarCopiada(p.chave)
        ultimoCopiado = p.parada.titulo
    }
    fun copiarParada(p: Parada) { passos.firstOrNull { it.chave == p.id }?.let { copiarPasso(it) } }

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
            } else CabecalhoResultado(calculo, sol, solucoes, alt) { modelo.escolherAlternativa(it) }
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
                copiadas = copiadas, proxima = proximo?.chave, aoCopiar = { copiarParada(it) },
                aoCopiarPonto = {
                    if (modo.destino) passos.firstOrNull { it.chave == chaveDestino(r.carro) }?.let { copiarPasso(it) }
                    else { copiar(contexto, enderecoParaColar(aberta, calculo.partida)); toasts.mostrar("Partida copiada") }
                },
                emFoco = foco == r.carro, aoFocar = if (sol.rotas.size > 1) ({ foco = if (foco == r.carro) null else r.carro }) else null,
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
    copiadas: Set<Long>, proxima: Long?, aoCopiar: (Parada) -> Unit, aoCopiarPonto: () -> Unit,
    emFoco: Boolean, aoFocar: (() -> Unit)?,
) {
    val c = OdTema.cores
    val modo = calculo.modo
    Column(
        Modifier.fillMaxWidth().background(c.superficieAlta, RoundedCornerShape(OdRaios.painel)).padding(vertical = OdEspacos.e3),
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
            val total = paradas.size + 1
            var k = 0
            if (!modo.destino) {
                ItemTrajeto(true, false, linha, vao = 0.dp, marcador = { NumeroParada(modo.letraPonto, OdTema.cores.texto, tamanho = 28.dp, quadrado = true) },
                    fim = { BotaoCopiar(false, false, "Copiar o endereço da partida", aoCopiarPonto) },
                ) {
                    TextosParada(calculo.partida.titulo, "Partida")
                }
                k++
            }
            paradas.forEachIndexed { i, p ->
                val copiada = p.id in copiadas
                val sub = buildList {
                    if (copiada) add("copiada")
                    if (modo.comCarros && p.pessoas != 1) add(modo.pessoasNaParada(p.pessoas))
                    if (p.nome.isNotBlank()) add(p.endereco)
                }.joinToString(" · ").ifBlank { null }
                ItemTrajeto(
                    k == 0, k == total - 1, linha, vao = 0.dp,
                    marcador = { NumeroParada("${i + 1}", if (copiada) cor.copy(alpha = 0.45f) else cor) },
                    aoClicar = { aoTocar(p) }, rotulo = "Parada ${i + 1}: ${p.titulo}",
                    fim = {
                        SelosTrava(p, modo, travaDe(p), ultimaDe(p))
                        BotaoCopiar(copiada, p.id == proxima, "Copiar o endereço da parada ${i + 1}") { aoCopiar(p) }
                    },
                ) { TextosParada(p.titulo, sub, apagado = copiada, linhasTitulo = if (p.nome.isBlank()) 2 else 1) }
                k++
            }
            if (modo.destino) {
                ItemTrajeto(false, true, linha, vao = 0.dp, marcador = { NumeroParada(modo.letraPonto, OdTema.cores.texto, tamanho = 28.dp, quadrado = true) },
                    fim = { chaveDestino(r.carro).let { BotaoCopiar(it in copiadas, it == proxima, "Copiar o endereço do destino", aoCopiarPonto) } },
                ) {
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
    }
    if (rotas.size > 1 || modo.entrega) { appendLine(); append("Total: ${Texto.distancia(s.metros)}") }
}.trimEnd()

fun copiar(contexto: Context, texto: String, rotulo: String = "Endereço") {
    val cm = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(rotulo, texto))
}

private fun compartilhar(contexto: Context, texto: String) {
    val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, texto) }
    contexto.startActivity(Intent.createChooser(i, "Compartilhar resumo"))
}

