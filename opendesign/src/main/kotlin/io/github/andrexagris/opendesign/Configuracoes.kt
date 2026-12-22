package io.github.andrexagris.opendesign

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Liga e desliga com efeito imediato. Trilho primaria quando ligado. Usa o Switch do Material 3 (52 × 32). */
@Composable
fun OdInterruptor(ligado: Boolean, aoMudar: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, habilitado: Boolean = true) {
    val c = OdTema.cores
    Switch(
        checked = ligado, onCheckedChange = aoMudar, modifier = modifier, enabled = habilitado,
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.primaria.sobre, checkedTrackColor = c.primaria.cor,
            checkedBorderColor = Color.Transparent, checkedIconColor = c.primaria.cor,
            uncheckedThumbColor = c.texto2, uncheckedTrackColor = c.superficieAlta, uncheckedBorderColor = c.bordaControle,
            disabledCheckedThumbColor = c.textoDesabilitado, disabledCheckedTrackColor = c.superficieDesabilitada, disabledCheckedBorderColor = Color.Transparent,
            disabledUncheckedThumbColor = c.textoDesabilitado, disabledUncheckedTrackColor = c.superficieDesabilitada, disabledUncheckedBorderColor = Color.Transparent,
        ),
    )
}

/** Grupo de configurações: título curto e as linhas numa lista com divisórias. */
@Composable
fun OdGrupoConfig(titulo: String?, modifier: Modifier = Modifier, linhas: @Composable ColumnScope.() -> Unit) {
    val c = OdTema.cores
    val forma = RoundedCornerShape(OdRaios.painel)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
        if (titulo != null) Text(
            titulo, style = OdTema.tipografia.labelLg, color = c.texto2,
            modifier = Modifier.padding(horizontal = OdEspacos.e1).semantics { heading() },
        )
        // Sem contorno (a superfície já separa); a cor do divisor aparece no espaço de 1 dp entre as linhas.
        Column(
            Modifier.fillMaxWidth().clip(forma).background(c.borda),
            verticalArrangement = Arrangement.spacedBy(OdMedidas.divisor), content = linhas,
        )
    }
}

/** Linha base: ícone, título, descrição e o que vai à direita. */
@Composable
fun OdLinhaConfig(
    titulo: String,
    modifier: Modifier = Modifier,
    descricao: String? = null,
    icone: ImageVector? = null,
    habilitado: Boolean = true,
    perigo: Boolean = false,
    final: @Composable RowScope.() -> Unit = {},
) {
    val c = OdTema.cores
    val t = OdTema.tipografia
    val corTexto = when { !habilitado -> c.textoDesabilitado; perigo -> c.erro.texto; else -> c.texto }
    Row(
        modifier.fillMaxWidth().background(c.superficie)
            .heightIn(min = if (descricao != null) 56.dp else maxOf(OdMedidas.alvoToque, OdTema.densidade.alturaItemLista))
            .padding(horizontal = OdEspacos.e4, vertical = OdEspacos.e2 * OdTema.densidade.fator),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OdEspacos.e3),
    ) {
        if (icone != null) Icon(icone, null, Modifier.size(20.dp), tint = when { !habilitado -> c.textoDesabilitado; perigo -> c.erro.texto; else -> c.texto2 })
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(titulo, style = t.bodyLg.copy(fontWeight = FontWeight.Medium), color = corTexto)
            if (descricao != null) Text(descricao, style = t.bodyMdParagrafo, color = if (habilitado) c.texto2 else c.textoDesabilitado)
        }
        CompositionLocalProvider(LocalContentColor provides c.texto2) { final() }
    }
}

/** Linha com interruptor: a linha inteira liga e desliga. */
@Composable
fun OdLinhaInterruptor(titulo: String, ligado: Boolean, aoMudar: (Boolean) -> Unit, descricao: String? = null, icone: ImageVector? = null, habilitado: Boolean = true) {
    OdLinhaConfig(
        titulo, Modifier.toggleable(value = ligado, enabled = habilitado, role = Role.Switch, onValueChange = aoMudar),
        descricao, icone, habilitado,
    ) { OdInterruptor(ligado, null, habilitado = habilitado) }
}

/** Linha com o valor atual e seta: abre uma subtela ou uma folha inferior com as opções. */
@Composable
fun OdLinhaValor(titulo: String, valor: String?, aoClicar: () -> Unit, descricao: String? = null, icone: ImageVector? = null, habilitado: Boolean = true, navega: Boolean = true) {
    OdLinhaConfig(titulo, Modifier.odClicavel(aoClicar, navega, habilitado), descricao, icone, habilitado) {
        if (valor != null) Text(valor, style = OdTema.tipografia.ui, color = OdTema.cores.texto2, maxLines = 1)
        Icon(OdIcones.Seta, null, Modifier.size(18.dp))
    }
}

/** Linha de ação simples (Restaurar padrões, Apagar histórico). perigo = texto erro.texto; confirme com OdDialogo. */
@Composable
fun OdLinhaAcao(titulo: String, aoClicar: () -> Unit, icone: ImageVector? = null, perigo: Boolean = false, descricao: String? = null) {
    OdLinhaConfig(titulo, Modifier.odClicavel(aoClicar), descricao, icone, perigo = perigo)
}

/** Opção de uma lista de escolha única (subtela ou folha): marca em primaria.texto na escolhida. */
@Composable
fun OdLinhaOpcao(titulo: String, selecionada: Boolean, aoClicar: () -> Unit, descricao: String? = null) {
    OdLinhaConfig(titulo, Modifier.selectable(selected = selecionada, role = Role.RadioButton, onClick = aoClicar), descricao) {
        Icon(OdIcones.Marca, null, Modifier.size(20.dp), tint = if (selecionada) OdTema.cores.primaria.texto else Color.Transparent)
    }
}

/** Linha com o controle embaixo do título (segmentado, amostras de cor). */
@Composable
fun OdLinhaEmpilhada(titulo: String, descricao: String? = null, icone: ImageVector? = null, controle: @Composable () -> Unit) {
    val c = OdTema.cores
    Column(Modifier.fillMaxWidth().background(c.superficie).padding(horizontal = OdEspacos.e4, vertical = OdEspacos.e3 * OdTema.densidade.fator)) {
        OdLinhaConfigCabecalho(titulo, descricao, icone)
        Box(Modifier.padding(start = if (icone != null) 32.dp else 0.dp, top = OdEspacos.e2)) { controle() }
    }
}

@Composable
private fun OdLinhaConfigCabecalho(titulo: String, descricao: String?, icone: ImageVector?) {
    val c = OdTema.cores
    Row(horizontalArrangement = Arrangement.spacedBy(OdEspacos.e3), verticalAlignment = Alignment.CenterVertically) {
        if (icone != null) Icon(icone, null, Modifier.size(20.dp), tint = c.texto2)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(titulo, style = OdTema.tipografia.bodyLg.copy(fontWeight = FontWeight.Medium), color = c.texto)
            if (descricao != null) Text(descricao, style = OdTema.tipografia.bodyMdParagrafo, color = c.texto2)
        }
    }
}

/** Controle segmentado: 2 a 5 opções exclusivas e curtas. */
@Composable
fun <T> OdSegmentado(opcoes: List<Pair<T, String>>, selecionada: T, aoEscolher: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = OdTema.cores
    val forma = RoundedCornerShape(OdRaios.controle)
    val formaItem = RoundedCornerShape(OdRaios.controle - 2.dp)
    Row(
        modifier.fillMaxWidth().clip(forma).background(c.superficieAlta).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        opcoes.forEach { (valor, rotulo) ->
            val sel = valor == selecionada
            Box(
                Modifier.weight(1f)
                    .then(if (sel) Modifier.odSombra(OdTema.sombras.baixa, formaItem) else Modifier)
                    .clip(formaItem).background(if (sel) c.superficieElevada else Color.Transparent)
                    .selectable(selected = sel, role = Role.RadioButton) { aoEscolher(valor) }
                    .heightIn(min = maxOf(OdTema.densidade.alturaControle - 6.dp, 40.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(rotulo, style = OdTema.tipografia.labelLg.copy(fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium), color = if (sel) c.texto else c.texto2, maxLines = 1)
            }
        }
    }
}

/** Amostras das 12 famílias de cor de destaque, em duas linhas de 6. A escolhida ganha contorno no texto e ✓. */
@Composable
fun OdAmostrasCor(selecionada: OdCor, aoEscolher: (OdCor) -> Unit) {
    val c = OdTema.cores
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OdCor.entries.chunked(6).forEach { linha ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                linha.forEach { cor ->
                    val fam = c.familias[cor.ordinal]
                    val sel = cor == selecionada
                    val forma = RoundedCornerShape(OdRaios.controle)
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).heightIn(min = 40.dp).clip(forma).background(fam.cor)
                            .border(2.dp, if (sel) c.texto else Color.Transparent, forma)
                            .selectable(selected = sel, role = Role.RadioButton) { aoEscolher(cor) }
                            .semantics { contentDescription = cor.nome },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (sel) Icon(OdIcones.Marca, null, Modifier.size(16.dp), tint = fam.sobre)
                    }
                }
                repeat(6 - linha.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Resumo da aparência para a linha "Aparência": "Laranja, densidade Padrão". */
private fun descricaoFundo(f: OdFundo) = when (f) {
    OdFundo.Cinza -> "Cinza neutro"
    OdFundo.Ardosia -> "Cinza azulado"
    OdFundo.Oled -> "Preto puro, que economiza bateria em telas OLED"
}

fun OdPreferencias.resumoAparencia(): String = "${familia.nome}, densidade ${densidade.nome}"

/** Linha "Aparência", sempre a primeira da tela de configurações. */
@Composable
fun OdLinhaAparencia(preferencias: OdPreferencias, aoClicar: () -> Unit) {
    OdLinhaConfig(
        "Aparência", Modifier.odClicavel(aoClicar, navega = true), preferencias.resumoAparencia(), OdIcones.Paleta,
    ) { Icon(OdIcones.Seta, null, Modifier.size(18.dp)) }
}

/**
 * Conteúdo da tela Aparência (13 da especificação): o mesmo em todo app do Open Design, na mesma ordem da Web.
 * Cor de destaque, cor secundária, fundo (Cinza, Ardósia ou OLED), profundidade ao toque, animações e densidade; no fim, restaurar o padrão
 * (com Desfazer no toast, se houver toasts). Use dentro de uma tela própria; o OdTelaConfiguracoes já faz isso.
 */
@Composable
fun OdConteudoAparencia(preferencias: OdPreferencias, aoMudar: (OdPreferencias) -> Unit, toasts: OdToasts? = null) {
    val p = preferencias
    val reduzirDoSistema = OdTema.movimento
    Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e5)) {
        OdGrupoConfig(null) {
            OdLinhaEmpilhada("Cor de destaque", p.familia.nome, OdIcones.Paleta) {
                OdAmostrasCor(p.familia, { aoMudar(p.copy(familia = it)) })
            }
            OdLinhaEmpilhada("Cor secundária", p.familiaSecundaria.nome, OdIcones.Paleta) {
                OdAmostrasCor(p.familiaSecundaria, { aoMudar(p.copy(familiaSecundaria = it)) })
            }
            OdLinhaEmpilhada("Fundo", descricaoFundo(p.fundo), OdIcones.Tema) {
                OdSegmentado(OdFundo.entries.map { it to it.nome }, p.fundo, { aoMudar(p.copy(fundo = it)) })
            }
            OdLinhaInterruptor(
                "Profundidade ao toque", p.profundidadeAoToque, { aoMudar(p.copy(profundidadeAoToque = it)) },
                "Botões e cartões afundam de leve ao serem pressionados", OdIcones.Ajustes,
            )
            OdLinhaEmpilhada("Animações", null, OdIcones.Animacoes) {
                OdSegmentado(OdNivelMovimento.entries.map { it to it.nome }, p.movimento ?: reduzirDoSistema, { aoMudar(p.copy(movimento = it)) })
            }
            OdLinhaEmpilhada("Densidade", "Espaço entre os elementos", OdIcones.Densidade) {
                OdSegmentado(OdDensidade.entries.map { it to it.nome }, p.densidade, { aoMudar(p.copy(densidade = it)) })
            }
        }
        OdGrupoConfig(null) {
            OdLinhaAcao("Restaurar o padrão", {
                val antes = p
                aoMudar(OdPreferencias())
                toasts?.mostrar("Aparência restaurada.", acao = "Desfazer", aoAgir = { aoMudar(antes) })
            }, OdIcones.Restaurar)
        }
    }
}

/**
 * Tela de configurações pronta, aberta pelo item "Mais". O primeiro item é sempre "Aparência" (igual em todo
 * app); depois vêm os grupos do projeto (opcoesDoApp) e, por fim, "Sobre". O botão Voltar do Android sai das subtelas.
 *
 *     OdTelaConfiguracoes(prefs, { prefs = it }, versao = "1.0.0", toasts = toasts) {
 *         OdGrupoConfig("Medição") { OdLinhaInterruptor("Manter tela ligada", …) }
 *     }
 */
@Composable
fun OdTelaConfiguracoes(
    preferencias: OdPreferencias,
    aoMudar: (OdPreferencias) -> Unit,
    modifier: Modifier = Modifier,
    versao: String? = null,
    toasts: OdToasts? = null,
    aoVoltar: (() -> Unit)? = null,
    aoAbrirLicencas: (() -> Unit)? = null,
    barraInferior: @Composable () -> Unit = {},
    opcoesDoApp: @Composable ColumnScope.() -> Unit = {},
) {
    var subtela by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = subtela != null) { subtela = null }
    val titulo = when (subtela) { "aparencia" -> "Aparência"; "sobre" -> "Sobre o app"; else -> "Configurações" }
    OdTelaApp(titulo, modifier, aoVoltar = if (subtela != null) ({ subtela = null }) else aoVoltar, toasts = toasts, barraInferior = barraInferior) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)
                .padding(PaddingValues(horizontal = OdMedidas.gradeMargemCompacta, vertical = OdEspacos.e4)),
            verticalArrangement = Arrangement.spacedBy(OdEspacos.e5),
        ) {
            when (subtela) {
                "aparencia" -> OdConteudoAparencia(preferencias, aoMudar, toasts)
                "sobre" -> OdGrupoConfig(null) {
                    if (versao != null) OdLinhaConfig("Versão") { Text(versao, style = OdTema.tipografia.ui) }
                    if (aoAbrirLicencas != null) OdLinhaValor("Licenças de código aberto", null, aoAbrirLicencas)
                }
                else -> {
                    OdGrupoConfig(null) { OdLinhaAparencia(preferencias) { subtela = "aparencia" } }
                    Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e5), content = opcoesDoApp)
                    if (versao != null || aoAbrirLicencas != null) OdGrupoConfig(null) {
                        OdLinhaValor("Sobre o app", versao, { subtela = "sobre" }, icone = OdIcones.Info)
                    }
                }
            }
            Spacer(Modifier.width(1.dp))
        }
    }
}
