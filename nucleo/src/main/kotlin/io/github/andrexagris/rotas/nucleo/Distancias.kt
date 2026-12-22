package io.github.andrexagris.rotas.nucleo

/**
 * Caminho de um ponto encaixado a outro: sai de [origem] pelo lado escolhido, passa pelos arcos e entra em
 * [destino]. [direto] = os dois pontos estão no mesmo segmento e o caminho não sai dele.
 */
class Caminho(val origem: Encaixe, val destino: Encaixe, val arcos: IntArray, val direto: Boolean, val metros: Double)

/** Matriz de distâncias (metros) entre os pontos (0 = partida) e os caminhos de cada par. */
class MatrizDistancias(val d: Array<DoubleArray>, private val caminhos: Array<Array<Caminho?>>) {
    val tamanho get() = d.size
    fun caminho(i: Int, j: Int): Caminho? = caminhos[i][j]
}

/**
 * Dijkstra a partir de cada ponto, parando quando todos os outros já foram alcançados. A matriz é
 * assimétrica por causa das ruas de mão única.
 */
class Distancias(private val c: Cidade) {
    private val n = c.totalNos
    private val dist = DoubleArray(n)
    private val marca = IntArray(n)      // == rodada: dist e pred valem
    private val fechado = IntArray(n)    // == rodada: nó já saiu da fila
    private val pred = IntArray(n)       // arco que chegou ao nó; -2 = saiu da origem para B; -3 = saiu da origem para A
    private var rodada = 0
    private val heapNo = IntArray(maxOf(16, c.arcDestino.size + 16))
    private val heapD = DoubleArray(heapNo.size)
    private var heapTam = 0

    fun matriz(pontos: List<Encaixe>): MatrizDistancias {
        val m = pontos.size
        val d = Array(m) { DoubleArray(m) }
        val cam = Array(m) { arrayOfNulls<Caminho>(m) }
        for (i in 0 until m) {
            val linha = dePonto(pontos[i], pontos)
            for (j in 0 until m) { d[i][j] = linha[j]?.metros ?: Double.POSITIVE_INFINITY; cam[i][j] = linha[j] }
        }
        return MatrizDistancias(d, cam)
    }

    private fun relaxar(v: Int, nd: Double, p: Int) {
        if (marca[v] != rodada || nd < dist[v]) {
            marca[v] = rodada; dist[v] = nd; pred[v] = p
            empurrar(v, nd)
        }
    }

    /** Caminhos do ponto [o] até cada um de [alvos] (o próprio o fica com 0). */
    fun dePonto(o: Encaixe, alvos: List<Encaixe>): Array<Caminho?> {
        rodada++
        heapTam = 0
        val s = o.seg
        val comp = c.segComp[s].toDouble()
        relaxar(c.segB[s], comp - o.pos, -2)
        if (!c.segMaoUnica[s]) relaxar(c.segA[s], o.pos, -3)

        // nós que precisamos fechar: a ponta A de cada alvo (entra por A, sempre permitido) e B se for mão dupla
        val precisa = HashSet<Int>()
        for (t in alvos) { precisa.add(c.segA[t.seg]); if (!c.segMaoUnica[t.seg]) precisa.add(c.segB[t.seg]) }
        var faltam = precisa.size

        while (heapTam > 0 && faltam > 0) {
            val v = heapNo[0]; val dv = heapD[0]
            tirar()
            if (fechado[v] == rodada || dv > dist[v]) continue
            fechado[v] = rodada
            if (v in precisa) faltam--
            for (k in c.arcInicio[v] until c.arcInicio[v + 1]) relaxar(c.arcDestino[k], dv + c.arcPeso[k], k)
        }

        return Array(alvos.size) { idx ->
            val t = alvos[idx]
            if (t === o) return@Array Caminho(o, t, IntArray(0), true, 0.0)
            var melhor = Double.POSITIVE_INFINITY; var fim = -1; var direto = false
            val a = c.segA[t.seg]; val b = c.segB[t.seg]
            if (fechado[a] == rodada && dist[a] + t.pos < melhor) { melhor = dist[a] + t.pos; fim = a }
            if (!c.segMaoUnica[t.seg] && fechado[b] == rodada && dist[b] + (c.segComp[t.seg] - t.pos) < melhor) {
                melhor = dist[b] + (c.segComp[t.seg] - t.pos); fim = b
            }
            if (t.seg == s) {
                if (t.pos >= o.pos && t.pos - o.pos < melhor) { melhor = t.pos - o.pos; direto = true }
                else if (!c.segMaoUnica[s] && t.pos < o.pos && o.pos - t.pos < melhor) { melhor = o.pos - t.pos; direto = true }
            }
            if (melhor == Double.POSITIVE_INFINITY) return@Array null
            if (direto) return@Array Caminho(o, t, IntArray(0), true, melhor)
            val arcos = ArrayList<Int>()
            var v = fim
            var guarda = 0
            while (pred[v] >= 0 && guarda++ < n) { arcos.add(pred[v]); v = arcoOrigem(pred[v]) }
            arcos.reverse()
            // o primeiro passo (sair da origem) e o último (entrar no alvo) ficam implícitos
            Caminho(o, t, arcos.toIntArray().let { inicioPor(pred[v], it) }, false, melhor)
        }
    }

    /** Guarda no início do vetor por qual ponta saiu da origem: -2 (para B) ou -3 (para A). */
    private fun inicioPor(p: Int, arcos: IntArray): IntArray = intArrayOf(p) + arcos

    private val origemDoArco: IntArray by lazy {
        val o = IntArray(c.arcDestino.size)
        for (v in 0 until n) for (k in c.arcInicio[v] until c.arcInicio[v + 1]) o[k] = v
        o
    }

    fun arcoOrigem(k: Int) = origemDoArco[k]

    // heap binário mínimo (com repetição; entradas velhas são ignoradas)
    private fun empurrar(v: Int, d: Double) {
        var i = heapTam++
        while (i > 0) {
            val p = (i - 1) / 2
            if (heapD[p] <= d) break
            heapNo[i] = heapNo[p]; heapD[i] = heapD[p]; i = p
        }
        heapNo[i] = v; heapD[i] = d
    }

    private fun tirar() {
        val ultV = heapNo[--heapTam]; val ultD = heapD[heapTam]
        var i = 0
        while (true) {
            var f = 2 * i + 1
            if (f >= heapTam) break
            if (f + 1 < heapTam && heapD[f + 1] < heapD[f]) f++
            if (heapD[f] >= ultD) break
            heapNo[i] = heapNo[f]; heapD[i] = heapD[f]; i = f
        }
        heapNo[i] = ultV; heapD[i] = ultD
    }

    /**
     * Pontos (x, y alternados) do caminho, para desenhar no mapa.
     */
    fun geometria(cam: Caminho): FloatArray {
        val pts = FloatArrayList()
        fun add(x: Float, y: Float) { pts.add(x); pts.add(y) }
        val o = cam.origem; val t = cam.destino
        add(o.x, o.y)
        if (cam.direto) {
            pedaco(o.seg, o.pos, t.pos, ::add)
            add(t.x, t.y)
            return pts.toArray()
        }
        val saida = cam.arcos[0]
        if (saida == -2) pedaco(o.seg, o.pos, c.segComp[o.seg].toDouble(), ::add) else pedaco(o.seg, o.pos, 0.0, ::add)
        for (i in 1 until cam.arcos.size) {
            val k = cam.arcos[i]; val s = c.arcSeg[k]
            val frente = c.segA[s] == arcoOrigem(k) && c.segB[s] == c.arcDestino[k]
            if (frente) pedaco(s, 0.0, c.segComp[s].toDouble(), ::add) else pedaco(s, c.segComp[s].toDouble(), 0.0, ::add)
        }
        // entra no segmento do alvo pela ponta em que o caminho terminou
        val ultimo = if (cam.arcos.size > 1) c.arcDestino[cam.arcos.last()] else if (saida == -2) c.segB[o.seg] else c.segA[o.seg]
        if (ultimo == c.segA[t.seg]) pedaco(t.seg, 0.0, t.pos, ::add) else pedaco(t.seg, c.segComp[t.seg].toDouble(), t.pos, ::add)
        add(t.x, t.y)
        return pts.toArray()
    }

    /** Pontos da geometria do segmento s entre as posições de e ate (em metros reais desde A), na ordem pedida. */
    private inline fun pedaco(s: Int, de: Double, ate: Double, add: (Float, Float) -> Unit) {
        val i0 = c.geoInicio[s]; val i1 = c.geoInicio[s + 1]
        val total = c.segComp[s].toDouble().coerceAtLeast(1e-9)
        // posição relativa (0..1) de cada vértice, pelo comprimento plano
        var plano = 0.0
        val rel = DoubleArray(i1 - i0)
        for (k in i0 + 1 until i1) {
            val dx = (c.geoX[k] - c.geoX[k - 1]).toDouble(); val dy = (c.geoY[k] - c.geoY[k - 1]).toDouble()
            plano += kotlin.math.sqrt(dx * dx + dy * dy); rel[k - i0] = plano
        }
        if (plano > 0) for (k in rel.indices) rel[k] /= plano
        val a = de / total; val b = ate / total
        if (a <= b) { for (k in rel.indices) if (rel[k] > a && rel[k] < b) add(c.geoX[i0 + k], c.geoY[i0 + k]) }
        else { for (k in rel.indices.reversed()) if (rel[k] < a && rel[k] > b) add(c.geoX[i0 + k], c.geoY[i0 + k]) }
        val (x, y) = Encaixador.pontoEm(c, s, ate)
        add(x, y)
    }
}
