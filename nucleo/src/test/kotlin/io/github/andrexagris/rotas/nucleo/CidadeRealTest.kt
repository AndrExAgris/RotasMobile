package io.github.andrexagris.rotas.nucleo

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * Medição com uma cidade real (resposta da Overpass salva em arquivo). Só roda quando o arquivo é informado:
 *     ./gradlew :nucleo:test --tests '*CidadeRealTest*' -Drotas.cidade=/caminho/joinville.json
 * Metas do plano: preparar em até uns 2 minutos e calcular 10 paradas em menos de 1 segundo.
 */
class CidadeRealTest {
    @Test
    fun medirCidadeReal() {
        val caminho = System.getProperty("rotas.cidade")
        assumeTrue("sem -Drotas.cidade", caminho != null && File(caminho).exists())
        val json = File(caminho!!)

        val etapas = LinkedHashMap<EtapaPreparacao, Long>()
        var t0 = System.nanoTime()
        val cidade = json.bufferedReader().use {
            Preparacao.preparar("Joinville", it, json.length(), Ponto(-26.3045, -48.8487)) { e, _ -> etapas.putIfAbsent(e, System.nanoTime()) }
        }
        val fins = etapas.values.drop(1) + System.nanoTime()
        println("Etapas: " + etapas.entries.zip(fins).joinToString { (e, f) -> "${e.key.name} ${(f - e.value) / 1_000_000} ms" })
        val prep = (System.nanoTime() - t0) / 1e6

        val arquivo = File.createTempFile("cidade", ".rotas")
        t0 = System.nanoTime()
        cidade.salvar(arquivo)
        val salvar = (System.nanoTime() - t0) / 1e6

        t0 = System.nanoTime()
        val c = Cidade.carregar(arquivo)
        val carregar = (System.nanoTime() - t0) / 1e6
        val aquecido = (1..6).minOf { val t = System.nanoTime(); Cidade.carregar(arquivo); (System.nanoTime() - t) / 1e6 }
        val indice = (1..4).minOf { val t = System.nanoTime(); BuscaEndereco(c); (System.nanoTime() - t) / 1e6 }
        println("Carregar aquecido: ${"%.0f".format(aquecido)} ms | índice da busca: ${"%.0f".format(indice)} ms")

        val conectados = c.segConectado.count { it }
        println("Download bruto: ${"%.1f".format(json.length() / 1e6)} MB")
        println("Preparação: ${"%.0f".format(prep)} ms | salvar: ${"%.0f".format(salvar)} ms | carregar: ${"%.0f".format(carregar)} ms")
        println("Arquivo: ${"%.2f".format(arquivo.length() / 1e6)} MB")
        println("Nós: ${c.totalNos} | segmentos: ${c.totalSegmentos} (conectados: $conectados) | arcos: ${c.arcDestino.size} | ruas: ${c.totalRuas} | endereços: ${c.endNumero.size} | bairros: ${c.bairros.size}")

        // busca de endereço
        val busca = BuscaEndereco(c)
        for (q in listOf("xv de novembro", "av getulio vargas", "dona francisca", "rua blumenau", "blumenau", "quinze de novembro 500", "otto bohem 48", "rua iririu 1250", "max colin america", "sao paulo floresta 1777")) {
            t0 = System.nanoTime()
            val achado = busca.buscar(q); val r = achado.ruas
            val ms = (System.nanoTime() - t0) / 1e6
            println("Busca \"$q\": ${r.size} ruas em ${"%.0f".format(ms)} ms; número ${achado.numero}; primeiras: ${r.take(3).joinToString(" / ") { it.descricao }}")
            r.firstOrNull()?.let { println("   nº 500: ${busca.localizar(it.rua, 500).let { e -> "${e.texto} (${e.precisao})" }}") }
        }
        val semBairro = c.segBairro.count { it < 0 }
        println("Segmentos sem bairro: $semBairro de ${c.totalSegmentos}")

        // 10 paradas: endereços sorteados, partida no centro
        val rnd = Random(2026)
        val tempos = ArrayList<Double>()
        repeat(5) { rodada ->
            val pontos = ArrayList<Encaixe>()
            t0 = System.nanoTime()
            pontos.add(Encaixador.encaixar(c, Ponto(-26.2465, -48.8417))!!) // UDESC (aprox.)
            repeat(10) {
                val i = rnd.nextInt(c.endNumero.size)
                pontos.add(Encaixador.encaixar(c, c.endX[i], c.endY[i])!!)
            }
            val dist = Distancias(c)
            val m = dist.matriz(pontos)
            val tMatriz = (System.nanoTime() - t0) / 1e6
            val r = Otimizador.resolver(Problema(m.d, IntArray(10) { 1 }, 3, 4))
            for (s in r.solucoes) for (rota in s.rotas) {
                var ant = 0
                for (p in rota.paradas) { dist.geometria(m.caminho(ant, p + 1)!!); ant = p + 1 }
            }
            val total = (System.nanoTime() - t0) / 1e6
            tempos.add(total)
            println("Rodada ${rodada + 1}: matriz ${"%.0f".format(tMatriz)} ms, total ${"%.0f".format(total)} ms, melhor ${Texto.distancia(r.solucoes[0].metros)} em 3 carros")
        }
        // a primeira rodada aquece a JVM; as metas valem para as seguintes
        assertTrue("cálculo de 10 paradas lento: $tempos", tempos.drop(1).all { it < 1000 })
        assertTrue("preparação lenta: $prep ms", prep < 120_000)
        // gravar em decímetros não muda as distâncias
        val alvos = IntArray(20) { rnd.nextInt(c.endNumero.size) }
        fun matriz(x: Cidade) = Distancias(x).matriz(alvos.map { Encaixador.encaixar(x, x.endX[it], x.endY[it])!! })
        val antes = matriz(cidade); val depois = matriz(c)
        for (i in alvos.indices) for (j in alvos.indices) org.junit.Assert.assertEquals(antes.d[i][j], depois.d[i][j], 10.0)
        System.getProperty("rotas.saida")?.let { arquivo.copyTo(File(it), overwrite = true) }
        arquivo.delete()
    }
}
