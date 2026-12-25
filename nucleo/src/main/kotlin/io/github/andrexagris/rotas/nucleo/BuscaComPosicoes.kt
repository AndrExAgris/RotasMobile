package io.github.andrexagris.rotas.nucleo

import kotlin.random.Random

/**
 * Busca local para quando há paradas travadas numa posição. Tirar ou pôr uma parada empurra as seguintes, então as
 * trocas são feitas só na sequência das paradas livres e, a cada tentativa, o carro é remontado com as travadas nos
 * seus lugares. Custa mais por tentativa do que [BuscaLocal], mas nunca sai de uma ordem válida.
 */
internal class BuscaComPosicoes(private val p: Problema) : Busca {

    private fun livre(i: Int) = p.posicoes[i] == 0 && !p.ultimas[i]
    private fun carga(r: List<Int>) = r.sumOf { p.pessoas[it] }
    override fun custo(rotas: List<List<Int>>) = rotas.sumOf { Otimizador.custo(p, it) }

    /** O carro com as [livres] nesta ordem e as [presas] nos seus lugares; null se as travas não cabem nele. */
    private fun montar(livres: List<Int>, presas: List<Int>): List<Int>? {
        if (presas.isEmpty()) return livres
        val m = livres.size + presas.size
        val r = IntArray(m) { -1 }
        for (i in presas) {
            val k = if (p.posicoes[i] > 0) p.posicoes[i] - 1 else m - 1
            if (k >= m || r[k] >= 0 || (p.ultimas[i] && k != m - 1)) return null
            r[k] = i
        }
        var j = 0
        for (k in 0 until m) if (r[k] < 0) r[k] = livres[j++]
        return r.asList()
    }

    private fun custoDe(livres: List<Int>, presas: List<Int>) = montar(livres, presas)?.let { Otimizador.custo(p, it) } ?: Double.POSITIVE_INFINITY

    override fun arrumar(rotas: List<MutableList<Int>>): List<MutableList<Int>>? =
        rotas.map { r -> (montar(r.filter(::livre), r.filter { !livre(it) }) ?: return null).toMutableList() }

    private fun gravar(r: MutableList<Int>, novo: List<Int>) { val c = novo.toList(); r.clear(); r.addAll(c) }

    override fun melhorar(rotas: List<MutableList<Int>>) {
        var voltas = 0
        while (voltas++ < 200) if (!dentroDoCarro(rotas) && !levar(rotas) && !trocar(rotas)) return
    }

    /** Dentro de cada carro: inverter um trecho das livres, mudar um bloco de lugar ou trocar duas de lugar. */
    private fun dentroDoCarro(rotas: List<MutableList<Int>>): Boolean {
        var mudou = false
        for (r in rotas) {
            val livres = r.filter(::livre); val presas = r.filter { !livre(it) }
            var melhor = Otimizador.custo(p, r) - GANHO; var achado: List<Int>? = null
            fun tentar(nova: List<Int>) {
                val m = montar(nova, presas) ?: return
                val c = Otimizador.custo(p, m)
                if (c < melhor) { melhor = c; achado = m }
            }
            for (i in livres.indices) for (j in i + 1 until livres.size) {
                tentar(livres.toMutableList().also { it.subList(i, j + 1).reverse() })
                if (j > i + 1) tentar(livres.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t })
            }
            for (i in livres.indices) for (t in 1..minOf(3, livres.size - i)) {
                val resto = livres.subList(0, i) + livres.subList(i + t, livres.size); val bloco = livres.subList(i, i + t)
                for (pos in 0..resto.size) if (pos != i) tentar(resto.subList(0, pos) + bloco + resto.subList(pos, resto.size))
            }
            achado?.let { gravar(r, it); mudou = true }
        }
        return mudou
    }

    /** O melhor lugar para [i] no carro (que já não a tem): custo e a ordem completa. */
    private fun encaixar(livres: List<Int>, presas: List<Int>, i: Int): Pair<Double, List<Int>>? {
        if (!livre(i)) return montar(livres, presas + i)?.let { Otimizador.custo(p, it) to it }
        var melhor = Double.POSITIVE_INFINITY; var pos = -1
        for (k in 0..livres.size) {
            val c = custoDe(livres.subList(0, k) + i + livres.subList(k, livres.size), presas)
            if (c < melhor) { melhor = c; pos = k }
        }
        return if (pos < 0) null else melhor to montar(livres.subList(0, pos) + i + livres.subList(pos, livres.size), presas)!!
    }

    /** Leva uma parada para outro carro, no melhor lugar dele. */
    private fun levar(rotas: List<MutableList<Int>>): Boolean {
        var melhor = -GANHO; var a = -1; var b = -1; var ra: List<Int> = emptyList(); var rb: List<Int> = emptyList()
        val cargas = rotas.map { carga(it) }; val custos = rotas.map { Otimizador.custo(p, it) }
        for (x in rotas.indices) if (rotas[x].size > 1) for (i in rotas[x]) {
            if (p.travas[i] > 0) continue
            val sem = rotas[x].filter { it != i }
            val nx = montar(sem.filter(::livre), sem.filter { !livre(it) }) ?: continue
            val ganho = Otimizador.custo(p, nx) - custos[x]
            for (y in rotas.indices) {
                if (x == y || cargas[y] + p.pessoas[i] > p.lotacao) continue
                val (c, ny) = encaixar(rotas[y].filter(::livre), rotas[y].filter { !livre(it) }, i) ?: continue
                val g = ganho + c - custos[y]
                if (g < melhor) { melhor = g; a = x; b = y; ra = nx; rb = ny }
            }
        }
        if (a < 0) return false
        gravar(rotas[a], ra); gravar(rotas[b], rb)
        return true
    }

    /** Troca uma parada de um carro com uma de outro, cada uma no melhor lugar: resolve quando os carros estão cheios. */
    private fun trocar(rotas: List<MutableList<Int>>): Boolean {
        val cargas = rotas.map { carga(it) }
        for (x in rotas.indices) for (y in x + 1 until rotas.size) {
            val antes = Otimizador.custo(p, rotas[x]) + Otimizador.custo(p, rotas[y])
            for (i in rotas[x]) for (j in rotas[y]) {
                if (p.travas[i] > 0 || p.travas[j] > 0) continue
                val dif = p.pessoas[j] - p.pessoas[i]
                if (cargas[x] + dif > p.lotacao || cargas[y] - dif > p.lotacao) continue
                val sx = rotas[x].filter { it != i }; val sy = rotas[y].filter { it != j }
                val (cx, nx) = encaixar(sx.filter(::livre), sx.filter { !livre(it) }, j) ?: continue
                val (cy, ny) = encaixar(sy.filter(::livre), sy.filter { !livre(it) }, i) ?: continue
                if (cx + cy < antes - GANHO) { gravar(rotas[x], nx); gravar(rotas[y], ny); return true }
            }
        }
        return false
    }

    /** Algumas mudanças ao acaso, sempre válidas, para sair de um ponto em que nenhuma troca simples ajuda. */
    override fun perturbar(rotas: List<MutableList<Int>>, rnd: Random) {
        repeat(2 + rnd.nextInt(3)) {
            val a = rotas[rnd.nextInt(rotas.size)]; val b = rotas[rnd.nextInt(rotas.size)]
            val i = a[rnd.nextInt(a.size)]
            if (a === b) {
                val livres = a.filter(::livre).toMutableList(); val presas = a.filter { !livre(it) }
                if (!livre(i)) return@repeat
                livres.remove(i); livres.add(rnd.nextInt(livres.size + 1), i)
                gravar(a, montar(livres, presas) ?: return@repeat)
                return@repeat
            }
            if (p.travas[i] > 0) return@repeat
            fun com(r: List<Int>, sai: Int?, entra: Int?): List<Int>? {
                val resto = r.filter { it != sai } + listOfNotNull(entra)
                return montar(resto.filter(::livre), resto.filter { !livre(it) })
            }
            if (a.size > 1 && carga(b) + p.pessoas[i] <= p.lotacao) {
                val na = com(a, i, null); val nb = com(b, null, i)
                if (na != null && nb != null) { gravar(a, na); gravar(b, nb); return@repeat }
            }
            val j = b[rnd.nextInt(b.size)]
            if (p.travas[j] > 0 || carga(a) - p.pessoas[i] + p.pessoas[j] > p.lotacao || carga(b) - p.pessoas[j] + p.pessoas[i] > p.lotacao) return@repeat
            val na = com(a, i, j) ?: return@repeat; val nb = com(b, j, i) ?: return@repeat
            gravar(a, na); gravar(b, nb)
        }
    }

    private companion object { const val GANHO = 1e-6 }
}
