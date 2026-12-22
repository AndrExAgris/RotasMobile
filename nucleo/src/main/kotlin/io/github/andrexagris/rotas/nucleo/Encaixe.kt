package io.github.andrexagris.rotas.nucleo

import kotlin.math.sqrt

/**
 * Um ponto encaixado num segmento: [pos] é a distância real em metros desde a ponta A do segmento,
 * e (x, y) é o ponto sobre a rua.
 */
data class Encaixe(val seg: Int, val pos: Double, val x: Float, val y: Float, val distancia: Double)

/** Projeção de um ponto numa polilinha: posição ao longo (em metros planos), ponto e distância. */
internal class Projetado(var posPlana: Double = 0.0, var x: Float = 0f, var y: Float = 0f, var dist2: Double = Double.MAX_VALUE, var totalPlano: Double = 0.0)

internal fun projetarNoSegmento(c: Cidade, s: Int, px: Float, py: Float, r: Projetado) {
    r.dist2 = Double.MAX_VALUE
    var acumulado = 0.0
    for (k in c.geoInicio[s] until c.geoInicio[s + 1] - 1) {
        val ax = c.geoX[k].toDouble(); val ay = c.geoY[k].toDouble()
        val dx = c.geoX[k + 1] - ax; val dy = c.geoY[k + 1] - ay
        val l2 = dx * dx + dy * dy
        val t = if (l2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0.0, 1.0)
        val qx = ax + t * dx; val qy = ay + t * dy
        val d2 = (px - qx) * (px - qx) + (py - qy) * (py - qy)
        val l = sqrt(l2)
        if (d2 < r.dist2) { r.dist2 = d2; r.x = qx.toFloat(); r.y = qy.toFloat(); r.posPlana = acumulado + t * l }
        acumulado += l
    }
    r.totalPlano = acumulado
}

object Encaixador {
    /**
     * Encaixa o ponto (x, y) no segmento mais próximo que passe no filtro (por padrão, os conectados).
     * Busca em anéis de células da grade, parando quando nenhum anel seguinte pode ter algo mais perto.
     */
    fun encaixar(c: Cidade, x: Float, y: Float, raioMax: Float = 50_000f, filtro: (Int) -> Boolean = { c.segConectado[it] }): Encaixe? {
        val g = c.grade
        val cx = g.col(x); val cy = g.lin(y)
        var melhor = -1
        val r = Projetado()
        var melhorD2 = Double.MAX_VALUE
        val px = Projetado()
        var anel = 0
        val anelMax = (raioMax / g.tamanho).toInt() + 1
        while (anel <= anelMax) {
            for (ix in cx - anel..cx + anel) for (iy in cy - anel..cy + anel) {
                if (maxOf(kotlin.math.abs(ix - cx), kotlin.math.abs(iy - cy)) != anel) continue
                g.segmentosNaCelula(ix, iy) { s ->
                    if (filtro(s)) {
                        projetarNoSegmento(c, s, x, y, px)
                        if (px.dist2 < melhorD2) {
                            melhorD2 = px.dist2; melhor = s
                            r.posPlana = px.posPlana; r.x = px.x; r.y = px.y; r.totalPlano = px.totalPlano
                        }
                    }
                }
            }
            // O ponto pode estar até (anel) células da borda do anel atual: depois dele, tudo está mais longe.
            if (melhor >= 0 && sqrt(melhorD2) <= anel * g.tamanho) break
            // Fora da grade em todas as direções: não há mais o que olhar.
            if (cx - anel < 0 && cy - anel < 0 && cx + anel >= g.colunas && cy + anel >= g.linhas) break
            anel++
        }
        if (melhor < 0) return null
        val escala = if (r.totalPlano > 0) c.segComp[melhor] / r.totalPlano else 0.0
        return Encaixe(melhor, (r.posPlana * escala).coerceIn(0.0, c.segComp[melhor].toDouble()), r.x, r.y, sqrt(melhorD2))
    }

    fun encaixar(c: Cidade, p: Ponto): Encaixe? = encaixar(c, c.projecao.x(p.lon), c.projecao.y(p.lat))

    /** Ponto (x, y) na posição [pos] (metros reais desde A) do segmento s. */
    fun pontoEm(c: Cidade, s: Int, pos: Double): Pair<Float, Float> {
        val i0 = c.geoInicio[s]; val i1 = c.geoInicio[s + 1]
        var total = 0.0
        for (k in i0 until i1 - 1) total += dist(c, k)
        val alvo = if (c.segComp[s] > 0) pos / c.segComp[s] * total else 0.0
        var acum = 0.0
        for (k in i0 until i1 - 1) {
            val l = dist(c, k)
            if (acum + l >= alvo && l > 0) {
                val t = ((alvo - acum) / l).toFloat()
                return Pair(c.geoX[k] + t * (c.geoX[k + 1] - c.geoX[k]), c.geoY[k] + t * (c.geoY[k + 1] - c.geoY[k]))
            }
            acum += l
        }
        return Pair(c.geoX[i1 - 1], c.geoY[i1 - 1])
    }

    private fun dist(c: Cidade, k: Int): Double {
        val dx = (c.geoX[k + 1] - c.geoX[k]).toDouble(); val dy = (c.geoY[k + 1] - c.geoY[k]).toDouble()
        return sqrt(dx * dx + dy * dy)
    }
}
