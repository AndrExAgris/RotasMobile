package io.github.andrexagris.opendesign

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Peças que o Assistente de Tabuleiro (At*) e o Ferramentas (Ft*) tinham escrito cada um do seu jeito, quase iguais.
 */

/** Coluna rolável com as margens da grade compacta e espaço entre os blocos: o corpo padrão de uma tela de app. */
@Composable
fun OdColuna(padding: PaddingValues, modifier: Modifier = Modifier, rolar: Boolean = true, conteudo: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().then(if (rolar) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(padding)
            .padding(horizontal = OdMedidas.gradeMargemCompacta, vertical = OdEspacos.e4),
        verticalArrangement = Arrangement.spacedBy(OdEspacos.e4),
        content = conteudo,
    )
}

/** Painel: agrupa um bloco com função (leitura grande, gráfico, instrumento), com superfície e borda. */
@Composable
fun OdPainel(modifier: Modifier = Modifier, titulo: String? = null, conteudo: @Composable ColumnScope.() -> Unit) {
    val c = OdTema.cores
    val forma = RoundedCornerShape(OdRaios.painel)
    Column(
        modifier.fillMaxWidth().background(c.superficie, forma).padding(OdEspacos.e4 * OdTema.densidade.fator),
        verticalArrangement = Arrangement.spacedBy(OdEspacos.e3),
    ) {
        if (titulo != null) Text(titulo, style = OdTema.tipografia.uiSubtitulo, color = c.texto)
        conteudo()
    }
}

/** Texto de ajuda discreto (como usar, limitações). */
@Composable
fun OdAjuda(texto: String, modifier: Modifier = Modifier) {
    Text(texto, style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto2, modifier = modifier)
}

/** Título de seção dentro de uma tela (Usadas por último, Categorias). */
@Composable
fun OdTituloSecao(texto: String, modifier: Modifier = Modifier) {
    Text(texto, style = OdTema.tipografia.uiMedio, color = OdTema.cores.texto2, modifier = modifier)
}

/** Estado vazio sem moldura: ícone, título, texto e uma ação opcional. */
@Composable
fun OdVazio(icone: ImageVector, titulo: String, texto: String, acao: String? = null, aoAgir: () -> Unit = {}) {
    val c = OdTema.cores
    Column(
        Modifier.fillMaxWidth().padding(vertical = OdEspacos.e6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(OdEspacos.e2),
    ) {
        Icon(icone, null, Modifier.size(40.dp), tint = c.texto2)
        Text(titulo, style = OdTema.tipografia.uiSubtitulo, color = c.texto, textAlign = TextAlign.Center)
        Text(texto, style = OdTema.tipografia.ui, color = c.texto2, textAlign = TextAlign.Center)
        if (acao != null) OdBotao(acao, aoAgir, tipo = OdTipoBotao.Primario)
    }
}

/** Resultado grande no centro (sorteio, conta), com legenda opcional. [aoCopiar]: tocar copia o valor. */
@Composable
fun OdResultado(texto: String, modifier: Modifier = Modifier, legenda: String? = null, aoCopiar: (() -> Unit)? = null) {
    val c = OdTema.cores
    Column(
        modifier.fillMaxWidth().then(if (aoCopiar != null) Modifier.clickable(onClickLabel = "Copiar", onClick = aoCopiar) else Modifier)
            .padding(vertical = OdEspacos.e4),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(texto, style = OdTema.tipografia.leituraDestaque, color = c.texto, textAlign = TextAlign.Center)
        if (legenda != null) Text(legenda, style = OdTema.tipografia.ui, color = c.texto2, textAlign = TextAlign.Center)
    }
}

/** Tempo até o toque virar "segurar" e o intervalo das repetições. */
const val OD_MS_SEGURAR = 500L

/**
 * Toque e segurar: um toque chama [aoTocar]; segurar chama [aoSegurar] em meio segundo e, mantendo o dedo, de novo a
 * cada meio segundo. Não anima nada: só há trabalho enquanto o dedo está na tela. [circulo]: só vale dentro do círculo
 * inscrito (os cantos do quadrado não contam).
 */
@Composable
fun Modifier.odToqueSegurar(descricao: String, aoTocar: () -> Unit, aoSegurar: () -> Unit, circulo: Boolean = false): Modifier {
    val tocar by rememberUpdatedState(aoTocar)
    val segurar by rememberUpdatedState(aoSegurar)
    return this
        .semantics {
            contentDescription = descricao
            role = Role.Button
            onClick { tocar(); true }
            onLongClick { segurar(); true }
        }
        .pointerInput(circulo) {
            coroutineScope {
                awaitEachGesture {
                    val toque = awaitFirstDown(requireUnconsumed = false)
                    if (circulo) {
                        val raio = minOf(size.width, size.height) / 2f
                        val dx = toque.position.x - size.width / 2f
                        val dy = toque.position.y - size.height / 2f
                        if (dx * dx + dy * dy > raio * raio) return@awaitEachGesture
                    }
                    var segurou = false
                    val repeticao = launch {
                        delay(OD_MS_SEGURAR)
                        segurou = true
                        while (true) {
                            segurar()
                            delay(OD_MS_SEGURAR)
                        }
                    }
                    val fim = waitForUpOrCancellation()
                    repeticao.cancel()
                    if (fim != null && !segurou) {
                        fim.consume()
                        tocar()
                    }
                }
            }
        }
}

/** Botão redondo de passo (−/+), com toque e segurar. */
@Composable
fun OdBotaoPasso(icone: ImageVector, descricao: String, aoTocar: () -> Unit, modifier: Modifier = Modifier, aoSegurar: () -> Unit = aoTocar, habilitado: Boolean = true) {
    val c = OdTema.cores
    Box(
        modifier.size(OdMedidas.alvoToque)
            .then(if (habilitado) Modifier.odToqueSegurar(descricao, aoTocar, aoSegurar) else Modifier)
            .background(c.superficieSutil, CircleShape).border(OdMedidas.bordaFina, c.bordaControle, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icone, null, Modifier.size(20.dp), tint = if (habilitado) c.texto else c.textoDesabilitado)
    }
}

/** Linha de contador: título, −, valor e +. Tocar muda 1; segurar muda [passoSegurar]. */
@Composable
fun OdLinhaContador(
    titulo: String,
    valor: Int,
    aoMudar: (Int) -> Unit,
    modifier: Modifier = Modifier,
    descricao: String? = null,
    passoSegurar: Int = 10,
    min: Int? = null,
    max: Int? = null,
    icone: ImageVector? = null,
) {
    val c = OdTema.cores
    fun limitar(v: Int) = v.let { if (min != null) maxOf(min, it) else it }.let { if (max != null) minOf(max, it) else it }
    Row(modifier.fillMaxWidth().sizeIn(minHeight = OdMedidas.alvoToque), verticalAlignment = Alignment.CenterVertically) {
        if (icone != null) {
            Icon(icone, null, Modifier.size(22.dp), tint = c.secundaria.texto)
            Box(Modifier.size(OdEspacos.e3))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(titulo, style = OdTema.tipografia.uiMedio, color = c.texto)
            if (descricao != null) Text(descricao, style = OdTema.tipografia.uiPequeno, color = c.texto2)
        }
        OdBotaoPasso(OdIcones.Subtrair, "Diminuir $titulo", { aoMudar(limitar(valor - 1)) }, aoSegurar = { aoMudar(limitar(valor - passoSegurar)) }, habilitado = min == null || valor > min)
        Text(valor.toString(), style = OdTema.tipografia.leitura, color = c.texto, textAlign = TextAlign.Center, modifier = Modifier.sizeIn(minWidth = 56.dp))
        OdBotaoPasso(OdIcones.Somar, "Aumentar $titulo", { aoMudar(limitar(valor + 1)) }, aoSegurar = { aoMudar(limitar(valor + passoSegurar)) }, habilitado = max == null || valor < max)
    }
}

/** Tinta legível sobre uma cor qualquer (jogador, deck, foto): escura sobre cores claras (luminância acima de 0,40), clara sobre escuras. */
@Composable
fun odTextoSobre(fundo: Color): Color = if (fundo.luminance() > 0.40f) OdTema.cores.tintaEscura else OdTema.cores.tintaClara
