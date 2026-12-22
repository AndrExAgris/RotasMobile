package io.github.andrexagris.rotas.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdLinhaContador
import io.github.andrexagris.opendesign.OdLinhaInterruptor
import io.github.andrexagris.opendesign.OdRaios
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.opendesign.OdTituloSecao
import io.github.andrexagris.opendesign.OdAjuda
import io.github.andrexagris.rotas.CidadeAberta
import io.github.andrexagris.rotas.Modelo
import io.github.andrexagris.rotas.dados.Lugar
import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.mapa.Arrastavel
import io.github.andrexagris.rotas.mapa.CameraMapa
import io.github.andrexagris.rotas.mapa.Mapa
import io.github.andrexagris.rotas.mapa.Marcador
import io.github.andrexagris.rotas.nucleo.Precisao
import io.github.andrexagris.rotas.nucleo.RuaEncontrada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors

/** Para que o lugar está sendo escolhido. */
sealed class Objetivo {
    data object Partida : Objetivo()
    data object NovaParada : Objetivo()
    data object NovoLugar : Objetivo()
    data class PosicaoParada(val parada: Parada) : Objetivo()
    data class PosicaoLugar(val lugar: Lugar) : Objetivo()
}

private enum class Passo { Escolha, Endereco, Lugares, Localizacao, Mapa, Detalhes }

/** Ponto escolhido, em metros da projeção da cidade. */
private data class Local(val x: Float, val y: Float, val endereco: String, val nota: String? = null)

@Composable
fun FluxoLocal(objetivo: Objetivo, modelo: Modelo, aberta: CidadeAberta, toasts: OdToasts, aoFechar: () -> Unit) {
    val c = aberta.cidade
    val lugares by modelo.lugares.collectAsState()
    val config by modelo.config.collectAsState()
    val ajuste = objetivo is Objetivo.PosicaoParada || objetivo is Objetivo.PosicaoLugar

    val inicial: Local? = when (objetivo) {
        is Objetivo.PosicaoParada -> objetivo.parada.let { Local(aberta.x(it.lon), aberta.y(it.lat), it.endereco) }
        is Objetivo.PosicaoLugar -> objetivo.lugar.let { Local(aberta.x(it.lon), aberta.y(it.lat), it.endereco) }
        else -> null
    }
    var passo by remember { mutableStateOf(if (ajuste) Passo.Mapa else Passo.Escolha) }
    var anterior by remember { mutableStateOf(listOf<Passo>()) }
    var local by remember { mutableStateOf(inicial) }
    var lugarEscolhido by remember { mutableStateOf<Lugar?>(null) }

    fun ir(p: Passo) { anterior = anterior + passo; passo = p }
    fun voltar() {
        if (anterior.isEmpty()) aoFechar() else { passo = anterior.last(); anterior = anterior.dropLast(1) }
    }
    BackHandler { voltar() }

    val oQue = when (objetivo) {
        Objetivo.Partida -> config.modo.oPonto
        Objetivo.NovaParada, is Objetivo.PosicaoParada -> "a parada"
        else -> "o lugar"
    }
    val titulo = when (objetivo) {
        Objetivo.Partida -> config.modo.tituloEscolhaPonto
        Objetivo.NovaParada -> "Nova parada"
        Objetivo.NovoLugar -> "Novo lugar"
        is Objetivo.PosicaoParada -> "Ajustar posição"
        is Objetivo.PosicaoLugar -> "Ajustar posição"
    }

    fun concluirPosicao(l: Local) {
        val p = c.ponto(l.x, l.y)
        when (objetivo) {
            is Objetivo.PosicaoParada -> { modelo.atualizarParada(objetivo.parada.copy(lat = p.lat, lon = p.lon, endereco = l.endereco)); aoFechar() }
            is Objetivo.PosicaoLugar -> { modelo.atualizarLugar(objetivo.lugar.copy(lat = p.lat, lon = p.lon, endereco = l.endereco)); toasts.mostrar("Posição do lugar ajustada."); aoFechar() }
            else -> ir(Passo.Detalhes)
        }
    }

    OdTelaApp(titulo, aoVoltar = { voltar() }, toasts = toasts) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (passo) {
                Passo.Escolha -> PassoEscolha(
                    objetivo, config.modo, temLugares = lugares.isNotEmpty() && objetivo != Objetivo.NovoLugar,
                    aoEscolher = { ir(it) },
                )
                Passo.Endereco -> PassoEndereco(aberta) { l -> local = l; ir(Passo.Mapa) }
                Passo.Lugares -> PassoLugares(lugares) { lg ->
                    lugarEscolhido = lg
                    local = Local(aberta.x(lg.lon), aberta.y(lg.lat), lg.endereco)
                    ir(Passo.Detalhes)
                }
                Passo.Localizacao -> PassoLocalizacao(aberta, config.modo, aoAchar = { l -> local = l; ir(Passo.Mapa) }, aoVoltar = { voltar() })
                Passo.Mapa -> PassoMapa(aberta, local, oQue, ajuste, aoMudar = { local = it }, aoConcluir = { concluirPosicao(it) })
                Passo.Detalhes -> PassoDetalhes(objetivo, local!!, lugarEscolhido, config.modo, aoConcluir = { nome, pessoas, salvar ->
                    val l = local!!
                    val p = c.ponto(l.x, l.y)
                    when (objetivo) {
                        Objetivo.Partida -> { modelo.definirPartida(nome, p.lat, p.lon, l.endereco); toasts.mostrar(config.modo.pontoDefinido) }
                        Objetivo.NovaParada -> modelo.adicionarParada(nome, p.lat, p.lon, l.endereco, pessoas)
                        else -> {}
                    }
                    if (salvar || objetivo == Objetivo.NovoLugar) {
                        modelo.salvarLugar(nome, p.lat, p.lon, l.endereco)
                        toasts.mostrar("\"$nome\" salvo nos lugares.")
                    }
                    aoFechar()
                })
            }
        }
    }
}

@Composable
private fun PassoEscolha(objetivo: Objetivo, modo: io.github.andrexagris.rotas.Modo, temLugares: Boolean, aoEscolher: (Passo) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(OdEspacos.e4), verticalArrangement = Arrangement.spacedBy(OdEspacos.e3)) {
        OdTituloSecao(if (objetivo == Objetivo.Partida) modo.perguntaPonto else "Como encontrar o lugar?")
        Bloco {
            LinhaLista("Buscar endereço", subtitulo = "Rua e número, sem precisar de internet", aoClicar = { aoEscolher(Passo.Endereco) }, inicio = { Icon(Icones.Busca, null, Modifier.size(22.dp)) }) { Icon(OdIcones.Seta, null, Modifier.size(18.dp)) }
            LinhaLista("Tocar no mapa", subtitulo = "Marque o ponto com o dedo", aoClicar = { aoEscolher(Passo.Mapa) }, inicio = { Icon(Icones.Toque, null, Modifier.size(22.dp)) }) { Icon(OdIcones.Seta, null, Modifier.size(18.dp)) }
            if (temLugares) LinhaLista("Lugar salvo", subtitulo = "Um dos seus lugares", aoClicar = { aoEscolher(Passo.Lugares) }, inicio = { Icon(OdIcones.Estrela, null, Modifier.size(22.dp)) }) { Icon(OdIcones.Seta, null, Modifier.size(18.dp)) }
            if (objetivo == Objetivo.Partida) LinhaLista("Minha localização", subtitulo = "Usa o GPS do celular", aoClicar = { aoEscolher(Passo.Localizacao) }, inicio = { Icon(Icones.Localizacao, null, Modifier.size(22.dp)) }) { Icon(OdIcones.Seta, null, Modifier.size(18.dp)) }
        }
    }
}

@Composable
private fun PassoEndereco(aberta: CidadeAberta, aoLocalizar: (Local) -> Unit) {
    var textoRua by remember { mutableStateOf("") }
    var rua by remember { mutableStateOf<RuaEncontrada?>(null) }
    var numero by remember { mutableStateOf("") }
    var resultados by remember { mutableStateOf<List<RuaEncontrada>>(emptyList()) }
    LaunchedEffect(textoRua) {
        if (textoRua.trim().length < 2) { resultados = emptyList(); return@LaunchedEffect }
        delay(150)
        resultados = withContext(Dispatchers.Default) { aberta.busca.buscarRuas(textoRua) }
    }
    fun localizar() {
        val r = rua ?: return
        val n = numero.filter { it.isDigit() }.toIntOrNull()
        val e = aberta.busca.localizar(r.rua, n)
        val bairro = aberta.busca.bairroEm(e.x, e.y)
        val texto = if (bairro != null) "${e.texto} - $bairro" else e.texto
        val nota = when (e.precisao) {
            Precisao.Conhecido -> null
            Precisao.MeioDaRua -> if (n == null) "Sem número: o pino ficou no meio da rua. Arraste até o lugar certo." else "Esse número não foi encontrado: o pino ficou no meio da rua. Arraste até o lugar certo."
            else -> e.precisao.texto + ". Confira e arraste o pino se precisar."
        }
        aoLocalizar(Local(e.x, e.y, texto, nota))
    }

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = OdEspacos.e4).padding(top = OdEspacos.e4), verticalArrangement = Arrangement.spacedBy(OdEspacos.e3)) {
        val r = rua
        if (r == null) {
            CampoTexto(textoRua, { textoRua = it }, "Rua", exemplo = "Ex.: Rua XV de Novembro", icone = Icones.Busca, acao = ImeAction.Search)
            if (textoRua.trim().length >= 2 && resultados.isEmpty()) OdAjuda("Nenhuma rua com esse nome em ${aberta.salva.nome}.")
            if (textoRua.isBlank()) OdAjuda("Digite o nome da rua. Se houver ruas com o mesmo nome, escolha pelo bairro.")
            LazyColumn(Modifier.weight(1f)) {
                items(resultados, key = { it.rua }) { res ->
                    LinhaLista(res.nome, subtitulo = res.bairros.take(3).joinToString(", ").ifBlank { null }, aoClicar = { rua = res })
                }
            }
        } else {
            Bloco {
                LinhaLista(r.nome, subtitulo = r.bairros.take(3).joinToString(", ").ifBlank { null }, inicio = { Icon(Icones.Pino, null, Modifier.size(22.dp)) }) {
                    OdBotao("Trocar", { rua = null; numero = "" }, tipo = OdTipoBotao.Terciario)
                }
            }
            CampoTexto(numero, { v -> numero = v.filter { it.isDigit() }.take(6) }, "Número", exemplo = "Ex.: 1200", ajuda = "Deixe em branco se não souber.", numerico = true, aoConfirmar = { localizar() })
            OdBotao("Ver no mapa", { localizar() }, Modifier.fillMaxWidth(), OdTipoBotao.Primario, icone = Icones.Mapa)
        }
    }
}

@Composable
private fun PassoLugares(lugares: List<Lugar>, aoEscolher: (Lugar) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = OdEspacos.e4), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = OdEspacos.e4)) {
        items(lugares, key = { it.id }) { l ->
            LinhaLista(l.nome, subtitulo = l.endereco, aoClicar = { aoEscolher(l) }, inicio = { Icon(OdIcones.Estrela, null, Modifier.size(22.dp)) })
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun PassoLocalizacao(aberta: CidadeAberta, modo: io.github.andrexagris.rotas.Modo, aoAchar: (Local) -> Unit, aoVoltar: () -> Unit) {
    val contexto = LocalContext.current
    var estado by remember { mutableStateOf("pedindo") } // pedindo, buscando, negada, erro, fora
    var tentativa by remember { mutableIntStateOf(0) }
    val escopo = rememberCoroutineScope()
    val permissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        estado = if (r.values.any { it }) "buscando" else "negada"
        if (estado == "buscando") tentativa++
    }
    LaunchedEffect(Unit) {
        val tem = ContextCompat.checkSelfPermission(contexto, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (tem) { estado = "buscando"; tentativa++ }
        else permissao.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    LaunchedEffect(tentativa) {
        if (tentativa == 0) return@LaunchedEffect
        estado = "buscando"
        val loc = withTimeoutOrNull(25_000) { localizacaoAtual(contexto) }
        if (loc == null) { estado = "erro"; return@LaunchedEffect }
        val x = aberta.x(loc.longitude); val y = aberta.y(loc.latitude)
        val g = aberta.cidade.grade
        val dentro = x >= g.minX - 1000 && y >= g.minY - 1000 && x <= g.minX + g.colunas * g.tamanho + 1000 && y <= g.minY + g.linhas * g.tamanho + 1000
        if (!dentro) { estado = "fora"; return@LaunchedEffect }
        aoAchar(Local(x, y, aberta.busca.descrever(x, y) ?: "Minha localização"))
    }
    Column(Modifier.fillMaxSize().padding(OdEspacos.e5), verticalArrangement = Arrangement.spacedBy(OdEspacos.e4, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        when (estado) {
            "buscando", "pedindo" -> {
                CircularProgressIndicator(color = OdTema.cores.primaria.cor)
                Text("Buscando sua localização…", style = OdTema.tipografia.bodyLg)
            }
            else -> {
                val msg = when (estado) {
                    "negada" -> "Sem permissão de localização. Você pode escolher ${modo.oPonto} por endereço ou tocando no mapa."
                    "fora" -> "Você está fora do mapa de ${aberta.salva.nome}. Escolha ${modo.oPonto} por endereço ou no mapa."
                    else -> "Não foi possível achar sua localização. Confira se o GPS está ligado."
                }
                Text(msg, style = OdTema.tipografia.bodyLg, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                if (estado == "erro") OdBotao("Tentar de novo", { escopo.launch { tentativa++ } }, tipo = OdTipoBotao.Primario)
                OdBotao("Escolher de outro jeito", aoVoltar, tipo = OdTipoBotao.Terciario)
            }
        }
    }
}

@SuppressLint("MissingPermission")
private suspend fun localizacaoAtual(contexto: Context): Location? = suspendCancellableCoroutine { cont ->
    val lm = contexto.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val provedor = when {
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
        lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
        else -> null
    }
    if (provedor == null) { cont.resume(null) { _, _, _ -> }; return@suspendCancellableCoroutine }
    val cancelar = android.os.CancellationSignal()
    cont.invokeOnCancellation { cancelar.cancel() }
    LocationManagerCompat.getCurrentLocation(lm, provedor, cancelar, Executors.newSingleThreadExecutor()) { loc ->
        if (cont.isActive) cont.resume(loc) { _, _, _ -> }
    }
}

@Composable
private fun PassoMapa(aberta: CidadeAberta, local: Local?, oQue: String, ajuste: Boolean, aoMudar: (Local) -> Unit, aoConcluir: (Local) -> Unit) {
    val camera = remember { CameraMapa() }
    var arrastando by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (local != null) {
            camera.enquadrar(local.x - 250, local.y - 250, local.x + 250, local.y + 250)
        } else {
            val d = aberta.desenho
            camera.enquadrar(d.minX, d.minY, d.maxX, d.maxY, margem = 16f)
        }
    }
    fun mover(x: Float, y: Float) {
        aoMudar(Local(x, y, aberta.busca.descrever(x, y) ?: "Ponto no mapa"))
    }
    Column(Modifier.fillMaxSize()) {
        Mapa(
            camera, aberta.desenho, Modifier.weight(1f).fillMaxWidth(),
            arrastaveis = listOfNotNull(local?.let { Arrastavel(it.x, it.y, pino = true) }),
            aoArrastar = { _, x, y -> arrastando = true; aoMudar(Local(x, y, local?.endereco ?: "", local?.nota)) },
            aoSoltar = { arrastando = false; local?.let { mover(it.x, it.y) } },
            aoTocar = { x, y -> mover(x, y) },
            descricao = "Mapa para marcar $oQue",
        )
        Column(
            Modifier.fillMaxWidth().background(OdTema.cores.superficie).navigationBarsPadding().padding(OdEspacos.e4),
            verticalArrangement = Arrangement.spacedBy(OdEspacos.e2),
        ) {
            if (local == null) {
                Text("Toque no mapa onde fica $oQue.", style = OdTema.tipografia.bodyLg)
                OdAjuda("Use dois dedos para aproximar.")
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(OdEspacos.e2), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icones.Pino, null, Modifier.size(20.dp), tint = OdTema.cores.primaria.texto)
                    Text(if (arrastando) "Solte para marcar aqui" else local.endereco, style = OdTema.tipografia.bodyLg)
                }
                OdAjuda(local.nota ?: "Arraste o pino ou toque em outro ponto para ajustar.")
                OdBotao(if (ajuste) "Salvar posição" else "Continuar", { aoConcluir(local) }, Modifier.fillMaxWidth(), OdTipoBotao.Primario)
            }
        }
    }
}

@Composable
private fun PassoDetalhes(objetivo: Objetivo, local: Local, lugar: Lugar?, modo: io.github.andrexagris.rotas.Modo, aoConcluir: (nome: String, pessoas: Int, salvar: Boolean) -> Unit) {
    var nome by remember { mutableStateOf(lugar?.nome ?: "") }
    var pessoas by remember { mutableIntStateOf(1) }
    var salvar by remember { mutableStateOf(false) }
    var erroNome by remember { mutableStateOf<String?>(null) }
    val precisaNome = salvar || objetivo == Objetivo.NovoLugar
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(OdEspacos.e4),
        verticalArrangement = Arrangement.spacedBy(OdEspacos.e4),
    ) {
        Row(
            Modifier.fillMaxWidth().background(OdTema.cores.superficie, RoundedCornerShape(OdRaios.painel)).padding(OdEspacos.e3),
            horizontalArrangement = Arrangement.spacedBy(OdEspacos.e3), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (lugar != null) OdIcones.Estrela else Icones.Pino, null, Modifier.size(22.dp), tint = OdTema.cores.primaria.texto)
            Text(local.endereco, style = OdTema.tipografia.bodyLg)
        }
        CampoTexto(
            nome, { nome = it; erroNome = null },
            if (objetivo == Objetivo.NovoLugar) "Nome do lugar" else "Nome (opcional)",
            exemplo = if (objetivo == Objetivo.Partida) "Ex.: UDESC" else "Ex.: Casa do João",
            erro = erroNome,
        )
        if (objetivo == Objetivo.NovaParada && !modo.entrega) {
            Bloco {
                Box(Modifier.padding(horizontal = OdEspacos.e3)) {
                    OdLinhaContador(modo.pessoasAqui, pessoas, { pessoas = it }, min = 1, max = 20, passoSegurar = 1)
                }
            }
        }
        if (lugar == null && objetivo != Objetivo.NovoLugar) {
            Bloco {
                OdLinhaInterruptor("Salvar nos lugares", salvar, { salvar = it; erroNome = null }, descricao = "Para usar de novo com um toque", icone = OdIcones.Estrela)
            }
        }
        val acao = when (objetivo) { Objetivo.Partida -> modo.usarComoPonto; Objetivo.NovaParada -> "Adicionar parada"; else -> "Salvar lugar" }
        OdBotao(acao, {
            if (precisaNome && nome.isBlank()) erroNome = if (objetivo == Objetivo.NovoLugar) "Dê um nome ao lugar." else "Dê um nome para salvar nos lugares."
            else aoConcluir(nome.trim(), pessoas, salvar)
        }, Modifier.fillMaxWidth(), OdTipoBotao.Primario)
    }
}
