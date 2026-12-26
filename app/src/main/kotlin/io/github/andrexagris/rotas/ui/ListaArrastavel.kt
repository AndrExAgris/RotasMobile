package io.github.andrexagris.rotas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.andrexagris.opendesign.OdRaios
import io.github.andrexagris.opendesign.OdTema
import kotlin.math.abs

/** Para onde vai o item [de] quando arrastado [dy] pixels, com itens destas [alturas]: o lugar mais perto do topo dele. */
internal fun destinoDoArrasto(alturas: IntArray, de: Int, dy: Float): Int {
    val topo = (0 until de).sumOf { alturas[it] } + dy
    var melhor = 0; var menor = Float.MAX_VALUE; var acima = 0f
    for (k in alturas.indices) { // k = lugar na lista sem o item arrastado
        val d = abs(acima - topo)
        if (d < menor) { menor = d; melhor = k }
        val j = if (k < de) k else k + 1
        if (j < alturas.size) acima += alturas[j]
    }
    return melhor
}

/** Em que lugar de uma lista com itens destas [alturas] entra algo que está a [y] pixels do topo dela: 0 = antes do primeiro. */
internal fun lugarDeEntrada(alturas: IntArray, y: Float): Int {
    var topo = 0f
    for (i in alturas.indices) { if (y < topo + alturas[i] / 2f) return i; topo += alturas[i] }
    return alturas.size
}

/** Um dos cartões na tela, em pixels da janela. */
private class Cartao(var topo: Float = 0f, var pe: Float = 0f, var topoLista: Float = 0f, var alturas: IntArray = IntArray(0))

/** Os cartões entre os quais uma parada pode ser arrastada, e onde ela está agora. */
class GrupoArrasto {
    private val cartoes = HashMap<Int, Cartao>()
    /** Cartão de onde saiu o item arrastado, ou null. */
    internal var origem by mutableStateOf<Int?>(null)
    /** Outro cartão debaixo do item e o lugar em que ele entraria, ou null se ainda está no dele. */
    internal var alvo by mutableStateOf<Pair<Int, Int>?>(null)

    /** Altura do item arrastado: o espaço que se abre no outro cartão. */
    internal var altura by mutableIntStateOf(0)

    fun recebe(cartao: Int) = alvo?.first == cartao

    private fun cartao(id: Int) = cartoes.getOrPut(id) { Cartao() }
    internal fun mediuCartao(id: Int, topo: Float, altura: Int) = cartao(id).let { it.topo = topo; it.pe = topo + altura }
    internal fun mediuLista(id: Int, topo: Float, alturas: IntArray) = cartao(id).let { it.topoLista = topo; it.alturas = alturas }
    internal fun saiu(id: Int) { cartoes.remove(id) }

    /** O item arrastado está com o meio em [y]: vale o cartão que está ali ou, no vão entre dois, o mais perto. */
    internal fun apontar(y: Float) {
        if (origem == null) return // já foi solto
        val (id, c) = cartoes.minByOrNull { (_, c) -> maxOf(c.topo - y, y - c.pe, 0f) } ?: return
        alvo = if (id == origem) null else id to lugarDeEntrada(c.alturas, y - c.topoLista)
    }

    internal fun soltar() { origem = null; alvo = null }
}

/** O cartão [id] do [grupo]: diz onde está e passa por cima dos outros enquanto um item dele é arrastado. */
@Composable
fun Modifier.cartaoDoGrupo(grupo: GrupoArrasto, id: Int): Modifier {
    DisposableEffect(grupo, id) { onDispose { grupo.saiu(id) } }
    return zIndex(if (grupo.origem == id) 1f else 0f).onGloballyPositioned { grupo.mediuCartao(id, it.positionInWindow().y, it.size.height) }
}

/**
 * Coluna de [n] itens que se reordenam segurando e arrastando, dentro da lista da folha: ao chegar perto da beirada, a
 * [lista] rola. Com [outros] cartões no [grupo], o item também pode ser solto num deles. Para quem usa leitor de tela,
 * cada item tem as ações de mover para cima, para baixo e para outro carro.
 * [item] recebe o Modifier do gesto, que vai na linha inteira.
 */
@Composable
fun ListaArrastavel(
    n: Int, folha: EstadoFolha, lista: LazyListState, aoMover: (de: Int, para: Int) -> Unit,
    grupo: GrupoArrasto, cartao: Int, outros: List<Int>, aoTrocar: (de: Int, cartao: Int, lugar: Int?) -> Unit,
    item: @Composable (Int, Modifier) -> Unit,
) {
    var de by remember(n) { mutableStateOf<Int?>(null) }
    /** Onde o topo do item arrastado está na janela: segue o dedo, mesmo com a lista rolando por baixo. */
    var topoItem by remember(n) { mutableFloatStateOf(0f) }
    val alturas = remember(n) { IntArray(n) }
    var topoNaTela by remember { mutableFloatStateOf(0f) }
    val mover by rememberUpdatedState(aoMover)
    val trocar by rememberUpdatedState(aoTrocar)
    val livre = outros.isNotEmpty()
    val vibrar = LocalHapticFeedback.current
    val fundo = OdTema.cores.superficieElevada
    val beirada = with(LocalDensity.current) { 32.dp.toPx() }
    val fixador = LocalPinnableContainer.current

    fun acima(i: Int) = alturas.take(i).sum()
    fun desvioLivre(i: Int) = topoItem - topoNaTela - acima(i)
    fun limitado(i: Int) = desvioLivre(i).coerceIn(-acima(i).toFloat(), (alturas.sum() - acima(i) - alturas[i]).toFloat())
    fun apontar(i: Int) { if (livre) grupo.apontar(topoItem + alturas[i] / 2f) }
    // lido só ao desenhar: arrastar move as linhas prontas, sem refazer a lista a cada quadro
    val para by remember(n) { derivedStateOf { de?.let { if (grupo.alvo != null) it else destinoDoArrasto(alturas, it, limitado(it)) } } }
    fun desvio(i: Int): Float {
        grupo.alvo?.let { (c, lugar) -> if (c == cartao) return if (i >= lugar) grupo.altura.toFloat() else 0f }
        val d = de ?: return 0f; val p = para ?: return 0f
        return when (i) { d -> if (livre) desvioLivre(d) else limitado(d); in p until d -> alturas[d].toFloat(); in d + 1..p -> -alturas[d].toFloat(); else -> 0f }
    }

    LaunchedEffect(de) {
        val i = de ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val pe = topoItem + alturas[i]
            val solto = livre || limitado(i) == desvioLivre(i)
            val falta = when {
                topoItem < folha.areaLista.start + beirada && solto -> topoItem - folha.areaLista.start - beirada
                pe > folha.areaLista.endInclusive - beirada && solto -> pe - folha.areaLista.endInclusive + beirada
                else -> 0f
            }
            if (falta != 0f) lista.scrollBy(falta.coerceIn(-beirada, beirada) / 3)
            apontar(i)
        }
    }
    // o cartão de onde o item saiu continua montado mesmo que a lista role para longe dele
    if (de != null) DisposableEffect(fixador) { val preso = fixador?.pin(); onDispose { preso?.release(); if (grupo.origem == cartao) grupo.soltar() } }

    Column(
        Modifier.onGloballyPositioned { topoNaTela = it.positionInWindow().y; grupo.mediuLista(cartao, topoNaTela, alturas) }
            // onde a parada de outro carro vai entrar se abre um espaço do tamanho dela
            .padding(bottom = if (grupo.recebe(cartao)) with(LocalDensity.current) { grupo.altura.toDp() } else 0.dp),
    ) {
        for (i in 0 until n) {
            val meu = de == i
            val acoes = buildList {
                if (i > 0) add(CustomAccessibilityAction("Mover para cima") { mover(i, i - 1); true })
                if (i < n - 1) add(CustomAccessibilityAction("Mover para baixo") { mover(i, i + 1); true })
                for (o in outros) add(CustomAccessibilityAction("Levar para o carro $o") { trocar(i, o, null); true })
            }
            val arrastar = if (n < 2 && !livre) Modifier else Modifier
                .onSizeChanged { alturas[i] = it.height }
                .zIndex(if (meu) 1f else 0f)
                .graphicsLayer { translationY = desvio(i) }
                .then(if (meu) Modifier.shadow(8.dp, RoundedCornerShape(OdRaios.controle)).background(fundo, RoundedCornerShape(OdRaios.controle)) else Modifier)
                .pointerInput(n, i, livre) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { topoItem = topoNaTela + acima(i); de = i; grupo.altura = alturas[i]; grupo.origem = cartao; grupo.alvo = null; vibrar.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onDragEnd = {
                            apontar(i)
                            val outro = grupo.alvo; val lugar = destinoDoArrasto(alturas, i, limitado(i))
                            de = null; grupo.soltar()
                            if (outro != null) trocar(i, outro.first, outro.second) else if (lugar != i) mover(i, lugar)
                        },
                        onDragCancel = { de = null; grupo.soltar() },
                    ) { m, d -> m.consume(); topoItem += d.y; apontar(i) }
                }
                .semantics { customActions = acoes }
            item(i, arrastar)
        }
    }
}
