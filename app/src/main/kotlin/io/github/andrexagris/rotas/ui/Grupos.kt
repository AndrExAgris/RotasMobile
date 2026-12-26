package io.github.andrexagris.rotas.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.andrexagris.opendesign.OdAjuda
import io.github.andrexagris.opendesign.OdDialogo
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdFolhaInferior
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdItemFolha
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.rotas.Modelo
import io.github.andrexagris.rotas.dados.GrupoSalvo
import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.nucleo.Otimizador

/** Os nomes das primeiras paradas: a lista toda de um grupo grande empurraria as ações para fora da tela. */
fun nomesDoGrupo(g: GrupoSalvo, max: Int = 4): String {
    val nomes = g.paradas.map { it.titulo }
    return if (nomes.size <= max + 1) nomes.joinToString(", ") else "${nomes.take(max).joinToString(", ")} e mais ${nomes.size - max}"
}

fun resumoGrupo(g: GrupoSalvo) = "${paradas(g.soltas.size)} · ${pessoas(g.pessoas)}"

/** Guardar as paradas da lista como um grupo. Com o nome de um que já existe, avisa que vai trocar as paradas dele. */
@Composable
fun DialogoSalvarGrupo(modelo: Modelo, lista: List<Parada>, aoFechar: () -> Unit, aoSalvar: (String) -> Unit) {
    val grupos by modelo.grupos.collectAsState()
    var nome by rememberSaveable { mutableStateOf("") }
    var erro by remember { mutableStateOf<String?>(null) }
    val igual = grupos.firstOrNull { it.nome.equals(nome.trim(), ignoreCase = true) }
    OdDialogo(
        "Salvar como grupo", "Guarda as ${paradas(lista.size)} da lista, com nomes e pessoas, para usar de novo. As travas não entram.",
        if (igual == null) "Salvar" else "Substituir",
        aoConfirmar = {
            if (nome.isBlank()) erro = "Dê um nome ao grupo."
            else { modelo.salvarGrupo(nome.trim(), lista, igual); aoSalvar(nome.trim()); aoFechar() }
        },
        aoFechar = aoFechar,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
            CampoTexto(nome, { nome = it; erro = null }, "Nome do grupo", exemplo = "Ex.: Amigos da faculdade", erro = erro)
            if (igual != null) OdAjuda("Já existe um grupo com esse nome. Salvar troca as paradas dele pelas da lista.")
        }
    }
}

/** Pôr um grupo na lista. Com a lista vazia, entra direto; senão, pergunta se junta ou troca. Sempre dá para desfazer. */
@Composable
fun UsarGrupo(modelo: Modelo, g: GrupoSalvo, toasts: OdToasts, aoFechar: () -> Unit, aoUsar: () -> Unit) {
    fun usar(trocar: Boolean) {
        val total = if (trocar) g.soltas.size else modelo.paradas.size + modelo.novasDoGrupo(g).size
        aoFechar()
        if (total > Otimizador.LIMITE_PARADAS) {
            toasts.mostrar("A lista ficaria com $total paradas. O máximo é ${Otimizador.LIMITE_PARADAS}.", OdTipoToast.Erro)
            return
        }
        val antes = modelo.usarGrupo(g, trocar)
        toasts.mostrar("Grupo \"${g.nome}\" na lista.", acao = "Desfazer", aoAgir = { modelo.desfazer(antes) })
        aoUsar()
    }
    if (modelo.paradas.isEmpty()) { LaunchedEffect(g) { usar(trocar = true) }; return }
    val novas = modelo.novasDoGrupo(g).size
    OdFolhaInferior(aoFechar, titulo = "Usar \"${g.nome}\"", descricao = "Você já tem ${paradas(modelo.paradas.size)} na lista.") {
        if (novas > 0) OdItemFolha(if (novas < g.soltas.size) "Juntar: entram $novas que ainda não estão na lista" else "Juntar às paradas da lista", OdIcones.Somar) { usar(trocar = false) }
        OdItemFolha("Trocar a lista pelas paradas do grupo", Icones.Trocar) { usar(trocar = true) }
    }
}
