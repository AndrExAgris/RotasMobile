// Gerado por android/ferramentas/gerar_compose.py a partir de tokens/tokens.css e componentes/open-design.css. Não edite à mão.
package io.github.andrexagris.opendesign

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

/** Fontes em res/font (licença OFL): Inter e Source Serif 4 variáveis, JetBrains Mono estática. */
object OdFontes {
    private fun inter(peso: Int, estilo: FontStyle = FontStyle.Normal) = Font(
        if (estilo == FontStyle.Italic) R.font.inter_italic else R.font.inter, FontWeight(peso), estilo,
        variationSettings = FontVariation.Settings(FontVariation.weight(peso)),
    )
    private fun serif(peso: Int, estilo: FontStyle = FontStyle.Normal) = Font(
        if (estilo == FontStyle.Italic) R.font.source_serif_4_italic else R.font.source_serif_4, FontWeight(peso), estilo,
        variationSettings = FontVariation.Settings(FontVariation.weight(peso)),
    )
    val interface_ = FontFamily(inter(400), inter(500), inter(600), inter(700), inter(400, FontStyle.Italic))
    val editorial = FontFamily(serif(400), serif(600), serif(400, FontStyle.Italic))
    val codigo = FontFamily(
        Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
        Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    )
}

private val alinhamento = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/**
 * Estilos de texto (5.3 da especificação). A escala oficial vem primeiro (displayLg … labelSm); depois, os nomes
 * usados pelos componentes, que apontam para ela. Os de leitura usam números tabulares.
 */
@Immutable
data class OdTipografia(
    /** display.lg */
    val displayLg: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 48.sp,
        lineHeight = 56.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** display.md */
    val displayMd: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 40.sp,
        lineHeight = 48.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** headline.lg */
    val headlineLg: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** headline.md */
    val headlineMd: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** headline.sm */
    val headlineSm: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** title.lg */
    val titleLg: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** title.md */
    val titleMd: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** title.sm */
    val titleSm: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight(500),
        lineHeightStyle = alinhamento,
    ),
    /** body.lg */
    val bodyLg: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight(400),
        lineHeightStyle = alinhamento,
    ),
    /** body.md */
    val bodyMd: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight(400),
        lineHeightStyle = alinhamento,
    ),
    /** body.sm */
    val bodySm: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight(400),
        lineHeightStyle = alinhamento,
    ),
    /** label.lg */
    val labelLg: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight(500),
        lineHeightStyle = alinhamento,
    ),
    /** label.md */
    val labelMd: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight(500),
        lineHeightStyle = alinhamento,
    ),
    /** label.sm */
    val labelSm: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight(500),
        lineHeightStyle = alinhamento,
    ),
    /** body.md.paragraph: texto que quebra linha, entrelinha 1,5. */
    val bodyMdParagrafo: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight(400),
        lineHeightStyle = alinhamento,
    ),
    /** body.sm.paragraph: ajuda, mensagem de campo, entrelinha 1,5. */
    val bodySmParagrafo: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight(400),
        lineHeightStyle = alinhamento,
    ),
    /** Título da página (headline.sm). */
    val uiTituloPagina: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** Título de seção, painel ou diálogo (title.md). */
    val uiTitulo: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** Título de grupo, cabeçalho de cartão (title.sm). */
    val uiSubtitulo: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight(500),
        lineHeightStyle = alinhamento,
    ),
    /** Texto padrão da interface (body.lg, 16 sp). */
    val ui: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight(400),
        lineHeightStyle = alinhamento,
    ),
    /** Rótulo de botão e item (label.lg). */
    val uiMedio: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight(500),
        lineHeightStyle = alinhamento,
    ),
    /** Metadado de uma linha (body.sm). */
    val uiPequeno: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight(400),
        lineHeightStyle = alinhamento,
    ),
    /** Destaque editorial. */
    val editorialDestaque: TextStyle = TextStyle(
        fontFamily = OdFontes.editorial,
        fontSize = 48.sp,
        lineHeight = 56.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** Título editorial 1. */
    val editorialTitulo1: TextStyle = TextStyle(
        fontFamily = OdFontes.editorial,
        fontSize = 34.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** Título editorial 2. */
    val editorialTitulo2: TextStyle = TextStyle(
        fontFamily = OdFontes.editorial,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** Título editorial 3. */
    val editorialTitulo3: TextStyle = TextStyle(
        fontFamily = OdFontes.editorial,
        fontSize = 21.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight(600),
        lineHeightStyle = alinhamento,
    ),
    /** Leitura longa (serif, entrelinha 1,5). */
    val editorialLeitura: TextStyle = TextStyle(
        fontFamily = OdFontes.editorial,
        fontSize = 18.sp,
        lineHeight = 27.sp,
        fontWeight = FontWeight(400),
        lineHeightStyle = alinhamento,
    ),
    /** Valor principal de um instrumento. Números tabulares. */
    val leituraDestaque: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 48.sp,
        lineHeight = 56.sp,
        fontWeight = FontWeight(600),
        fontFeatureSettings = "tnum",
        lineHeightStyle = alinhamento,
    ),
    /** Valor de cartão de leitura ao vivo. */
    val leitura: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight(600),
        fontFeatureSettings = "tnum",
        lineHeightStyle = alinhamento,
    ),
    /** Valores em listas, tabelas e eixos. */
    val leituraPequena: TextStyle = TextStyle(
        fontFamily = OdFontes.interface_,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight(500),
        fontFeatureSettings = "tnum",
        lineHeightStyle = alinhamento,
    ),
    /** Blocos de código e terminal. */
    val codigo: TextStyle = TextStyle(
        fontFamily = OdFontes.codigo,
        fontSize = 13.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight(400),
        lineHeightStyle = alinhamento,
    ),
)
