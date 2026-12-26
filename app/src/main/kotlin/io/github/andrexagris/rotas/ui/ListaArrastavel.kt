package io.github.andrexagris.rotas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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

/**
 * Coluna de [n] itens que se reordenam segurando e arrastando, dentro da lista da folha: ao chegar perto da beirada, a
 * [lista] rola. Para quem usa leitor de tela, cada item tem as ações de mover para cima e para baixo.
 * [item] recebe o Modifier do gesto, que vai na linha inteira.
 */
@Composable
fun ListaArrastavel(n: Int, folha: EstadoFolha, lista: LazyListState, aoMover: (de: Int, para: Int) -> Unit, item: @Composable (Int, Modifier) -> Unit) {
    var de by remember(n) { mutableStateOf<Int?>(null) }
    var dy by remember(n) { mutableFloatStateOf(0f) }
    val alturas = remember(n) { IntArray(n) }
    var topoNaTela by remember { mutableFloatStateOf(0f) }
    val mover by rememberUpdatedState(aoMover)
    val vibrar = LocalHapticFeedback.current
    val fundo = OdTema.cores.superficieElevada
    val beirada = with(LocalDensity.current) { 32.dp.toPx() }

    fun limitar(v: Float): Float { val i = de ?: return 0f; val acima = alturas.take(i).sum(); return v.coerceIn(-acima.toFloat(), (alturas.sum() - acima - alturas[i]).toFloat()) }
    // lido só ao desenhar: arrastar move as linhas prontas, sem refazer a lista a cada quadro
    val para by remember(n) { derivedStateOf { de?.let { destinoDoArrasto(alturas, it, limitar(dy)) } } }
    fun desvio(i: Int): Float {
        val d = de ?: return 0f; val p = para ?: return 0f
        return when (i) { d -> limitar(dy); in p until d -> alturas[d].toFloat(); in d + 1..p -> -alturas[d].toFloat(); else -> 0f }
    }

    LaunchedEffect(de) {
        val i = de ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val topo = topoNaTela + alturas.take(i).sum() + limitar(dy); val pe = topo + alturas[i]
            val falta = when {
                topo < folha.areaLista.start + beirada && limitar(dy) == dy -> topo - folha.areaLista.start - beirada
                pe > folha.areaLista.endInclusive - beirada && limitar(dy) == dy -> pe - folha.areaLista.endInclusive + beirada
                else -> 0f
            }
            // a lista anda por baixo do dedo: o item acompanha
            if (falta != 0f) dy += lista.scrollBy(falta.coerceIn(-beirada, beirada) / 3)
        }
    }

    Column(Modifier.onGloballyPositioned { topoNaTela = it.positionInWindow().y }) {
        for (i in 0 until n) {
            val meu = de == i
            val acoes = buildList {
                if (i > 0) add(CustomAccessibilityAction("Mover para cima") { mover(i, i - 1); true })
                if (i < n - 1) add(CustomAccessibilityAction("Mover para baixo") { mover(i, i + 1); true })
            }
            val arrastar = if (n < 2) Modifier else Modifier
                .onSizeChanged { alturas[i] = it.height }
                .zIndex(if (meu) 1f else 0f)
                .graphicsLayer { translationY = desvio(i) }
                .then(if (meu) Modifier.shadow(8.dp, RoundedCornerShape(OdRaios.controle)).background(fundo, RoundedCornerShape(OdRaios.controle)) else Modifier)
                .pointerInput(n, i) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { de = i; dy = 0f; vibrar.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onDragEnd = {
                            val alvo = destinoDoArrasto(alturas, i, limitar(dy))
                            de = null; dy = 0f
                            if (alvo != i) mover(i, alvo)
                        },
                        onDragCancel = { de = null; dy = 0f },
                    ) { m, d -> m.consume(); dy += d.y }
                }
                .semantics { customActions = acoes }
            item(i, arrastar)
        }
    }
}
