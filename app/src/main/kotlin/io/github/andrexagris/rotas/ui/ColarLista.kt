package io.github.andrexagris.rotas.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdAjuda
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdBotaoIcone
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.rotas.CidadeAberta
import io.github.andrexagris.rotas.Modelo
import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.mapa.Arrastavel
import io.github.andrexagris.rotas.mapa.CameraMapa
import io.github.andrexagris.rotas.mapa.Mapa
import io.github.andrexagris.rotas.nucleo.Achado
import io.github.andrexagris.rotas.nucleo.LinhaEndereco
import io.github.andrexagris.rotas.nucleo.ListaEnderecos
import io.github.andrexagris.rotas.nucleo.Otimizador
import io.github.andrexagris.rotas.nucleo.ResultadoBusca
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val LinhasSaver = listSaver<List<LinhaEndereco>, Any>(
    save = { l -> l.flatMap { listOf(it.linha, it.achado.name, it.x, it.y, it.endereco, it.nota ?: "") } },
    restore = { l -> l.chunked(6).map { LinhaEndereco(it[0] as String, Achado.valueOf(it[1] as String), it[2] as Float, it[3] as Float, it[4] as String, (it[5] as String).ifEmpty { null }) } },
)

/** Mais que isto não é uma lista de endereços: evita travar o campo com um texto enorme colado por engano. */
private const val MAX_TEXTO = 20_000

/**
 * Várias paradas de uma vez: colar o texto, conferir o que foi encontrado em cada linha (e corrigir pela busca ou no
 * mapa) e só então adicionar.
 */
@Composable
fun ColarLista(modelo: Modelo, aberta: CidadeAberta, toasts: OdToasts, aoFechar: () -> Unit) {
    val todas by modelo.paradasTodas.collectAsState()
    val cabem = (Otimizador.LIMITE_PARADAS - todas.orEmpty().count { !it.partida }).coerceAtLeast(0)
    var texto by rememberSaveable { mutableStateOf("") }
    var linhas by rememberSaveable(stateSaver = LinhasSaver) { mutableStateOf(emptyList()) }
    /** Linha em correção, ou null. */
    var corrigindo by rememberSaveable { mutableStateOf<Int?>(null) }
    var noMapa by rememberSaveable { mutableStateOf(false) }
    var procurando by remember { mutableStateOf(false) }
    val escopo = rememberCoroutineScope()

    fun voltar() { when { noMapa -> noMapa = false; corrigindo != null -> corrigindo = null; linhas.isNotEmpty() -> linhas = emptyList(); else -> aoFechar() } }
    BackHandler { voltar() }

    fun procurar() {
        val l = ListaEnderecos.linhas(texto)
        when {
            l.isEmpty() -> { toasts.mostrar("Nenhum endereço no texto. Escreva um por linha.", OdTipoToast.Aviso); return }
            l.size > cabem -> { toasts.mostrar("São ${l.size} endereços, e ${if (cabem == 0) "a lista já está cheia" else "só cabem mais $cabem"} (o máximo é ${Otimizador.LIMITE_PARADAS} paradas).", OdTipoToast.Erro); return }
        }
        escopo.launch {
            procurando = true
            try { linhas = withContext(Dispatchers.Default) { l.map { ListaEnderecos.localizar(it, aberta.busca, aberta.salva.nome, estado(aberta)) } } } finally { procurando = false }
        }
    }
    fun corrigir(i: Int, x: Float, y: Float, endereco: String) {
        linhas = linhas.toMutableList().also { it[i] = LinhaEndereco(it[i].linha, Achado.Certo, x, y, endereco) }
        noMapa = false; corrigindo = null
    }

    val i = corrigindo?.takeIf { it in linhas.indices }
    OdTelaApp(if (i != null) (if (noMapa) "Marcar no mapa" else "Corrigir endereço") else if (linhas.isEmpty()) "Colar uma lista" else "Conferir os endereços", aoVoltar = { voltar() }, toasts = toasts) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                i != null && noMapa -> MarcarNoMapa(aberta, linhas[i]) { x, y, e -> corrigir(i, x, y, e) }
                i != null -> CorrigirLinha(aberta, linhas[i], aoMapa = { noMapa = true }) { x, y, e -> corrigir(i, x, y, e) }
                linhas.isEmpty() -> PassoTexto(texto, { texto = it.take(MAX_TEXTO) }, procurando, ::procurar)
                else -> PassoConferir(
                    linhas, aoCorrigir = { corrigindo = it }, aoTirar = { k -> linhas = linhas.filterIndexed { j, _ -> j != k } },
                ) {
                    val boas = linhas.filter { it.achado != Achado.Nada }
                    modelo.adicionarVarias(boas.map { l -> aberta.cidade.ponto(l.x, l.y).let { Parada(ordem = 0, nome = "", lat = it.lat, lon = it.lon, endereco = l.endereco) } })
                    toasts.mostrar(if (boas.size == 1) "1 parada adicionada." else "${boas.size} paradas adicionadas.")
                    aoFechar()
                }
            }
        }
    }
}

/** O estado do município (numa área desenhada, a descrição não é o estado). */
private fun estado(a: CidadeAberta) = if (a.salva.porArea) "" else a.salva.descricao

@Composable
private fun Rodape(conteudo: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().background(OdTema.cores.superficie).navigationBarsPadding().padding(horizontal = OdEspacos.e4, vertical = OdEspacos.e3), verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) { conteudo() }

@Composable
private fun PassoTexto(texto: String, aoMudar: (String) -> Unit, procurando: Boolean, aoProcurar: () -> Unit) {
    val contexto = LocalContext.current
    fun colar() {
        val cm = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val novo = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(contexto)?.toString().orEmpty()
        if (novo.isNotBlank()) aoMudar(if (texto.isBlank()) novo else texto.trimEnd() + "\n" + novo)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(OdEspacos.e4), verticalArrangement = Arrangement.spacedBy(OdEspacos.e3)) {
            Text("Um endereço por linha, com rua e número. O bairro ajuda quando há ruas com o mesmo nome.", style = OdTema.tipografia.bodyMdParagrafo, color = OdTema.cores.texto2)
            OdBotao("Colar", ::colar, Modifier.fillMaxWidth(), icone = Icones.Lista)
            CampoTexto(texto, aoMudar, "Endereços", exemplo = "Rua Blumenau, 500\nRua São Paulo, 1200 - Floresta", linhas = 6)
        }
        Rodape { OdBotao("Procurar endereços", aoProcurar, Modifier.fillMaxWidth(), OdTipoBotao.Primario, icone = Icones.Busca, habilitado = texto.isNotBlank(), carregando = procurando) }
    }
}

@Composable
private fun PassoConferir(linhas: List<LinhaEndereco>, aoCorrigir: (Int) -> Unit, aoTirar: (Int) -> Unit, aoAdicionar: () -> Unit) {
    val c = OdTema.cores
    val nada = linhas.count { it.achado == Achado.Nada }; val conferir = linhas.count { it.achado == Achado.Conferir }; val boas = linhas.size - nada
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(OdEspacos.e4), verticalArrangement = Arrangement.spacedBy(OdEspacos.e3)) {
            item("resumo") {
                Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e1)) {
                    Text(
                        listOfNotNull("$boas ${if (boas == 1) "encontrado" else "encontrados"}", if (conferir > 0) "$conferir para conferir" else null, if (nada > 0) "$nada não ${if (nada == 1) "encontrado" else "encontrados"}" else null).joinToString(" · "),
                        style = OdTema.tipografia.titleMd, color = c.texto,
                    )
                    OdAjuda("Toque num endereço para corrigir.")
                }
            }
            item("linhas") {
                Bloco {
                    linhas.forEachIndexed { i, l ->
                        val (icone, cor) = when (l.achado) {
                            Achado.Certo -> OdIcones.Sucesso to c.sucesso.texto
                            Achado.Conferir -> OdIcones.Aviso to c.aviso.texto
                            Achado.Nada -> OdIcones.Erro to c.erro.texto
                        }
                        LinhaConferir(
                            if (l.achado == Achado.Nada) "Não encontrado" else l.endereco, "Na lista: ${l.linha}", l.nota, cor,
                            inicio = { Icon(icone, when (l.achado) { Achado.Certo -> "Encontrado"; Achado.Conferir -> "Conferir"; else -> null }, Modifier.size(22.dp), tint = cor) },
                            aoClicar = { aoCorrigir(i) },
                        ) { OdBotaoIcone(OdIcones.Fechar, "Tirar da lista: ${l.linha}", { aoTirar(i) }) }
                    }
                }
            }
        }
        Rodape {
            if (nada > 0) OdAjuda(if (nada == 1) "O endereço não encontrado fica de fora se não for corrigido." else "Os $nada não encontrados ficam de fora se não forem corrigidos.")
            OdBotao(if (boas == 1) "Adicionar 1 parada" else "Adicionar $boas paradas", aoAdicionar, Modifier.fillMaxWidth(), OdTipoBotao.Primario, icone = OdIcones.Somar, habilitado = boas > 0)
        }
    }
}

/** Corrigir uma linha: a mesma busca da nova parada, já com o texto dela, ou o mapa. */
@Composable
private fun CorrigirLinha(aberta: CidadeAberta, linha: LinhaEndereco, aoMapa: () -> Unit, aoEscolher: (Float, Float, String) -> Unit) {
    var texto by rememberSaveable { mutableStateOf(linha.linha) }
    var resultado by remember { mutableStateOf<ResultadoBusca?>(null) }
    LaunchedEffect(texto) { delay(120); resultado = withContext(Dispatchers.Default) { aberta.busca.buscar(texto) } }
    Column(Modifier.fillMaxSize().imePadding()) {
        CampoTexto(
            texto, { texto = it }, "Rua e número", Modifier.padding(horizontal = OdEspacos.e4).padding(top = OdEspacos.e3), icone = Icones.Busca, acao = ImeAction.Search,
            fim = if (texto.isEmpty()) null else ({ OdBotaoIcone(OdIcones.Fechar, "Limpar a busca", { texto = "" }) }),
        )
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(OdEspacos.e4), verticalArrangement = Arrangement.spacedBy(OdEspacos.e3)) {
            item("mapa") { Bloco { LinhaLista("Marcar no mapa", subtitulo = "Toque no ponto certo", aoClicar = aoMapa, inicio = { Icon(Icones.Toque, null, Modifier.size(22.dp)) }) { Icon(OdIcones.Seta, null, Modifier.size(18.dp)) } } }
            val r = resultado
            if (r != null && r.ruas.isNotEmpty()) item("ruas") {
                Bloco {
                    r.ruas.forEach { rua ->
                        LinhaLista(
                            if (r.numero != null) "${rua.nome}, ${r.numero}" else rua.nome, subtitulo = rua.bairros.take(3).joinToString(", ").ifBlank { null },
                            aoClicar = { aberta.busca.localizar(rua.rua, r.numero).let { aoEscolher(it.x, it.y, ListaEnderecos.comBairro(aberta.busca, it)) } },
                            inicio = { Icon(Icones.Pino, null, Modifier.size(22.dp)) },
                        )
                    }
                }
            } else if (r != null && texto.isNotBlank()) item("nada") { OdAjuda("Nenhuma rua parecida em ${aberta.salva.nome}. Confira o nome, tente só uma palavra dele ou marque o ponto no mapa.") }
        }
    }
}

@Composable
private fun MarcarNoMapa(aberta: CidadeAberta, linha: LinhaEndereco, aoUsar: (Float, Float, String) -> Unit) {
    val camera = remember { CameraMapa() }
    var x by rememberSaveable { mutableStateOf(if (linha.achado == Achado.Nada) null else linha.x) }
    var y by rememberSaveable { mutableStateOf(if (linha.achado == Achado.Nada) null else linha.y) }
    LaunchedEffect(Unit) {
        val px = x; val py = y
        if (px != null && py != null) camera.enquadrar(px - 250, py - 250, px + 250, py + 250)
        else aberta.desenho.urbana.let { u -> camera.enquadrar(u.left, u.top, u.right, u.bottom, margem = 16f) }
    }
    val px = x; val py = y
    Column(Modifier.fillMaxSize()) {
        Mapa(
            camera, aberta.desenho, Modifier.weight(1f).fillMaxWidth(),
            arrastaveis = if (px != null && py != null) listOf(Arrastavel(px, py, pino = true)) else emptyList(),
            aoArrastar = { _, nx, ny -> x = nx; y = ny }, aoTocar = { nx, ny -> x = nx; y = ny }, descricao = "Mapa para marcar o endereço",
        )
        Rodape {
            val achado = if (px != null && py != null) aberta.busca.descrever(px, py) ?: "Ponto no mapa" else null
            Text(achado ?: "Toque no mapa onde fica:", style = OdTema.tipografia.bodyLg)
            Text(linha.linha, style = OdTema.tipografia.bodySm, color = OdTema.cores.texto2, maxLines = 2)
            if (px != null && py != null && achado != null) OdBotao("Usar este ponto", { aoUsar(px, py, achado) }, Modifier.fillMaxWidth(), OdTipoBotao.Primario)
        }
    }
}
