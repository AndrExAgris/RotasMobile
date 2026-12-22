package io.github.andrexagris.rotas.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class DistanciasTest {
    private val c = Grade4.montar().preparar()
    private fun ponto(x: Double, y: Double) = Encaixador.encaixar(c, c.projecao.x(Grade4.lon(x)), c.projecao.y(Grade4.lat(y)))!!

    @Test
    fun distanciasNaGrade() {
        val origem = ponto(0.0, 0.0)
        val pts = listOf(origem, ponto(300.0, 0.0), ponto(300.0, 300.0), ponto(150.0, 200.0))
        val m = Distancias(c).matriz(pts)
        assertEquals(0.0, m.d[0][0], 0.01)
        assertEquals(300.0, m.d[0][1], 1.0)
        assertEquals(600.0, m.d[0][2], 1.0)
        assertEquals(350.0, m.d[0][3], 1.0)
        assertEquals(m.d[0][1], m.d[1][0], 1.0) // H0 é mão dupla
    }

    @Test
    fun maoUnicaDeixaAMatrizAssimetrica() {
        // H1 (y = 100) só vai para o leste
        val q = ponto(50.0, 100.0)
        val p = ponto(250.0, 100.0)
        val m = Distancias(c).matriz(listOf(q, p))
        assertEquals(200.0, m.d[0][1], 1.0)
        // de P até Q: segue para o leste até x = 300, dá a volta pela H0 e entra em H1 pela ponta x = 0
        assertEquals(600.0, m.d[1][0], 1.0)
    }

    @Test
    fun mesmoSegmento() {
        val a = ponto(20.0, 100.0); val b = ponto(70.0, 100.0)
        val m = Distancias(c).matriz(listOf(a, b))
        assertEquals(50.0, m.d[0][1], 1.0)
        // voltar 50 m na contramão não pode: dá a volta no quarteirão (30 até x = 100, desce a V1, volta pela H0,
        // sobe a V0 e entra de novo na H1: 30 + 100 + 100 + 100 + 20)
        assertEquals(350.0, m.d[1][0], 1.0)
    }

    @Test
    fun geometriaDoCaminhoTemOComprimentoCerto() {
        val pts = listOf(ponto(250.0, 100.0), ponto(50.0, 100.0), ponto(150.0, 300.0))
        val d = Distancias(c)
        val m = d.matriz(pts)
        for (i in pts.indices) for (j in pts.indices) {
            if (i == j) continue
            val g = d.geometria(m.caminho(i, j)!!)
            var comp = 0.0
            for (k in 2 until g.size step 2) {
                val dx = (g[k] - g[k - 2]).toDouble(); val dy = (g[k + 1] - g[k - 1]).toDouble(); comp += sqrt(dx * dx + dy * dy)
            }
            assertEquals("caminho $i→$j", m.d[i][j], comp, 2.0)
        }
    }
}
