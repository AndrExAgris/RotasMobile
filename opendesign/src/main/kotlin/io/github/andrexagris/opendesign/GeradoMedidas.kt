// Gerado por android/ferramentas/gerar_compose.py a partir de tokens/tokens.css e componentes/open-design.css. Não edite à mão.
package io.github.andrexagris.opendesign

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Espaços (4.4): múltiplos de 4. Espaços internos de componentes acompanham a densidade: multiplique por [OdDensidade.fator]. */
object OdEspacos {
    val e1: Dp = 4.dp
    val e2: Dp = 8.dp
    val e3: Dp = 12.dp
    val e4: Dp = 16.dp
    val e5: Dp = 24.dp
    val e6: Dp = 32.dp
    val e7: Dp = 48.dp
    val e8: Dp = 64.dp
    val space1: Dp = 4.dp
    val space2: Dp = 8.dp
    val space3: Dp = 12.dp
    val space4: Dp = 16.dp
    val space6: Dp = 24.dp
    val space8: Dp = 32.dp
    val space10: Dp = 40.dp
    val space12: Dp = 48.dp
    val space16: Dp = 64.dp
}

/** Raios (4.3). */
object OdRaios {
    val tecnico: Dp = 0.dp
    val indicador: Dp = 4.dp
    val controle: Dp = 8.dp
    val painel: Dp = 12.dp
    val flutuante: Dp = 16.dp
    val total: Dp = 1000.dp
}

/** Medidas de controles, bordas, foco e grade (densidade padrão). */
object OdMedidas {
    val alvoToque: Dp = 48.dp
    val alturaControle: Dp = 40.dp
    val alturaCampo: Dp = 44.dp
    val alturaChip: Dp = 32.dp
    val alturaAba: Dp = 48.dp
    val alturaItemLista: Dp = 48.dp
    val alturaItemNav: Dp = 48.dp
    val alturaBarraSuperior: Dp = 56.dp
    val larguraNav: Dp = 240.dp
    val larguraNavCompacta: Dp = 60.dp
    val alturaNavInferior: Dp = 64.dp
    val alturaBotaoGrande: Dp = 56.dp
    val bordaFina: Dp = 2.dp
    val divisor: Dp = 1.dp
    val anelFoco: Dp = 2.dp
    val afastamentoFoco: Dp = 2.dp
    val gradeMargemCompacta: Dp = 16.dp
    val gradeMargemMedia: Dp = 24.dp
    val gradeMargemExpandida: Dp = 32.dp
    val gradeMedianizCompacta: Dp = 12.dp
    val gradeMedianizMedia: Dp = 16.dp
    val gradeMedianizExpandida: Dp = 24.dp
    val vidroDesfoque: Dp = 16.dp
    val iconeP: Dp = 16.dp
    val icone: Dp = 20.dp
    val iconeG: Dp = 24.dp
    val pontoMedia: Dp = 600.dp
    val pontoExpandida: Dp = 840.dp
    const val espessuraIcone: Float = 1.75f
    const val gradeColunasCompacta: Int = 4
    const val gradeColunasMedia: Int = 8
    const val gradeColunasExpandida: Int = 12
}

/** Durações (ms) e curvas (6.2). Use [OdTema.duracao] para respeitar o nível de animação escolhido. */
object OdMovimento {
    const val duracaoRapida: Int = 120
    const val duracao: Int = 160
    const val duracaoLenta: Int = 220
    const val duracaoEspecial: Int = 300
    const val duracaoPulso: Int = 1600
    /** Snackbar: 5 s; 10 s quando tem ação (U27). */
    const val duracaoToast: Int = 5000
    const val duracaoToastComAcao: Int = 10000
    const val duracaoToque: Int = 100
    const val atrasoCarregando: Int = 150
    /** Toque que leva a outra tela: o pressionado fica visível por pelo menos isto, contado do toque (6.3). */
    const val atrasoNavegacao: Int = 100
    val curva = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val curvaEntrada = CubicBezierEasing(0.0f, 0.0f, 0.0f, 1.0f)
    val curvaSaida = CubicBezierEasing(0.3f, 0.0f, 1.0f, 1.0f)
}

/** Camadas de estado (7.1) e profundidade ao toque (6.1). */
object OdOpacidades {
    const val hover: Float = 0.08f
    const val pressionado: Float = 0.12f
    /** Escala do elemento pressionado com a profundidade ao toque ligada; linhas largas usam [escalaPressionadoLinha]. */
    const val escalaPressionado: Float = 0.98f
    const val escalaPressionadoLinha: Float = 0.99f
}

/** Densidade (4.5): muda espaços internos e alturas; nunca fontes, raios ou cores. */
enum class OdDensidade(
    val id: String, val nome: String, val fator: Float, val alturaControle: Dp, val alturaCampo: Dp, val alturaChip: Dp,
    val alturaItemLista: Dp, val alturaItemNav: Dp, val alturaBarraSuperior: Dp,
) {
    Compacta("compacta", "Compacta", 0.75f, 32.dp, 36.dp, 28.dp, 40.dp, 40.dp, 48.dp),
    Equilibrada("equilibrada", "Padrão", 1f, 40.dp, 44.dp, 32.dp, 48.dp, 48.dp, 56.dp),
    Arejada("arejada", "Confortável", 1.25f, 48.dp, 48.dp, 40.dp, 56.dp, 56.dp, 64.dp);

    companion object {
        fun deId(id: String?): OdDensidade? = entries.firstOrNull { it.id == id }
    }
}
