// Gerado por android/ferramentas/gerar_compose.py a partir de tokens/tokens.css e componentes/open-design.css. Não edite à mão.
package io.github.andrexagris.opendesign

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Uma camada de sombra, como no CSS (x, y, desfoque, espalhamento, cor; interna = inset). */
@Immutable
data class OdCamadaSombra(val x: Dp, val y: Dp, val desfoque: Dp, val espalhamento: Dp, val cor: Color, val interna: Boolean)

/** Sombras (3.6): controles e contêineres sem sombra; o que flutua tem duas camadas e um fio de luz no topo. */
@Immutable
data class OdSombras(
    val relevo: List<OdCamadaSombra>,
    val afundado: List<OdCamadaSombra>,
    val painel: List<OdCamadaSombra>,
    val menu: List<OdCamadaSombra>,
    val dialogo: List<OdCamadaSombra>,
    val cartao: List<OdCamadaSombra>,
    val baixa: List<OdCamadaSombra>,
)

val odSombras = OdSombras(
    relevo = emptyList(),
    afundado = emptyList(),
    painel = emptyList(),
    menu = listOf(OdCamadaSombra(0.dp, 2.dp, 4.dp, 0.dp, Color(0x66000000), false), OdCamadaSombra(0.dp, 8.dp, 16.dp, 0.dp, Color(0x66000000), false), OdCamadaSombra(0.dp, 1.dp, 0.dp, 0.dp, Color(0x0FFFFFFF), true)),
    dialogo = listOf(OdCamadaSombra(0.dp, 4.dp, 8.dp, 0.dp, Color(0x73000000), false), OdCamadaSombra(0.dp, 16.dp, 32.dp, 0.dp, Color(0x80000000), false), OdCamadaSombra(0.dp, 1.dp, 0.dp, 0.dp, Color(0x0FFFFFFF), true)),
    cartao = emptyList(),
    baixa = listOf(OdCamadaSombra(0.dp, 1.dp, 2.dp, 0.dp, Color(0x66000000), false), OdCamadaSombra(0.dp, 2.dp, 6.dp, 0.dp, Color(0x52000000), false)),
)
