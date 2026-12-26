package io.github.andrexagris.rotas.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdRegiaoToasts
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.opendesign.odClicavel
import io.github.andrexagris.opendesign.odTextoSobre
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Altura da folha inferior, como fração da área entre o topo da tela e a barra inferior. Três paradas:
 * recolhida (só o cabeçalho e o botão principal), meio (o mapa fica com uns dois terços) e aberta.
 */
@Stable
class EstadoFolha(inicial: Float = MEIO) {
    var fracao by mutableFloatStateOf(inicial)
        internal set

    /** Alturas de verdade nesta tela: num celular pequeno, ou com letra grande, a folha precisa de uma parte maior. */
    var recolhida by mutableFloatStateOf(RECOLHIDA)
        private set
    var meio by mutableFloatStateOf(MEIO)
        private set
    /** Onde a lista está na tela, em pixels: quem arrasta um item até a beirada faz a lista rolar. */
    internal var areaLista = 0f..0f

    val paradas get() = floatArrayOf(recolhida, meio, ABERTA)

    /** Recolhida mostra o [fixo] (cabeçalho e rodapé) inteiro; no meio, sobra pelo menos [lista] para a lista. */
    internal fun medir(fixo: Float, lista: Float) {
        val eraMeio = abs(fracao - meio) < 0.005f; val eraRecolhida = abs(fracao - recolhida) < 0.005f
        recolhida = maxOf(RECOLHIDA, fixo).coerceAtMost(0.6f)
        meio = maxOf(meio, recolhida + lista).coerceAtMost(0.72f) // só cresce: tocar numa parada não mexe no mapa
        if (eraMeio) fracao = meio else if (eraRecolhida) fracao = recolhida
    }

    internal suspend fun irPara(alvo: Float) {
        animate(fracao, alvo, animationSpec = spring(dampingRatio = 0.85f, stiffness = 500f)) { v, _ -> fracao = v }
    }

    /** Escolhe a parada mais perto, ou a próxima na direção do gesto se ele foi rápido. */
    internal fun alvo(velocidadeFracao: Float): Float {
        if (abs(velocidadeFracao) > 0.6f) {
            return if (velocidadeFracao > 0) paradas.firstOrNull { it > fracao + 0.01f } ?: ABERTA
            else paradas.lastOrNull { it < fracao - 0.01f } ?: recolhida
        }
        return paradas.minBy { abs(it - fracao) }
    }

    /** Abre pelo menos até [minimo] (por exemplo, ao mostrar os detalhes de uma parada). */
    suspend fun abrirAte(minimo: Float = meio) { if (fracao < minimo - 0.01f) irPara(minimo) }

    companion object {
        const val RECOLHIDA = 0.26f
        const val MEIO = 0.42f
        const val ABERTA = 0.9f
    }
}

@Composable
fun rememberEstadoFolha(inicial: Float = EstadoFolha.MEIO) = remember { EstadoFolha(inicial) }

/**
 * Tela de mapa com folha inferior arrastável (como nos apps de rotas): o mapa ocupa a tela inteira, por baixo;
 * a folha tem a alça, um [cabecalho] fixo, a lista ([conteudo], que rola) e um [rodape] fixo com o botão
 * principal, sempre à vista. Arrastar a alça ou o cabeçalho muda a altura; rolar a lista também abre a folha
 * antes de rolar, e puxar a lista para baixo no topo recolhe.
 *
 * [mapa] recebe, em pixels, a altura da folha na posição do meio (para enquadrar os pontos na parte visível) e a
 * altura de agora, que só deve ser lida ao posicionar ou desenhar: assim arrastar a folha não refaz a tela inteira.
 * [sobreMapa] desenha botões flutuantes sobre o mapa, já abaixo da barra de status.
 */
@Composable
fun TelaMapaFolha(
    estado: EstadoFolha,
    toasts: OdToasts,
    barraInferior: @Composable () -> Unit = {},
    mapa: @Composable (alturaMeio: Float, alturaFolha: () -> Int) -> Unit,
    sobreMapa: @Composable BoxScope.() -> Unit = {},
    cabecalho: @Composable ColumnScope.() -> Unit = {},
    rodape: (@Composable ColumnScope.() -> Unit)? = null,
    lista: LazyListState = rememberLazyListState(),
    conteudo: LazyListScope.() -> Unit,
) {
    val c = OdTema.cores
    val escopo = rememberCoroutineScope()
    var alturaRodape by remember { mutableIntStateOf(0) }
    if (rodape == null) alturaRodape = 0
    Scaffold(
        bottomBar = barraInferior,
        // acima do rodapé: a mensagem não pode cobrir o botão que a pessoa vai tocar de novo
        snackbarHost = { Box(Modifier.offset { IntOffset(0, -alturaRodape) }) { OdRegiaoToasts(toasts) } },
        containerColor = c.fundo, contentColor = c.texto,
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
            val alturaTotal = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val alturaFolha = remember(estado, alturaTotal) { { (alturaTotal * estado.fracao).roundToInt() } }

            var alturaTopo by remember { mutableIntStateOf(0) }
            val sobraLista = with(LocalDensity.current) { 100.dp.toPx() }
            LaunchedEffect(alturaTopo, alturaRodape, alturaTotal) {
                if (alturaTopo > 0) estado.medir((alturaTopo + alturaRodape) / alturaTotal, sobraLista / alturaTotal)
            }

            fun mover(dyPx: Float) {
                estado.fracao = (estado.fracao - dyPx / alturaTotal).coerceIn(estado.recolhida, EstadoFolha.ABERTA)
            }
            val arrastar = rememberDraggableState { mover(it) }
            val conexao = remember(estado, alturaTotal) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        // dedo subindo: primeiro abre a folha, depois rola a lista
                        if (available.y < 0 && source == NestedScrollSource.UserInput && estado.fracao < EstadoFolha.ABERTA) {
                            val antes = estado.fracao
                            mover(available.y)
                            return Offset(0f, (antes - estado.fracao) * alturaTotal)
                        }
                        return Offset.Zero
                    }

                    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                        // dedo descendo com a lista já no topo: recolhe a folha
                        if (available.y > 0 && source == NestedScrollSource.UserInput) {
                            val antes = estado.fracao
                            mover(available.y)
                            return Offset(0f, (antes - estado.fracao) * alturaTotal)
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        val entreParadas = estado.paradas.none { abs(it - estado.fracao) < 0.005f }
                        if (!entreParadas) return Velocity.Zero
                        estado.irPara(estado.alvo(-available.y / alturaTotal))
                        return available
                    }
                }
            }

            Box(Modifier.fillMaxSize()) { mapa(alturaTotal * estado.meio, alturaFolha) }
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) { sobreMapa() }

            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .layout { m, limites ->
                        val h = alturaFolha()
                        val p = m.measure(limites.copy(minHeight = h, maxHeight = h))
                        layout(p.width, h) { p.place(0, 0) }
                    }
                    .shadow(12.dp, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(c.superficie, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
            ) {
                // alça e cabeçalho: arrastar muda a altura; tocar na alça alterna entre meio e aberta
                Column(
                    Modifier.fillMaxWidth().onSizeChanged { alturaTopo = it.height }.draggable(
                        arrastar, Orientation.Vertical,
                        onDragStopped = { v -> escopo.launch { estado.irPara(estado.alvo(-v / alturaTotal)) } },
                    ),
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(22.dp)
                            .odClicavel({
                                escopo.launch { estado.irPara(if (estado.fracao < EstadoFolha.ABERTA - 0.05f) EstadoFolha.ABERTA else estado.meio) }
                            }, rotulo = "Abrir ou recolher a lista", linha = false)
                            .semantics { contentDescription = "Lista" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.width(40.dp).height(4.dp).background(c.bordaControle, CircleShape))
                    }
                    Column(Modifier.padding(horizontal = OdEspacos.e4).padding(bottom = OdEspacos.e2)) { cabecalho() }
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { val y = it.positionInWindow().y; estado.areaLista = y..y + it.size.height }.nestedScroll(conexao),
                    state = lista,
                    contentPadding = PaddingValues(start = OdEspacos.e4, end = OdEspacos.e4, top = OdEspacos.e1, bottom = OdEspacos.e4),
                    verticalArrangement = Arrangement.spacedBy(OdEspacos.e3),
                    content = conteudo,
                )
                if (rodape != null) Column(
                    Modifier.fillMaxWidth().onSizeChanged { alturaRodape = it.height }.background(c.superficie)
                        .drawBehind { drawLine(c.borda, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
                        .padding(horizontal = OdEspacos.e4, vertical = OdEspacos.e3),
                    verticalArrangement = Arrangement.spacedBy(OdEspacos.e2),
                ) { rodape() }
            }
        }
    }
}

/** Botão redondo flutuante sobre o mapa. */
@Composable
fun BotaoMapa(icone: ImageVector, descricao: String, aoClicar: () -> Unit, modifier: Modifier = Modifier) {
    val c = OdTema.cores
    Box(
        modifier.size(48.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(c.superficieElevada)
            .odClicavel(aoClicar, linha = false).semantics { contentDescription = descricao },
        contentAlignment = Alignment.Center,
    ) { Icon(icone, null, Modifier.size(22.dp), tint = c.texto) }
}

/** Etiqueta flutuante sobre o mapa (nome da cidade, título). */
@Composable
fun EtiquetaMapa(texto: String, modifier: Modifier = Modifier, icone: ImageVector? = null, aoClicar: (() -> Unit)? = null) {
    val c = OdTema.cores
    Row(
        modifier.heightIn(min = 48.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(c.superficieElevada)
            .then(if (aoClicar != null) Modifier.odClicavel(aoClicar, linha = false) else Modifier)
            .padding(horizontal = OdEspacos.e4),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OdEspacos.e2),
    ) {
        if (icone != null) Icon(icone, null, Modifier.size(20.dp), tint = c.texto)
        Text(texto, style = OdTema.tipografia.titleSm, color = c.texto, maxLines = 1)
    }
}

/** Número da parada num círculo cheio, bem legível (ou letra num quadrado, para partida e destino). */
@Composable
fun NumeroParada(texto: String, cor: Color, modifier: Modifier = Modifier, tamanho: Dp = 34.dp, quadrado: Boolean = false, contorno: Color? = null) {
    val forma = if (quadrado) RoundedCornerShape(tamanho * 0.28f) else CircleShape
    Box(
        modifier.size(tamanho).background(cor, forma)
            .then(if (contorno != null) Modifier.border(2.dp, contorno, forma) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            texto, color = odTextoSobre(cor), textAlign = TextAlign.Center,
            style = OdTema.tipografia.labelLg.copy(fontWeight = FontWeight.Bold, fontSize = (tamanho.value * 0.44f).sp),
        )
    }
}

/**
 * Item de lista em trajeto: o marcador à esquerda, ligado ao de cima e ao de baixo por uma linha vertical.
 * [tracejadoAbaixo]: a ligação para o próximo item é tracejada (por exemplo, até o "Adicionar parada").
 */
@Composable
fun ItemTrajeto(
    primeiro: Boolean,
    ultimo: Boolean,
    corLinha: Color,
    marcador: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    aoClicar: (() -> Unit)? = null,
    rotulo: String? = null,
    tracejadoAcima: Boolean = false,
    tracejadoAbaixo: Boolean = false,
    /** Espaço entre um item e o de cima, que a linha também cobre (o espaçamento da lista). */
    vao: Dp = OdEspacos.e3,
    fim: @Composable RowScope.() -> Unit = {},
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min)
            .then(if (aoClicar != null) Modifier.odClicavel(aoClicar, rotulo = rotulo) else Modifier)
            .then(if (rotulo != null && aoClicar == null) Modifier.semantics { contentDescription = rotulo } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(52.dp).fillMaxHeight().drawBehind {
                val x = size.width / 2
                val meio = size.height / 2
                val esp = 3.dp.toPx()
                val traco = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                if (!primeiro) drawLine(corLinha, Offset(x, -vao.toPx()), Offset(x, meio), esp, pathEffect = if (tracejadoAcima) traco else null)
                if (!ultimo) drawLine(corLinha, Offset(x, meio), Offset(x, size.height), esp, pathEffect = if (tracejadoAbaixo) traco else null)
            },
            contentAlignment = Alignment.Center,
        ) { marcador() }
        Column(Modifier.weight(1f).heightIn(min = 64.dp).padding(start = OdEspacos.e2, top = OdEspacos.e2, bottom = OdEspacos.e2), verticalArrangement = Arrangement.Center) {
            conteudo()
        }
        fim()
        Spacer(Modifier.width(OdEspacos.e1))
    }
}

/** Título e subtítulo de um item de trajeto. */
@Composable
fun TextosParada(titulo: String, subtitulo: String?, destaque: Boolean = false, apagado: Boolean = false, linhasTitulo: Int = 1) {
    val c = OdTema.cores
    Text(titulo, style = if (destaque) OdTema.tipografia.titleSm else OdTema.tipografia.bodyLg, color = if (apagado) c.texto2 else c.texto, maxLines = linhasTitulo, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    if (subtitulo != null) Text(subtitulo, style = OdTema.tipografia.bodySm, color = c.texto2, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

/** Espaço no fim da tela para a barra de navegação do sistema, quando não há barra inferior. */
@Composable
fun EspacoNavegacao() = Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
