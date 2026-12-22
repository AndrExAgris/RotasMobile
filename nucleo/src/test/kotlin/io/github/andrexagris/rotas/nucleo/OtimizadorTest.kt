package io.github.andrexagris.rotas.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OtimizadorTest {

    // ---------- casos montados à mão ----------

    /** Pontos numa reta: partida em 0, paradas em 1, 2 e 3 km. Ida direta é a melhor ordem. */
    private fun reta(posicoes: List<Double>): Array<DoubleArray> {
        val todos = listOf(0.0) + posicoes
        return Array(todos.size) { i -> DoubleArray(todos.size) { j -> kotlin.math.abs(todos[i] - todos[j]) } }
    }

    @Test
    fun umCarroNaReta() {
        val p = Problema(reta(listOf(3000.0, 1000.0, 2000.0)), intArrayOf(1, 1, 1), carros = 1, lotacao = 4)
        val r = Otimizador.resolver(p)
        assertTrue(r.exato)
        val melhor = r.solucoes[0]
        assertEquals(listOf(1, 2, 0), melhor.rotas[0].paradas)
        assertEquals(3000.0, melhor.metros, 1e-6)
        // alternativas: diferentes e piores ou iguais, em ordem
        assertEquals(3, r.solucoes.size)
        assertTrue(r.solucoes[1].metros >= melhor.metros && r.solucoes[2].metros >= r.solucoes[1].metros)
    }

    @Test
    fun doisLadosDuasViagens() {
        // paradas em lados opostos: com dois carros, cada um vai para um lado
        val p = Problema(reta(listOf(-1000.0, -2000.0, 1000.0, 2000.0)), intArrayOf(1, 1, 1, 1), carros = 2, lotacao = 2)
        val melhor = Otimizador.resolver(p).solucoes[0]
        assertEquals(4000.0, melhor.metros, 1e-6)
        val grupos = melhor.rotas.map { it.paradas }.toSet()
        assertEquals(setOf(listOf(0, 1), listOf(2, 3)), grupos)
    }

    @Test
    fun lotacaoContaAsPessoas() {
        // parada 0 tem 3 pessoas: não cabe com a 1 (2 pessoas) num carro de 4
        val p = Problema(reta(listOf(1000.0, 1100.0, -500.0)), intArrayOf(3, 2, 1), carros = 2, lotacao = 4)
        val melhor = Otimizador.resolver(p).solucoes[0]
        for (r in melhor.rotas) assertTrue(r.paradas.sumOf { p.pessoas[it] } <= 4)
        assertTrue(melhor.rotas.none { 0 in it.paradas && 1 in it.paradas })
    }

    @Test
    fun travaColocaAParadaNoCarroCerto() {
        val d = reta(listOf(-1000.0, -2000.0, 1000.0, 2000.0))
        val livre = Otimizador.resolver(Problema(d, IntArray(4) { 1 }, 2, 4)).solucoes[0]
        val parada1Livre = livre.rotas.first { 1 in it.paradas }
        // trava a parada 1 junto com a 3, no carro 2
        val travas = intArrayOf(0, 2, 0, 2)
        val r = Otimizador.resolver(Problema(d, IntArray(4) { 1 }, 2, 4, travas)).solucoes[0]
        val carro2 = r.rotas.first { it.carro == 2 }
        assertTrue(1 in carro2.paradas && 3 in carro2.paradas)
        assertTrue(r.metros >= livre.metros)
        assertTrue(parada1Livre.paradas.size >= 1)
    }

    @Test(expected = ProblemaInvalido::class)
    fun pessoasDemais() {
        Otimizador.resolver(Problema(reta(listOf(1.0, 2.0)), intArrayOf(3, 3), 1, 4))
    }

    @Test(expected = ProblemaInvalido::class)
    fun maisCarrosQueParadas() {
        Otimizador.resolver(Problema(reta(listOf(1.0, 2.0)), intArrayOf(1, 1), 3, 4))
    }

    // ---------- comparação com força bruta ----------

    private fun matrizAleatoria(n: Int, rnd: Random): Array<DoubleArray> {
        // pontos no plano com custos assimétricos (como mão única): base euclidiana × fator 1..1.6
        val x = DoubleArray(n + 1) { rnd.nextDouble(0.0, 5000.0) }
        val y = DoubleArray(n + 1) { rnd.nextDouble(0.0, 5000.0) }
        return Array(n + 1) { i ->
            DoubleArray(n + 1) { j ->
                if (i == j) 0.0 else kotlin.math.hypot(x[i] - x[j], y[i] - y[j]) * rnd.nextDouble(1.0, 1.6)
            }
        }
    }

    /**
     * Força bruta: todas as ordens das paradas e todas as formas de cortar em k carros; guarda o custo de cada
     * solução diferente (conjunto de rotas) e devolve os 3 menores.
     */
    private fun forcaBruta(p: Problema): List<Double> {
        val n = p.n
        val vistos = HashMap<String, Double>()
        val perm = IntArray(n) { it }
        fun cortes(inicio: Int, restantes: Int, atual: MutableList<List<Int>>) {
            if (restantes == 1) {
                val g = perm.slice(inicio until n)
                if (g.isEmpty()) return
                val grupos = atual + listOf(g)
                if (!valida(p, grupos)) return
                val chave = grupos.map { it.joinToString(",") }.sorted().joinToString("|")
                vistos.getOrPut(chave) { grupos.sumOf { Otimizador.custoRota(p.d, it) } }
                return
            }
            for (fim in inicio + 1..n - restantes + 1) {
                atual.add(perm.slice(inicio until fim)); cortes(fim, restantes - 1, atual); atual.removeAt(atual.lastIndex)
            }
        }
        fun permutar(k: Int) {
            if (k == n) { cortes(0, p.carros, ArrayList()); return }
            for (i in k until n) {
                perm[k] = perm[i].also { perm[i] = perm[k] }
                permutar(k + 1)
                perm[k] = perm[i].also { perm[i] = perm[k] }
            }
        }
        permutar(0)
        return vistos.values.sorted().take(3)
    }

    private fun valida(p: Problema, grupos: List<List<Int>>): Boolean {
        for (g in grupos) {
            if (g.sumOf { p.pessoas[it] } > p.lotacao) return false
            if (g.map { p.travas[it] }.filter { it > 0 }.toSet().size > 1) return false
        }
        for (c in 1..p.carros) {
            val comTrava = grupos.count { g -> g.any { p.travas[it] == c } }
            if (comTrava > 1) return false
        }
        return true
    }

    private fun conferirSolucao(p: Problema, s: Solucao) {
        val todas = s.rotas.flatMap { it.paradas }.sorted()
        assertEquals((0 until p.n).toList(), todas)
        assertEquals(p.carros, s.rotas.size)
        for (r in s.rotas) {
            assertTrue(r.paradas.isNotEmpty())
            assertTrue(r.paradas.sumOf { p.pessoas[it] } <= p.lotacao)
            for (i in r.paradas) if (p.travas[i] > 0) assertEquals(p.travas[i], r.carro)
            assertEquals(Otimizador.custoRota(p.d, r.paradas), r.metros, 1e-6)
        }
        assertEquals(s.rotas.sumOf { it.metros }, s.metros, 1e-6)
    }

    @Test
    fun exatoIgualAForcaBrutaAte8Paradas() {
        val rnd = Random(42)
        var casos = 0
        for (n in 1..8) {
            val repeticoes = if (n <= 6) 12 else 4
            repeat(repeticoes) {
                val d = matrizAleatoria(n, rnd)
                val pessoas = IntArray(n) { 1 + rnd.nextInt(3) }
                val carros = 1 + rnd.nextInt(minOf(n, 3))
                val lotacao = maxOf(pessoas.max(), (pessoas.sum() + carros - 1) / carros + rnd.nextInt(2))
                val travas = IntArray(n) { if (rnd.nextInt(5) == 0) 1 + rnd.nextInt(carros) else 0 }
                val p = Problema(d, pessoas, carros, lotacao, travas)
                val esperado = forcaBruta(p)
                val r = try { Otimizador.resolver(p) } catch (e: ProblemaInvalido) {
                    // só pode recusar se a força bruta também não achou solução
                    assertTrue("recusou um caso que tem solução: ${e.message}", esperado.isEmpty())
                    return@repeat
                }
                assertTrue(r.exato)
                val obtido = r.solucoes.map { it.metros }
                assertEquals("n=$n carros=$carros lotação=$lotacao pessoas=${pessoas.toList()} travas=${travas.toList()}", esperado.size, obtido.size)
                for (i in esperado.indices) assertEquals("alternativa ${i + 1} (n=$n)", esperado[i], obtido[i], 0.05)
                r.solucoes.forEach { conferirSolucao(p, it) }
                casos++
            }
        }
        assertTrue("poucos casos válidos: $casos", casos > 40)
    }

    @Test
    fun modoEntregaUmCarroSemLimite() {
        val rnd = Random(7)
        val n = 8
        val p = Problema(matrizAleatoria(n, rnd), IntArray(n) { 1 }, 1, Int.MAX_VALUE)
        val esperado = forcaBruta(p)
        val obtido = Otimizador.resolver(p).solucoes.map { it.metros }
        for (i in esperado.indices) assertEquals(esperado[i], obtido[i], 0.05)
    }

    @Test
    fun aproximadoValidoEPertoDoExato() {
        val rnd = Random(3)
        // até 12 paradas dá para comparar com o exato
        repeat(6) {
            val n = 12
            val d = matrizAleatoria(n, rnd)
            val p = Problema(d, IntArray(n) { 1 }, 3, 4)
            val exato = Otimizador.exato(p)[0].metros
            val aprox = Otimizador.aproximado(p)
            aprox.forEach { conferirSolucao(p, it) }
            assertTrue(aprox[0].metros >= exato - 1e-6)
            assertTrue("aproximação ${aprox[0].metros} muito longe do exato $exato", aprox[0].metros <= exato * 1.15)
        }
    }

    @Test
    fun acimaDe15UsaAproximacaoEAvisa() {
        val rnd = Random(5)
        val n = 25
        val p = Problema(matrizAleatoria(n, rnd), IntArray(n) { 1 }, 7, 4, IntArray(n).also { it[3] = 2 })
        val r = Otimizador.resolver(p)
        assertTrue(!r.exato)
        assertTrue(r.solucoes.isNotEmpty())
        r.solucoes.forEach { conferirSolucao(p, it) }
    }

    @Test
    fun quinzeParadasExatoRapido() {
        val rnd = Random(11)
        val n = 15
        val p = Problema(matrizAleatoria(n, rnd), IntArray(n) { 1 }, 4, 4)
        val t0 = System.nanoTime()
        val r = Otimizador.resolver(p)
        val ms = (System.nanoTime() - t0) / 1e6
        println("15 paradas, 4 carros: ${"%.0f".format(ms)} ms")
        assertTrue(r.exato)
        r.solucoes.forEach { conferirSolucao(p, it) }
    }
}
