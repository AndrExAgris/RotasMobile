package io.github.andrexagris.rotas.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdQuadroIcone
import io.github.andrexagris.opendesign.OdRaios
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.opendesign.odClicavel
import io.github.andrexagris.rotas.Modo

/** Ícone e cor de cada tipo de cálculo (as mesmas na escolha e no topo da lista). */
val Modo.icone get() = when (this) {
    Modo.Partida -> Icones.Dividir
    Modo.Destino -> Icones.Juntar
    Modo.Entrega -> Icones.Pacote
}

@Composable
fun Modo.cor(): Color = OdTema.cores.graficoCategorica[ordinal]

/**
 * Escolha do tipo de cálculo, antes da lista de paradas: três cartões grandes. Com [atual], é a troca de tipo
 * de uma lista que já existe (mostra qual está em uso e tem o voltar).
 */
@Composable
fun TelaModo(
    atual: Modo?,
    toasts: OdToasts,
    barra: @Composable () -> Unit,
    aoVoltar: (() -> Unit)?,
    /** O tipo do cálculo anterior, para achar rápido o de sempre. */
    ultimo: Modo? = null,
    aoEscolher: (Modo) -> Unit,
) {
    OdTelaApp(if (atual == null) "Novo cálculo" else "Tipo de cálculo", aoVoltar = aoVoltar, toasts = toasts, barraInferior = barra) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(OdEspacos.e4),
            verticalArrangement = Arrangement.spacedBy(OdEspacos.e3),
        ) {
            Text("Que tipo de rota?", style = OdTema.tipografia.headlineSm, color = OdTema.cores.texto)
            Text(
                if (atual == null) "Escolha como o grupo vai se deslocar. Dá para trocar depois."
                else "As paradas da lista continuam. Só muda a forma de calcular.",
                style = OdTema.tipografia.bodyMdParagrafo, color = OdTema.cores.texto2,
            )
            for (m in Modo.entries) CartaoModo(m, selecionado = m == atual, ultimo = atual == null && m == ultimo) { aoEscolher(m) }
        }
    }
}

@Composable
private fun CartaoModo(modo: Modo, selecionado: Boolean, ultimo: Boolean, aoClicar: () -> Unit) {
    val c = OdTema.cores
    val forma = RoundedCornerShape(OdRaios.painel)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 120.dp).clip(forma)
            .background(if (selecionado) c.primaria.fundo.copy(alpha = 0.35f) else c.superficie)
            .border(if (selecionado) BorderStroke(2.dp, c.primaria.cor) else BorderStroke(1.dp, c.borda), forma)
            .odClicavel(aoClicar)
            .semantics { selected = selecionado }
            .padding(OdEspacos.e4),
        horizontalArrangement = Arrangement.spacedBy(OdEspacos.e4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OdQuadroIcone(modo.icone, modo.cor(), 64.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OdEspacos.e1)) {
            if (ultimo) Text("USADO POR ÚLTIMO", style = OdTema.tipografia.labelSm, color = c.primaria.texto)
            Text(modo.nome, style = OdTema.tipografia.titleLg, color = c.texto)
            Text(modo.explicacao, style = OdTema.tipografia.bodyMdParagrafo, color = c.texto2)
        }
        if (selecionado) Icon(Icones.Conferido, "Em uso", Modifier.size(24.dp), tint = c.primaria.texto)
        else Icon(OdIcones.Seta, null, Modifier.size(20.dp), tint = c.texto3)
    }
}
