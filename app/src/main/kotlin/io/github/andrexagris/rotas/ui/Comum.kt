package io.github.andrexagris.rotas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdRaios
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.odClicavel
import io.github.andrexagris.opendesign.odTextoSobre
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val LOCALE_BR: Locale = Locale.forLanguageTag("pt-BR")

fun dataBr(ms: Long): String = SimpleDateFormat("dd/MM/yyyy", LOCALE_BR).format(Date(ms))

fun megabytes(bytes: Long): String = String.format(LOCALE_BR, "%.1f MB", bytes / 1_000_000.0)

fun pessoas(n: Int) = if (n == 1) "1 pessoa" else "$n pessoas"
fun paradas(n: Int) = if (n == 1) "1 parada" else "$n paradas"

/** Cor de cada carro (1, 2, …), da paleta categórica dos gráficos do Open Design. */
@Composable
fun corCarro(carro: Int): Color {
    val p = OdTema.cores.graficoCategorica
    return p[(carro - 1).mod(p.size)]
}

/**
 * Campo de texto com as cores e fontes do Open Design (o Open Design ainda não tem um campo próprio:
 * candidato em PENDENCIAS.md). Começa sempre vazio, com um exemplo no lugar do valor.
 */
@Composable
fun CampoTexto(
    valor: String,
    aoMudar: (String) -> Unit,
    rotulo: String,
    modifier: Modifier = Modifier,
    exemplo: String? = null,
    ajuda: String? = null,
    erro: String? = null,
    numerico: Boolean = false,
    acao: ImeAction = ImeAction.Done,
    aoConfirmar: () -> Unit = {},
    icone: ImageVector? = null,
    /** Algo no fim do campo, como o botão de limpar. */
    fim: (@Composable () -> Unit)? = null,
    /** Mais de uma: campo alto, em que Enter quebra a linha. */
    linhas: Int = 1,
) {
    val c = OdTema.cores
    OutlinedTextField(
        value = valor,
        onValueChange = aoMudar,
        modifier = modifier.fillMaxWidth(),
        label = { Text(rotulo) },
        placeholder = exemplo?.let { { Text(it, color = c.texto3) } },
        supportingText = (erro ?: ajuda)?.let { { Text(it) } },
        isError = erro != null,
        singleLine = linhas == 1, minLines = linhas, maxLines = if (linhas == 1) 1 else linhas * 2,
        leadingIcon = icone?.let { { Icon(it, null, Modifier.size(20.dp)) } },
        trailingIcon = fim,
        keyboardOptions = KeyboardOptions(
            capitalization = if (numerico) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
            keyboardType = if (numerico) KeyboardType.Number else KeyboardType.Text,
            imeAction = if (linhas == 1) acao else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onDone = { aoConfirmar() }, onSearch = { aoConfirmar() }, onGo = { aoConfirmar() }),
        shape = RoundedCornerShape(OdRaios.controle),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.primaria.cor, unfocusedBorderColor = c.bordaControle,
            focusedLabelColor = c.primaria.texto, cursorColor = c.primaria.cor,
            focusedContainerColor = c.superficie, unfocusedContainerColor = c.superficie,
        ),
        textStyle = OdTema.tipografia.bodyLg,
    )
}

/** Selo numerado (parada 1, 2…) ou com letra (P de partida). */
@Composable
fun Selo(texto: String, cor: Color, quadrado: Boolean = false) {
    Box(
        Modifier.size(28.dp).background(cor, if (quadrado) RoundedCornerShape(6.dp) else CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, style = OdTema.tipografia.labelLg, color = odTextoSobre(cor), textAlign = TextAlign.Center)
    }
}

/** Linha de lista: algo à esquerda, título, subtítulo e algo à direita. */
@Composable
fun LinhaLista(
    titulo: String,
    modifier: Modifier = Modifier,
    subtitulo: String? = null,
    aoClicar: (() -> Unit)? = null,
    inicio: @Composable () -> Unit = {},
    fim: @Composable RowScope.() -> Unit = {},
) {
    val c = OdTema.cores
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (aoClicar != null) Modifier.odClicavel(aoClicar) else Modifier)
            .padding(horizontal = OdEspacos.e3, vertical = OdEspacos.e2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OdEspacos.e3),
    ) {
        inicio()
        Column(Modifier.weight(1f)) {
            Text(titulo, style = OdTema.tipografia.bodyLg, color = c.texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitulo != null) Text(subtitulo, style = OdTema.tipografia.bodySm, color = c.texto2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        fim()
    }
}

/** Linha para conferir um item: título inteiro, o texto de origem e, se houver, uma observação na [cor] do estado. */
@Composable
fun LinhaConferir(titulo: String, origem: String, nota: String?, cor: Color, inicio: @Composable () -> Unit, aoClicar: () -> Unit, fim: @Composable () -> Unit) {
    val c = OdTema.cores
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).odClicavel(aoClicar, rotulo = "Corrigir").padding(horizontal = OdEspacos.e3, vertical = OdEspacos.e2),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OdEspacos.e3),
    ) {
        inicio()
        Column(Modifier.weight(1f)) {
            Text(titulo, style = OdTema.tipografia.bodyLg, color = c.texto, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(origem, style = OdTema.tipografia.bodySm, color = c.texto2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (nota != null) Text(nota, style = OdTema.tipografia.bodySm, color = cor)
        }
        fim()
    }
}

/** Bloco com fundo de superfície e cantos de painel, para agrupar linhas de lista. */
@Composable
fun Bloco(modifier: Modifier = Modifier, conteudo: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().background(OdTema.cores.superficie, RoundedCornerShape(OdRaios.painel)).padding(vertical = OdEspacos.e1)) { conteudo() }
}

/** Aviso destacado (informação ou atenção) dentro de uma tela. */
@Composable
fun Aviso(texto: String, icone: ImageVector, cor: Color = OdTema.cores.aviso.texto, fundo: Color = OdTema.cores.aviso.fundo.copy(alpha = 0.35f)) {
    Row(
        Modifier.fillMaxWidth().background(fundo, RoundedCornerShape(OdRaios.controle)).padding(OdEspacos.e3),
        horizontalArrangement = Arrangement.spacedBy(OdEspacos.e2), verticalAlignment = Alignment.Top,
    ) {
        Icon(icone, null, Modifier.size(20.dp), tint = cor)
        Text(texto, style = OdTema.tipografia.bodyMdParagrafo, color = OdTema.cores.texto)
    }
}
