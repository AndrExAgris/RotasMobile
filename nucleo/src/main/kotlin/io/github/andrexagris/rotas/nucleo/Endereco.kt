package io.github.andrexagris.rotas.nucleo

import kotlin.math.sqrt

/** Uma rua encontrada na busca: nome e bairros por onde passa. */
data class RuaEncontrada(val rua: Int, val nome: String, val bairros: List<String>) {
    val descricao: String get() = if (bairros.isEmpty()) nome else "$nome · ${bairros.take(2).joinToString(", ")}${if (bairros.size > 2) "…" else ""}"
}

/**
 * Resultado da busca: as ruas, da mais provável para a menos, e o número que a pessoa digitou junto, se houver.
 * [parecido] = nada bateu exatamente e foi preciso aceitar erros de digitação.
 */
data class ResultadoBusca(val ruas: List<RuaEncontrada>, val numero: Int?, val parecido: Boolean = false)

/** Como o ponto do número foi achado. */
enum class Precisao(val texto: String) {
    Interpolado("Posição estimada pelos números vizinhos"),
    Conhecido("Número encontrado no mapa"),
    Metrico("Posição estimada pela distância desde o início da rua"),
    MeioDaRua("Sem número: pino no meio da rua"),
}

data class EnderecoLocalizado(val x: Float, val y: Float, val texto: String, val precisao: Precisao)

/**
 * Busca de endereço offline numa [Cidade].
 */
class BuscaEndereco(private val c: Cidade) {

    private val tokensNome: Array<List<String>> = Array(c.nomes.size) { c.nomesNormalizados[it].split(' ') }
    private val ruasDoNome: Array<IntArray>
    private val comprimento = DoubleArray(c.totalRuas) { comprimentoRua(it) }

    /** Palavras de cada bairro, para "rua blumenau centro". */
    private val tokensBairro: Array<List<String>> = Array(c.bairros.size) { Texto.tokens(c.bairros[it]) }

    init {
        val l = Array(c.nomes.size) { ArrayList<Int>() }
        for (r in 0 until c.totalRuas) l[c.ruaNome[r]].add(r)
        ruasDoNome = Array(l.size) { l[it].toIntArray() }
    }

    /** Só as ruas de [buscar]. */
    fun buscarRuas(consulta: String, limite: Int = 30): List<RuaEncontrada> = buscar(consulta, limite).ruas

    /**
     * Busca numa linha só: rua, número e bairro em qualquer ordem ("xv de novembro 500", "blumenau, 120, centro").
     * - Cada palavra pode ser só o começo da palavra do nome; "Rua" no lugar de "Avenida" não atrapalha.
     * - Números por extenso, em algarismos ou romanos são iguais (XV = 15 = quinze).
     * - Sem nada exato, aceita um erro de digitação por palavra (dois nas longas).
     * Ruas de mesmo nome em bairros diferentes aparecem separadas.
     */
    fun buscar(consulta: String, limite: Int = 30): ResultadoBusca {
        val q = Texto.tokens(consulta)
        if (q.isEmpty()) return ResultadoBusca(emptyList(), null)
        for (tolerante in listOf(false, true)) {
            // primeiro tudo como nome ("rua 7 de setembro"); depois, cada número do fim para o começo como o da casa
            procurar(q, null, limite, tolerante).let { if (it.isNotEmpty()) return ResultadoBusca(it, null, tolerante) }
            for (i in q.indices.reversed()) {
                if (i == 0 || !q[i].matches(numeroCasa)) continue
                val antes = if (i > 1 && q[i - 1] in marcaNumero) i - 1 else i
                val numero = Texto.numeroCasa(q[i])
                procurar(q.subList(0, antes) + q.subList(i + 1, q.size), numero, limite, tolerante).let { if (it.isNotEmpty()) return ResultadoBusca(it, numero, tolerante) }
            }
        }
        return ResultadoBusca(emptyList(), null)
    }

    /** 3 = palavra igual, 1 = começo da palavra (ou erro de digitação, se [tolerante]), 0 = não casa. */
    private fun casa(digitada: String, palavra: String, tolerante: Boolean): Int {
        if (palavra == digitada) return 3
        val nd = numerais[digitada]
        if (nd != null && nd == (numerais[palavra] ?: palavra)) return 3
        if (nd == null && numerais[palavra] == digitada) return 3
        if (palavra.startsWith(digitada)) return 1
        return if (tolerante && digitada.length >= 4 && Texto.errosAteComeco(digitada, palavra) <= (if (digitada.length >= 8) 2 else 1)) 1 else 0
    }

    private class Cand(val nome: Int, val ruas: List<Int>, val pontos: Int, val relevancia: Double)

    private fun procurar(q: List<String>, numero: Int?, limite: Int, tolerante: Boolean): List<RuaEncontrada> {
        val conteudo = q.filter { it !in Texto.tiposLogradouro && it !in ligacoes }
        if (q.isEmpty()) return emptyList()
        val cands = ArrayList<Cand>()
        val sobras = ArrayList<String>()
        for (i in tokensNome.indices) {
            if (ruasDoNome[i].isEmpty()) continue
            val t = tokensNome[i]
            var pontos = 0; var achouNome = conteudo.isEmpty()
            sobras.clear()
            for (p in q) {
                var melhor = 0
                for (w in t) { melhor = maxOf(melhor, casa(p, w, tolerante)); if (melhor == 3) break }
                pontos += melhor
                if (melhor > 0) { if (p !in Texto.tiposLogradouro && p !in ligacoes) achouNome = true }
                else if (p in Texto.tiposLogradouro && conteudo.isNotEmpty()) pontos -= 2 // "rua" para uma avenida
                else if (p !in ligacoes) sobras.add(p)
            }
            if (!achouNome) continue
            // o que não é do nome tem que ser do bairro
            val ruas = if (sobras.isEmpty()) ruasDoNome[i].toList() else ruasDoNome[i].filter { r ->
                sobras.all { p -> c.ruaBairros[r].any { b -> tokensBairro[b].any { w -> casa(p, w, tolerante) > 0 } } }
            }
            if (ruas.isEmpty()) continue
            // nomes mais curtos e que começam pela primeira palavra digitada vêm antes
            val semTipo = t.dropWhile { it in Texto.tiposLogradouro }
            val primeira = conteudo.firstOrNull() ?: q.first()
            if (semTipo.firstOrNull()?.let { casa(primeira, it, tolerante) > 0 } == true) pontos += 2
            // empate: a rua que tem o número, e depois a mais conhecida (mais casas e mais comprida)
            val relevancia = ruas.sumOf { comprimento[it] + 40.0 * (c.ruaEndInicio[it + 1] - c.ruaEndInicio[it]) } + ruas.maxOf { temNumero(it, numero) } * 1e7
            cands.add(Cand(i, ruas, pontos * 100 - t.size, relevancia))
        }
        cands.sortWith(compareByDescending<Cand> { it.pontos }.thenByDescending { it.relevancia }.thenBy { c.nomes[it.nome] })
        val saida = ArrayList<RuaEncontrada>()
        for (cand in cands) {
            // a mesma rua partida em pedaços no mesmo bairro aparece uma vez só: o pedaço que tem o número, ou o mais comprido
            val porBairro = LinkedHashMap<Int, Int>()
            for (r in cand.ruas.sortedWith(compareByDescending<Int> { temNumero(it, numero) }.thenByDescending { comprimento[it] })) {
                val b = c.ruaBairros[r].firstOrNull() ?: -1
                if (b !in porBairro) porBairro[b] = r
            }
            for ((_, r) in porBairro) {
                saida.add(RuaEncontrada(r, c.nomes[cand.nome], c.ruaBairros[r].map { c.bairros[it] }))
                if (saida.size >= limite) return saida
            }
        }
        return saida
    }

    /** 2 = o número está no mapa; 1 = fica entre os números conhecidos da rua; 0 = não se sabe. */
    private fun temNumero(rua: Int, numero: Int?): Int {
        if (numero == null) return 0
        val a = c.ruaEndInicio[rua]; val b = c.ruaEndInicio[rua + 1]
        if (a == b) return 0
        if (java.util.Arrays.binarySearch(c.endNumero, a, b, numero) >= 0) return 2
        return if (numero in c.endNumero[a]..c.endNumero[b - 1]) 1 else 0
    }

    private companion object {
        val numeroCasa = Regex("\\d{1,6}[a-z]?")
        val marcaNumero = setOf("n", "no", "nr", "num", "numero")
        val ligacoes = setOf("de", "da", "do", "das", "dos", "e")
        /** Números por extenso e romanos comuns em nomes de rua. */
        val numerais: Map<String, String> = HashMap<String, String>().apply {
            listOf("primeiro" to 1, "um" to 1, "dois" to 2, "tres" to 3, "quatro" to 4, "cinco" to 5, "seis" to 6, "sete" to 7, "oito" to 8, "nove" to 9,
                "dez" to 10, "onze" to 11, "doze" to 12, "treze" to 13, "quatorze" to 14, "catorze" to 14, "quinze" to 15, "dezesseis" to 16, "dezessete" to 17,
                "dezoito" to 18, "dezenove" to 19, "vinte" to 20, "trinta" to 30).forEach { (k, v) -> put(k, v.toString()) }
            listOf("ii", "iii", "iv", "", "vi", "vii", "viii", "ix", "", "xi", "xii", "xiii", "xiv", "xv", "xvi", "xvii", "xviii", "xix", "xx", "xxi", "xxii", "xxiii")
                .forEachIndexed { i, r -> if (r.isNotEmpty()) put(r, (i + 2).toString()) }
        }
    }

    fun comprimentoRua(r: Int): Double {
        var t = 0.0
        for (k in c.ruaSegInicio[r] until c.ruaSegInicio[r + 1]) t += c.segComp[c.ruaSegLista[k]]
        return t
    }

    /** Todas as ruas com o mesmo nome e ligadas entre si fazem uma só para os números. */
    private fun segmentosDaRua(r: Int): IntArray = c.ruaSegLista.copyOfRange(c.ruaSegInicio[r], c.ruaSegInicio[r + 1])

    /**
     * Acha o ponto do número na rua:
     * 1. número conhecido no mapa, ou interpolação entre os números conhecidos vizinhos;
     * 2. sem números conhecidos, regra métrica (o número é a distância em metros desde o início da rua),
     *    com o início orientado pelo número conhecido, se houver um, ou pelo lado mais perto do centro da cidade;
     * 3. sem número ou fora da rua, o meio da rua.
     */
    fun localizar(rua: Int, numero: Int?): EnderecoLocalizado {
        val nome = c.nomes[c.ruaNome[rua]]
        val i0 = c.ruaEndInicio[rua]; val i1 = c.ruaEndInicio[rua + 1]
        val linha = linhaDaRua(rua)
        fun texto(n: String?) = if (n == null) nome else "$nome, $n"

        if (numero == null) return meio(linha, nome)

        if (i1 - i0 >= 2) {
            // exato
            for (i in i0 until i1) if (c.endNumero[i] == numero) {
                val p = linha.encaixar(c.endX[i], c.endY[i])
                return EnderecoLocalizado(p.first, p.second, texto(c.endTexto[i]), Precisao.Conhecido)
            }
            // posição de cada número conhecido ao longo da rua
            val pos = DoubleArray(i1 - i0) { linha.posicao(c.endX[i0 + it], c.endY[i0 + it]) }
            val nums = IntArray(i1 - i0) { c.endNumero[i0 + it] }
            // vizinhos: o maior abaixo e o menor acima (de mesma paridade, se houver)
            var ab = -1; var ac = -1
            for (k in nums.indices) {
                if (nums[k] < numero && (ab < 0 || nums[k] > nums[ab] || (nums[k] == nums[ab] && (nums[k] - numero) % 2 == 0))) ab = k
                if (nums[k] > numero && (ac < 0 || nums[k] < nums[ac])) ac = k
            }
            val (k1, k2) = when {
                ab >= 0 && ac >= 0 -> ab to ac
                ab >= 0 -> (nums.indices.filter { it != ab && nums[it] < nums[ab] }.maxByOrNull { nums[it] } ?: -1) to ab
                else -> ac to (nums.indices.filter { it != ac && nums[it] > nums[ac] }.minByOrNull { nums[it] } ?: -1)
            }
            if (k1 >= 0 && k2 >= 0 && nums[k1] != nums[k2]) {
                val t = (numero - nums[k1]).toDouble() / (nums[k2] - nums[k1])
                var p = pos[k1] + t * (pos[k2] - pos[k1])
                // fora da faixa conhecida: extrapola, mas no máximo até 300 m além do último número conhecido
                val lo = minOf(pos[k1], pos[k2]) - 300; val hi = maxOf(pos[k1], pos[k2]) + 300
                p = p.coerceIn(maxOf(0.0, lo), minOf(linha.total, hi))
                val (x, y) = linha.pontoEm(p)
                return EnderecoLocalizado(x, y, texto(numero.toString()), Precisao.Interpolado)
            }
        }

        // Regra métrica
        if (numero <= linha.total) {
            val inicioNaPontaA = if (i1 - i0 == 1) {
                // um número conhecido: a ponta que deixa a posição dele mais perto do próprio número
                val p = linha.posicao(c.endX[i0], c.endY[i0])
                kotlin.math.abs(p - c.endNumero[i0]) <= kotlin.math.abs(linha.total - p - c.endNumero[i0])
            } else {
                val (ax, ay) = linha.pontoEm(0.0); val (bx, by) = linha.pontoEm(linha.total)
                dist2(ax, ay, c.centroX, c.centroY) <= dist2(bx, by, c.centroX, c.centroY)
            }
            val p = if (inicioNaPontaA) numero.toDouble() else linha.total - numero
            val (x, y) = linha.pontoEm(p)
            if (i1 - i0 == 1 && c.endNumero[i0] == numero) {
                val q = linha.encaixar(c.endX[i0], c.endY[i0])
                return EnderecoLocalizado(q.first, q.second, texto(c.endTexto[i0]), Precisao.Conhecido)
            }
            return EnderecoLocalizado(x, y, texto(numero.toString()), Precisao.Metrico)
        }
        return meio(linha, nome).copy(texto = texto(numero.toString()))
    }

    private fun meio(linha: LinhaRua, nome: String): EnderecoLocalizado {
        val (x, y) = linha.pontoEm(linha.total / 2)
        return EnderecoLocalizado(x, y, nome, Precisao.MeioDaRua)
    }

    private fun dist2(ax: Float, ay: Float, bx: Float, by: Float) = ((ax - bx) * (ax - bx) + (ay - by) * (ay - by)).toDouble()

    /**
     * Endereço aproximado de um ponto: nome da rua mais próxima e o número conhecido mais perto (até 80 m),
     * para colar no Uber. Sem rua com nome por perto, devolve null.
     */
    fun descrever(x: Float, y: Float): String? {
        val e = Encaixador.encaixar(c, x, y, 400f) { c.segNome[it] >= 0 } ?: return null
        if (e.distancia > 400) return null
        val rua = c.segRua[e.seg]
        val nome = c.nomes[c.segNome[e.seg]]
        var melhor = -1; var md = 80.0 * 80.0
        for (i in c.ruaEndInicio[rua] until c.ruaEndInicio[rua + 1]) {
            val d = dist2(c.endX[i], c.endY[i], x, y)
            if (d < md) { md = d; melhor = i }
        }
        val bairro = c.segBairro[e.seg].takeIf { it >= 0 }?.let { c.bairros[it] }
        val base = if (melhor >= 0) "$nome, ${c.endTexto[melhor]}" else nome
        return if (bairro != null) "$base - $bairro" else base
    }

    /** Bairro do segmento mais perto do ponto, para completar o endereço. */
    fun bairroEm(x: Float, y: Float): String? {
        val e = Encaixador.encaixar(c, x, y, 400f) { true } ?: return null
        return c.segBairro[e.seg].takeIf { it >= 0 }?.let { c.bairros[it] }
    }

    fun bairrosDaRua(rua: Int): List<String> = c.ruaBairros[rua].map { c.bairros[it] }

    // ---------- Linha da rua ----------

    /**
     * A rua como uma linha só: o caminho mais longo entre duas pontas dentro dos segmentos dela (diâmetro),
     * para medir "distância desde o início". Ruas com ramificações ficam com o tronco principal.
     */
    internal fun linhaDaRua(rua: Int): LinhaRua {
        val segs = segmentosDaRua(rua)
        val adj = HashMap<Int, MutableList<Int>>()
        for (s in segs) {
            adj.getOrPut(c.segA[s]) { ArrayList() }.add(s)
            adj.getOrPut(c.segB[s]) { ArrayList() }.add(s)
        }
        fun maisLonge(de: Int): Pair<Int, HashMap<Int, Pair<Int, Int>>> {
            // Dijkstra simples (ruas têm poucos segmentos)
            val dist = HashMap<Int, Double>(); val pred = HashMap<Int, Pair<Int, Int>>()
            dist[de] = 0.0
            val fila = java.util.PriorityQueue<Pair<Double, Int>>(compareBy { it.first })
            fila.add(0.0 to de)
            while (fila.isNotEmpty()) {
                val (d, v) = fila.poll()
                if (d > (dist[v] ?: Double.MAX_VALUE)) continue
                for (s in adj[v] ?: emptyList()) {
                    val w = if (c.segA[s] == v) c.segB[s] else c.segA[s]
                    val nd = d + c.segComp[s]
                    if (nd < (dist[w] ?: Double.MAX_VALUE)) { dist[w] = nd; pred[w] = v to s; fila.add(nd to w) }
                }
            }
            return dist.maxByOrNull { it.value }!!.key to pred
        }
        val ponta1 = maisLonge(c.segA[segs[0]]).first
        val (ponta2, pred) = maisLonge(ponta1)
        // monta a sequência de pontos de ponta1 até ponta2
        val caminho = ArrayList<Pair<Int, Int>>() // (nó de onde sai, segmento)
        var v = ponta2
        while (v != ponta1) { val (p, s) = pred[v]!!; caminho.add(p to s); v = p }
        caminho.reverse()
        val xs = FloatArrayList(); val ys = FloatArrayList()
        if (caminho.isEmpty()) {
            val s = segs[0]
            for (k in c.geoInicio[s] until c.geoInicio[s + 1]) { xs.add(c.geoX[k]); ys.add(c.geoY[k]) }
        }
        for ((de, s) in caminho) {
            val idx = (c.geoInicio[s] until c.geoInicio[s + 1]).let { if (c.segA[s] == de) it.toList() else it.reversed() }
            for ((n, k) in idx.withIndex()) {
                if (n == 0 && xs.size > 0) continue
                xs.add(c.geoX[k]); ys.add(c.geoY[k])
            }
        }
        return LinhaRua(xs.toArray(), ys.toArray())
    }
}

/** Polilinha com medida ao longo dela (metros planos). */
internal class LinhaRua(val x: FloatArray, val y: FloatArray) {
    val acum = DoubleArray(x.size)
    val total: Double

    init {
        for (i in 1 until x.size) {
            val dx = (x[i] - x[i - 1]).toDouble(); val dy = (y[i] - y[i - 1]).toDouble()
            acum[i] = acum[i - 1] + sqrt(dx * dx + dy * dy)
        }
        total = acum.lastOrNull() ?: 0.0
    }

    fun pontoEm(pos: Double): Pair<Float, Float> {
        if (x.size == 1) return x[0] to y[0]
        val p = pos.coerceIn(0.0, total)
        var i = java.util.Arrays.binarySearch(acum, p).let { if (it < 0) -it - 2 else it }.coerceIn(0, x.size - 2)
        val l = acum[i + 1] - acum[i]
        val t = if (l > 0) ((p - acum[i]) / l).toFloat() else 0f
        return (x[i] + t * (x[i + 1] - x[i])) to (y[i] + t * (y[i + 1] - y[i]))
    }

    private fun projetar(px: Float, py: Float): Triple<Double, Float, Float> {
        var melhor = Double.MAX_VALUE; var pos = 0.0; var qx = x[0]; var qy = y[0]
        for (i in 0 until x.size - 1) {
            val ax = x[i].toDouble(); val ay = y[i].toDouble()
            val dx = x[i + 1] - ax; val dy = y[i + 1] - ay
            val l2 = dx * dx + dy * dy
            val t = if (l2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0.0, 1.0)
            val cx = ax + t * dx; val cy = ay + t * dy
            val d = (px - cx) * (px - cx) + (py - cy) * (py - cy)
            if (d < melhor) { melhor = d; pos = acum[i] + t * sqrt(l2); qx = cx.toFloat(); qy = cy.toFloat() }
        }
        return Triple(pos, qx, qy)
    }

    fun posicao(px: Float, py: Float) = projetar(px, py).first
    fun encaixar(px: Float, py: Float) = projetar(px, py).let { it.second to it.third }
}
