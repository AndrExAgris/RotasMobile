package io.github.andrexagris.rotas.nucleo

import java.io.Reader

/** Onde baixar: o limite oficial do município (relação do OpenStreetMap) ou um retângulo. */
sealed class AreaDownload {
    data class Municipio(val relacaoOsm: Long) : AreaDownload()
    data class Retangulo(val sul: Double, val oeste: Double, val norte: Double, val leste: Double) : AreaDownload()
}

object Overpass {
    const val SERVIDOR = "https://overpass-api.de/api/interpreter"
    const val SERVIDOR_RESERVA = "https://overpass.private.coffee/api/interpreter"

    private const val VIAS =
        "way[\"highway\"~\"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link|living_street|road|service)$\"]" +
            "[\"area\"!=\"yes\"][\"access\"!~\"^(no|private)$\"][\"motor_vehicle\"!~\"^(no|private)$\"][\"motorcar\"!~\"^(no|private)$\"]" +
            "[\"service\"!~\"^(parking_aisle|driveway|drive-through|emergency_access)$\"]"

    /**
     * Uma consulta só: vias por onde carro passa (com os nós), endereços com número, limites de bairro
     * (com geometria) e pontos de bairro.
     */
    fun consulta(area: AreaDownload): String {
        val (prefixo, filtro) = when (area) {
            is AreaDownload.Municipio -> "area(id:${3_600_000_000L + area.relacaoOsm})->.a;\n" to "(area.a)"
            is AreaDownload.Retangulo -> "" to "(${area.sul},${area.oeste},${area.norte},${area.leste})"
        }
        return """
            [out:json][timeout:300][maxsize:536870912];
            $prefixo$VIAS$filtro->.vias;
            .vias out body qt;
            node(w.vias);
            out skel qt;
            nwr["addr:housenumber"]["addr:street"]$filtro;
            out tags center qt;
            (rel["boundary"="administrative"]["admin_level"~"^(9|10)$"]$filtro; rel["place"~"^(suburb|neighbourhood|quarter)$"]$filtro;);
            out geom qt;
            node["place"~"^(suburb|neighbourhood|quarter)$"]$filtro;
            out tags qt;
        """.trimIndent()
    }
}

/** Etapas da preparação, para a barra de progresso. [inicio] e [fim]: a parte de cada uma no tempo total. */
enum class EtapaPreparacao(val texto: String, val inicio: Float, val fim: Float) {
    Lendo("Lendo os dados baixados", 0f, 0.5f),
    Grafo("Montando o mapa das ruas", 0.5f, 0.6f),
    Conexoes("Conferindo as ligações entre as ruas", 0.6f, 0.61f),
    Bairros("Identificando os bairros", 0.61f, 0.65f),
    Enderecos("Organizando os endereços", 0.65f, 0.9f);

    /** Andamento do trabalho todo (0 a 1), com [fracao] desta etapa pronta: a barra só anda para a frente. */
    fun geral(fracao: Float) = inicio + (fim - inicio) * fracao.coerceIn(0f, 1f)
}

fun interface ProgressoPreparacao {
    /** fracao de 0 a 1 dentro da etapa. */
    fun avisar(etapa: EtapaPreparacao, fracao: Float)
}

class PreparacaoException(mensagem: String) : Exception(mensagem)

/**
 * Transforma a resposta da Overpass numa [Cidade]. Roda no celular, em segundo plano.
 */
object Preparacao {

    // ---------- Leitura ----------

    private class Bruto {
        // nós sem tag (geometria das vias)
        var nId = LongArray(1 shl 16); var nLat = DoubleArray(1 shl 16); var nLon = DoubleArray(1 shl 16); var nTotal = 0
        // vias
        val viaNos = ArrayList<LongArray>()
        val viaClasse = ArrayList<Int>()
        val viaNome = ArrayList<String?>()
        val viaMao = ArrayList<Int>() // 0 dupla, 1 ida, -1 volta
        // endereços
        val endRua = ArrayList<String>(); val endNumero = ArrayList<String>(); val endLat = ArrayList<Double>(); val endLon = ArrayList<Double>()
        // bairros: polígonos (arestas de todos os membros) e pontos
        val poligonos = ArrayList<Poligono>()
        val pontosBairro = ArrayList<Triple<String, Double, Double>>()

        fun addNo(id: Long, lat: Double, lon: Double) {
            if (nTotal == nId.size) {
                val t = nTotal * 2
                nId = nId.copyOf(t); nLat = nLat.copyOf(t); nLon = nLon.copyOf(t)
            }
            nId[nTotal] = id; nLat[nTotal] = lat; nLon[nTotal] = lon; nTotal++
        }
    }

    private class Poligono(val nome: String, val prioridade: Int, val lat: DoubleArray, val lon: DoubleArray, val quebra: BooleanArray) {
        // quebra[i] = true quando o ponto i não se liga ao i-1 (início de outro membro)
        val minLat = lat.minOrNull() ?: 0.0; val maxLat = lat.maxOrNull() ?: 0.0
        val minLon = lon.minOrNull() ?: 0.0; val maxLon = lon.maxOrNull() ?: 0.0

        /** Regra par-ímpar sobre todas as arestas dos membros (externos e internos): dispensa montar os anéis. */
        fun contem(la: Double, lo: Double): Boolean {
            if (la < minLat || la > maxLat || lo < minLon || lo > maxLon) return false
            var dentro = false
            for (i in 1 until lat.size) {
                if (quebra[i]) continue
                val y1 = lat[i - 1]; val y2 = lat[i]
                if ((y1 > la) != (y2 > la)) {
                    val x = lon[i - 1] + (la - y1) / (y2 - y1) * (lon[i] - lon[i - 1])
                    if (lo < x) dentro = !dentro
                }
            }
            return dentro
        }
    }

    private fun classe(highway: String): Int = when (highway.removeSuffix("_link")) {
        "motorway", "trunk" -> ClasseVia.EXPRESSA
        "primary" -> ClasseVia.PRINCIPAL
        "secondary" -> ClasseVia.SECUNDARIA
        "tertiary" -> ClasseVia.TERCIARIA
        "service" -> ClasseVia.SERVICO
        else -> ClasseVia.LOCAL
    }

    private fun ler(entrada: Reader, tamanhoEstimado: Long, progresso: ProgressoPreparacao): Bruto {
        val b = Bruto()
        val j = LeitorJson(entrada)
        if (j.proximo() != LeitorJson.Token.InicioObjeto) throw PreparacaoException("Resposta inesperada do servidor de mapas.")
        var achouElementos = false
        while (true) {
            val t = j.proximo()
            if (t == LeitorJson.Token.FimObjeto || t == LeitorJson.Token.Fim) break
            if (t != LeitorJson.Token.Nome) continue
            when (j.valor) {
                "elements" -> {
                    achouElementos = true
                    j.proximo() // [
                    var cont = 0
                    while (j.espiar() == LeitorJson.Token.InicioObjeto) {
                        lerElemento(j, b)
                        if (++cont % 5000 == 0 && tamanhoEstimado > 0) progresso.avisar(EtapaPreparacao.Lendo, (j.caracteresLidos.toFloat() / tamanhoEstimado).coerceAtMost(1f))
                    }
                    j.proximo() // ]
                }
                "remark" -> {
                    val r = j.lerTextoValor() ?: ""
                    if (r.contains("error", ignoreCase = true) || r.contains("timed out", ignoreCase = true)) {
                        throw PreparacaoException("O servidor de mapas não conseguiu terminar o download. Tente de novo mais tarde.")
                    }
                }
                else -> j.pularValor()
            }
        }
        if (!achouElementos) throw PreparacaoException("Resposta inesperada do servidor de mapas.")
        return b
    }

    private fun lerElemento(j: LeitorJson, b: Bruto) {
        j.proximo() // {
        var tipo = ""; var id = 0L; var lat = Double.NaN; var lon = Double.NaN
        var nos: LongArray? = null
        var tags: HashMap<String, String>? = null
        var geometria: MutableList<DoubleArray>? = null // membros: lista de [lat0, lon0, lat1, lon1, ...]
        while (true) {
            val t = j.proximo()
            if (t == LeitorJson.Token.FimObjeto) break
            when (j.valor) {
                "type" -> tipo = j.lerTextoValor() ?: ""
                "id" -> id = j.lerLong()
                "lat" -> lat = j.lerDouble()
                "lon" -> lon = j.lerDouble()
                "center" -> {
                    j.proximo()
                    while (j.proximo() == LeitorJson.Token.Nome) {
                        when (j.valor) { "lat" -> lat = j.lerDouble(); "lon" -> lon = j.lerDouble(); else -> j.pularValor() }
                    }
                }
                "nodes" -> {
                    j.proximo()
                    var a = LongArray(16); var n = 0
                    while (j.proximo() == LeitorJson.Token.Numero) {
                        if (n == a.size) a = a.copyOf(n * 2)
                        a[n++] = j.valor.toLong()
                    }
                    nos = a.copyOf(n)
                }
                "tags" -> {
                    val m = HashMap<String, String>()
                    j.proximo()
                    while (j.proximo() == LeitorJson.Token.Nome) {
                        val k = j.valor
                        val v = j.lerTextoValor()
                        if (v != null) m[k] = v
                    }
                    tags = m
                }
                "members" -> {
                    val g = ArrayList<DoubleArray>()
                    j.proximo() // [
                    while (j.proximo() == LeitorJson.Token.InicioObjeto) {
                        var mTipo = ""; var pts: DoubleArray? = null
                        while (j.proximo() == LeitorJson.Token.Nome) {
                            when (j.valor) {
                                "type" -> mTipo = j.lerTextoValor() ?: ""
                                "geometry" -> {
                                    var a = DoubleArray(64); var n = 0
                                    j.proximo() // [
                                    while (j.proximo() == LeitorJson.Token.InicioObjeto) {
                                        var la = Double.NaN; var lo = Double.NaN
                                        while (j.proximo() == LeitorJson.Token.Nome) {
                                            when (j.valor) { "lat" -> la = j.lerDouble(); "lon" -> lo = j.lerDouble(); else -> j.pularValor() }
                                        }
                                        if (!la.isNaN() && !lo.isNaN()) {
                                            if (n + 2 > a.size) a = a.copyOf(a.size * 2)
                                            a[n++] = la; a[n++] = lo
                                        }
                                    }
                                    pts = a.copyOf(n)
                                }
                                else -> j.pularValor()
                            }
                        }
                        if (mTipo == "way" && pts != null && pts.size >= 4) g.add(pts)
                    }
                    geometria = g
                }
                else -> j.pularValor()
            }
        }
        val hw = tags?.get("highway")
        when {
            tipo == "way" && hw != null && nos != null && nos.size >= 2 -> {
                val tg = tags
                b.viaNos.add(nos)
                b.viaClasse.add(classe(hw))
                b.viaNome.add(tg["name"] ?: tg["ref"])
                val ow = tg["oneway"]
                val mao = when {
                    ow == "-1" || ow == "reverse" -> -1
                    ow == "yes" || ow == "true" || ow == "1" -> 1
                    ow == "no" || ow == "false" || ow == "0" -> 0
                    tg["junction"] == "roundabout" || tg["junction"] == "circular" -> 1
                    hw == "motorway" -> 1
                    else -> 0
                }
                b.viaMao.add(mao)
            }
            tipo == "node" && tags == null && !lat.isNaN() -> b.addNo(id, lat, lon)
            else -> {
                val tg = tags ?: return
                val rua = tg["addr:street"]; val num = tg["addr:housenumber"]
                if (rua != null && num != null && !lat.isNaN() && !lon.isNaN()) {
                    b.endRua.add(rua); b.endNumero.add(num); b.endLat.add(lat); b.endLon.add(lon)
                }
                val nome = tg["name"] ?: return
                if (tipo == "relation" && geometria != null && geometria.isNotEmpty()) {
                    val prioridade = when {
                        tg["admin_level"] == "10" -> 0
                        tg["place"] != null -> 1
                        else -> 2
                    }
                    val total = geometria.sumOf { it.size / 2 }
                    val la = DoubleArray(total); val lo = DoubleArray(total); val qb = BooleanArray(total)
                    var k = 0
                    for (m in geometria) {
                        for (p in 0 until m.size / 2) { la[k] = m[2 * p]; lo[k] = m[2 * p + 1]; qb[k] = p == 0; k++ }
                    }
                    b.poligonos.add(Poligono(nome, prioridade, la, lo, qb))
                } else if (tipo == "node" && tg["place"] != null && !lat.isNaN()) {
                    b.pontosBairro.add(Triple(nome, lat, lon))
                }
            }
        }
    }

    // ---------- Montagem ----------

    /**
     * Lê a resposta da Overpass e monta a cidade.
     * @param tamanhoEstimado número de caracteres da resposta, só para o progresso da leitura (0 se não souber).
     * @param centro marco zero da cidade (centro do município); null usa o meio das ruas.
     */
    fun preparar(nome: String, entrada: Reader, tamanhoEstimado: Long = 0, centro: Ponto? = null, progresso: ProgressoPreparacao = ProgressoPreparacao { _, _ -> }): Cidade {
        progresso.avisar(EtapaPreparacao.Lendo, 0f)
        val b = ler(entrada, tamanhoEstimado, progresso)
        if (b.viaNos.isEmpty() || b.nTotal == 0) throw PreparacaoException("Nenhuma rua encontrada nessa área.")
        return montar(nome, b, centro, progresso)
    }

    private fun montar(nome: String, b: Bruto, centro: Ponto?, progresso: ProgressoPreparacao): Cidade {
        progresso.avisar(EtapaPreparacao.Grafo, 0f)
        // Nós ordenados por id (sem repetição), para achar por busca binária.
        val ids = b.nId.copyOf(b.nTotal).also { it.sort() }.let { o ->
            var u = 0
            for (i in o.indices) if (i == 0 || o[i] != o[i - 1]) o[u++] = o[i]
            o.copyOf(u)
        }
        val n = ids.size
        val lat = DoubleArray(n); val lon = DoubleArray(n)
        for (i in 0 until b.nTotal) { val k = java.util.Arrays.binarySearch(ids, b.nId[i]); lat[k] = b.nLat[i]; lon[k] = b.nLon[i] }
        fun idx(id: Long): Int = java.util.Arrays.binarySearch(ids, id).let { if (it < 0) -1 else it }

        var somaLat = 0.0; var somaLon = 0.0
        for (i in 0 until n) { somaLat += lat[i]; somaLon += lon[i] }
        val proj = Projecao(somaLat / n, somaLon / n)

        // Quantas vezes cada nó aparece: cruzamento se em 2 ou mais lugares, ou ponta de via.
        val uso = IntArray(n)
        val viaIdx = ArrayList<IntArray>(b.viaNos.size)
        for (v in b.viaNos.indices) {
            val refs = b.viaNos[v]
            val ix = IntArray(refs.size) { idx(refs[it]) }
            viaIdx.add(ix)
            for (k in ix.indices) if (ix[k] >= 0) {
                uso[ix[k]]++
                if (k == 0 || k == ix.lastIndex) uso[ix[k]]++
            }
        }
        val noGrafo = IntArray(n) { -1 }
        val noX = FloatArrayList(); val noY = FloatArrayList()
        fun grafo(i: Int): Int {
            if (noGrafo[i] < 0) { noGrafo[i] = noX.size; noX.add(proj.x(lon[i])); noY.add(proj.y(lat[i])) }
            return noGrafo[i]
        }

        // Nomes
        val nomeId = HashMap<String, Int>(); val nomes = ArrayList<String>()
        fun idNome(s: String?): Int = if (s.isNullOrBlank()) -1 else nomeId.getOrPut(s.trim()) { nomes.add(s.trim()); nomes.size - 1 }

        val segA = IntArrayList(); val segB = IntArrayList(); val segComp = FloatArrayList()
        val segMao = ArrayList<Boolean>(); val segClasse = ByteArrayList(); val segNome = IntArrayList()
        val geoInicio = IntArrayList(); val geoX = FloatArrayList(); val geoY = FloatArrayList()

        for (v in viaIdx.indices) {
            if (v % 2000 == 0) progresso.avisar(EtapaPreparacao.Grafo, v.toFloat() / viaIdx.size)
            val ix = viaIdx[v].filter { it >= 0 }.toIntArray()
            if (ix.size < 2) continue
            val mao = b.viaMao[v]
            val nid = idNome(b.viaNome[v])
            var inicio = 0
            for (k in 1 until ix.size) {
                if (uso[ix[k]] >= 2 || k == ix.lastIndex) {
                    // segmento de ix[inicio] a ix[k]
                    val pts = if (mao == -1) (k downTo inicio).map { ix[it] } else (inicio..k).map { ix[it] }
                    var comp = 0.0
                    for (p in 1 until pts.size) comp += Geo.distancia(lat[pts[p - 1]], lon[pts[p - 1]], lat[pts[p]], lon[pts[p]])
                    val a = grafo(pts.first()); val bb = grafo(pts.last())
                    if (a != bb || comp > 0.5) {
                        segA.add(a); segB.add(bb); segComp.add(comp.toFloat()); segMao.add(mao != 0)
                        segClasse.add(b.viaClasse[v].toByte()); segNome.add(nid)
                        geoInicio.add(geoX.size)
                        for (p in pts) { geoX.add(proj.x(lon[p])); geoY.add(proj.y(lat[p])) }
                    }
                    inicio = k
                }
            }
        }
        geoInicio.add(geoX.size)
        val totalNos = noX.size
        val totalSeg = segA.size
        if (totalSeg == 0) throw PreparacaoException("Nenhuma rua encontrada nessa área.")

        // Maior parte fortemente conectada (Tarjan iterativo).
        progresso.avisar(EtapaPreparacao.Conexoes, 0f)
        val conectado = BooleanArray(totalSeg)
        run {
            val grau = IntArray(totalNos + 1)
            for (s in 0 until totalSeg) { grau[segA[s] + 1]++; if (!segMao[s]) grau[segB[s] + 1]++ }
            for (i in 0 until totalNos) grau[i + 1] += grau[i]
            val adj = IntArray(grau[totalNos]); val cur = grau.copyOf()
            for (s in 0 until totalSeg) { adj[cur[segA[s]]++] = segB[s]; if (!segMao[s]) adj[cur[segB[s]]++] = segA[s] }
            val comp = componentesFortes(totalNos, grau, adj)
            val tam = IntArray(totalNos)
            for (c in comp) tam[c]++
            val maior = tam.indices.maxByOrNull { tam[it] } ?: 0
            for (s in 0 until totalSeg) conectado[s] = comp[segA[s]] == maior && comp[segB[s]] == maior
        }

        // Bairros
        progresso.avisar(EtapaPreparacao.Bairros, 0f)
        val bairroId = HashMap<String, Int>(); val bairros = ArrayList<String>()
        fun idBairro(s: String) = bairroId.getOrPut(s) { bairros.add(s); bairros.size - 1 }
        val poligonos = b.poligonos.sortedBy { it.prioridade }
        val polId = IntArray(poligonos.size) { idBairro(poligonos[it].nome) }
        val pontos = b.pontosBairro.map { Triple(idBairro(it.first), proj.x(it.third), proj.y(it.second)) }
        fun bairroDe(x: Float, y: Float): Int {
            val la = proj.lat(y); val lo = proj.lon(x)
            for (p in poligonos.indices) if (poligonos[p].contem(la, lo)) return polId[p]
            var melhor = -1; var md = 2500f * 2500f
            for ((id, px, py) in pontos) {
                val d = (px - x) * (px - x) + (py - y) * (py - y)
                if (d < md) { md = d; melhor = id }
            }
            return melhor
        }
        val segBairro = IntArray(totalSeg)
        for (s in 0 until totalSeg) {
            if (s % 5000 == 0) progresso.avisar(EtapaPreparacao.Bairros, s.toFloat() / totalSeg)
            val meio = (geoInicio[s] + geoInicio[s + 1]) / 2
            segBairro[s] = bairroDe(geoX[meio], geoY[meio])
        }

        // Ruas: segmentos de mesmo nome ligados por um nó.
        progresso.avisar(EtapaPreparacao.Enderecos, 0f)
        val uf = UniaoBusca(totalSeg)
        run {
            val porNo = HashMap<Long, Int>()
            for (s in 0 until totalSeg) {
                val nm = segNome[s]
                if (nm < 0) continue
                for (no in intArrayOf(segA[s], segB[s])) {
                    val chave = no.toLong() * 1_000_003L + nm
                    val outro = porNo[chave]
                    if (outro == null) porNo[chave] = s else uf.unir(s, outro)
                }
            }
        }
        val ruaDeRaiz = HashMap<Int, Int>(); val ruaNome = IntArrayList()
        val segRua = IntArray(totalSeg) { s ->
            if (segNome[s] < 0) -1 else ruaDeRaiz.getOrPut(uf.raiz(s)) { ruaNome.add(segNome[s]); ruaNome.size - 1 }
        }

        val segConectadoFinal = conectado
        val centroX = centro?.let { proj.x(it.lon) } ?: 0f
        val centroY = centro?.let { proj.y(it.lat) } ?: 0f

        // Cidade provisória sem endereços, para usar a grade no encaixe dos endereços.
        val semEnd = Cidade(
            nome, proj, noX.toArray(), noY.toArray(), segA.toArray(), segB.toArray(), segComp.toArray(), segMao.toBooleanArray(),
            segClasse.toArray(), segNome.toArray(), segBairro, segRua, segConectadoFinal, geoInicio.toArray(), geoX.toArray(), geoY.toArray(),
            nomes.toTypedArray(), bairros.toTypedArray(), ruaNome.toArray(), IntArray(ruaNome.size + 1), IntArray(0), emptyArray(),
            FloatArray(0), FloatArray(0), centroX, centroY,
        )

        // Endereços: cada um vai para a rua de mesmo nome mais próxima (até 300 m).
        // Cada nome normalizado vira um número, para comparar rápido; o nome escrito se repete muito, então guarda o resultado.
        val idNorm = HashMap<String, Int>()
        val normDoNome = IntArray(nomes.size) { idNorm.getOrPut(semEnd.nomesNormalizados[it]) { idNorm.size } }
        val normDaRua = HashMap<String, Int>()
        // segmentos de cada nome, com a caixa de cada um: só olha os da rua certa, e só projeta os que podem estar mais perto
        val segsDoNome = Array(idNorm.size) { IntArrayList(8) }
        for (s in 0 until totalSeg) if (segNome[s] >= 0) segsDoNome[normDoNome[segNome[s]]].add(s)
        val caixa = FloatArray(totalSeg * 4)
        for (s in 0 until totalSeg) {
            var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
            for (k in geoInicio[s] until geoInicio[s + 1]) { x0 = minOf(x0, geoX[k]); x1 = maxOf(x1, geoX[k]); y0 = minOf(y0, geoY[k]); y1 = maxOf(y1, geoY[k]) }
            caixa[4 * s] = x0; caixa[4 * s + 1] = y0; caixa[4 * s + 2] = x1; caixa[4 * s + 3] = y1
        }
        val proj1 = Projetado()
        fun segmentoMaisPerto(nome: Int, x: Float, y: Float, raio: Double): Int {
            var melhor = -1; var d2 = raio * raio
            val l = segsDoNome[nome]
            for (k in 0 until l.size) {
                val s = l[k]
                val dx = maxOf(caixa[4 * s] - x, x - caixa[4 * s + 2], 0f).toDouble(); val dy = maxOf(caixa[4 * s + 1] - y, y - caixa[4 * s + 3], 0f).toDouble()
                if (dx * dx + dy * dy > d2) continue
                projetarNoSegmento(semEnd, s, x, y, proj1)
                if (proj1.dist2 < d2) { d2 = proj1.dist2; melhor = s }
            }
            return melhor
        }
        data class End(val rua: Int, val numero: Int, val texto: String, val x: Float, val y: Float)
        val ends = ArrayList<End>()
        val vistos = HashSet<String>()
        for (i in b.endRua.indices) {
            if (i % 5000 == 0) progresso.avisar(EtapaPreparacao.Enderecos, i.toFloat() / b.endRua.size)
            val alvo = normDaRua.getOrPut(b.endRua[i]) { idNorm[Texto.normalizar(b.endRua[i])] ?: -1 }
            if (alvo < 0) continue
            val num = Texto.numeroCasa(b.endNumero[i]) ?: continue
            val x = proj.x(b.endLon[i]); val y = proj.y(b.endLat[i])
            val seg = segmentoMaisPerto(alvo, x, y, 300.0)
            if (seg < 0) continue
            val rua = segRua[seg]
            // o mesmo número na mesma rua aparece às vezes duas vezes (prédio e entrada): fica o primeiro
            if (!vistos.add("$rua/${b.endNumero[i]}")) continue
            ends.add(End(rua, num, b.endNumero[i].trim(), x, y))
        }
        ends.sortWith(compareBy<End>({ it.rua }, { it.numero }))
        val ruaEndInicio = IntArray(ruaNome.size + 1)
        for (e in ends) ruaEndInicio[e.rua + 1]++
        for (r in 0 until ruaNome.size) ruaEndInicio[r + 1] += ruaEndInicio[r]

        return Cidade(
            nome, proj, semEnd.noX, semEnd.noY, semEnd.segA, semEnd.segB, semEnd.segComp, semEnd.segMaoUnica, semEnd.segClasse,
            semEnd.segNome, segBairro, segRua, segConectadoFinal, semEnd.geoInicio, semEnd.geoX, semEnd.geoY, semEnd.nomes, semEnd.bairros,
            semEnd.ruaNome, ruaEndInicio, IntArray(ends.size) { ends[it].numero }, Array(ends.size) { ends[it].texto },
            FloatArray(ends.size) { ends[it].x }, FloatArray(ends.size) { ends[it].y },
            if (centro != null) centroX else (semEnd.grade.minX + semEnd.grade.colunas * semEnd.grade.tamanho / 2),
            if (centro != null) centroY else (semEnd.grade.minY + semEnd.grade.linhas * semEnd.grade.tamanho / 2),
        )
    }

    /** Componentes fortemente conectados (Tarjan, sem recursão). Devolve o número do componente de cada nó. */
    internal fun componentesFortes(n: Int, inicio: IntArray, adj: IntArray): IntArray {
        val indice = IntArray(n) { -1 }; val baixo = IntArray(n); val naPilha = BooleanArray(n)
        val pilha = IntArray(n); var topo = 0
        val comp = IntArray(n) { -1 }
        val chamada = IntArray(n); val proxArco = IntArray(n)
        var contador = 0; var totalComp = 0
        for (raiz in 0 until n) {
            if (indice[raiz] >= 0) continue
            var sp = 0
            chamada[sp++] = raiz
            indice[raiz] = contador; baixo[raiz] = contador; contador++
            pilha[topo++] = raiz; naPilha[raiz] = true; proxArco[raiz] = inicio[raiz]
            while (sp > 0) {
                val v = chamada[sp - 1]
                if (proxArco[v] < inicio[v + 1]) {
                    val w = adj[proxArco[v]++]
                    if (indice[w] < 0) {
                        indice[w] = contador; baixo[w] = contador; contador++
                        pilha[topo++] = w; naPilha[w] = true; proxArco[w] = inicio[w]
                        chamada[sp++] = w
                    } else if (naPilha[w]) {
                        baixo[v] = minOf(baixo[v], indice[w])
                    }
                } else {
                    sp--
                    if (sp > 0) { val pai = chamada[sp - 1]; baixo[pai] = minOf(baixo[pai], baixo[v]) }
                    if (baixo[v] == indice[v]) {
                        while (true) {
                            val w = pilha[--topo]; naPilha[w] = false; comp[w] = totalComp
                            if (w == v) break
                        }
                        totalComp++
                    }
                }
            }
        }
        return comp
    }
}

internal class UniaoBusca(n: Int) {
    private val pai = IntArray(n) { it }
    fun raiz(x: Int): Int {
        var r = x
        while (pai[r] != r) r = pai[r]
        var y = x
        while (pai[y] != r) { val p = pai[y]; pai[y] = r; y = p }
        return r
    }
    fun unir(a: Int, b: Int) { val ra = raiz(a); val rb = raiz(b); if (ra != rb) pai[ra] = rb }
}

internal class IntArrayList(capacidade: Int = 1024) {
    private var a = IntArray(capacidade); var size = 0; private set
    fun add(v: Int) { if (size == a.size) a = a.copyOf(size * 2); a[size++] = v }
    operator fun get(i: Int) = a[i]
    fun toArray() = a.copyOf(size)
}

internal class FloatArrayList {
    private var a = FloatArray(1024); var size = 0; private set
    fun add(v: Float) { if (size == a.size) a = a.copyOf(size * 2); a[size++] = v }
    operator fun get(i: Int) = a[i]
    fun toArray() = a.copyOf(size)
}

internal class ByteArrayList {
    private var a = ByteArray(1024); var size = 0; private set
    fun add(v: Byte) { if (size == a.size) a = a.copyOf(size * 2); a[size++] = v }
    fun toArray() = a.copyOf(size)
}
