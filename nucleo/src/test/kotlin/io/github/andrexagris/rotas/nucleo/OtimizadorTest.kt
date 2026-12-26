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

    // ---------- número de carros ----------

    @Test
    fun carrosMinimosContaOsGruposInteiros() {
        assertEquals(1, Otimizador.carrosMinimos(IntArray(0), 4))
        assertEquals(2, Otimizador.carrosMinimos(intArrayOf(1, 1, 1, 1, 1), 4))
        // 3 + 3 + 2 = 8 pessoas, mas nenhum par cabe junto num carro de 4
        assertEquals(3, Otimizador.carrosMinimos(intArrayOf(3, 3, 2), 4))
        assertEquals(2, Otimizador.carrosMinimos(intArrayOf(3, 1, 2, 2), 4))
        // travadas em carros diferentes, ou duas últimas: não dividem o carro
        assertEquals(2, Otimizador.carrosMinimos(intArrayOf(1, 1), 4, travas = intArrayOf(1, 2)))
        assertEquals(2, Otimizador.carrosMinimos(intArrayOf(1, 1, 1), 4, ultimas = booleanArrayOf(true, true, false)))
    }

    @Test
    fun carrosMinimosIgualAForcaBruta() {
        val rnd = Random(21)
        repeat(150) {
            val n = 1 + rnd.nextInt(6)
            val lotacao = 2 + rnd.nextInt(5)
            val pessoas = IntArray(n) { 1 + rnd.nextInt(lotacao) }
            val ultimas = BooleanArray(n) { rnd.nextInt(4) == 0 }
            val travas = IntArray(n) { if (rnd.nextInt(4) == 0) 1 + rnd.nextInt(2) else 0 }
            if ((1..2).any { c -> (0 until n).filter { travas[it] == c }.let { g -> g.sumOf { pessoas[it] } > lotacao || g.count { ultimas[it] } > 1 } }) return@repeat
            // todas as formas de separar as paradas em grupos
            var melhor = Int.MAX_VALUE
            val grupo = IntArray(n)
            fun separar(i: Int, usados: Int) {
                if (i == n) {
                    val grupos = (0 until usados).map { g -> (0 until n).filter { grupo[it] == g } }
                    val ok = grupos.all { g -> g.sumOf { pessoas[it] } <= lotacao && g.count { ultimas[it] } <= 1 && g.map { travas[it] }.filter { it > 0 }.toSet().size <= 1 } &&
                        (1..2).all { c -> grupos.count { g -> g.any { travas[it] == c } } <= 1 }
                    if (ok) melhor = minOf(melhor, usados)
                    return
                }
                for (g in 0..usados) { grupo[i] = g; separar(i + 1, maxOf(usados, g + 1)) }
            }
            separar(0, 0)
            assertEquals("pessoas=${pessoas.toList()} lotação=$lotacao travas=${travas.toList()} últimas=${ultimas.toList()}", melhor, Otimizador.carrosMinimos(pessoas, lotacao, travas, ultimas))
        }
    }

    // ---------- mesmo destino ----------

    @Test
    fun mesmoDestinoNaReta() {
        // destino em 0, embarques em 3, 1 e 2 km: o carro começa no mais longe e vem vindo
        val p = Problema(reta(listOf(3000.0, 1000.0, 2000.0)), intArrayOf(1, 1, 1), 1, 4, destino = true)
        val melhor = Otimizador.resolver(p).solucoes[0]
        assertEquals(listOf(0, 2, 1), melhor.rotas[0].paradas)
        assertEquals(3000.0, melhor.metros, 1e-6)
    }

    @Test
    fun mesmoDestinoRespeitaADirecao() {
        // mão única: de A para B é perto, de B para A é longe. Indo para o destino, A antes de B.
        // índices: 0 = destino, 1 = A, 2 = B
        val d = arrayOf(
            doubleArrayOf(0.0, 500.0, 500.0),
            doubleArrayOf(500.0, 0.0, 100.0),   // A → B = 100
            doubleArrayOf(500.0, 900.0, 0.0),   // B → A = 900
        )
        val p = Problema(d, intArrayOf(1, 1), 1, 4, destino = true)
        val melhor = Otimizador.resolver(p).solucoes[0]
        assertEquals(listOf(0, 1), melhor.rotas[0].paradas) // A, B, destino
        assertEquals(600.0, melhor.metros, 1e-6)
        // na mesma matriz, saindo de 0, a ordem continua A, B (0 → A → B = 600; 0 → B → A = 1400)
        assertEquals(listOf(0, 1), Otimizador.resolver(Problema(d, intArrayOf(1, 1), 1, 4)).solucoes[0].rotas[0].paradas)
    }

    @Test
    fun mesmoDestinoDoisCarros() {
        val p = Problema(reta(listOf(-1000.0, -2000.0, 1000.0, 2000.0)), IntArray(4) { 1 }, 2, 2, destino = true)
        val melhor = Otimizador.resolver(p).solucoes[0]
        assertEquals(4000.0, melhor.metros, 1e-6)
        assertEquals(setOf(listOf(1, 0), listOf(3, 2)), melhor.rotas.map { it.paradas }.toSet())
    }

    // ---------- trava como última parada ----------

    @Test
    fun ultimaParadaFicaNoFim() {
        // paradas em 1, 2 e 3 km; a de 2 km tem que ser a última: 0 → 1 → 3 → 2 = 4000
        val p = Problema(reta(listOf(1000.0, 2000.0, 3000.0)), intArrayOf(1, 1, 1), 1, 4, ultimas = booleanArrayOf(false, true, false))
        val melhor = Otimizador.resolver(p).solucoes[0]
        assertEquals(listOf(0, 2, 1), melhor.rotas[0].paradas)
        assertEquals(4000.0, melhor.metros, 1e-6)
    }

    @Test
    fun ultimaEJuntoComTravaNoCarro() {
        // a parada 0 (-1 km) é a última do carro 2; a 1 (-2 km) vai no carro 2 também
        val d = reta(listOf(-1000.0, -2000.0, 1000.0, 2000.0))
        val p = Problema(d, IntArray(4) { 1 }, 2, 4, travas = intArrayOf(2, 2, 0, 0), ultimas = booleanArrayOf(true, false, false, false))
        val melhor = Otimizador.resolver(p).solucoes[0]
        val carro2 = melhor.rotas.first { it.carro == 2 }
        assertEquals(listOf(1, 0), carro2.paradas)
        assertEquals(3000.0 + 2000.0, melhor.metros, 1e-6)
    }

    @Test(expected = ProblemaInvalido::class)
    fun duasUltimasNumCarroSo() {
        Otimizador.resolver(Problema(reta(listOf(1.0, 2.0)), intArrayOf(1, 1), 1, 4, ultimas = booleanArrayOf(true, true)))
    }

    @Test
    fun aproximadoComUltimasEDestino() {
        val rnd = Random(9)
        val n = 22
        val ultimas = BooleanArray(n).also { it[2] = true; it[7] = true }
        val travas = IntArray(n).also { it[7] = 3; it[10] = 3 }
        val p = Problema(matrizAleatoria(n, rnd), IntArray(n) { 1 }, 6, 4, travas, ultimas)
        val r = Otimizador.resolver(p)
        assertTrue(!r.exato)
        r.solucoes.forEach { conferirSolucao(p, it) }
        val pd = Problema(matrizAleatoria(n, rnd), IntArray(n) { 1 }, 6, 4, travas, destino = true)
        Otimizador.resolver(pd).solucoes.forEach { conferirSolucao(pd, it) }
    }

    @Test
    fun aproximadoComUltimasPertoDoExato() {
        val rnd = Random(13)
        repeat(4) {
            val n = 12
            val p = Problema(matrizAleatoria(n, rnd), IntArray(n) { 1 }, 3, 4, ultimas = BooleanArray(n).also { it[1] = true; it[5] = true })
            val exato = Otimizador.exato(p)[0].metros
            val aprox = Otimizador.aproximado(p)
            aprox.forEach { conferirSolucao(p, it) }
            assertTrue(aprox[0].metros >= exato - 1e-6)
            assertTrue("aproximação ${aprox[0].metros} muito longe do exato $exato", aprox[0].metros <= exato * 1.15)
        }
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
                vistos.getOrPut(chave) { grupos.sumOf { Otimizador.custo(p, it) } }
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
            // parada travada como última: no máximo uma por carro, e no fim
            val u = g.filter { p.ultimas[it] }
            if (u.size > 1 || (u.size == 1 && g.last() != u[0])) return false
            if (g.withIndex().any { (k, i) -> p.posicoes[i] != 0 && p.posicoes[i] != k + 1 }) return false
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
            r.paradas.forEachIndexed { k, i -> if (p.posicoes[i] > 0) assertEquals("posição da parada $i", p.posicoes[i], k + 1) }
            for (i in r.paradas) if (p.ultimas[i]) assertEquals("parada $i travada como última", i, r.paradas.last())
            assertEquals(Otimizador.custo(p, r.paradas), r.metros, 1e-6)
        }
        assertEquals(s.rotas.sumOf { it.metros }, s.metros, 1e-6)
    }

    @Test
    fun exatoIgualAForcaBrutaAte8Paradas() = compararComForcaBruta(semente = 42, comUltimas = false, destino = false)

    @Test
    fun ultimaParadaIgualAForcaBrutaAte8Paradas() = compararComForcaBruta(semente = 43, comUltimas = true, destino = false)

    @Test
    fun mesmoDestinoIgualAForcaBrutaAte8Paradas() = compararComForcaBruta(semente = 44, comUltimas = false, destino = true)

    @Test
    fun voltaAPartidaIgualAForcaBrutaAte8Paradas() = compararComForcaBruta(semente = 45, comUltimas = true, destino = false, volta = true)

    @Test
    fun posicaoTravadaIgualAForcaBrutaAte8Paradas() {
        compararComForcaBruta(semente = 46, comUltimas = true, destino = false, comPosicoes = true)
        compararComForcaBruta(semente = 47, comUltimas = false, destino = true, comPosicoes = true)
        compararComForcaBruta(semente = 48, comUltimas = false, destino = false, comPosicoes = true, volta = true)
    }

    private fun compararComForcaBruta(semente: Long, comUltimas: Boolean, destino: Boolean, volta: Boolean = false, comPosicoes: Boolean = false) {
        val rnd = Random(semente)
        var casos = 0
        for (n in 1..8) {
            val repeticoes = if (n <= 6) 12 else 4
            repeat(repeticoes) {
                val d = matrizAleatoria(n, rnd)
                val pessoas = IntArray(n) { 1 + rnd.nextInt(3) }
                val carros = 1 + rnd.nextInt(minOf(n, 3))
                val lotacao = maxOf(pessoas.max(), (pessoas.sum() + carros - 1) / carros + rnd.nextInt(2))
                val travas = IntArray(n) { if (rnd.nextInt(5) == 0) 1 + rnd.nextInt(carros) else 0 }
                val ultimas = BooleanArray(n) { comUltimas && rnd.nextInt(4) == 0 }
                val posicoes = IntArray(n) { if (comPosicoes && rnd.nextInt(3) == 0) 1 + rnd.nextInt(n) else 0 }
                val p = Problema(d, pessoas, carros, lotacao, travas, ultimas, destino, posicoes, volta)
                val esperado = forcaBruta(p)
                val r = try { Otimizador.resolver(p) } catch (e: ProblemaInvalido) {
                    // só pode recusar se a força bruta também não achou solução
                    assertTrue("recusou um caso que tem solução: ${e.message}", esperado.isEmpty())
                    return@repeat
                }
                assertTrue(r.exato)
                val obtido = r.solucoes.map { it.metros }
                assertEquals("n=$n carros=$carros lotação=$lotacao pessoas=${pessoas.toList()} travas=${travas.toList()} últimas=${ultimas.toList()}", esperado.size, obtido.size)
                for (i in esperado.indices) assertEquals("alternativa ${i + 1} (n=$n)", esperado[i], obtido[i], 0.05)
                r.solucoes.forEach { conferirSolucao(p, it) }
                casos++
            }
        }
        assertTrue("poucos casos válidos: $casos", casos > if (comPosicoes) 25 else 40)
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

    /** Distância média da aproximação para o ótimo, em casos em que ainda dá para calcular o exato. */
    @Test
    fun aproximacaoComCarrosCheiosQuaseIgualAoExato() {
        val rnd = Random(77)
        var soma = 0.0; var pior = 0.0; var casos = 0
        for (destino in listOf(false, true)) repeat(12) {
            val n = 12 + rnd.nextInt(3)
            val pessoas = IntArray(n) { if (rnd.nextInt(4) == 0) 2 else 1 }
            val travas = IntArray(n).also { t -> if (it % 3 == 0) { t[0] = 1; t[5] = 2 } }
            val ultimas = BooleanArray(n).also { u -> if (!destino && it % 4 == 0) u[3] = true }
            val carros = Otimizador.carrosMinimos(pessoas, 4, travas, ultimas)
            val p = Problema(matrizAleatoria(n, rnd), pessoas, carros, 4, travas, ultimas)
            val exato = Otimizador.exato(p)[0].metros
            val aprox = Otimizador.aproximado(p)
            aprox.forEach { conferirSolucao(p, it) }
            val dif = aprox[0].metros / exato - 1
            soma += dif; pior = maxOf(pior, dif); casos++
        }
        println("Aproximação com carros cheios: média +${"%.2f".format(100 * soma / casos)}%, pior +${"%.2f".format(100 * pior)}%")
        assertTrue("média longe do ótimo: ${soma / casos}", soma / casos < 0.01)
        assertTrue("pior caso longe do ótimo: $pior", pior < 0.05)
    }

    @Test
    fun aproximadoNoLimiteDeParadas() {
        val rnd = Random(40)
        val n = Otimizador.LIMITE_PARADAS
        for ((carros, lotacao) in listOf(10 to 4, 1 to Int.MAX_VALUE, 6 to 8)) {
            val p = Problema(matrizAleatoria(n, rnd), IntArray(n) { 1 }, carros, lotacao)
            val t0 = System.nanoTime()
            val r = Otimizador.resolver(p)
            println("$n paradas, $carros carros: ${"%.0f".format((System.nanoTime() - t0) / 1e6)} ms, ${Texto.distancia(r.solucoes[0].metros)}")
            r.solucoes.forEach { conferirSolucao(p, it) }
        }
    }

    @Test
    fun aproximadoAchaDivisaoQuandoOsCarrosEnchemJusto() {
        // 6 grupos de 3 e 6 de 1 em 6 carros de 4, mais 2 carros com 2+2: só cabe de um jeito
        val rnd = Random(8)
        val pessoas = intArrayOf(1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 3, 3)
        val p = Problema(matrizAleatoria(16, rnd), pessoas, 8, 4)
        Otimizador.resolver(p).solucoes.forEach { conferirSolucao(p, it) }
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
        val folgado = Problema(p.d, IntArray(n) { 1 }, 5, 20)
        val t1 = System.nanoTime()
        Otimizador.resolver(folgado).solucoes.forEach { conferirSolucao(folgado, it) }
        println("15 paradas, 5 carros com folga: ${"%.0f".format((System.nanoTime() - t1) / 1e6)} ms")
        assertTrue(r.exato)
        r.solucoes.forEach { conferirSolucao(p, it) }
    }

    /** O aviso antes de calcular tem que concordar com o cálculo: só avisa quando nenhuma divisão existe. */
    @Test
    fun validarGrupoConcordaComForcaBruta() {
        val rnd = Random(77)
        var impossiveis = 0
        repeat(1200) { it0 ->
            val n = 1 + rnd.nextInt(6); val k = 1 + rnd.nextInt(minOf(n, 3)); val lot = 2 + rnd.nextInt(4)
            val pessoas = IntArray(n) { 1 + rnd.nextInt(3) }
            val travas = IntArray(n) { if (rnd.nextInt(3) == 0) 1 + rnd.nextInt(k) else 0 }
            val ultimas = BooleanArray(n) { rnd.nextInt(5) == 0 }
            val posicoes = IntArray(n) { if (it0 % 2 == 1 && rnd.nextInt(3) == 0) 1 + rnd.nextInt(n) else 0 }
            var existe = false
            val carro = IntArray(n)
            fun tentar(i: Int) {
                if (existe) return
                if (i == n) {
                    existe = (0 until k).all { c ->
                        val g = (0 until n).filter { carro[it] == c }
                        g.isNotEmpty() && g.sumOf { pessoas[it] } <= lot && g.count { ultimas[it] } <= 1 && temOrdem(g, posicoes, ultimas)
                    }
                    return
                }
                for (c in 0 until k) if (travas[i] == 0 || travas[i] == c + 1) { carro[i] = c; tentar(i + 1) }
            }
            tentar(0)
            val aceita = try { Otimizador.validarGrupo(Problema(emptyArray(), pessoas, k, lot, travas, ultimas, posicoes = posicoes)); true } catch (e: ProblemaInvalido) { false }
            assertEquals("pessoas ${pessoas.toList()} carros $k lotação $lot travas ${travas.toList()} últimas ${ultimas.toList()} posições ${posicoes.toList()}", existe, aceita)
            if (!existe) impossiveis++
        }
        assertTrue("$impossiveis", impossiveis in 150..1050)
    }

    /** Alguma ordem do grupo respeita as posições e a última? */
    private fun temOrdem(g: List<Int>, posicoes: IntArray, ultimas: BooleanArray): Boolean {
        fun montar(k: Int, resto: List<Int>): Boolean = resto.isEmpty() || resto.any { i ->
            (posicoes[i] == 0 || posicoes[i] == k) && (!ultimas[i] || resto.size == 1) && montar(k + 1, resto - i)
        }
        return montar(1, g)
    }

    // ---------- volta à partida, posição travada e ordem manual ----------

    @Test
    fun aVoltaMudaAMelhorOrdem() {
        // só a parada 1 tem volta barata para a partida: com a volta na conta, ela passa a ser a última
        val d = arrayOf(
            doubleArrayOf(0.0, 100.0, 100.0),
            doubleArrayOf(100.0, 0.0, 100.0), // da parada 0: voltar custa 100, ir à 1 custa 100
            doubleArrayOf(900.0, 90.0, 0.0),  // da parada 1: voltar custa 900, ir à 0 custa 90
        )
        assertEquals(listOf(1, 0), Otimizador.resolver(Problema(d, intArrayOf(1, 1), 1, 9)).solucoes[0].rotas[0].paradas)
        val comVolta = Otimizador.resolver(Problema(d, intArrayOf(1, 1), 1, 9, volta = true)).solucoes
        assertEquals(listOf(1, 0), comVolta[0].rotas[0].paradas); assertEquals(290.0, comVolta[0].metros, 1e-6)
        assertEquals(1100.0, comVolta[1].metros, 1e-6)
        // com a parada 0 longe da partida na volta, a ordem se inverte
        d[1][0] = 2000.0
        assertEquals(listOf(0, 1), Otimizador.resolver(Problema(d, intArrayOf(1, 1), 1, 9, volta = true)).solucoes[0].rotas[0].paradas)
    }

    @Test
    fun posicaoTravadaRecalculaOResto() {
        val d = reta(listOf(1000.0, 2000.0, 3000.0))
        // a de 3 km tem que ser a primeira: 0 → 3 → 2 → 1 ou 0 → 3 → 1 → 2, a primeira é menor
        val s = Otimizador.resolver(Problema(d, IntArray(3) { 1 }, 1, 9, posicoes = intArrayOf(0, 0, 1))).solucoes[0]
        assertEquals(listOf(2, 1, 0), s.rotas[0].paradas); assertEquals(5000.0, s.metros, 1e-6)
        // no mesmo destino, a posição também conta do começo do trajeto
        val m = Otimizador.resolver(Problema(d, IntArray(3) { 1 }, 1, 9, destino = true, posicoes = intArrayOf(1, 0, 0))).solucoes[0]
        assertEquals(0, m.rotas[0].paradas[0])
    }

    @Test
    fun travasIncompativeisDizemPorQue() {
        val d = reta(listOf(1000.0, 2000.0, 3000.0))
        fun erro(carros: Int = 1, posicoes: IntArray = IntArray(3), ultimas: BooleanArray = BooleanArray(3), travas: IntArray = IntArray(3)) =
            try { Otimizador.resolver(Problema(d, IntArray(3) { 1 }, carros, 9, travas, ultimas, posicoes = posicoes, nomes = listOf("Ana", "Bia", "Caio"))); "" } catch (e: ProblemaInvalido) { e.message!! }
        assertTrue(erro(posicoes = intArrayOf(2, 2, 0)).contains("\"Ana\" e \"Bia\" estão travadas na mesma posição (2)"))
        assertTrue(erro(posicoes = intArrayOf(4, 0, 0)).contains("a lista tem só 3 paradas"))
        assertTrue(erro(carros = 2, posicoes = intArrayOf(3, 0, 0)).contains("nenhum chega a 3 paradas"))
        assertTrue(erro(posicoes = intArrayOf(2, 0, 0), ultimas = booleanArrayOf(true, false, false)).contains("como última e também na posição 2"))
        assertTrue(erro(posicoes = intArrayOf(0, 3, 0), ultimas = booleanArrayOf(true, false, false)).contains("que é a última"))
        assertTrue(erro(carros = 2, posicoes = intArrayOf(1, 1, 0), travas = intArrayOf(2, 2, 0)).contains("mesma posição (1) do mesmo carro"))
        assertEquals("", erro(posicoes = intArrayOf(3, 0, 0), ultimas = booleanArrayOf(true, false, false)))
        assertEquals("", erro(carros = 2, posicoes = intArrayOf(1, 1, 0)))
    }

    @Test
    fun aproximadoComPosicoesEVoltaPertoDoExato() {
        val rnd = Random(31)
        var soma = 0.0; var pior = 0.0; var casos = 0
        repeat(18) { t ->
            val n = 12 + rnd.nextInt(2)
            val umCarro = t % 3 == 0
            val posicoes = IntArray(n).also { it[1] = 2; it[4] = 1; it[7] = if (umCarro) 9 else 3 }
            val ultimas = BooleanArray(n).also { if (t % 4 == 1) it[9] = true }
            val p = Problema(matrizAleatoria(n, rnd), IntArray(n) { 1 }, if (umCarro) 1 else 4, if (umCarro) 99 else 4, IntArray(n), ultimas,
                destino = t % 3 == 2 && t % 4 != 1, posicoes = posicoes, volta = umCarro)
            val exato = Otimizador.exato(p)[0].metros
            val aprox = Otimizador.aproximado(p)
            aprox.forEach { conferirSolucao(p, it) }
            assertTrue(aprox[0].metros >= exato - 1e-6)
            val dif = aprox[0].metros / exato - 1
            soma += dif; pior = maxOf(pior, dif); casos++
        }
        println("Aproximação com posições travadas: média +${"%.2f".format(100 * soma / casos)}%, pior +${"%.2f".format(100 * pior)}%")
        assertTrue("média longe do ótimo: ${soma / casos}", soma / casos < 0.01)
        assertTrue("pior caso longe do ótimo: $pior", pior < 0.05)
    }

    @Test
    fun quarentaParadasComPosicoesEVolta() {
        val rnd = Random(41); val n = Otimizador.LIMITE_PARADAS
        for ((carros, lotacao) in listOf(1 to Int.MAX_VALUE, 10 to 4)) {
            val posicoes = IntArray(n).also { it[3] = 1; it[8] = 2; it[20] = if (carros == 1) 30 else 4 }
            val p = Problema(matrizAleatoria(n, rnd), IntArray(n) { 1 }, carros, lotacao, posicoes = posicoes, volta = carros == 1)
            val t0 = System.nanoTime()
            val r = Otimizador.resolver(p)
            println("$n paradas com posições, $carros carros: ${"%.0f".format((System.nanoTime() - t0) / 1e6)} ms, ${Texto.distancia(r.solucoes[0].metros)}")
            r.solucoes.forEach { conferirSolucao(p, it) }
        }
    }

    @Test
    fun ordemManualRefazAContaDoCarro() {
        val p = Problema(reta(listOf(1000.0, 2000.0, 3000.0)), IntArray(3) { 1 }, 1, 9, volta = true)
        val melhor = Otimizador.resolver(p).solucoes[0]
        val nova = OrdemManual.comOrdem(p, melhor, 1, OrdemManual.mover(listOf(0, 1, 2), 0, 1))
        assertEquals(listOf(1, 0, 2), nova.rotas[0].paradas)
        assertEquals(2000.0 + 1000 + 2000 + 3000, nova.metros, 1e-6)
        assertEquals("2,0 km a mais que a melhor ordem", OrdemManual.diferenca(nova.metros, melhor.metros))
        assertEquals("300 m a menos que a ordem calculada", OrdemManual.diferenca(9700.0, 10000.0))
        assertEquals("Mesma distância da melhor ordem", OrdemManual.diferenca(10000.0, 10000.0))
        assertEquals(listOf(1, 2, 0), OrdemManual.mover(listOf(0, 1, 2), 0, 2)); assertEquals(listOf(2, 0, 1), OrdemManual.mover(listOf(0, 1, 2), 2, 0))
    }

    @Test
    fun ordemManualRespeitaAsTravas() {
        val p = Problema(reta(listOf(1000.0, 2000.0, 3000.0)), IntArray(3) { 1 }, 1, 9, ultimas = booleanArrayOf(false, false, true), posicoes = intArrayOf(1, 0, 0))
        assertEquals(null, OrdemManual.travaContrariada(p, listOf(0, 1, 2)))
        assertTrue(OrdemManual.travaContrariada(p, listOf(1, 0, 2))!!.contains("posição 1"))
        assertTrue(OrdemManual.travaContrariada(p, listOf(0, 2, 1))!!.contains("como última"))
    }

    @Test
    fun trocarDeCarroRefazOsDoisCarros() {
        val p = Problema(reta(listOf(-1000.0, -2000.0, 1000.0, 2000.0)), IntArray(4) { 1 }, 2, 3)
        val s = Solucao(listOf(RotaCarro(1, listOf(0, 1), 2000.0), RotaCarro(2, listOf(2, 3), 2000.0)), 4000.0)
        val t = OrdemManual.trocarDeCarro(p, s, parada = 1, para = 2, lugar = 1)
        assertEquals(null, t.motivo); assertEquals(listOf(listOf(0), listOf(2, 1, 3)), t.solucao!!.rotas.map { it.paradas })
        conferirSolucao(p, t.solucao); assertEquals(1000.0 + 1000 + 3000 + 4000, t.solucao.metros, 1e-6)
        // a solução de antes não muda, e desfazer a troca volta a ela
        assertEquals(listOf(0, 1), s.rotas[0].paradas)
        assertEquals(s, OrdemManual.trocarDeCarro(p, t.solucao, 1, 1, 1).solucao)
    }

    @Test
    fun trocarDeCarroDizPorQueNaoDa() {
        val nomes = listOf("Ana", "Bia", "Caio", "Duda")
        fun p(lotacao: Int = 9, pessoas: IntArray = IntArray(4) { 1 }, travas: IntArray = IntArray(4), ultimas: BooleanArray = BooleanArray(4), posicoes: IntArray = IntArray(4)) =
            Problema(reta(listOf(1000.0, 2000.0, 3000.0, 4000.0)), pessoas, 2, lotacao, travas, ultimas, posicoes = posicoes, nomes = nomes)
        val s = Solucao(listOf(RotaCarro(1, listOf(0, 1), 2000.0), RotaCarro(2, listOf(2, 3), 4000.0)), 6000.0)
        fun motivo(p: Problema, parada: Int = 0, lugar: Int = 0, de: Solucao = s) = OrdemManual.trocarDeCarro(p, de, parada, 2, lugar).also { assertTrue((it.solucao == null) != (it.motivo == null)) }.motivo.orEmpty()
        assertEquals("", motivo(p()))
        assertEquals("Não cabe no carro 2: ele está cheio.", motivo(p(lotacao = 2)))
        assertEquals("Não cabe no carro 2: sobra 1 lugar e a parada tem 2 pessoas.", motivo(p(lotacao = 3, pessoas = intArrayOf(2, 1, 1, 1))))
        assertEquals("Não cabe no carro 2: sobram 2 lugares e a parada tem 3 pessoas.", motivo(p(lotacao = 4, pessoas = intArrayOf(3, 1, 1, 1))))
        assertTrue(motivo(p(travas = intArrayOf(1, 0, 0, 0))).contains("\"Ana\" está travada no carro 1"))
        assertTrue("a que fica perde a posição", motivo(p(posicoes = intArrayOf(0, 2, 0, 0))).contains("\"Bia\" está travada na posição 2"))
        assertTrue("a de lá perde a posição", motivo(p(posicoes = intArrayOf(0, 0, 1, 0))).contains("\"Caio\" está travada na posição 1"))
        assertEquals("", motivo(p(posicoes = intArrayOf(0, 0, 1, 0)), lugar = 1))
        assertTrue(motivo(p(ultimas = booleanArrayOf(false, false, false, true)), lugar = 2).contains("\"Duda\" está travada como última"))
        val sozinha = Solucao(listOf(RotaCarro(1, listOf(0), 1000.0), RotaCarro(2, listOf(1, 2, 3), 4000.0)), 5000.0)
        assertTrue(motivo(p(), de = sozinha).contains("O carro 1 ficaria sem nenhuma parada"))
    }

    /**
     * Força bruta da troca: monta todas as divisões possíveis e fica com as que são a solução de antes com uma parada em
     * outro carro. A troca tem que aceitar exatamente essas, com o mesmo total, e a melhor tem que ser a menor delas.
     */
    @Test
    fun trocaDeCarroIgualAForcaBruta() {
        val rnd = Random(77); var aceitas = 0; var recusadas = 0
        repeat(150) { t ->
            val n = 4 + rnd.nextInt(3); val k = 2 + rnd.nextInt(2)
            val destino = t % 3 == 1
            val p = Problema(
                matrizAleatoria(n, rnd), IntArray(n) { 1 + rnd.nextInt(2) }, k, 4 + rnd.nextInt(2),
                IntArray(n) { if (rnd.nextInt(8) == 0) 1 + rnd.nextInt(k) else 0 }, BooleanArray(n) { !destino && rnd.nextInt(9) == 0 },
                destino, IntArray(n) { if (rnd.nextInt(9) == 0) 1 + rnd.nextInt(2) else 0 }, volta = t % 3 == 2,
            )
            val s = try { Otimizador.resolver(p).solucoes.last() } catch (e: ProblemaInvalido) { return@repeat }
            assertTrue("toda solução calculada é válida", OrdemManual.valida(p, s.rotas))
            val otimo = Otimizador.exato(p)[0].metros
            // todas as divisões válidas, pela conferência dos testes, que não usa a OrdemManual
            val validas = HashMap<List<List<Int>>, Double>()
            fun dividir(i: Int, carros: List<List<Int>>) {
                if (i == n) {
                    val rotas = carros.mapIndexed { c, r -> RotaCarro(c + 1, r, somaDoCaminho(p, r)) }
                    if (carros.none { it.isEmpty() } && runCatching { conferirSolucao(p, Solucao(rotas, rotas.sumOf { it.metros })) }.isSuccess) validas[carros] = rotas.sumOf { it.metros }
                    return
                }
                for (c in carros.indices) for (j in 0..carros[c].size) dividir(i + 1, carros.mapIndexed { x, r -> if (x == c) r.toMutableList().apply { add(j, i) } else r })
            }
            dividir(0, List(k) { emptyList() })
            val antes = s.rotas.sortedBy { it.carro }.map { it.paradas }
            for (parada in 0 until n) for (para in 1..k) {
                val origem = antes.indexOfFirst { parada in it }
                if (origem == para - 1) continue
                val esperadas = validas.filterKeys { d -> parada in d[para - 1] && d.map { it - parada } == antes.map { it - parada } }
                val feitas = (0..antes[para - 1].size).mapNotNull { OrdemManual.trocarDeCarro(p, s, parada, para, it).solucao }
                    .associate { x -> conferirSolucao(p, x); assertTrue(OrdemManual.valida(p, x.rotas)); x.rotas.sortedBy { it.carro }.map { it.paradas } to x.metros }
                assertEquals("caso $t, parada $parada para o carro $para", esperadas.keys, feitas.keys)
                for ((d, m) in esperadas) { assertEquals(m, feitas[d]!!, 1e-6); assertTrue(m >= otimo - 1e-3) }
                val melhor = OrdemManual.melhorTroca(p, s, parada, para)
                if (esperadas.isEmpty()) { assertTrue(melhor.motivo != null); recusadas++ } else { assertEquals(esperadas.values.min(), melhor.solucao!!.metros, 1e-6); aceitas++ }
            }
        }
        println("Troca de carro contra a força bruta: $aceitas trocas possíveis e $recusadas recusadas")
        assertTrue(aceitas > 200 && recusadas > 50)
    }

    /** A soma feita direto na matriz, sem o Otimizador. */
    private fun somaDoCaminho(p: Problema, r: List<Int>): Double {
        val nos = r.map { it + 1 }
        val todos = if (p.destino) nos + 0 else listOf(0) + nos + if (p.volta) listOf(0) else emptyList()
        return todos.zipWithNext().sumOf { (a, b) -> p.d[a][b] }
    }
}
