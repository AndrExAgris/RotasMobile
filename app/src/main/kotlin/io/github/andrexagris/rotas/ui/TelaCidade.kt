package io.github.andrexagris.rotas.ui

import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdAjuda
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdPainel
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.rotas.Modelo
import io.github.andrexagris.rotas.Preparo
import io.github.andrexagris.rotas.mapa.Arrastavel
import io.github.andrexagris.rotas.mapa.CameraMapa
import io.github.andrexagris.rotas.mapa.Mapa
import io.github.andrexagris.rotas.nucleo.Projecao
import io.github.andrexagris.rotas.rede.ErroRede
import io.github.andrexagris.rotas.rede.Municipio
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Escolher e preparar uma cidade: buscar o município (com internet), confirmar e preparar a cidade inteira ou
 * só uma área desenhada no mapa. [primeira] = primeira abertura do app (sem voltar).
 */
@Composable
fun TelaCidade(modelo: Modelo, toasts: OdToasts, primeira: Boolean, aoVoltar: () -> Unit) {
    var escolhido by remember { mutableStateOf<Municipio?>(null) }
    var area by remember { mutableStateOf(false) }
    // a busca fica aqui para continuar na tela ao voltar da confirmação
    var texto by rememberSaveable { mutableStateOf("") }
    var resultados by remember { mutableStateOf<List<Municipio>?>(null) }
    BackHandler(enabled = escolhido != null || !primeira) {
        when {
            area -> area = false
            escolhido != null -> escolhido = null
            else -> aoVoltar()
        }
    }
    val m = escolhido
    val titulo = when { area -> "Escolher área"; m != null -> m.nome; primeira -> "Bem-vindo ao Rotas"; else -> "Preparar cidade" }
    OdTelaApp(
        titulo, toasts = toasts,
        aoVoltar = when { area -> ({ area = false }); m != null -> ({ escolhido = null }); primeira -> null; else -> aoVoltar },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                m == null -> BuscaMunicipio(modelo, primeira, texto, { texto = it }, resultados, { resultados = it }) { escolhido = it }
                area -> EscolhaArea(m) { s, o, n, l -> modelo.preparar(modelo.pedidoArea(m, s, o, n, l)) }
                else -> ConfirmarMunicipio(m, aoPreparar = { modelo.preparar(modelo.pedidoMunicipio(m)) }, aoArea = { area = true })
            }
        }
    }
}

@Composable
private fun BuscaMunicipio(
    modelo: Modelo, primeira: Boolean, texto: String, aoDigitar: (String) -> Unit,
    resultados: List<Municipio>?, aoAchar: (List<Municipio>?) -> Unit, aoEscolher: (Municipio) -> Unit,
) {
    var buscando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    val escopo = rememberCoroutineScope()
    fun buscar() {
        if (texto.isBlank() || buscando) return
        escopo.launch {
            buscando = true; erro = null
            try { aoAchar(modelo.buscarMunicipios(texto)) } catch (e: ErroRede) { erro = e.message } catch (e: Exception) { erro = "Não foi possível buscar agora. Tente de novo." }
            buscando = false
        }
    }
    Column(Modifier.fillMaxSize().imePadding().padding(OdEspacos.e4), verticalArrangement = Arrangement.spacedBy(OdEspacos.e3)) {
        if (primeira) {
            Text("O Rotas diz em que ordem passar pelas paradas e como dividir o grupo entre os carros.", style = OdTema.tipografia.bodyLg)
            Text("Para começar, escolha a sua cidade. O mapa dela é baixado uma vez e depois tudo funciona sem internet.", style = OdTema.tipografia.bodyMdParagrafo, color = OdTema.cores.texto2)
        }
        CampoTexto(texto, { aoDigitar(it); aoAchar(null); erro = null }, "Cidade", exemplo = "Ex.: Joinville", icone = Icones.Busca, acao = ImeAction.Search, aoConfirmar = { buscar() }, erro = erro)
        OdBotao("Buscar", { buscar() }, Modifier.fillMaxWidth(), OdTipoBotao.Primario, habilitado = texto.isNotBlank(), carregando = buscando)
        val r = resultados
        if (r != null && r.isEmpty()) OdAjuda("Nenhum município com esse nome no Brasil. Confira a grafia.")
        if (!r.isNullOrEmpty()) LazyColumn(Modifier.weight(1f)) {
            items(r, key = { it.relacao }) { m ->
                LinhaLista(m.nome, subtitulo = m.estado.ifBlank { null }, aoClicar = { aoEscolher(m) }, inicio = { Icon(Icones.Mapa, null, Modifier.size(22.dp)) }) {
                    Icon(OdIcones.Seta, null, Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ConfirmarMunicipio(m: Municipio, aoPreparar: () -> Unit, aoArea: () -> Unit) {
    val largura = io.github.andrexagris.rotas.nucleo.Geo.distancia(m.sul, m.oeste, m.sul, m.leste) / 1000
    val altura = io.github.andrexagris.rotas.nucleo.Geo.distancia(m.sul, m.oeste, m.norte, m.oeste) / 1000
    val grande = largura * altura > 2500
    Column(Modifier.fillMaxSize().padding(OdEspacos.e4), verticalArrangement = Arrangement.spacedBy(OdEspacos.e4)) {
        OdPainel(titulo = "${m.nome}${if (m.estado.isNotBlank()) ", ${m.estado}" else ""}") {
            Text(String.format(Locale.forLanguageTag("pt-BR"), "Área do município: cerca de %.0f × %.0f km.", largura, altura), style = OdTema.tipografia.ui, color = OdTema.cores.texto2)
            Aviso("O download pode passar de 30 MB. Use o Wi-Fi. A preparação leva de 1 a 3 minutos e acontece uma vez só.", OdIcones.Wifi, OdTema.cores.info.texto, OdTema.cores.info.fundo.copy(alpha = 0.35f))
            if (grande) Aviso("É um município grande. Se você só usa uma parte dele, escolha a área no mapa: fica mais rápido e ocupa menos espaço.", OdIcones.Aviso)
        }
        OdBotao("Preparar cidade", aoPreparar, Modifier.fillMaxWidth(), if (grande) OdTipoBotao.Secundario else OdTipoBotao.Primario, icone = Icones.Baixar)
        OdBotao("Escolher área no mapa", aoArea, Modifier.fillMaxWidth(), if (grande) OdTipoBotao.Primario else OdTipoBotao.Contornado, icone = Icones.Retangulo)
        OdAjuda("Os dados vêm do OpenStreetMap, © colaboradores do OpenStreetMap.")
    }
}

/** Contorno do município e um retângulo com quatro cantos para arrastar. */
@Composable
private fun EscolhaArea(m: Municipio, aoPreparar: (sul: Double, oeste: Double, norte: Double, leste: Double) -> Unit) {
    val proj = remember(m) { Projecao(m.lat, m.lon) }
    val contornos = remember(m) {
        m.contorno.map { anel -> FloatArray(anel.size) { k -> if (k % 2 == 0) proj.x(anel[k + 1]) else proj.y(anel[k - 1]) } }
    }
    val x0 = proj.x(m.oeste); val x1 = proj.x(m.leste); val y0 = proj.y(m.sul); val y1 = proj.y(m.norte)
    // começa com a área central (metade de cada lado)
    var ret by remember(m) {
        val cx = proj.x(m.lon); val cy = proj.y(m.lat)
        val w = (x1 - x0) / 4; val h = (y1 - y0) / 4
        mutableStateOf(floatArrayOf(cx - w, cy - h, cx + w, cy + h))
    }
    val camera = remember { CameraMapa() }
    LaunchedEffect(m) { camera.enquadrar(x0, y0, x1, y1, margem = 24f) }
    val (a, b, cc, d) = ret.toList()
    val larguraKm = (cc - a) / 1000; val alturaKm = (d - b) / 1000
    Column(Modifier.fillMaxSize()) {
        Mapa(
            camera, null, Modifier.weight(1f).fillMaxWidth(), contornos = contornos,
            retangulo = RectF(a, b, cc, d),
            arrastaveis = listOf(Arrastavel(a, b, false), Arrastavel(cc, b, false), Arrastavel(cc, d, false), Arrastavel(a, d, false)),
            aoArrastar = { i, x, y ->
                val r = ret.copyOf()
                when (i) {
                    0 -> { r[0] = x; r[1] = y }
                    1 -> { r[2] = x; r[1] = y }
                    2 -> { r[2] = x; r[3] = y }
                    else -> { r[0] = x; r[3] = y }
                }
                ret = floatArrayOf(min(r[0], r[2]), min(r[1], r[3]), max(r[0], r[2]), max(r[1], r[3]))
            },
            descricao = "Contorno de ${m.nome} e a área escolhida",
        )
        Column(
            Modifier.fillMaxWidth().background(OdTema.cores.superficie).navigationBarsPadding().padding(OdEspacos.e4),
            verticalArrangement = Arrangement.spacedBy(OdEspacos.e2),
        ) {
            Text("Arraste os cantos para cobrir a região que você usa.", style = OdTema.tipografia.bodyLg)
            val muitoGrande = larguraKm * alturaKm > 3000
            OdAjuda(
                String.format(Locale.forLanguageTag("pt-BR"), "Área: %.1f × %.1f km.", larguraKm, alturaKm) +
                    if (muitoGrande) " Área grande demais: diminua para até uns 50 × 50 km." else "",
            )
            OdBotao("Preparar esta área", {
                aoPreparar(proj.lat(b), proj.lon(a), proj.lat(d), proj.lon(cc))
            }, Modifier.fillMaxWidth(), OdTipoBotao.Primario, icone = Icones.Baixar, habilitado = !muitoGrande && larguraKm > 0.3f && alturaKm > 0.3f)
        }
    }
}

/** Andamento da preparação, com cancelar; em erro, tentar de novo. */
@Composable
fun TelaPreparo(preparo: Preparo, modelo: Modelo, toasts: OdToasts, aoDesistir: () -> Unit) {
    BackHandler { if (preparo is Preparo.Erro) { modelo.fecharErroPreparo(); aoDesistir() } }
    OdTelaApp("Preparando ${preparo.nome}", toasts = toasts) { padding ->
        Column(
            // com a tela apagada o sistema pode interromper o preparo
            Modifier.fillMaxSize().then(if (preparo is Preparo.Erro) Modifier else Modifier.keepScreenOn()).padding(padding).padding(OdEspacos.e5),
            verticalArrangement = Arrangement.spacedBy(OdEspacos.e4, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (preparo) {
                is Preparo.Erro -> {
                    Icon(OdIcones.Erro, null, Modifier.size(40.dp), tint = OdTema.cores.erro.texto)
                    Text(preparo.mensagem, style = OdTema.tipografia.bodyLg, textAlign = TextAlign.Center)
                    OdBotao("Tentar de novo", { modelo.preparar(preparo.pedido) }, Modifier.fillMaxWidth(), OdTipoBotao.Primario, icone = OdIcones.Refazer)
                    OdBotao("Voltar", { modelo.fecharErroPreparo(); aoDesistir() }, Modifier.fillMaxWidth(), OdTipoBotao.Terciario)
                }
                else -> {
                    val (texto, fracao) = when (preparo) {
                        is Preparo.Baixando -> (if (preparo.megabytes < 0.05f) "Pedindo os dados ao servidor do OpenStreetMap…" else String.format(Locale.forLanguageTag("pt-BR"), "Baixando o mapa: %.1f MB", preparo.megabytes)) to null
                        is Preparo.Esperando -> "Servidor ocupado. Nova tentativa em ${preparo.segundos} s (${preparo.tentativa}ª de 3)." to null
                        is Preparo.Processando -> preparo.etapa to preparo.fracao
                        else -> "" to null
                    }
                    Text(
                        if (preparo is Preparo.Processando) "Passo 2 de 2: montar a cidade" else "Passo 1 de 2: baixar o mapa",
                        style = OdTema.tipografia.labelLg, color = OdTema.cores.primaria.texto,
                    )
                    Text(texto, style = OdTema.tipografia.bodyLg, textAlign = TextAlign.Center)
                    if (fracao == null) LinearProgressIndicator(Modifier.fillMaxWidth(), color = OdTema.cores.primaria.cor, trackColor = OdTema.cores.superficieAlta)
                    else LinearProgressIndicator({ fracao }, Modifier.fillMaxWidth(), color = OdTema.cores.primaria.cor, trackColor = OdTema.cores.superficieAlta)
                    OdAjuda(
                        if (preparo is Preparo.Processando) "Falta pouco. Mantenha o app aberto até terminar."
                        else "Mantenha o app aberto até terminar. O servidor pode levar um ou dois minutos para começar a enviar.",
                    )
                    OdBotao("Cancelar", { modelo.cancelarPreparo(); aoDesistir() }, tipo = OdTipoBotao.Terciario)
                }
            }
        }
    }
}
