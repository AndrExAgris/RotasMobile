package io.github.andrexagris.opendesign

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Vindo do contador de vida do Assistente de Tabuleiro: texto e ícone sobre um fundo que não é do sistema
 * (cor do jogador, foto, fundo pintado) levam contorno na tinta oposta. Tinta clara → contorno tinta-escura, e vice-versa.
 */

/** Espessura padrão do contorno de textos pequenos e ícones (números grandes usam mais, uns 2,25 dp). */
val OdContornoPadrao: Dp = 1.25.dp

/** Contorno para a tinta [tinta]: a oposta. */
@Composable
fun odCorContorno(tinta: Color): Color = if (tinta == OdTema.cores.tintaEscura) OdTema.cores.tintaClara else OdTema.cores.tintaEscura

/** Texto com contorno: primeiro só o traço (com o dobro da espessura, porque metade fica para dentro), depois o preenchimento. */
@Composable
fun OdTextoContornado(
    texto: String,
    estilo: TextStyle,
    cor: Color,
    contorno: Color,
    modifier: Modifier = Modifier,
    espessura: Dp = OdContornoPadrao,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val px = with(LocalDensity.current) { espessura.toPx() }
    Box(modifier) {
        Text(
            texto, style = estilo.copy(shadow = null, drawStyle = Stroke(width = 2 * px, join = StrokeJoin.Round)), color = contorno,
            textAlign = textAlign, maxLines = maxLines, overflow = overflow,
        )
        Text(texto, style = estilo.copy(shadow = null), color = cor, textAlign = textAlign, maxLines = maxLines, overflow = overflow)
    }
}

/**
 * Ícone com contorno: ícones de traço não engrossam; o contorno é o ícone na tinta oposta desenhado em volta
 * (12 deslocamentos em círculo) e o ícone por cima. Desenhado uma vez, parado.
 */
@Composable
fun OdIconeContornado(icone: ImageVector, cor: Color, contorno: Color, modifier: Modifier, espessura: Dp = OdContornoPadrao) {
    val pintor = rememberVectorPainter(icone)
    Canvas(modifier) {
        val e = espessura.toPx()
        val filtroContorno = ColorFilter.tint(contorno)
        repeat(12) { k ->
            val a = 2 * PI * k / 12
            translate((cos(a) * e).toFloat(), (sin(a) * e).toFloat()) {
                with(pintor) { draw(size, colorFilter = filtroContorno) }
            }
        }
        with(pintor) { draw(size, colorFilter = ColorFilter.tint(cor)) }
    }
}
