package io.github.andrexagris.rotas.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import io.github.andrexagris.opendesign.OdAjuda
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdBotaoIcone
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdLinhaContador
import io.github.andrexagris.opendesign.OdLinhaInterruptor
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTituloSecao
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.rotas.CidadeAberta
import io.github.andrexagris.rotas.Modelo
import io.github.andrexagris.rotas.Modo
import io.github.andrexagris.rotas.dados.GrupoSalvo
import io.github.andrexagris.rotas.dados.Lugar
import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.mapa.Arrastavel
import io.github.andrexagris.rotas.mapa.CameraMapa
import io.github.andrexagris.rotas.mapa.Mapa
import io.github.andrexagris.rotas.mapa.Marcador
import io.github.andrexagris.rotas.nucleo.Precisao
import io.github.andrexagris.rotas.nucleo.ResultadoBusca
import io.github.andrexagris.rotas.nucleo.RuaEncontrada
import io.github.andrexagris.rotas.nucleo.Texto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Para que o lugar está sendo escolhido. [chave] guarda o objetivo quando a tela é recriada (girar o celular). */
sealed class Objetivo(val chave: String) {
    data object Partida : Objetivo("partida")
    data object NovaParada : Objetivo("parada")
    data object NovoLugar : Objetivo("lugar")
    /** Várias paradas de uma vez, de uma lista de endereços colada. */
    data object VariasParadas : Objetivo("varias")
    /** Um ponto já marcado no mapa (tocar e segurar): só falta confirmar. */
    data class ParadaEm(val lat: Double, val lon: Double) : Objetivo("em:$lat:$lon")
    data class PosicaoParada(val parada: Parada) : Objetivo("posParada:${parada.id}")
    data class PosicaoLugar(val lugar: Lugar) : Objetivo("posLugar:${lugar.id}")

    companion object {
        fun de(chave: String?, paradas: List<Parada>, lugares: List<Lugar>): Objetivo? = when {
            chave == null -> null
            chave == Partida.chave -> Partida
            chave == NovaParada.chave -> NovaParada
            chave == NovoLugar.chave -> NovoLugar
            chave == VariasParadas.chave -> VariasParadas
            chave.startsWith("em:") -> chave.split(':').let { ParadaEm(it[1].toDouble(), it[2].toDouble()) }
            chave.startsWith("posParada:") -> paradas.firstOrNull { "${it.id}" == chave.substringAfter(':') }?.let { PosicaoParada(it) }
            else -> lugares.firstOrNull { "${it.id}" == chave.substringAfter(':') }?.let { PosicaoLugar(it) }
        }
    }
}

private enum class Passo { Busca, Localizacao, Mapa }

/** Ponto escolhido, em metros da projeção da cidade. */
private data class Local(val x: Float, val y: Float, val endereco: String, val nota: String? = null)

private val LocalSaver = listSaver<Local?, Any>(
    save = { l -> if (l == null) emptyList() else listOf(l.x, l.y, l.endereco, l.nota ?: "") },
    restore = { if (it.isEmpty()) null else Local(it[0] as Float, it[1] as Float, it[2] as String, (it[3] as String).ifEmpty { null }) },
)

/**
 * Escolher um lugar em até dois passos: a busca (endereço, lugares salvos, mapa ou localização, tudo na mesma tela) e
 * o mapa com o pino, o nome e as pessoas. Um lugar salvo entra direto, com um toque.
 */
@Composable
fun FluxoLocal(objetivo: Objetivo, modelo: Modelo, aberta: CidadeAberta, toasts: OdToasts, aoColarLista: () -> Unit, aoFechar: () -> Unit) {
    val c = aberta.cidade
    var usarGrupo by remember { mutableStateOf<GrupoSalvo?>(null) }
    val lugares by modelo.lugares.collectAsState()
    val todas by modelo.paradasTodas.collectAsState()
    val config by modelo.config.collectAsState()
    val modo = config.modo
    val ajuste = objetivo is Objetivo.PosicaoParada || objetivo is Objetivo.PosicaoLugar
    val novaParada = objetivo == Objetivo.NovaParada || objetivo is Objetivo.ParadaEm

    fun descrever(x: Float, y: Float) = Local(x, y, aberta.busca.descrever(x, y) ?: "Ponto no mapa")
    fun inicial(): Local? = when (objetivo) {
        is Objetivo.PosicaoParada -> objetivo.parada.let { Local(aberta.x(it.lon), aberta.y(it.lat), it.endereco) }
        is Objetivo.PosicaoLugar -> objetivo.lugar.let { Local(aberta.x(it.lon), aberta.y(it.lat), it.endereco) }
        is Objetivo.ParadaEm -> descrever(aberta.x(objetivo.lon), aberta.y(objetivo.lat))
        else -> null
    }
    val primeiro = if (ajuste || objetivo is Objetivo.ParadaEm) Passo.Mapa else Passo.Busca
    var passo by rememberSaveable { mutableStateOf(primeiro) }
    var local by rememberSaveable(stateSaver = LocalSaver) { mutableStateOf(inicial()) }
    var texto by rememberSaveable { mutableStateOf("") }

    fun voltar() { if (passo == primeiro) aoFechar() else passo = Passo.Busca }
    BackHandler { voltar() }

    val oQue = when {
        objetivo == Objetivo.Partida -> modo.oPonto
        novaParada || objetivo is Objetivo.PosicaoParada -> "a parada"
        else -> "o lugar"
    }
    val titulo = when {
        objetivo == Objetivo.Partida -> modo.tituloEscolhaPonto
        novaParada -> "Nova parada"
        ajuste -> "Ajustar posição"
        else -> "Novo lugar"
    }

    fun usarLugar(l: Lugar) {
        if (objetivo == Objetivo.Partida) { modelo.definirPartida(l.nome, l.lat, l.lon, l.endereco); aoFechar(); return }
        val jaTem = todas.orEmpty().firstOrNull { !it.partida && it.ehO(l) }
        if (jaTem != null) modelo.removerParada(jaTem) else modelo.adicionarParada(l.nome, l.lat, l.lon, l.endereco, 1)
    }

    fun concluir(l: Local, nome: String, pessoas: Int, salvar: Boolean) {
        val p = c.ponto(l.x, l.y)
        when (objetivo) {
            is Objetivo.PosicaoParada -> modelo.atualizarParada(objetivo.parada.copy(lat = p.lat, lon = p.lon, endereco = l.endereco))
            is Objetivo.PosicaoLugar -> { modelo.atualizarLugar(objetivo.lugar.copy(lat = p.lat, lon = p.lon, endereco = l.endereco)); toasts.mostrar("Posição do lugar ajustada.") }
            Objetivo.Partida -> modelo.definirPartida(nome, p.lat, p.lon, l.endereco)
            Objetivo.NovaParada, is Objetivo.ParadaEm -> modelo.adicionarParada(nome, p.lat, p.lon, l.endereco, pessoas)
            Objetivo.NovoLugar, Objetivo.VariasParadas -> {}
        }
        if (salvar || objetivo == Objetivo.NovoLugar) {
            modelo.salvarLugar(nome, p.lat, p.lon, l.endereco)
            toasts.mostrar("\"$nome\" salvo nos lugares.")
        }
        aoFechar()
    }

    OdTelaApp(titulo, aoVoltar = { voltar() }, toasts = toasts) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (passo) {
                Passo.Busca -> PassoBusca(
                    aberta, objetivo, texto, { texto = it },
                    lugares = if (objetivo == Objetivo.NovoLugar) emptyList() else lugares,
                    escolhidos = if (novaParada) todas.orEmpty().filter { !it.partida } else null,
                    aoUsarLugar = ::usarLugar, aoLocalizar = { local = it; passo = Passo.Mapa },
                    aoMapa = { local = null; passo = Passo.Mapa }, aoLocalizacao = { passo = Passo.Localizacao }, aoColarLista = aoColarLista,
                    grupos = if (novaParada) modelo.grupos.collectAsState().value else emptyList(), aoUsarGrupo = { usarGrupo = it }, aoFechar = aoFechar,
                )
                Passo.Localizacao -> PassoLocalizacao(aberta, oQue, aoAchar = { l -> local = l; passo = Passo.Mapa }, aoVoltar = { voltar() })
                Passo.Mapa -> PassoMapa(
                    aberta, objetivo, local, oQue, modo, contexto = todas.orEmpty().filter { objetivo !is Objetivo.PosicaoParada || it.id != objetivo.parada.id },
                    aoMudar = { local = it }, descrever = ::descrever, aoConcluir = ::concluir,
                )
            }
        }
    }
    usarGrupo?.let { g -> UsarGrupo(modelo, g, toasts, aoFechar = { usarGrupo = null }, aoUsar = aoFechar) }
}

/** A parada veio deste lugar salvo (mesmo ponto)? */
private fun Parada.ehO(l: Lugar) = lat == l.lat && lon == l.lon

/** Busca e atalhos numa tela só. Sem texto: mapa, localização e lugares salvos; com texto: lugares e ruas que combinam. */
@Composable
private fun PassoBusca(
    aberta: CidadeAberta, objetivo: Objetivo, texto: String, aoDigitar: (String) -> Unit, lugares: List<Lugar>,
    /** Paradas já na lista (os lugares delas aparecem marcados), ou null quando se escolhe um lugar só. */
    escolhidos: List<Parada>?,
    aoUsarLugar: (Lugar) -> Unit, aoLocalizar: (Local) -> Unit, aoMapa: () -> Unit, aoLocalizacao: () -> Unit,
    aoColarLista: () -> Unit, grupos: List<GrupoSalvo>, aoUsarGrupo: (GrupoSalvo) -> Unit, aoFechar: () -> Unit,
) {
    val c = OdTema.cores
    val procura = texto.trim().length >= 2
    var resultado by remember { mutableStateOf<ResultadoBusca?>(null) }
    LaunchedEffect(texto) {
        if (!procura) { resultado = null; return@LaunchedEffect }
        delay(120)
        resultado = withContext(Dispatchers.Default) { aberta.busca.buscar(texto) }
    }
    fun localizar(r: RuaEncontrada) {
        val n = resultado?.numero
        val e = aberta.busca.localizar(r.rua, n)
        val bairro = aberta.busca.bairroEm(e.x, e.y)
        val nota = when (e.precisao) {
            Precisao.Conhecido -> null
            Precisao.MeioDaRua -> if (n == null) "Sem número: o pino ficou no meio da rua. Arraste até o lugar certo." else "Esse número não foi encontrado: o pino ficou no meio da rua. Arraste até o lugar certo."
            else -> e.precisao.texto + ". Confira e arraste o pino se precisar."
        }
        aoLocalizar(Local(e.x, e.y, if (bairro != null) "${e.texto} - $bairro" else e.texto, nota))
    }
    val palavras = Texto.tokens(texto)
    val lugaresVistos = if (!procura) lugares else lugares.filter { l -> Texto.tokens(l.nome).let { t -> palavras.all { p -> t.any { it.startsWith(p) } } } }

    // sem lugares salvos, o caminho mais provável é digitar: já abre o teclado
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (lugares.isEmpty() && texto.isEmpty()) runCatching { foco.requestFocus() } }

    Column(Modifier.fillMaxSize().imePadding()) {
        CampoTexto(
            texto, aoDigitar, "Rua e número", Modifier.padding(horizontal = OdEspacos.e4).padding(top = OdEspacos.e3).focusRequester(foco), exemplo = "Ex.: Rua Blumenau, 500",
            icone = Icones.Busca, acao = ImeAction.Search, aoConfirmar = { resultado?.ruas?.firstOrNull()?.let { localizar(it) } },
            fim = if (texto.isEmpty()) null else ({ OdBotaoIcone(OdIcones.Fechar, "Limpar a busca", { aoDigitar("") }) }),
        )
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = OdEspacos.e4, vertical = OdEspacos.e3),
            verticalArrangement = Arrangement.spacedBy(OdEspacos.e3),
        ) {
            if (!procura) item("atalhos") {
                Bloco {
                    LinhaLista("Tocar no mapa", subtitulo = "Marque o ponto com o dedo", aoClicar = aoMapa, inicio = { Icon(Icones.Toque, null, Modifier.size(22.dp)) }) { Icon(OdIcones.Seta, null, Modifier.size(18.dp)) }
                    LinhaLista("Minha localização", subtitulo = "Usa o GPS do celular", aoClicar = aoLocalizacao, inicio = { Icon(Icones.Localizacao, null, Modifier.size(22.dp)) }) { Icon(OdIcones.Seta, null, Modifier.size(18.dp)) }
                    if (objetivo == Objetivo.NovaParada) LinhaLista("Colar uma lista", subtitulo = "Vários endereços, um por linha", aoClicar = aoColarLista, inicio = { Icon(Icones.Lista, null, Modifier.size(22.dp)) }) { Icon(OdIcones.Seta, null, Modifier.size(18.dp)) }
                }
            }
            if (lugaresVistos.isNotEmpty()) item("lugares") {
                Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
                    OdTituloSecao("Lugares salvos")
                    if (!procura && escolhidos != null) OdAjuda("Toque em todos que vão entrar na lista. Tocar de novo tira.")
                    Bloco {
                        lugaresVistos.forEach { l ->
                            val marcado = escolhidos?.any { it.ehO(l) } == true
                            LinhaLista(
                                l.nome, Modifier.semantics { if (escolhidos != null) selected = marcado }, subtitulo = l.endereco, aoClicar = { aoUsarLugar(l) },
                                inicio = { Icon(if (marcado) OdIcones.EstrelaCheia else OdIcones.Estrela, null, Modifier.size(22.dp), tint = if (marcado) c.primaria.texto else c.texto) },
                            ) { if (escolhidos != null) Icon(if (marcado) Icones.Conferido else OdIcones.Somar, null, Modifier.size(20.dp), tint = if (marcado) c.primaria.texto else c.texto2) }
                        }
                    }
                }
            }
            if (!procura && grupos.isNotEmpty()) item("grupos") {
                Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
                    OdTituloSecao("Grupos de paradas")
                    Bloco {
                        grupos.forEach { g ->
                            LinhaLista(g.nome, subtitulo = resumoGrupo(g), aoClicar = { aoUsarGrupo(g) }, inicio = { Icon(Icones.Pessoas, null, Modifier.size(22.dp)) }) { Icon(OdIcones.Somar, null, Modifier.size(20.dp), tint = c.texto2) }
                        }
                    }
                }
            }
            val r = resultado
            if (procura && r != null) {
                if (r.ruas.isNotEmpty()) item("ruas") {
                    Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
                        if (lugaresVistos.isNotEmpty()) OdTituloSecao("Ruas")
                        if (r.numero == null) OdAjuda("Escreva também o número para o pino cair no lugar certo.")
                        Bloco {
                            r.ruas.forEach { rua ->
                                LinhaLista(
                                    if (r.numero != null) "${rua.nome}, ${r.numero}" else rua.nome, subtitulo = rua.bairros.take(3).joinToString(", ").ifBlank { null },
                                    aoClicar = { localizar(rua) }, inicio = { Icon(Icones.Pino, null, Modifier.size(22.dp)) },
                                )
                            }
                        }
                    }
                } else if (lugaresVistos.isEmpty()) item("nada") {
                    Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
                        Text("Nenhuma rua parecida em ${aberta.salva.nome}.", style = OdTema.tipografia.bodyLg)
                        OdAjuda("Confira o nome, tente só uma palavra dele ou marque o ponto no mapa.")
                        OdBotao("Tocar no mapa", aoMapa, icone = Icones.Toque)
                    }
                }
            }
        }
        val n = escolhidos?.count { p -> lugares.any { p.ehO(it) } } ?: 0
        if (n > 0 && !procura) Column(Modifier.fillMaxWidth().background(c.superficie).navigationBarsPadding().padding(horizontal = OdEspacos.e4, vertical = OdEspacos.e3)) {
            OdBotao("Pronto: ${escolhidos!!.size} ${if (escolhidos.size == 1) "parada" else "paradas"} na lista", aoFechar, Modifier.fillMaxWidth(), OdTipoBotao.Primario)
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun PassoLocalizacao(aberta: CidadeAberta, oQue: String, aoAchar: (Local) -> Unit, aoVoltar: () -> Unit) {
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
                    "negada" -> "Sem permissão de localização. Você pode escolher $oQue por endereço ou tocando no mapa."
                    "fora" -> "Você está fora do mapa de ${aberta.salva.nome}. Escolha $oQue por endereço ou no mapa."
                    else -> "Não foi possível achar sua localização. Confira se o GPS está ligado."
                }
                Text(msg, style = OdTema.tipografia.bodyLg, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                if (estado == "erro") OdBotao("Tentar de novo", { escopo.launch { tentativa++ } }, tipo = OdTipoBotao.Primario)
                OdBotao("Escolher de outro jeito", aoVoltar, tipo = OdTipoBotao.Terciario)
            }
        }
    }
}

/**
 * A posição de agora. Usa uma posição recente (até 2 minutos) se houver; senão pede uma nova ao provedor combinado do
 * Android, à rede e ao GPS ao mesmo tempo e fica com a primeira que responder (dentro de casa, o GPS sozinho demora).
 */
@SuppressLint("MissingPermission")
private suspend fun localizacaoAtual(contexto: Context): Location? = suspendCancellableCoroutine { cont ->
    val lm = contexto.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val provedores = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        .filter { p -> runCatching { p in lm.allProviders && lm.isProviderEnabled(p) }.getOrDefault(false) }
    val recente = provedores.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < 120_000_000_000L && it.accuracy < 100 }
        .minByOrNull { it.accuracy }
    if (recente != null || provedores.isEmpty()) { cont.resume(recente) { _, _, _ -> }; return@suspendCancellableCoroutine }
    val cancelar = CancellationSignal()
    cont.invokeOnCancellation { cancelar.cancel() }
    var faltam = provedores.size
    // tudo na linha principal: não cria nenhuma outra
    for (p in provedores) try {
        LocationManagerCompat.getCurrentLocation(lm, p, cancelar, ContextCompat.getMainExecutor(contexto)) { loc ->
            faltam--
            if (cont.isActive && (loc != null || faltam == 0)) { cont.resume(loc) { _, _, _ -> }; cancelar.cancel() }
        }
    } catch (e: SecurityException) { // só a localização aproximada foi permitida
        faltam--
        if (faltam == 0 && cont.isActive) cont.resume(null) { _, _, _ -> }
    }
}

/** O mapa com o pino e, embaixo, o que falta para concluir: conferir, dar um nome e dizer quantas pessoas. */
@Composable
private fun PassoMapa(
    aberta: CidadeAberta, objetivo: Objetivo, local: Local?, oQue: String, modo: Modo, contexto: List<Parada>,
    aoMudar: (Local) -> Unit, descrever: (Float, Float) -> Local, aoConcluir: (Local, nome: String, pessoas: Int, salvar: Boolean) -> Unit,
) {
    val c = OdTema.cores
    val ajuste = objetivo is Objetivo.PosicaoParada || objetivo is Objetivo.PosicaoLugar
    val novaParada = objetivo == Objetivo.NovaParada || objetivo is Objetivo.ParadaEm
    val camera = remember { CameraMapa() }
    var arrastando by remember { mutableStateOf(false) }
    var nome by rememberSaveable { mutableStateOf("") }
    var pessoas by rememberSaveable { mutableIntStateOf(1) }
    var salvar by rememberSaveable { mutableStateOf(false) }
    var erroNome by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val xs = contexto.map { aberta.x(it.lon) }; val ys = contexto.map { aberta.y(it.lat) }
        when {
            local != null -> camera.enquadrar(local.x - 250, local.y - 250, local.x + 250, local.y + 250)
            // já há pontos na lista: o próximo costuma ser por perto
            xs.isNotEmpty() -> camera.enquadrar(xs.min() - 1500, ys.min() - 1500, xs.max() + 1500, ys.max() + 1500, margem = 16f)
            else -> aberta.desenho.urbana.let { u -> camera.enquadrar(u.left, u.top, u.right, u.bottom, margem = 16f) }
        }
    }
    val marcadores = contexto.map {
        Marcador(aberta.x(it.lon), aberta.y(it.lat), if (it.partida) modo.letraPonto else "${contexto.filter { p -> !p.partida }.indexOf(it) + 1}", if (it.partida) corPonto() else corParadaLivre(), partida = it.partida, apagado = true)
    }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
    // o mapa nunca fica com menos de 40% da altura: o que não couber embaixo rola, com o botão sempre à vista
    val maximo = maxHeight * 0.6f
    Column(Modifier.fillMaxSize()) {
        Mapa(
            camera, aberta.desenho, Modifier.weight(1f).fillMaxWidth(), marcadores = marcadores,
            arrastaveis = listOfNotNull(local?.let { Arrastavel(it.x, it.y, pino = true) }),
            aoArrastar = { _, x, y -> arrastando = true; aoMudar(Local(x, y, local?.endereco ?: "", local?.nota)) },
            aoSoltar = { if (arrastando) { arrastando = false; local?.let { aoMudar(descrever(it.x, it.y)) } } },
            aoTocar = { x, y -> aoMudar(descrever(x, y)) },
            descricao = "Mapa para marcar $oQue",
        )
        Column(
            Modifier.fillMaxWidth().heightIn(max = maximo).background(c.superficie).navigationBarsPadding().padding(OdEspacos.e4),
            verticalArrangement = Arrangement.spacedBy(OdEspacos.e2),
        ) {
            if (local == null) {
                Text("Toque no mapa onde fica $oQue.", style = OdTema.tipografia.bodyLg)
                OdAjuda("Use dois dedos para aproximar.")
                return@Column
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(OdEspacos.e2), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icones.Pino, null, Modifier.size(20.dp), tint = c.primaria.texto)
                Text(if (arrastando) "Solte para marcar aqui" else local.endereco, style = OdTema.tipografia.bodyLg)
            }
            OdAjuda(local.nota ?: "Arraste o pino ou toque em outro ponto para ajustar.")
            if (!ajuste) {
                CampoTexto(
                    nome, { nome = it; erroNome = null }, if (objetivo == Objetivo.NovoLugar) "Nome do lugar" else "Nome (opcional)",
                    exemplo = if (objetivo == Objetivo.Partida) "Ex.: UDESC" else "Ex.: Casa do João", erro = erroNome,
                )
                // o nome é o que identifica o lugar salvo: a opção aparece quando há um
                if (objetivo != Objetivo.NovoLugar && nome.isNotBlank()) OdLinhaInterruptor("Salvar nos lugares", salvar, { salvar = it }, descricao = "Para usar de novo com um toque", icone = OdIcones.Estrela)
                if (novaParada && modo.comCarros) OdLinhaContador(modo.pessoasAqui, pessoas, { pessoas = it }, min = 1, max = 20, passoSegurar = 1)
            }
            }
            val acao = when {
                ajuste -> "Salvar posição"
                objetivo == Objetivo.Partida -> modo.usarComoPonto
                novaParada -> "Adicionar parada"
                else -> "Salvar lugar"
            }
            OdBotao(acao, {
                if (objetivo == Objetivo.NovoLugar && nome.isBlank()) erroNome = "Dê um nome ao lugar."
                else aoConcluir(local, nome.trim(), pessoas, salvar && nome.isNotBlank())
            }, Modifier.fillMaxWidth(), OdTipoBotao.Primario)
        }
    }
    }
}
