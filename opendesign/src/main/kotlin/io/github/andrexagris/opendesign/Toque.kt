package io.github.andrexagris.opendesign

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Toque antes de navegar (6.3 da especificação)
 *
 * 1. O pressionado aparece no mesmo quadro do toque. O clickable do Compose, dentro de uma lista rolável, só marca o
 *    pressionado depois de ~100 ms (espera para saber se é rolagem); num toque rápido, o pressionado e a navegação
 *    chegavam juntos e o "afundar" não aparecia. O odToque observa o dedo sem consumir nada e marca na hora; se o dedo
 *    andar mais que o touch slop (é rolagem), desmarca.
 * 2. O toque que leva a outra tela (navega = true) só chama a ação depois que o pressionado ficou visível por
 *    OdMovimento.atrasoNavegacao, contado do toque. Quem segurou mais que isso navega na hora, sem espera nenhuma.
 *    Enquanto espera, o elemento continua pressionado e um segundo toque é ignorado.
 */

/** Estado de toque de um elemento: [pressionado] já vale no primeiro quadro do toque. */
@Stable
class OdToque internal constructor(internal val escopo: CoroutineScope) {
    val interacao = MutableInteractionSource()
    internal var dedo by mutableStateOf(false)
    internal var esperando by mutableStateOf(false)
    internal var inicio = 0L
    internal var pressionadoInteracao: State<Boolean>? = null

    /** Pressionado agora: dedo na tela, pressionado do clickable ou esperando para navegar. */
    val pressionado: Boolean get() = dedo || esperando || pressionadoInteracao?.value == true

    /** Chama [acao] respeitando a regra: imediata se não navega ou se o pressionado já ficou visível o bastante. */
    fun acionar(navega: Boolean, acao: () -> Unit) {
        if (esperando) return
        if (!navega) { acao(); return }
        val agora = SystemClock.uptimeMillis()
        val desde = if (inicio > 0 && agora - inicio < 1000) inicio else agora // teclado e leitor de tela: conta de agora
        val falta = OdMovimento.atrasoNavegacao - (agora - desde)
        if (falta <= 0) { acao(); return }
        esperando = true
        escopo.launch {
            try { delay(falta); acao() } finally { esperando = false }
        }
    }
}

@Composable
fun rememberOdToque(): OdToque {
    val escopo = rememberCoroutineScope()
    val t = remember { OdToque(escopo) }
    t.pressionadoInteracao = t.interacao.collectIsPressedAsState()
    return t
}

/**
 * Torna o elemento tocável com a regra do toque: pressionado na hora, [aoClicar] depois do atraso quando [navega].
 * Não desenha nada: o componente lê [OdToque.pressionado] para a cor, a camada e a profundidade.
 */
@Composable
fun Modifier.odToque(
    toque: OdToque,
    aoClicar: () -> Unit,
    navega: Boolean = false,
    habilitado: Boolean = true,
    papel: Role? = Role.Button,
    rotulo: String? = null,
): Modifier {
    val acao by rememberUpdatedState(aoClicar)
    return this
        .then(
            if (!habilitado) Modifier else Modifier.pointerInput(toque) {
                awaitEachGesture {
                    val baixo = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    toque.inicio = SystemClock.uptimeMillis()
                    toque.dedo = true
                    try {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val m = ev.changes.firstOrNull { it.id == baixo.id } ?: break
                            if (!m.pressed) break
                            if ((m.position - baixo.position).getDistance() > viewConfiguration.touchSlop) break
                        }
                    } finally {
                        toque.dedo = false
                    }
                }
            },
        )
        .clickable(
            interactionSource = toque.interacao, indication = null, enabled = habilitado, role = papel, onClickLabel = rotulo,
        ) { toque.acionar(navega) { acao() } }
}

/**
 * Atalho para linhas e áreas tocáveis sem visual próprio: regra do toque, profundidade (linha larga = 99%) e a camada
 * de pressionado (12% de [camada]) por cima do conteúdo. Use no lugar de Modifier.clickable.
 */
@Composable
fun Modifier.odClicavel(
    aoClicar: () -> Unit,
    navega: Boolean = false,
    habilitado: Boolean = true,
    papel: Role? = Role.Button,
    rotulo: String? = null,
    linha: Boolean = true,
    camada: Color = OdTema.cores.texto,
): Modifier {
    val t = rememberOdToque()
    val pressionado = habilitado && t.pressionado
    return this
        .odProfundidade(pressionado, linha)
        .drawWithContent {
            drawContent()
            if (pressionado) drawRect(camada.copy(alpha = OdOpacidades.pressionado))
        }
        .odToque(t, aoClicar, navega, habilitado, papel, rotulo)
}
