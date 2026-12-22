package io.github.andrexagris.opendesign

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Cartões de atalho (categorias, grupos, jogos, ferramentas), vindos do Minijogos, do Assistente de Tabuleiro
 * (AtQuadroIcone, AtCartaoGrade, AtGrade2) e do Ferramentas (FtQuadroIcone, FtCartaoGrade, FtGrade2, FtAtalho).
 * A cor de cada categoria é uma das doze famílias (odCorCategoria(OdCor.X)): é identidade da categoria, a única
 * exceção à regra de usar só a família de destaque. Como na Web (8.5), o cartão de categoria usa o container da
 * família, com ícone no acento e nome no texto do container; nada tem sombra.
 */

/** Estilo do cartão de atalho. */
enum class OdEstiloAtalho {
    /** Quadrado no container da família, ícone no acento, só o nome (coleções curtas, como jogos). */
    Suave,
    /** Cartão neutro (superfície container) com o quadro do ícone, nome e descrição (coleções com explicação). */
    Quadro,
}

/** Cor (ação) da família [cor] no tema atual, para usar como cor de categoria nos componentes abaixo. */
@Composable
fun odCorCategoria(cor: OdCor): Color = OdTema.cores.familias[cor.ordinal].cor

/** A família completa (container, acento, texto) de uma cor de categoria; cores fora das famílias viram uma família aproximada. */
@Composable
fun odFamiliaCategoria(cor: Color): OdFamilia {
    val c = OdTema.cores
    return c.familias.firstOrNull { it.cor == cor || it.texto == cor } ?: OdFamilia(
        cor = cor, texto = lerp(cor, Color.White, 0.35f), fundo = lerp(c.superficie, cor, 0.35f), sobre = Color.White,
        fundoTexto = lerp(cor, Color.White, 0.8f), hover = cor, pressionado = cor,
    )
}

/** Quadro do ícone: container da família com o ícone no acento, sem sombra (8.5). */
@Composable
fun OdQuadroIcone(icone: ImageVector, cor: Color, tamanho: Dp, modifier: Modifier = Modifier) {
    val f = odFamiliaCategoria(cor)
    val forma = RoundedCornerShape(tamanho * 0.26f)
    Box(modifier.size(tamanho).clip(forma).background(f.fundo), contentAlignment = Alignment.Center) {
        Icon(icone, null, Modifier.size(tamanho * 0.48f), tint = f.texto)
    }
}

/**
 * Cartão de atalho. [texto] só aparece no estilo Quadro. [indisponivel]: apagado, com a etiqueta "Indisponível"
 * (estado nunca só por cor), e continua tocável para explicar o motivo. [canto]: botão no canto de cima à direita
 * (favorito) ou um ícone (pessoas, nos jogos para mais de um).
 */
@Composable
fun OdCartaoAtalho(
    icone: ImageVector,
    cor: Color,
    nome: String,
    aoClicar: () -> Unit,
    modifier: Modifier = Modifier,
    texto: String? = null,
    estilo: OdEstiloAtalho = OdEstiloAtalho.Suave,
    indisponivel: Boolean = false,
    canto: (@Composable () -> Unit)? = null,
    navega: Boolean = true,
) {
    val c = OdTema.cores
    val f = odFamiliaCategoria(cor)
    val forma = RoundedCornerShape(OdRaios.painel)
    val suave = estilo == OdEstiloAtalho.Suave
    val fundo = when { indisponivel -> c.superficieDesabilitada; suave -> f.fundo; else -> c.superficie }
    val toque = rememberOdToque()
    val pressionado = toque.pressionado
    val camada = if (suave) f.fundoTexto else c.texto
    Box(
        modifier.then(if (suave) Modifier.aspectRatio(1f) else Modifier.fillMaxHeight())
            .odProfundidade(pressionado).clip(forma).background(fundo)
            .drawWithContent {
                drawContent()
                if (pressionado) drawRect(camada.copy(alpha = OdOpacidades.pressionado))
            }
            .odToque(toque, aoClicar, navega)
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(nome, texto?.takeIf { !suave }).joinToString(". ")
                if (indisponivel) stateDescription = "Indisponível"
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .padding(horizontal = if (suave) 6.dp else OdEspacos.e2, vertical = if (suave) OdEspacos.e2 else OdEspacos.e3),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, if (suave) Alignment.CenterVertically else Alignment.Top),
        ) {
            if (suave) {
                Icon(icone, null, Modifier.fillMaxWidth(0.36f).aspectRatio(1f), tint = if (indisponivel) c.textoDesabilitado else f.texto)
                // U14: nome inteiro, até 3 linhas.
                Text(nome, style = OdTema.tipografia.uiMedio, color = if (indisponivel) c.textoDesabilitado else f.fundoTexto, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            } else {
                if (indisponivel) Box(Modifier.padding(bottom = 6.dp).size(64.dp).clip(RoundedCornerShape(64.dp * 0.26f)).background(c.superficieAlta), contentAlignment = Alignment.Center) {
                    Icon(icone, null, Modifier.size(64.dp * 0.48f), tint = c.textoDesabilitado)
                } else OdQuadroIcone(icone, cor, 64.dp, Modifier.padding(bottom = 6.dp))
                Text(nome, style = OdTema.tipografia.uiSubtitulo, color = if (indisponivel) c.textoDesabilitado else c.texto, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (!texto.isNullOrBlank()) {
                    Text(texto, style = OdTema.tipografia.uiPequeno, color = if (indisponivel) c.textoDesabilitado else c.texto2, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (indisponivel) Box(Modifier.align(Alignment.TopStart).padding(OdEspacos.e2)) { OdChipEstado(OdTipoChip.Indisponivel) }
        if (canto != null) Box(Modifier.align(Alignment.TopEnd)) { canto() }
    }
}

/** Grade de cartões com [colunas] por linha (3 no estilo Suave, 2 no Quadro) e a mesma altura em cada linha. */
@Composable
fun <T> OdGradeAtalhos(itens: List<T>, modifier: Modifier = Modifier, colunas: Int = 3, cartao: @Composable (T, Modifier) -> Unit) {
    val espaco = if (colunas >= 3) OdEspacos.e2 + 2.dp else OdEspacos.e3
    Column(modifier, verticalArrangement = Arrangement.spacedBy(espaco)) {
        itens.chunked(colunas).forEach { linha ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(espaco)) {
                linha.forEach { cartao(it, Modifier.weight(1f)) }
                repeat(colunas - linha.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** Atalho pequeno (usadas por último, favoritas): quadro do ícone e o nome em duas linhas embaixo. Quatro por linha. */
@Composable
fun OdAtalho(icone: ImageVector, cor: Color, nome: String, aoClicar: () -> Unit, modifier: Modifier = Modifier, tamanho: Dp = 56.dp, navega: Boolean = true) {
    Column(
        modifier.clip(RoundedCornerShape(OdRaios.painel)).odClicavel(aoClicar, navega, linha = false)
            .semantics(mergeDescendants = true) { contentDescription = "Abrir $nome" }
            .padding(vertical = OdEspacos.e2, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OdQuadroIcone(icone, cor, tamanho)
        Text(nome, style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto, textAlign = TextAlign.Center, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
