package io.github.andrexagris.opendesign

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Importância do botão (8.1). Secundário é tonal (container da família); Contornado é a alternativa ao secundário.
 * Risco é outro eixo: Destrutivo (contornado em erro) ou DestrutivoForte (preenchido, só para o que não se desfaz).
 */
enum class OdTipoBotao { Primario, Secundario, Contornado, Terciario, Destrutivo, DestrutivoForte }

private data class VisualBotao(
    val fundo: Color, val conteudo: Color, val borda: Color,
    val hover: Color? = null, val pressionado: Color? = null,
)

/**
 * Botão do Open Design (8.1): sem relevo. O primário troca de cor no hover e no pressionado; os outros recebem a
 * camada de estado (8% e 12%). Com a profundidade ao toque, encolhe 2% enquanto pressionado. Altura de
 * altura-controle (40 dp na densidade padrão) e área de toque de 48 dp.
 */
@Composable
fun OdBotao(
    texto: String,
    aoClicar: () -> Unit,
    modifier: Modifier = Modifier,
    tipo: OdTipoBotao = OdTipoBotao.Secundario,
    icone: ImageVector? = null,
    habilitado: Boolean = true,
    carregando: Boolean = false,
    navega: Boolean = false,
) {
    val c = OdTema.cores
    val v = when {
        !habilitado -> VisualBotao(if (tipo == OdTipoBotao.Terciario) Color.Transparent else c.superficieDesabilitada, c.textoDesabilitado, Color.Transparent)
        tipo == OdTipoBotao.Primario -> VisualBotao(c.primaria.cor, c.primaria.sobre, Color.Transparent, c.primaria.hover, c.primaria.pressionado)
        tipo == OdTipoBotao.Secundario -> VisualBotao(c.primaria.fundo, c.primaria.fundoTexto, Color.Transparent)
        tipo == OdTipoBotao.Contornado -> VisualBotao(Color.Transparent, c.texto, c.bordaControle)
        tipo == OdTipoBotao.Terciario -> VisualBotao(Color.Transparent, c.primaria.texto, Color.Transparent)
        tipo == OdTipoBotao.Destrutivo -> VisualBotao(Color.Transparent, c.erro.texto, c.erro.cor)
        else -> VisualBotao(c.erro.cor, c.erro.sobre, Color.Transparent)
    }
    val forte = tipo == OdTipoBotao.Primario || tipo == OdTipoBotao.DestrutivoForte
    BaseBotao(aoClicar, modifier, v, habilitado && !carregando, Role.Button, null, navega = navega) {
        Row(
            Modifier.padding(horizontal = OdEspacos.e3 * OdTema.densidade.fator + 2.dp).alpha(if (carregando) 0f else 1f),
            horizontalArrangement = Arrangement.spacedBy(OdEspacos.e2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icone != null) Icon(icone, null, Modifier.size(18.dp))
            Text(texto, style = OdTema.tipografia.uiMedio.copy(fontWeight = if (forte) FontWeight.SemiBold else FontWeight.Medium), maxLines = 1)
        }
        if (carregando) CircularProgressIndicator(Modifier.size(16.dp), color = v.conteudo, strokeWidth = 2.dp)
    }
}

/** Botão só com ícone, sem preenchimento (8.1): branco em repouso. descricao é obrigatória: é o que o leitor de tela fala. */
@Composable
fun OdBotaoIcone(icone: ImageVector, descricao: String, aoClicar: () -> Unit, modifier: Modifier = Modifier, habilitado: Boolean = true, navega: Boolean = false) {
    val c = OdTema.cores
    val v = VisualBotao(Color.Transparent, if (habilitado) c.texto else c.textoDesabilitado, Color.Transparent)
    BaseBotao(aoClicar, modifier, v, habilitado, Role.Button, descricao, quadrado = true, navega = navega) {
        Icon(icone, null, Modifier.size(20.dp))
    }
}

@Composable
private fun BaseBotao(
    aoClicar: () -> Unit,
    modifier: Modifier,
    v: VisualBotao,
    habilitado: Boolean,
    papel: Role,
    descricao: String?,
    quadrado: Boolean = false,
    navega: Boolean = false,
    conteudo: @Composable () -> Unit,
) {
    val forma = RoundedCornerShape(OdRaios.controle)
    val toque = rememberOdToque()
    val pressionado = toque.pressionado
    val hover by toque.interacao.collectIsHoveredAsState()
    val altura = OdTema.densidade.alturaControle
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .odProfundidade(habilitado && pressionado)
            .clip(forma)
            .background(if (habilitado && pressionado && v.pressionado != null) v.pressionado else if (habilitado && hover && v.hover != null) v.hover else v.fundo)
            .then(if (v.borda != Color.Transparent) Modifier.border(OdMedidas.bordaFina, v.borda, forma) else Modifier)
            .drawWithContent {
                drawContent()
                if (habilitado && v.hover == null && (pressionado || hover)) drawRect(v.conteudo.copy(alpha = if (pressionado) OdOpacidades.pressionado else OdOpacidades.hover))
            }
            .odToque(toque, aoClicar, navega, habilitado, papel)
            .then(if (descricao != null) Modifier.semantics { contentDescription = descricao } else Modifier)
            .heightIn(min = altura)
            .then(if (quadrado) Modifier.size(altura) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides v.conteudo) { conteudo() }
    }
}
