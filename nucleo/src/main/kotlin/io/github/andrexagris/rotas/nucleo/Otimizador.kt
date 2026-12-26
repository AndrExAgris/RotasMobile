package io.github.andrexagris.rotas.nucleo

import kotlin.random.Random

/** Um carro no resultado: número (1, 2…), paradas em ordem (índices 0..n-1) e distância em metros. */
data class RotaCarro(val carro: Int, val paradas: List<Int>, val metros: Double)

data class Solucao(val rotas: List<RotaCarro>, val metros: Double)

data class Resultado(val solucoes: List<Solucao>, val exato: Boolean)

/**
 * O problema: n paradas, cada uma com quantas pessoas descem (ou sobem), k carros iguais com a mesma lotação.
 * Objetivo: menor distância total somada.
 *
 * - Mesma partida (`destino = false`): todos os carros saem do ponto 0 e não voltam.
 * - Mesmo destino (`destino = true`): cada carro começa na primeira parada dele e termina no ponto 0.
 *
 * @param d matriz (n+1)×(n+1): índice 0 = partida ou destino, i+1 = parada i. d[a][b] = de a para b.
 * @param pessoas pessoas de cada parada.
 * @param travas 0 = livre; c (1..k) = a parada tem que ir no carro c.
 * @param ultimas true = o carro que tiver essa parada termina nela (só no modo de mesma partida).
 * @param posicoes 0 = livre; k = a parada é a k-ésima do carro em que estiver.
 * @param volta true = cada carro volta ao ponto 0 no fim, e essa distância conta (só no modo de mesma partida).
 * @param nomes como chamar cada parada nas mensagens; sem isso, "parada 3".
 */
class Problema(
    val d: Array<DoubleArray>, val pessoas: IntArray, val carros: Int, val lotacao: Int,
    val travas: IntArray = IntArray(pessoas.size),
    val ultimas: BooleanArray = BooleanArray(pessoas.size),
    val destino: Boolean = false,
    val posicoes: IntArray = IntArray(pessoas.size),
    val volta: Boolean = false,
    private val nomes: List<String>? = null,
) {
    val n get() = pessoas.size

    /** Custo de começar um carro na parada [i] e de terminar nela. */
    fun custoInicio(i: Int) = if (destino) 0.0 else d[0][i + 1]
    fun custoFim(i: Int) = if (destino || volta) d[i + 1][0] else 0.0

    internal fun nome(i: Int) = nomes?.get(i)?.let { "\"$it\"" } ?: "${i + 1}"
    val temPosicoes get() = posicoes.any { it > 0 }
}

class ProblemaInvalido(mensagem: String) : Exception(mensagem)

object Otimizador {
    const val LIMITE_EXATO = 15
    const val LIMITE_PARADAS = 40
    private const val INF = Float.POSITIVE_INFINITY

    /** O grupo cabe nos carros, com as travas? Não usa as distâncias: serve para avisar antes de calcular. */
    fun validarGrupo(p: Problema) {
        val n = p.n
        if (n == 0) throw ProblemaInvalido("Adicione pelo menos uma parada.")
        if (n > LIMITE_PARADAS) throw ProblemaInvalido("São no máximo $LIMITE_PARADAS paradas.")
        if (p.carros < 1) throw ProblemaInvalido("Escolha pelo menos um carro.")
        if (p.carros > n) throw ProblemaInvalido("Há mais carros (${p.carros}) do que paradas ($n). Cada carro precisa de pelo menos uma parada.")
        val maisCheia = p.pessoas.indices.firstOrNull { p.pessoas[it] > p.lotacao }
        if (maisCheia != null) throw ProblemaInvalido("A parada ${p.nome(maisCheia)} tem ${p.pessoas[maisCheia]} pessoas, mais do que cabe num carro (${p.lotacao}).")
        if (p.pessoas.sum() > p.carros.toLong() * p.lotacao) {
            throw ProblemaInvalido("São ${p.pessoas.sum()} pessoas e só cabem ${p.carros * p.lotacao} em ${p.carros} ${if (p.carros == 1) "carro" else "carros"}.")
        }
        for (c in 1..p.carros) {
            val soma = p.pessoas.indices.filter { p.travas[it] == c }.sumOf { p.pessoas[it] }
            if (soma > p.lotacao) throw ProblemaInvalido("As paradas travadas no carro $c somam $soma pessoas, mais do que a lotação (${p.lotacao}).")
        }
        if (p.travas.any { it > p.carros }) throw ProblemaInvalido("Há parada travada num carro que não existe mais. Destrave ou aumente o número de carros.")
        if (p.destino && p.ultimas.any { it }) throw ProblemaInvalido("No modo de mesmo destino todos terminam no destino: não há parada travada como última.")
        val nUltimas = p.ultimas.count { it }
        if (nUltimas > p.carros) {
            throw ProblemaInvalido("São $nUltimas paradas travadas como última e só ${p.carros} ${if (p.carros == 1) "carro" else "carros"}. Cada carro termina numa parada só.")
        }
        for (c in 1..p.carros) {
            if (p.pessoas.indices.count { p.ultimas[it] && p.travas[it] == c } > 1) {
                throw ProblemaInvalido("O carro $c tem duas paradas travadas como última. Ele só pode terminar numa.")
            }
        }
        validarPosicoes(p)
        if (acharDivisao(p.pessoas, p.carros, p.lotacao, p.travas, p.ultimas, p.posicoes) == null) {
            val comTravas = p.travas.any { it > 0 } || nUltimas > 0 || p.temPosicoes
            throw ProblemaInvalido(
                "Não dá para dividir em ${p.carros} ${if (p.carros == 1) "carro" else "carros"} sem separar quem está junto. Aumente os carros ou os lugares" +
                    if (comTravas) ", ou solte alguma trava." else ".",
            )
        }
    }

    /** Os conflitos mais comuns das travas de posição, cada um com a sua explicação. */
    private fun validarPosicoes(p: Problema) {
        val n = p.n
        // o carro mais comprido possível: os outros precisam de pelo menos uma parada cada
        val maior = n - p.carros + 1
        for (i in 0 until n) if (p.posicoes[i] > maior) throw ProblemaInvalido(
            "A parada ${p.nome(i)} está travada na posição ${p.posicoes[i]}, mas " +
                (if (p.carros == 1) "a lista tem só $n ${if (n == 1) "parada" else "paradas"}." else "com ${p.carros} carros nenhum chega a ${p.posicoes[i]} paradas.") + " Solte essa trava.",
        )
        fun juntas(i: Int, j: Int) = p.carros == 1 || (p.travas[i] > 0 && p.travas[i] == p.travas[j])
        for (i in 0 until n) for (j in 0 until n) {
            if (i == j || !juntas(i, j) || p.posicoes[j] == 0) continue
            if (i < j && p.posicoes[i] == p.posicoes[j]) throw ProblemaInvalido(
                "As paradas ${p.nome(i)} e ${p.nome(j)} estão travadas na mesma posição (${p.posicoes[j]}) do mesmo carro. Solte uma delas.",
            )
            if (p.ultimas[i] && p.posicoes[i] in 1 until p.posicoes[j]) throw ProblemaInvalido(
                "A parada ${p.nome(i)} está travada como última e na posição ${p.posicoes[i]}, mas a parada ${p.nome(j)} está travada na posição ${p.posicoes[j]} do mesmo carro. Solte uma das travas.",
            )
            if (p.carros == 1 && p.ultimas[i] && p.posicoes[j] == n) throw ProblemaInvalido(
                "A parada ${p.nome(i)} está travada como última, e a parada ${p.nome(j)} está travada na posição $n, que é a última. Solte uma das travas.",
            )
        }
        if (p.carros == 1) for (i in 0 until n) if (p.ultimas[i] && p.posicoes[i] in 1 until n) throw ProblemaInvalido(
            "A parada ${p.nome(i)} está travada como última e também na posição ${p.posicoes[i]}, mas a última é a $n. Solte uma das travas.",
        )
    }

    fun validar(p: Problema) {
        validarGrupo(p)
        val n = p.n
        for (i in 0..n) for (j in 0..n) if (p.d[i][j].isInfinite()) throw ProblemaInvalido("Não há caminho de carro entre dois pontos. Ajuste o pino da parada.")
    }

    /**
     * Menor número de carros em que o grupo cabe de verdade. Não basta dividir o total de pessoas pela lotação:
     * três grupos de 3, 3 e 2 pessoas somam 8, mas não cabem em 2 carros de 4, porque quem desce junto vai junto.
     * Conta também as paradas que não podem dividir o carro (travadas em carros diferentes ou como última).
     */
    fun carrosMinimos(
        pessoas: IntArray, lotacao: Int, travas: IntArray = IntArray(pessoas.size), ultimas: BooleanArray = BooleanArray(pessoas.size),
        posicoes: IntArray = IntArray(pessoas.size),
    ): Int {
        val n = pessoas.size
        if (n == 0) return 1
        val base = ((pessoas.sum() + lotacao - 1) / lotacao).coerceIn(1, n)
        if (pessoas.any { it > lotacao }) return base // quem calcula avisa que essa parada não cabe
        // o número do carro travado não importa aqui, só quem fica com quem
        val rotulos = travas.filter { it > 0 }.distinct().sorted()
        val t = IntArray(n) { if (travas[it] > 0) rotulos.indexOf(travas[it]) + 1 else 0 }
        for (k in base..n) if (acharDivisao(pessoas, k, lotacao, t, ultimas, posicoes) != null) return k
        return base
    }

    /** O que um carro já tem, durante a procura de uma divisão. */
    private class Carga {
        var pessoas = 0; var paradas = 0
        var ultima = false; var posUltima = 0
        /** Posições já ocupadas por trava (bit k = posição k). */
        var posicoes = 0L

        /** Quantas paradas o carro precisa ter para as travas dele valerem; -1 se elas se contradizem. */
        fun minimo(): Int {
            val maior = if (posicoes == 0L) 0 else 63 - java.lang.Long.numberOfLeadingZeros(posicoes)
            if (!ultima) return maxOf(1, maior)
            if (posUltima == 0) return maior + 1
            return if (maior > posUltima || paradas > posUltima) -1 else posUltima
        }
        /** Dois carros com a mesma chave são iguais para quem ainda vai entrar. */
        fun chave(): Long = (posicoes shr 1 shl 22) or (minOf(pessoas, 1023).toLong() shl 12) or (paradas.toLong() shl 6) or (if (ultima) posUltima + 1L else 0L)
    }

    /**
     * Uma divisão válida qualquer (o carro 0..k-1 de cada parada), sem olhar distâncias; null se não achar. Cada carro
     * fica com pelo menos uma parada e com quantas as travas de posição e de última dele pedirem.
     */
    internal fun acharDivisao(
        pessoas: IntArray, carros: Int, lotacao: Int, travas: IntArray, ultimas: BooleanArray, posicoes: IntArray = IntArray(pessoas.size),
    ): IntArray? {
        val n = pessoas.size
        if (n < carros || travas.any { it > carros } || ultimas.count { it } > carros) return null
        if (posicoes.any { it > n } || posicoes.filter { it > 0 }.groupBy { it }.any { it.value.size > carros }) return null
        val carro = IntArray(n) { -1 }
        val cargas = Array(carros) { Carga() }
        fun cabe(i: Int, c: Carga) = c.pessoas + pessoas[i] <= lotacao && !(ultimas[i] && c.ultima) &&
            (posicoes[i] == 0 || c.posicoes and (1L shl posicoes[i]) == 0L)
        fun por(i: Int, c: Int) {
            val g = cargas[c]; carro[i] = c
            g.pessoas += pessoas[i]; g.paradas++
            if (ultimas[i]) { g.ultima = true; g.posUltima = posicoes[i] }
            if (posicoes[i] > 0) g.posicoes = g.posicoes or (1L shl posicoes[i])
        }
        fun tirar(i: Int) {
            val g = cargas[carro[i]]; carro[i] = -1
            g.pessoas -= pessoas[i]; g.paradas--
            if (ultimas[i]) { g.ultima = false; g.posUltima = 0 }
            if (posicoes[i] > 0) g.posicoes = g.posicoes and (1L shl posicoes[i]).inv()
        }
        /** Ainda dá para completar todos os carros com as [restam] paradas que faltam colocar? */
        fun possivel(restam: Int): Boolean {
            var faltam = 0
            for (g in cargas) {
                val m = g.minimo()
                if (m < 0) return false
                val f = m - g.paradas
                if (f > 0) { if (f > lotacao - g.pessoas) return false; faltam += f }
            }
            return faltam <= restam
        }
        for (i in 0 until n) if (travas[i] > 0) { if (!cabe(i, cargas[travas[i] - 1])) return null; por(i, travas[i] - 1) }
        // os grupos maiores e as paradas com trava primeiro: as tentativas que não dão certo aparecem cedo
        val soltas = (0 until n).filter { carro[it] < 0 }
            .sortedWith(compareByDescending<Int> { pessoas[it] }.thenByDescending { posicoes[it] }.thenByDescending { ultimas[it] })
        if (!possivel(soltas.size)) return null
        var passos = 0
        fun colocar(k: Int): Boolean {
            if (k == soltas.size) return true
            if (++passos > 100_000) return false
            val i = soltas[k]
            val vistos = LongArray(carros); var nv = 0
            for (c in 0 until carros) {
                if (!cabe(i, cargas[c])) continue
                val chave = cargas[c].chave()
                if ((0 until nv).any { vistos[it] == chave }) continue // carro igual a um já tentado
                vistos[nv++] = chave
                por(i, c)
                if (possivel(soltas.size - k - 1) && colocar(k + 1)) return true
                tirar(i)
            }
            return false
        }
        return if (colocar(0)) carro else null
    }

    fun resolver(p: Problema, semente: Long = 1): Resultado {
        validar(p)
        return if (p.n <= LIMITE_EXATO) Resultado(exato(p), true) else Resultado(aproximado(p, semente), false)
    }

    /** Distância de um carro com as paradas nesta ordem, do começo ao fim (com a volta, se houver). */
    fun custo(p: Problema, ordem: List<Int>): Double {
        if (ordem.isEmpty()) return 0.0
        var c = p.custoInicio(ordem.first())
        for (i in 0 until ordem.size - 1) c += p.d[ordem[i] + 1][ordem[i + 1] + 1]
        return c + p.custoFim(ordem.last())
    }

    // ---------------- Exato ----------------

    /** As 3 melhores soluções diferentes (ou menos, se não houver 3). */
    fun exato(p: Problema): List<Solucao> {
        val n = p.n
        val total = 1 shl n
        // Held-Karp com as 3 melhores: hk[(mask*n + j)*3 + r] = custo do r-ésimo melhor caminho que começa o
        // carro, visita mask e termina em j. O número de paradas de mask é a posição de j.
        val pessoasMask = IntArray(total)
        for (mask in 1 until total) { val low = Integer.numberOfTrailingZeros(mask); pessoasMask[mask] = pessoasMask[mask and (mask - 1)] + p.pessoas[low] }
        val hk = FloatArray(total * n * 3) { INF }
        val hkPrevJ = ByteArray(total * n * 3)
        val hkPrevR = ByteArray(total * n * 3)
        var ultimaMask = 0
        for (i in 0 until n) if (p.ultimas[i]) ultimaMask = ultimaMask or (1 shl i)
        for (j in 0 until n) { val e = ((1 shl j) * n + j) * 3; hkPrevJ[e] = -1
            if (p.posicoes[j] <= 1) hk[e] = p.custoInicio(j).toFloat()
        }
        for (mask in 1 until total) {
            if (pessoasMask[mask] >= p.lotacao) continue // carro cheio: ninguém mais entra
            for (j in 0 until n) {
                if (mask and (1 shl j) == 0) continue
                if (ultimaMask and (1 shl j) != 0) continue // a última parada não segue para outra
                val base = (mask * n + j) * 3
                if (hk[base] == INF) continue
                for (k in 0 until n) {
                    if (mask and (1 shl k) != 0) continue
                    if (p.posicoes[k] != 0 && p.posicoes[k] != Integer.bitCount(mask) + 1) continue // travada em outra posição
                    val nm = mask or (1 shl k)
                    if (pessoasMask[nm] > p.lotacao) continue // não cabe num carro: esse grupo nunca é usado
                    val dest = (nm * n + k) * 3
                    val djk = p.d[j + 1][k + 1].toFloat()
                    for (r in 0 until 3) {
                        val v = hk[base + r]
                        if (v == INF) break
                        val c = v + djk
                        if (c >= hk[dest + 2]) break
                        inserir3(hk, hkPrevJ, hkPrevR, dest, c, j, r)
                    }
                }
            }
        }
        // melhor caminho de cada subconjunto: top-3 entre os finais
        val pc = FloatArray(total * 3) { INF }
        val pcJ = ByteArray(total * 3); val pcR = ByteArray(total * 3)
        for (mask in 1 until total) {
            val b = mask * 3
            val u = mask and ultimaMask
            if (Integer.bitCount(u) > 1) continue // duas "últimas" no mesmo carro: impossível
            for (j in 0 until n) {
                if (mask and (1 shl j) == 0) continue
                if (u != 0 && u != (1 shl j)) continue // com uma "última" no grupo, o caminho termina nela
                val fim = p.custoFim(j).toFloat()
                for (r in 0 until 3) {
                    val v = hk[(mask * n + j) * 3 + r] + fim
                    if (v == INF || v >= pc[b + 2]) break
                    inserir3(pc, pcJ, pcR, b, v, j, r)
                }
            }
        }

        // grupos válidos: lotação e travas (as paradas travadas no mesmo carro ficam juntas, e carros
        // diferentes não se misturam)
        val travaMask = IntArray(p.carros + 1)
        for (i in 0 until n) if (p.travas[i] > 0) travaMask[p.travas[i]] = travaMask[p.travas[i]] or (1 shl i)
        val valido = BooleanArray(total) { mask ->
            if (mask == 0 || pessoasMask[mask] > p.lotacao) return@BooleanArray false
            if (Integer.bitCount(mask and ultimaMask) > 1) return@BooleanArray false
            var labels = 0
            for (c in 1..p.carros) {
                val t = travaMask[c]
                if (t == 0) continue
                val x = mask and t
                if (x != 0) { if (x != t) return@BooleanArray false; labels++ }
            }
            labels <= 1
        }

        // Divisão em k grupos: f[c][mask] = top-3 de dividir mask em c grupos válidos (o grupo que tem a
        // menor parada de mask é escolhido primeiro, para não contar a mesma divisão duas vezes).
        val k = p.carros
        val f = Array(k + 1) { FloatArray(total * 3) { INF } }
        val fG = Array(k + 1) { IntArray(total * 3) }
        val fRg = Array(k + 1) { ByteArray(total * 3) }
        val fRr = Array(k + 1) { ByteArray(total * 3) }
        for (mask in 1 until total) if (valido[mask]) for (r in 0 until 3) {
            f[1][mask * 3 + r] = pc[mask * 3 + r]; fG[1][mask * 3 + r] = mask; fRg[1][mask * 3 + r] = r.toByte()
        }
        for (c in 2..k) {
            val fc = f[c]; val fa = f[c - 1]
            // Só interessa dividir tudo em k grupos. O grupo escolhido por último em cada nível leva a menor parada,
            // então os níveis intermediários nunca têm a parada 0, e o nível k só precisa do conjunto completo.
            val masks = if (c == k) (total - 1)..(total - 1) else 2 until total step 2
            for (mask in masks) {
                val bits = Integer.bitCount(mask)
                if (bits < c || bits > n - (k - c)) continue
                val low = mask and -mask
                val resto = mask xor low
                val b = mask * 3
                // g = low + submáscara de resto
                var sub = resto
                while (true) {
                    val g = sub or low
                    val r2 = mask xor g
                    if (r2 != 0 && valido[g] && fa[r2 * 3] != INF) {
                        for (rg in 0 until 3) {
                            val vg = pc[g * 3 + rg]
                            if (vg == INF || vg + fa[r2 * 3] >= fc[b + 2]) break
                            for (rr in 0 until 3) {
                                val v = vg + fa[r2 * 3 + rr]
                                if (fa[r2 * 3 + rr] == INF || v >= fc[b + 2]) break
                                inserirDivisao(fc, fG[c], fRg[c], fRr[c], b, v, g, rg, rr)
                            }
                        }
                    }
                    if (sub == 0) break
                    sub = (sub - 1) and resto
                }
            }
        }

        val tudo = total - 1
        val solucoes = ArrayList<Solucao>()
        for (r in 0 until 3) {
            if (f[k][tudo * 3 + r] == INF) break
            // desmonta a divisão
            val grupos = ArrayList<List<Int>>()
            var mask = tudo; var c = k; var rank = r
            while (c >= 1) {
                val e = mask * 3 + rank
                val g = fG[c][e]; val rg = fRg[c][e].toInt(); val rr = fRr[c][e].toInt()
                grupos.add(caminhoHk(n, g, pcJ[g * 3 + rg].toInt(), pcR[g * 3 + rg].toInt(), hkPrevJ, hkPrevR))
                mask = mask xor g; c--; rank = rr
            }
            solucoes.add(montar(p, grupos))
        }
        if (solucoes.isEmpty()) throw ProblemaInvalido("Não há como dividir as paradas com essa lotação e essas travas.")
        return solucoes
    }

    private fun caminhoHk(n: Int, mask0: Int, j0: Int, r0: Int, prevJ: ByteArray, prevR: ByteArray): List<Int> {
        val ordem = ArrayList<Int>()
        var mask = mask0; var j = j0; var r = r0
        while (j >= 0) {
            ordem.add(j)
            val e = (mask * n + j) * 3 + r
            val pj = prevJ[e].toInt(); val pr = prevR[e].toInt()
            mask = mask xor (1 shl j); j = pj; r = pr
        }
        ordem.reverse()
        return ordem
    }

    /** Insere (v, a, b) entre os 3 menores em arr[base..base+2], mantendo a ordem. */
    private fun inserir3(arr: FloatArray, pa: ByteArray, pb: ByteArray, base: Int, v: Float, a: Int, b: Int) {
        var i = 2
        if (v >= arr[base + 2]) return
        while (i > 0 && arr[base + i - 1] > v) {
            arr[base + i] = arr[base + i - 1]; pa[base + i] = pa[base + i - 1]; pb[base + i] = pb[base + i - 1]; i--
        }
        arr[base + i] = v; pa[base + i] = a.toByte(); pb[base + i] = b.toByte()
    }

    private fun inserirDivisao(arr: FloatArray, g: IntArray, rg: ByteArray, rr: ByteArray, base: Int, v: Float, gv: Int, rgv: Int, rrv: Int) {
        var i = 2
        while (i > 0 && arr[base + i - 1] > v) {
            arr[base + i] = arr[base + i - 1]; g[base + i] = g[base + i - 1]; rg[base + i] = rg[base + i - 1]; rr[base + i] = rr[base + i - 1]; i--
        }
        arr[base + i] = v; g[base + i] = gv; rg[base + i] = rgv.toByte(); rr[base + i] = rrv.toByte()
    }

    /** Numera os carros: grupo com parada travada vai no carro da trava; os outros ocupam os números livres. */
    private fun montar(p: Problema, grupos: List<List<Int>>): Solucao {
        val numero = IntArray(grupos.size)
        val usados = HashSet<Int>()
        for ((i, g) in grupos.withIndex()) {
            val t = g.map { p.travas[it] }.firstOrNull { it > 0 }
            if (t != null) { numero[i] = t; usados.add(t) }
        }
        val livres = (1..p.carros).filter { it !in usados }.iterator()
        val ordemLivres = grupos.indices.filter { numero[it] == 0 }.sortedBy { grupos[it].first() }
        for (i in ordemLivres) numero[i] = livres.next()
        val rotas = grupos.indices.map { RotaCarro(numero[it], grupos[it], custo(p, grupos[it])) }.sortedBy { it.carro }
        return Solucao(rotas, rotas.sumOf { it.metros })
    }

    // ---------------- Aproximado (acima de 15 paradas) ----------------

    /**
     * Parte de várias divisões iniciais (vizinho mais próximo, respeitando lotação e travas) e melhora cada uma com
     * trocas dentro do carro e entre carros; depois mexe um pouco na melhor e melhora de novo, várias vezes. Fica com
     * as 3 melhores soluções diferentes. O número de voltas é fixo: a mesma lista dá sempre o mesmo resultado.
     */
    fun aproximado(
        p: Problema, semente: Long = 1,
        // com posições travadas cada tentativa custa bem mais: menos partidas, com o mesmo resultado nos testes
        partidas: Int = if (p.temPosicoes) 3 else 8, voltas: Int = (if (p.temPosicoes) 450 else 900) / maxOf(p.n, 15),
    ): List<Solucao> {
        val rnd = Random(semente)
        val busca: Busca = if (p.temPosicoes) BuscaComPosicoes(p) else BuscaLocal(p)
        val vistas = HashMap<String, Solucao>()
        fun guardar(rotas: List<List<Int>>) {
            val chave = rotas.map { it.joinToString(",") }.sorted().joinToString("|")
            if (chave !in vistas) vistas[chave] = montar(p, rotas.map { it.toList() })
        }
        for (t in 0 until partidas) {
            var atual = (if (p.temPosicoes) null else construir(p, rnd, aleatorio = t > 0)) ?: deDivisao(p) ?: break
            if (p.temPosicoes) { atual = busca.arrumar(atual) ?: break; repeat(t) { busca.perturbar(atual, rnd) } }
            busca.melhorar(atual); guardar(atual)
            var custo = busca.custo(atual)
            repeat(voltas) {
                val outra = atual.map { ArrayList(it) }
                busca.perturbar(outra, rnd)
                busca.melhorar(outra); guardar(outra)
                val c = busca.custo(outra)
                if (c <= custo + 1e-6) { atual = outra; custo = c }
            }
        }
        if (vistas.isEmpty()) throw ProblemaInvalido("Não há como dividir as paradas com essa lotação e essas travas.")
        return vistas.values.sortedBy { it.metros }.take(3)
    }

    /** Quando a construção gulosa se enrola (carros quase cheios), parte de uma divisão que com certeza cabe. */
    private fun deDivisao(p: Problema): List<MutableList<Int>>? {
        val carro = acharDivisao(p.pessoas, p.carros, p.lotacao, p.travas, p.ultimas, p.posicoes) ?: return null
        return List(p.carros) { c -> (0 until p.n).filter { carro[it] == c }.sortedBy { p.ultimas[it] }.toMutableList() }
    }

    private fun construir(p: Problema, rnd: Random, aleatorio: Boolean): List<MutableList<Int>>? {
        val n = p.n; val k = p.carros
        val rotas = List(k) { ArrayList<Int>() }
        val fim = IntArray(k) { -1 } // parada travada como última de cada carro
        val carga = IntArray(k)
        val livre = BooleanArray(n) { true }
        // travadas primeiro, cada uma no seu carro
        for (i in 0 until n) if (p.travas[i] > 0) {
            val c = p.travas[i] - 1
            if (p.ultimas[i]) fim[c] = i else rotas[c].add(i)
            carga[c] += p.pessoas[i]; livre[i] = false
        }
        // "últimas" sem carro: cada uma num carro que ainda não tem fim
        for (i in 0 until n) if (p.ultimas[i] && livre[i]) {
            val cands = (0 until k).filter { fim[it] < 0 && carga[it] + p.pessoas[i] <= p.lotacao }
            if (cands.isEmpty()) return null
            val c = if (aleatorio) cands[rnd.nextInt(cands.size)] else cands[0]
            fim[c] = i; carga[c] += p.pessoas[i]; livre[i] = false
        }
        var restantes = livre.count { it }
        for (c in 0 until k) {
            val vaziosDepois = (c + 1 until k).count { rotas[it].isEmpty() && fim[it] < 0 }
            while (restantes > vaziosDepois) {
                val ultimo = rotas[c].lastOrNull()?.let { it + 1 } ?: 0
                val cands = (0 until n).filter { livre[it] && carga[c] + p.pessoas[it] <= p.lotacao }
                    .sortedBy { if (p.destino) p.d[it + 1][ultimo] else p.d[ultimo][it + 1] }
                if (cands.isEmpty()) break
                // no último carro, todos os que sobraram
                val escolha = if (aleatorio && cands.size > 1 && rnd.nextInt(3) == 0) cands[1] else cands[0]
                // deixa espaço: se este carro encher demais, os próximos podem ficar sem parada; o limite acima cuida disso
                rotas[c].add(escolha); carga[c] += p.pessoas[escolha]; livre[escolha] = false; restantes--
                if (c < k - 1 && aleatorio && rnd.nextInt(n) == 0) break
            }
        }
        if (restantes > 0) {
            // sobrou alguém: tenta pôr onde couber
            for (i in 0 until n) if (livre[i]) {
                val c = (0 until k).filter { carga[it] + p.pessoas[i] <= p.lotacao }.minByOrNull { carga[it] } ?: return null
                rotas[c].add(i); carga[c] += p.pessoas[i]; livre[i] = false
            }
        }
        for (c in 0 until k) if (fim[c] >= 0) rotas[c].add(fim[c])
        if (rotas.any { it.isEmpty() }) return null
        if (p.destino) rotas.forEach { it.reverse() } // montado do destino para trás
        return rotas
    }
}

/** O que a aproximação precisa de uma busca local; as rotas são mudadas no lugar e continuam válidas. */
internal interface Busca {
    fun custo(rotas: List<List<Int>>): Double
    fun melhorar(rotas: List<MutableList<Int>>)
    fun perturbar(rotas: List<MutableList<Int>>, rnd: Random)
    /** Põe cada parada com trava no lugar dela; null se algum carro não comporta as suas travas. */
    fun arrumar(rotas: List<MutableList<Int>>): List<MutableList<Int>>? = rotas
}

/**
 * Busca local da aproximação. Cada troca é avaliada só pelas ligações que mudam (a matriz é assimétrica, então o
 * sentido conta). Regras: lotação, travas de carro, "última" no fim e nenhum carro vazio.
 */
private class BuscaLocal(private val p: Problema) : Busca {
    private val n = p.n
    private val fim = n + 1

    /** custo[a][b] com 0 = ponto fixo, i + 1 = parada i e n + 1 = fim do caminho (a volta ou o destino, se houver). */
    private val e = Array(n + 2) { a ->
        DoubleArray(n + 2) { b ->
            when {
                a == fim -> 0.0
                b == fim -> if (a == 0) 0.0 else p.custoFim(a - 1)
                a > 0 && p.ultimas[a - 1] -> PROIBIDO // a "última" não segue para outra parada
                a == 0 && b > 0 -> p.custoInicio(b - 1)
                else -> p.d[a][b]
            }
        }
    }

    private fun no(r: List<Int>, i: Int) = if (i < 0) 0 else if (i >= r.size) fim else r[i] + 1
    private fun carga(r: List<Int>) = r.sumOf { p.pessoas[it] }
    override fun custo(rotas: List<List<Int>>) = rotas.sumOf { r -> (0..r.size).sumOf { e[no(r, it - 1)][no(r, it)] } }

    /** Aplica a melhor troca de cada tipo até nenhuma ajudar. */
    override fun melhorar(rotas: List<MutableList<Int>>) {
        var voltas = 0
        do {
            var mudou = false
            for (r in rotas) while (inverter(r)) mudou = true
            while (mover(rotas)) mudou = true
            while (trocar(rotas)) mudou = true
            while (trocarFinais(rotas)) mudou = true
        } while (mudou && ++voltas < 100)
    }

    /** Inverte um trecho do carro (2-opt). */
    private fun inverter(r: MutableList<Int>): Boolean {
        var melhor = -GANHO; var mi = -1; var mj = -1
        for (i in 0 until r.size - 1) {
            var ida = 0.0; var volta = 0.0
            for (j in i + 1 until r.size) {
                ida += e[r[j - 1] + 1][r[j] + 1]; volta += e[r[j] + 1][r[j - 1] + 1]
                val g = e[no(r, i - 1)][r[j] + 1] + volta + e[r[i] + 1][no(r, j + 1)] -
                    e[no(r, i - 1)][r[i] + 1] - ida - e[r[j] + 1][no(r, j + 1)]
                if (g < melhor) { melhor = g; mi = i; mj = j }
            }
        }
        if (mi < 0) return false
        r.subList(mi, mj + 1).reverse()
        return true
    }

    /** Leva um bloco de 1 a 3 paradas para outro lugar, no mesmo carro ou em outro. */
    private fun mover(rotas: List<MutableList<Int>>): Boolean {
        var melhor = -GANHO; var ma = -1; var mi = 0; var mt = 0; var mb = 0; var mpos = 0
        val cargas = IntArray(rotas.size) { carga(rotas[it]) }
        for (a in rotas.indices) {
            val ra = rotas[a]
            for (i in ra.indices) {
                var pessoas = 0; var travado = false
                for (t in 1..minOf(3, ra.size - i)) {
                    pessoas += p.pessoas[ra[i + t - 1]]; travado = travado || p.travas[ra[i + t - 1]] > 0
                    val prim = ra[i] + 1; val ult = ra[i + t - 1] + 1
                    val tira = e[no(ra, i - 1)][no(ra, i + t)] - e[no(ra, i - 1)][prim] - e[ult][no(ra, i + t)]
                    for (b in rotas.indices) {
                        if (a != b && (travado || t == ra.size || cargas[b] + pessoas > p.lotacao)) continue
                        val rb = rotas[b]
                        for (pos in 0..rb.size) {
                            if (a == b && pos in i..i + t) continue
                            val g = tira + e[no(rb, pos - 1)][prim] + e[ult][no(rb, pos)] - e[no(rb, pos - 1)][no(rb, pos)]
                            if (g < melhor) { melhor = g; ma = a; mi = i; mt = t; mb = b; mpos = pos }
                        }
                    }
                }
            }
        }
        if (ma < 0) return false
        val bloco = ArrayList(rotas[ma].subList(mi, mi + mt))
        rotas[ma].subList(mi, mi + mt).clear()
        rotas[mb].addAll(if (ma == mb && mpos > mi) mpos - mt else mpos, bloco)
        return true
    }

    /** Troca blocos de 1 ou 2 paradas entre dois carros: é o que resolve quando os carros estão cheios. */
    private fun trocar(rotas: List<MutableList<Int>>): Boolean {
        var melhor = -GANHO; var ma = -1; var mi = 0; var mta = 0; var mb = 0; var mj = 0; var mtb = 0
        val cargas = IntArray(rotas.size) { carga(rotas[it]) }
        for (a in rotas.indices) for (b in a + 1 until rotas.size) {
            val ra = rotas[a]; val rb = rotas[b]
            for (i in ra.indices) for (ta in 1..minOf(2, ra.size - i)) {
                if ((i until i + ta).any { p.travas[ra[it]] > 0 }) continue
                val pa = (i until i + ta).sumOf { p.pessoas[ra[it]] }
                val a0 = no(ra, i - 1); val a1 = ra[i] + 1; val a2 = ra[i + ta - 1] + 1; val a3 = no(ra, i + ta)
                for (j in rb.indices) for (tb in 1..minOf(2, rb.size - j)) {
                    if (p.travas[rb[j]] > 0 || p.travas[rb[j + tb - 1]] > 0) continue
                    val pb = p.pessoas[rb[j]] + if (tb == 2) p.pessoas[rb[j + 1]] else 0
                    if (cargas[a] - pa + pb > p.lotacao || cargas[b] - pb + pa > p.lotacao) continue
                    val b0 = no(rb, j - 1); val b1 = rb[j] + 1; val b2 = rb[j + tb - 1] + 1; val b3 = no(rb, j + tb)
                    val g = e[a0][b1] + e[b2][a3] + e[b0][a1] + e[a2][b3] - e[a0][a1] - e[a2][a3] - e[b0][b1] - e[b2][b3]
                    if (g < melhor) { melhor = g; ma = a; mi = i; mta = ta; mb = b; mj = j; mtb = tb }
                }
            }
        }
        if (ma < 0) return false
        val sa = rotas[ma].subList(mi, mi + mta); val ba = ArrayList(sa); sa.clear()
        val sb = rotas[mb].subList(mj, mj + mtb); val bb = ArrayList(sb); sb.clear()
        rotas[ma].addAll(mi, bb); rotas[mb].addAll(mj, ba)
        return true
    }

    /** Dois carros trocam o final do caminho a partir de um ponto de cada um. */
    private fun trocarFinais(rotas: List<MutableList<Int>>): Boolean {
        var melhor = -GANHO; var ma = -1; var mi = 0; var mb = 0; var mj = 0
        for (a in rotas.indices) for (b in a + 1 until rotas.size) {
            val ra = rotas[a]; val rb = rotas[b]
            val ta = carga(ra); val tb = carga(rb)
            var pa = 0
            for (i in 0..ra.size) { // ra[0 until i] fica
                if (i > 0) pa += p.pessoas[ra[i - 1]]
                if ((i until ra.size).any { p.travas[ra[it]] > 0 }) continue
                var pb = 0
                for (j in 0..rb.size) {
                    if (j > 0) pb += p.pessoas[rb[j - 1]]
                    if (i + rb.size - j == 0 || j + ra.size - i == 0) continue
                    if (pa + tb - pb > p.lotacao || pb + ta - pa > p.lotacao) continue
                    val g = e[no(ra, i - 1)][no(rb, j)] + e[no(rb, j - 1)][no(ra, i)] - e[no(ra, i - 1)][no(ra, i)] - e[no(rb, j - 1)][no(rb, j)]
                    if (g < melhor && (j until rb.size).none { p.travas[rb[it]] > 0 }) { melhor = g; ma = a; mi = i; mb = b; mj = j }
                }
            }
        }
        if (ma < 0) return false
        val sa = rotas[ma].subList(mi, rotas[ma].size); val fa = ArrayList(sa); sa.clear()
        val sb = rotas[mb].subList(mj, rotas[mb].size); val fb = ArrayList(sb); sb.clear()
        rotas[ma].addAll(fb); rotas[mb].addAll(fa)
        return true
    }

    /** Algumas mudanças ao acaso (sempre válidas), para sair de um ponto em que nenhuma troca simples ajuda. */
    override fun perturbar(rotas: List<MutableList<Int>>, rnd: Random) {
        repeat(2 + rnd.nextInt(3)) {
            val a = rnd.nextInt(rotas.size); val b = rnd.nextInt(rotas.size)
            val ra = rotas[a]; val rb = rotas[b]
            val i = rnd.nextInt(ra.size); val s = ra[i]
            if (p.ultimas[s]) return@repeat
            fun lugar(r: List<Int>) = rnd.nextInt(r.size + if (r.isNotEmpty() && p.ultimas[r.last()]) 0 else 1)
            if (a == b) { ra.removeAt(i); ra.add(if (ra.isEmpty()) 0 else lugar(ra), s); return@repeat }
            if (p.travas[s] > 0) return@repeat
            if (ra.size > 1 && carga(rb) + p.pessoas[s] <= p.lotacao) { ra.removeAt(i); rb.add(lugar(rb), s); return@repeat }
            val j = rnd.nextInt(rb.size); val t = rb[j]
            if (p.travas[t] > 0 || p.ultimas[t]) return@repeat
            if (carga(ra) - p.pessoas[s] + p.pessoas[t] <= p.lotacao && carga(rb) - p.pessoas[t] + p.pessoas[s] <= p.lotacao) { ra[i] = t; rb[j] = s }
        }
    }

    private companion object {
        const val PROIBIDO = 1e12
        const val GANHO = 1e-6
    }
}
