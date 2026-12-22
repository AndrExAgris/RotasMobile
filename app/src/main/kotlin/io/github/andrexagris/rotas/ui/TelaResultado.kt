package io.github.andrexagris.rotas.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import io.github.andrexagris.opendesign.OdAjuda
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdBotaoIcone
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdRaios
import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.opendesign.OdTelaApp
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
import io.github.andrexagris.rotas.nucleo.Solucao
import io.github.andrexagris.rotas.nucleo.Texto
import kotlinx.coroutines.launch

@Composable
fun TelaResultado(modelo: Modelo, aberta: CidadeAberta, calculo: Calculo, toasts: OdToasts, aoVoltar: () -> Unit) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    val todas by modelo.paradasTodas.collectAsState()
    val calculando by modelo.calculando.collectAsState()
    var alt by remember(calculo) { mutableIntStateOf(0) }
    val solucoes = calculo.resultado.solucoes
    val sol = solucoes[alt.coerceIn(0, solucoes.lastIndex)]
    val camera = remember { CameraMapa() }

    // travas atuais (podem ter mudado desde o cálculo)
    val travaAtual = todas.orEmpty().associate { it.id to it.trava }
    val ultimaAtual = todas.orEmpty().associate { it.id to it.ultima }
    val travasMudaram = calculo.paradas.any { (travaAtual[it.id] ?: it.trava) != it.trava || (ultimaAtual[it.id] ?: it.ultima) != it.ultima }

    val cores = sol.rotas.associate { it.carro to corCarro(it.carro) }
    val linhas = sol.rotas.mapIndexed { i, r -> Linha(calculo.trajetos[alt][i], cores[r.carro]!!) }
    val marcadores = buildList {
        add(Marcador(aberta.x(calculo.partida.lon), aberta.y(calculo.partida.lat), if (calculo.modo.destino) "D" else "P", OdTema.cores.primaria.cor, partida = true))
        for (r in sol.rotas) r.paradas.forEachIndexed { k, i ->
            val p = calculo.paradas[i]
            add(Marcador(aberta.x(p.lon), aberta.y(p.lat), "${k + 1}", cores[r.carro]!!))
        }
    }
    LaunchedEffect(calculo) {
        val xs = marcadores.map { it.x } + linhas.flatMap { l -> l.pontos.filterIndexed { k, _ -> k % 2 == 0 } }
        val ys = marcadores.map { it.y } + linhas.flatMap { l -> l.pontos.filterIndexed { k, _ -> k % 2 == 1 } }
        camera.enquadrar(xs.min() - 100, ys.min() - 100, xs.max() + 100, ys.max() + 100, margem = 32f)
    }

    OdTelaApp(
        "Resultado", aoVoltar = aoVoltar, toasts = toasts,
        acoes = { OdBotaoIcone(Icones.Compartilhar, "Compartilhar o resumo", { compartilhar(contexto, resumo(aberta, calculo, sol)) }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Mapa(camera, aberta.desenho, Modifier.fillMaxWidth().weight(0.42f), marcadores = marcadores, linhas = linhas, descricao = "Trajeto de cada carro")
            LazyColumn(
                Modifier.fillMaxWidth().weight(0.58f),
                contentPadding = PaddingValues(OdEspacos.e4),
                verticalArrangement = Arrangement.spacedBy(OdEspacos.e3),
            ) {
                if (!calculo.resultado.exato) item("aviso") {
                    Aviso("Com mais de 15 paradas, o resultado é uma aproximação: bom, mas pode não ser o melhor possível.", OdIcones.Aviso)
                }
                if (solucoes.size > 1) item("alternativas") {
                    val opcoes = solucoes.indices.map { i ->
                        i to if (i == 0) "Melhor" else "${i + 1}ª (+${Texto.distancia(solucoes[i].metros - solucoes[0].metros)})"
                    }
                    OdSegmentado(opcoes, alt, { alt = it })
                }
                item("total") {
                    Column {
                        Text("Distância total", style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto2)
                        Text(Texto.distancia(sol.metros), style = OdTema.tipografia.leituraDestaque, color = OdTema.cores.texto)
                        val n = sol.rotas.size
                        Text(
                            if (calculo.entrega) "Um carro, ${calculo.paradas.size} paradas" else "$n ${if (n == 1) "carro" else "carros"}, ${if (calculo.modo.destino) "chegando a" else "saindo de"} ${calculo.partida.titulo}",
                            style = OdTema.tipografia.ui, color = OdTema.cores.texto2,
                        )
                    }
                }
                items(sol.rotas, key = { "carro-${it.carro}-$alt" }) { r ->
                    CartaoCarro(r.carro, cores[r.carro]!!, r.paradas.map { calculo.paradas[it] }, r.metros, calculo.modo, travaAtual, ultimaAtual,
                        aoCopiar = {
                            copiar(contexto, r.paradas.joinToString("\n") { enderecoParaColar(aberta, calculo.paradas[it]) })
                            toasts.mostrar("Endereços do carro ${r.carro} copiados, em ordem.")
                        },
                        aoTravar = { p, carro -> escopo.launch { modelo.mudarTravas(p, trava = carro)?.let { toasts.mostrar(it, OdTipoToast.Erro) } } },
                        aoUltima = { p -> escopo.launch { modelo.mudarTravas(p, ultima = !(ultimaAtual[p.id] ?: p.ultima))?.let { toasts.mostrar(it, OdTipoToast.Erro) } } },
                        mostrarCarro = sol.rotas.size > 1 || !calculo.entrega,
                    )
                }
            }
            // travas mudaram: o aviso fica fixo embaixo, à vista de quem está rolando a lista
            if (travasMudaram) Column(
                Modifier.fillMaxWidth().background(OdTema.cores.fundo)
                    .padding(horizontal = OdEspacos.e4, vertical = OdEspacos.e3),
                verticalArrangement = Arrangement.spacedBy(OdEspacos.e2),
            ) {
                OdAjuda("As travas mudaram. Recalcule para ver a nova divisão.")
                OdBotao("Recalcular", {
                    escopo.launch { modelo.calcular()?.let { toasts.mostrar(it, OdTipoToast.Erro) } }
                }, Modifier.fillMaxWidth(), OdTipoBotao.Primario, icone = OdIcones.Refazer, carregando = calculando)
            }
        }
    }
}

@Composable
private fun CartaoCarro(
    carro: Int, cor: Color, paradas: List<Parada>, metros: Double, modo: io.github.andrexagris.rotas.Modo, travaAtual: Map<Long, Int>, ultimaAtual: Map<Long, Boolean>,
    aoCopiar: () -> Unit, aoTravar: (Parada, Int) -> Unit, aoUltima: (Parada) -> Unit, mostrarCarro: Boolean,
) {
    val entrega = modo.entrega
    val c = OdTema.cores
    Column(
        Modifier.fillMaxWidth().background(c.superficie, RoundedCornerShape(OdRaios.painel)).padding(vertical = OdEspacos.e3),
        verticalArrangement = Arrangement.spacedBy(OdEspacos.e1),
    ) {
        Row(Modifier.padding(horizontal = OdEspacos.e4), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
            Box(Modifier.size(14.dp).background(cor, CircleShape))
            Text(if (mostrarCarro) "Carro $carro" else "Entrega", style = OdTema.tipografia.uiSubtitulo, color = c.texto, modifier = Modifier.weight(1f))
            val pessoasCarro = paradas.sumOf { it.pessoas }
            Text(
                if (entrega) Texto.distancia(metros) else "${pessoas(pessoasCarro)} · ${Texto.distancia(metros)}",
                style = OdTema.tipografia.ui, color = c.texto2,
            )
        }
        paradas.forEachIndexed { k, p ->
            val travada = (travaAtual[p.id] ?: p.trava) == carro
            val sub = buildList {
                if (p.nome.isNotBlank()) add(p.endereco)
                if (!entrega) add(modo.pessoasNaParada(p.pessoas))
                if (ultimaAtual[p.id] ?: p.ultima) add("última parada")
            }.joinToString(" · ")
            LinhaLista(p.titulo, subtitulo = sub.ifBlank { null }, inicio = { Selo("${k + 1}", cor) }) {
                if (!modo.destino) OdBotaoIcone(
                    Icones.Bandeira,
                    if (ultimaAtual[p.id] ?: p.ultima) "Destravar ${p.titulo} como última parada" else "Travar ${p.titulo} como última parada",
                    { aoUltima(p) },
                )
                if (!entrega) OdBotaoIcone(
                    if (travada) OdIcones.Cadeado else Icones.CadeadoAberto,
                    if (travada) "Destravar ${p.titulo} do carro $carro" else "Travar ${p.titulo} no carro $carro",
                    { aoTravar(p, if (travada) 0 else carro) },
                )
            }
        }
        Box(Modifier.padding(horizontal = OdEspacos.e3)) {
            OdBotao("Copiar endereços em ordem", aoCopiar, Modifier.fillMaxWidth(), OdTipoBotao.Secundario, icone = OdIcones.Copiar)
        }
    }
}

/** Endereço no formato para colar no Uber: "Rua X, 123 - Bairro, Cidade". */
fun enderecoParaColar(aberta: CidadeAberta, p: Parada): String = "${p.endereco}, ${aberta.salva.nome}"

private fun resumo(aberta: CidadeAberta, calculo: Calculo, s: Solucao): String = buildString {
    appendLine("Rotas · ${aberta.salva.nome}")
    appendLine("Partida: ${calculo.partida.titulo}")
    for (r in s.rotas) {
        appendLine()
        appendLine(if (calculo.entrega) "Entrega (${Texto.distancia(r.metros)}):" else "Carro ${r.carro} (${Texto.distancia(r.metros)}):")
        r.paradas.forEachIndexed { k, i ->
            val p = calculo.paradas[i]
            val nome = if (p.nome.isNotBlank()) "${p.nome} – ${p.endereco}" else p.endereco
            appendLine("${k + 1}. $nome")
        }
    }
    appendLine()
    append("Total: ${Texto.distancia(s.metros)}")
}

private fun copiar(contexto: Context, texto: String) {
    val cm = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Endereços", texto))
}

private fun compartilhar(contexto: Context, texto: String) {
    val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, texto) }
    contexto.startActivity(Intent.createChooser(i, "Compartilhar resumo"))
}
