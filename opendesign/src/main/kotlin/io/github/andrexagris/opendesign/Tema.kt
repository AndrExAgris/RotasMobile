package io.github.andrexagris.opendesign

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

/** Nível de animação (6.1 da especificação). Sem escolha da pessoa, segue o sistema. */
enum class OdNivelMovimento(val id: String, val nome: String) {
    Nenhum("nenhum", "Sem animação"), Reduzido("reduzido", "Reduzidas"), Completo("completo", "Completas");

    companion object {
        fun deId(id: String?): OdNivelMovimento? = entries.firstOrNull { it.id == id }
    }
}

/**
 * As escolhas de aparência (13 da especificação), as mesmas da Web e na mesma ordem da tela Aparência.
 * movimento = null segue o sistema: reduzidas quando as animações do Android estão desligadas, completas nos outros casos.
 */
@Immutable
data class OdPreferencias(
    val familia: OdCor = OdCor.Laranja,
    /** Cinza (padrão), Ardósia (cinza azulado) ou OLED (preto). */
    val fundo: OdFundo = OdFundo.Cinza,
    val profundidadeAoToque: Boolean = true,
    val movimento: OdNivelMovimento? = null,
    val densidade: OdDensidade = OdDensidade.Equilibrada,
    /** Cor secundária, a família complementar (2.2.0). */
    val familiaSecundaria: OdCor = OdCor.VerdePetroleo,
) {
    /** true no fundo OLED. */
    val oled: Boolean get() = fundo == OdFundo.Oled
}

val LocalOdCores = staticCompositionLocalOf { odCores() }
val LocalOdTipografia = staticCompositionLocalOf { OdTipografia() }
val LocalOdSombras = staticCompositionLocalOf { odSombras }
val LocalOdDensidade = staticCompositionLocalOf { OdDensidade.Equilibrada }
val LocalOdMovimento = staticCompositionLocalOf { OdNivelMovimento.Completo }
val LocalOdProfundidade = staticCompositionLocalOf { true }

/** Acesso ao tema atual: OdTema.cores.primaria.cor, OdTema.tipografia.ui, OdTema.densidade.fator… */
object OdTema {
    val cores: OdCores @Composable @ReadOnlyComposable get() = LocalOdCores.current
    val tipografia: OdTipografia @Composable @ReadOnlyComposable get() = LocalOdTipografia.current
    val sombras: OdSombras @Composable @ReadOnlyComposable get() = LocalOdSombras.current
    val densidade: OdDensidade @Composable @ReadOnlyComposable get() = LocalOdDensidade.current
    val movimento: OdNivelMovimento @Composable @ReadOnlyComposable get() = LocalOdMovimento.current

    /** Verdadeiro com animações reduzidas ou nenhuma: nada desliza, cresce ou pulsa. */
    val movimentoReduzido: Boolean @Composable @ReadOnlyComposable get() = LocalOdMovimento.current != OdNivelMovimento.Completo

    /** Profundidade ao toque ativa: ligada na Aparência e com animações completas. */
    val profundidadeAoToque: Boolean
        @Composable @ReadOnlyComposable get() = LocalOdProfundidade.current && LocalOdMovimento.current == OdNivelMovimento.Completo

    /**
     * Duração em ms já ajustada ao nível de animação: completa como pedida; reduzida vira um esmaecer curto
     * (no máximo motion.fast); nenhuma, 0.
     */
    @Composable @ReadOnlyComposable
    fun duracao(ms: Int): Int = when (LocalOdMovimento.current) {
        OdNivelMovimento.Completo -> ms
        OdNivelMovimento.Reduzido -> minOf(ms, OdMovimento.duracaoRapida)
        OdNivelMovimento.Nenhum -> 0
    }
}

/**
 * Raiz do tema. Envolva o conteúdo da Activity:
 *
 *     setContent { var prefs by rememberOdPreferencias(); OpenDesignTema(prefs) { App() } }
 *
 * Também configura o MaterialTheme por baixo, então componentes do Material 3 que você usar
 * direto (TextField, Slider, Checkbox…) já saem com as cores e fontes do Open Design.
 */
@Composable
fun OpenDesignTema(preferencias: OdPreferencias = OdPreferencias(), content: @Composable () -> Unit) {
    val contexto = LocalContext.current
    val cores = remember(preferencias.familia, preferencias.fundo, preferencias.familiaSecundaria) {
        odCores(preferencias.familia, preferencias.fundo, secundaria = preferencias.familiaSecundaria)
    }
    val tipografia = remember { OdTipografia() }
    val movimento = preferencias.movimento
        ?: if (animacoesDoSistemaDesligadas(contexto)) OdNivelMovimento.Reduzido else OdNivelMovimento.Completo
    CompositionLocalProvider(
        LocalOdCores provides cores,
        LocalOdTipografia provides tipografia,
        LocalOdSombras provides odSombras,
        LocalOdDensidade provides preferencias.densidade,
        LocalOdMovimento provides movimento,
        LocalOdProfundidade provides preferencias.profundidadeAoToque,
    ) {
        MaterialTheme(
            colorScheme = remember(cores) { cores.paraMaterial() },
            typography = remember(tipografia) { tipografia.paraMaterial() },
            shapes = Shapes(
                extraSmall = RoundedCornerShape(OdRaios.indicador),
                small = RoundedCornerShape(OdRaios.controle),
                medium = RoundedCornerShape(OdRaios.painel),
                large = RoundedCornerShape(OdRaios.flutuante),
                extraLarge = RoundedCornerShape(OdRaios.flutuante),
            ),
        ) {
            CompositionLocalProvider(LocalContentColor provides cores.texto, content = content)
        }
    }
}

/**
 * Profundidade ao toque (6.1): o elemento encolhe para 98% enquanto pressionado (linhas largas: [linha] = true, 99%).
 * Não faz nada com a opção desligada ou com animações reduzidas ou nenhuma.
 */
fun Modifier.odProfundidade(interacao: InteractionSource, linha: Boolean = false): Modifier = composed {
    val ativa = OdTema.profundidadeAoToque
    val pressionado by interacao.collectIsPressedAsState()
    val alvo = if (ativa && pressionado) (if (linha) OdOpacidades.escalaPressionadoLinha else OdOpacidades.escalaPressionado) else 1f
    val escala by animateFloatAsState(alvo, tween(OdMovimento.duracaoToque, easing = OdMovimento.curva), label = "profundidade")
    if (escala == 1f) Modifier else Modifier.graphicsLayer { scaleX = escala; scaleY = escala }
}

/** Profundidade ao toque a partir de um pressionado já calculado (OdToque.pressionado). */
@Composable
fun Modifier.odProfundidade(pressionado: Boolean, linha: Boolean = false): Modifier {
    val alvo = if (OdTema.profundidadeAoToque && pressionado) (if (linha) OdOpacidades.escalaPressionadoLinha else OdOpacidades.escalaPressionado) else 1f
    val escala = animateFloatAsState(alvo, tween(OdMovimento.duracaoToque, easing = OdMovimento.curva), label = "profundidade")
    return graphicsLayer { scaleX = escala.value; scaleY = escala.value }
}

private fun animacoesDoSistemaDesligadas(contexto: Context): Boolean = try {
    Settings.Global.getFloat(contexto.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
} catch (e: Exception) {
    false
}

/** Mapeia os papéis do Open Design para o ColorScheme do Material 3. */
fun OdCores.paraMaterial(): ColorScheme = darkColorScheme(
    primary = primaria.cor,
    onPrimary = primaria.sobre,
    primaryContainer = primaria.fundo,
    onPrimaryContainer = primaria.fundoTexto,
    inversePrimary = primaria.texto,
    secondary = secundaria.cor,
    onSecondary = secundaria.sobre,
    secondaryContainer = primaria.fundo, // indicador da NavigationBar = item selecionado
    onSecondaryContainer = primaria.fundoTexto,
    tertiary = info.cor,
    onTertiary = info.sobre,
    tertiaryContainer = info.fundo,
    onTertiaryContainer = texto,
    background = fundo,
    onBackground = texto,
    surface = superficie,
    onSurface = texto,
    surfaceVariant = superficieAlta,
    onSurfaceVariant = texto2,
    surfaceTint = Color.Transparent,
    inverseSurface = texto,
    inverseOnSurface = fundo,
    error = erro.cor,
    onError = erro.sobre,
    errorContainer = erro.fundo,
    onErrorContainer = texto,
    outline = bordaControle,
    outlineVariant = borda,
    scrim = Color.Black,
    surfaceBright = superficieElevada,
    surfaceContainer = superficie,
    surfaceContainerHigh = superficieAlta,
    surfaceContainerHighest = superficieElevada,
    surfaceContainerLow = superficie,
    surfaceContainerLowest = fundo,
    surfaceDim = fundo,
)

/** Mapeia a escala do Open Design para a Typography do Material 3 (os nomes coincidem). */
fun OdTipografia.paraMaterial() = Typography(
    displayLarge = displayLg,
    displayMedium = displayMd,
    displaySmall = headlineLg,
    headlineLarge = headlineLg,
    headlineMedium = headlineMd,
    headlineSmall = headlineSm,
    titleLarge = titleLg,
    titleMedium = titleMd,
    titleSmall = titleSm,
    bodyLarge = bodyLg,
    bodyMedium = bodyMd,
    bodySmall = bodySm,
    labelLarge = labelLg,
    labelMedium = labelMd,
    labelSmall = labelSm,
)
