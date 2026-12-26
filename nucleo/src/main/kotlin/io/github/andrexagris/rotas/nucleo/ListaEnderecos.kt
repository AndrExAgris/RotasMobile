package io.github.andrexagris.rotas.nucleo

/** Quanto confiar no que foi achado para uma linha colada. */
enum class Achado { Certo, Conferir, Nada }

/** Uma linha da lista colada e o que foi encontrado para ela. [x], [y] e [endereco] só valem se não for [Achado.Nada]. */
data class LinhaEndereco(val linha: String, val achado: Achado, val x: Float = 0f, val y: Float = 0f, val endereco: String = "", val nota: String? = null)

/**
 * Lista de endereços colada, um por linha. Tira o que não ajuda a achar a rua (numeração da lista, CEP, cidade,
 * estado, complemento) e procura cada linha no mapa da cidade.
 */
object ListaEnderecos {
    /** "[10:32, 25/12/2026] Ana: " ou "25/12/2026 10:32 - Ana: ", que o WhatsApp põe ao copiar várias mensagens. */
    private val mensagem = Regex("^(\\[[^\\]]{5,30}]\\s*[^:]{1,40}:\\s+|\\d{1,2}/\\d{1,2}/\\d{2,4},? \\d{1,2}:\\d{2} - [^:]{1,40}:\\s+)")
    private val marcador = Regex("^\\s*([-*•·–—]+|\\d{1,3}\\s*[.)ºª]|\\d{1,3}\\s*-(?=\\s))\\s*(?=\\S)")
    private val invisiveis = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]")
    private val cep = Regex("(?i)(\\bcep\\b:?\\s*)?\\b\\d{5}-?\\d{3}\\b")
    /** "1.250" é o número 1250. */
    private val milhar = Regex("\\b(\\d{1,2})\\.(\\d{3})\\b")
    private val complemento = Regex("(?i)[,\\s(-]+(apto|apt|ap|apartamento|bloco|bl|sala|casa|fundos|torre|andar|loja|cj|conjunto)\\b\\.?[^,;-]*")
    private val estados = setOf("ac", "al", "am", "ap", "ba", "ce", "df", "es", "go", "ma", "mg", "ms", "mt", "pa", "pb", "pe", "pi", "pr", "rj", "rn", "ro", "rr", "rs", "sc", "se", "sp", "to")

    /** Nenhum endereço passa disso: um texto corrido colado por engano não trava a busca. */
    private const val MAX_LINHA = 300

    /** As linhas com endereço, sem as vazias e sem a numeração. */
    fun linhas(texto: String): List<String> = texto.lineSequence()
        .map { it.replace(invisiveis, "").trim().replace(mensagem, "").replace(marcador, "").trim().take(MAX_LINHA) }
        .filter { l -> l.any { it.isLetter() } }.toList()

    /** A linha só com rua, número e bairro. */
    internal fun limpar(linha: String, cidade: String, estado: String): String {
        var s = linha.replace(cep, " ").replace(milhar, "$1$2")
        // complemento só depois do número da casa: antes dele, "Casa" ou "Torre" pode ser o nome da rua
        val numero = Regex("\\d").find(s)
        if (numero != null) s = s.substring(0, numero.range.first) + s.substring(numero.range.first).replace(complemento, " ")
        val fora = setOf(Texto.normalizar(cidade), Texto.normalizar(estado), "brasil")
        // do fim para o começo: "…, Joinville - SC, Brasil"; a primeira parte é a rua e fica sempre
        val partes = s.split(',', ';', '/', '(', ')').flatMap { it.split(" - ", " – ") }.map { it.trim(' ', '-', '.', '–') }.filter { it.isNotEmpty() }.toMutableList()
        var tirou = true
        while (tirou && partes.size > 1) {
            val n = Texto.normalizar(partes.last()); val palavras = n.split(' ')
            tirou = true
            when {
                n in fora || n in estados -> partes.removeAt(partes.lastIndex)
                palavras.size > 1 && palavras.last() in estados && palavras.dropLast(1).joinToString(" ") in fora -> partes.removeAt(partes.lastIndex)
                else -> tirou = false
            }
        }
        return partes.joinToString(", ")
    }

    fun localizar(linha: String, busca: BuscaEndereco, cidade: String, estado: String): LinhaEndereco {
        val limpa = limpar(linha, cidade, estado)
        var bairroIgnorado = false
        var r = busca.buscar(limpa)
        if (r.ruas.isEmpty()) {
            // sem o bairro (ou o que mais vier depois do número)
            val rua = Regex("^\\D*\\d+[a-zA-Z]?\\b").find(limpa)?.value ?: limpa.substringBefore(',')
            if (rua.length < limpa.length) { r = busca.buscar(rua); bairroIgnorado = r.ruas.isNotEmpty() }
        }
        val rua = r.ruas.firstOrNull() ?: return LinhaEndereco(linha, Achado.Nada)
        val e = busca.localizar(rua.rua, r.numero)
        val nome = Texto.normalizar(rua.nome)
        val digitadas = Texto.tokens(limpa)
        // ruas de mesmo nome em outros bairros, sem nada na linha que diga qual é
        val iguais = r.ruas.count { Texto.normalizar(it.nome) == nome }
        val dizBairro = !bairroIgnorado && rua.bairros.any { b -> Texto.tokens(b).any { it in digitadas && it !in nome.split(' ') } }
        val nota = when {
            bairroIgnorado -> "O bairro escrito não foi encontrado nessa rua."
            iguais > 1 && !dizBairro -> "Há mais de uma rua com esse nome."
            r.parecido -> "O nome é parecido, mas não igual."
            r.numero == null -> "Sem número: o ponto ficou no meio da rua."
            e.precisao == Precisao.MeioDaRua -> "Esse número não foi encontrado: o ponto ficou no meio da rua."
            else -> null
        }
        return LinhaEndereco(linha, if (nota == null) Achado.Certo else Achado.Conferir, e.x, e.y, comBairro(busca, e), nota)
    }

    /** "Rua X, 123 - Bairro", como o app mostra os endereços. */
    fun comBairro(busca: BuscaEndereco, e: EnderecoLocalizado): String = busca.bairroEm(e.x, e.y)?.let { "${e.texto} - $it" } ?: e.texto
}
