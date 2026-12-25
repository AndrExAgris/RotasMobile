package io.github.andrexagris.rotas.nucleo

import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.PI
import kotlin.math.cos

/** Tipo de via, do mais importante (0) ao menos (5). Define a espessura no mapa e quais nomes aparecem. */
object ClasseVia {
    const val EXPRESSA = 0
    const val PRINCIPAL = 1
    const val SECUNDARIA = 2
    const val TERCIARIA = 3
    const val LOCAL = 4
    const val SERVICO = 5
}

/**
 * Projeção plana local (metros) em torno de um ponto de origem. Numa cidade, o erro é desprezível e
 * simplifica encaixe, índice em grade, interpolação de números e desenho do mapa.
 */
class Projecao(val lat0: Double, val lon0: Double) {
    private val mLat = PI / 180 * Geo.RAIO_TERRA
    private val mLon = mLat * cos(lat0 * PI / 180)
    fun x(lon: Double) = ((lon - lon0) * mLon).toFloat()
    fun y(lat: Double) = ((lat - lat0) * mLat).toFloat()
    fun lat(y: Float) = lat0 + y / mLat
    fun lon(x: Float) = lon0 + x / mLon
    fun ponto(x: Float, y: Float) = Ponto(lat(y), lon(x))
}

/**
 * Uma cidade preparada: tudo o que o app precisa para funcionar offline.
 *
 * - Nós: cruzamentos e pontas de rua, em metros na projeção local.
 * - Segmentos: trechos de rua entre dois nós, com geometria, comprimento real, mão (dupla ou só de A para B),
 *   tipo de via, nome, bairro e rua. Só os segmentos [conectado] (maior parte fortemente conectada) servem para rotas.
 * - Ruas: segmentos de mesmo nome ligados entre si. Cada rua tem os números de casa conhecidos.
 */
class Cidade(
    val nome: String,
    val projecao: Projecao,
    val noX: FloatArray,
    val noY: FloatArray,
    val segA: IntArray,
    val segB: IntArray,
    val segComp: FloatArray,
    /** true = mão única, só de A para B. */
    val segMaoUnica: BooleanArray,
    val segClasse: ByteArray,
    val segNome: IntArray,
    val segBairro: IntArray,
    val segRua: IntArray,
    val segConectado: BooleanArray,
    /** Geometria do segmento s: pontos geoInicio[s] até geoInicio[s+1]-1, incluindo as pontas. */
    val geoInicio: IntArray,
    val geoX: FloatArray,
    val geoY: FloatArray,
    val nomes: Array<String>,
    val bairros: Array<String>,
    val ruaNome: IntArray,
    /** Endereços conhecidos, ordenados por rua e número: os da rua r vão de ruaEndInicio[r] a ruaEndInicio[r+1]-1. */
    val ruaEndInicio: IntArray,
    val endNumero: IntArray,
    val endTexto: Array<String>,
    val endX: FloatArray,
    val endY: FloatArray,
    /** Centro da cidade (marco zero aproximado), para orientar ruas sem número conhecido. */
    val centroX: Float,
    val centroY: Float,
) {
    val totalNos get() = noX.size
    val totalSegmentos get() = segA.size
    val totalRuas get() = ruaNome.size

    // ---------- Índices montados ao carregar ----------

    /** Arcos dirigidos (CSR por nó de origem), só dos segmentos conectados. */
    val arcInicio: IntArray
    val arcDestino: IntArray
    val arcPeso: FloatArray
    val arcSeg: IntArray

    /** Segmentos de cada rua (CSR). */
    val ruaSegInicio: IntArray
    val ruaSegLista: IntArray

    /** Bairros de cada rua, do que tem mais metros de rua ao que tem menos. */
    val ruaBairros: Array<IntArray>

    val nomesNormalizados: Array<String> = Array(nomes.size) { Texto.normalizar(nomes[it]) }

    val grade: Grade

    init {
        val n = noX.size
        val grau = IntArray(n + 1)
        for (s in segA.indices) if (segConectado[s]) {
            grau[segA[s]]++
            if (!segMaoUnica[s]) grau[segB[s]]++
        }
        arcInicio = IntArray(n + 1)
        for (i in 0 until n) arcInicio[i + 1] = arcInicio[i] + grau[i]
        val m = arcInicio[n]
        arcDestino = IntArray(m); arcPeso = FloatArray(m); arcSeg = IntArray(m)
        val cursor = arcInicio.copyOf()
        for (s in segA.indices) if (segConectado[s]) {
            var k = cursor[segA[s]]++
            arcDestino[k] = segB[s]; arcPeso[k] = segComp[s]; arcSeg[k] = s
            if (!segMaoUnica[s]) {
                k = cursor[segB[s]]++
                arcDestino[k] = segA[s]; arcPeso[k] = segComp[s]; arcSeg[k] = s
            }
        }

        val r = ruaNome.size
        val cont = IntArray(r + 1)
        for (s in segRua.indices) if (segRua[s] >= 0) cont[segRua[s] + 1]++
        for (i in 0 until r) cont[i + 1] += cont[i]
        ruaSegInicio = cont.copyOf()
        ruaSegLista = IntArray(cont[r])
        val c2 = cont.copyOf()
        for (s in segRua.indices) if (segRua[s] >= 0) ruaSegLista[c2[segRua[s]]++] = s

        ruaBairros = Array(r) { rua ->
            val metros = HashMap<Int, Float>()
            for (k in ruaSegInicio[rua] until ruaSegInicio[rua + 1]) {
                val s = ruaSegLista[k]
                if (segBairro[s] >= 0) metros[segBairro[s]] = (metros[segBairro[s]] ?: 0f) + segComp[s]
            }
            metros.entries.sortedByDescending { it.value }.map { it.key }.toIntArray()
        }

        grade = Grade(this)
    }

    fun ponto(x: Float, y: Float) = projecao.ponto(x, y)

    // ---------- Arquivo ----------

    fun salvar(arquivo: File) {
        val tmp = File(arquivo.path + ".tmp")
        tmp.outputStream().use { salvar(it) }
        // renomear por cima troca o arquivo de uma vez: nunca fica sem nenhum dos dois
        if (!tmp.renameTo(arquivo)) throw java.io.IOException("Não foi possível gravar ${arquivo.name}")
    }

    /**
     * Versão 2: inteiros em tamanho variável, coordenadas em decímetros guardadas como diferença para a anterior e as
     * pontas dos segmentos aproveitadas dos nós. Fica com cerca de metade do tamanho da versão 1, que continua sendo lida.
     */
    fun salvar(saida: OutputStream) {
        DataOutputStream(BufferedOutputStream(object : GZIPOutputStream(saida, 1 shl 16) { init { def.setLevel(9) } }, 1 shl 16)).use { o ->
            o.writeInt(MAGICO); o.writeInt(VERSAO_ARQUIVO)
            o.writeUTF(nome)
            o.writeDouble(projecao.lat0); o.writeDouble(projecao.lon0)
            o.writeFloat(centroX); o.writeFloat(centroY)
            o.escreverStrings(nomes); o.escreverStrings(bairros)
            o.diferencas(noX.size) { dm(noX[it]) }; o.diferencas(noY.size) { dm(noY[it]) }
            val m = totalSegmentos
            o.diferencas(m) { segA[it] }
            for (s in 0 until m) o.comSinal(segB[s] - segA[s])
            for (s in 0 until m) o.semSinal(dm(segComp[s]))
            for (s in 0 until m) o.writeByte((if (segMaoUnica[s]) 1 else 0) or (if (segConectado[s]) 2 else 0) or (segClasse[s].toInt() shl 2))
            o.diferencas(m) { segNome[it] }; o.diferencas(m) { segBairro[it] }; o.diferencas(m) { segRua[it] }
            // geometria: só os pontos do meio; as pontas são os nós A e B
            for (s in 0 until m) o.semSinal(geoInicio[s + 1] - geoInicio[s] - 2)
            for (eixo in 0..1) {
                val g = if (eixo == 0) geoX else geoY; val no = if (eixo == 0) noX else noY
                for (s in 0 until m) {
                    var ant = dm(no[segA[s]])
                    for (k in geoInicio[s] + 1 until geoInicio[s + 1] - 1) { val v = dm(g[k]); o.comSinal(v - ant); ant = v }
                }
            }
            o.diferencas(ruaNome.size) { ruaNome[it] }
            for (r in 0 until totalRuas) o.semSinal(ruaEndInicio[r + 1] - ruaEndInicio[r])
            o.diferencas(endNumero.size) { endNumero[it] }
            // o texto quase sempre é o próprio número: guarda só os diferentes ("123A")
            for (i in endTexto.indices) o.writeUTF(if (endTexto[i] == endNumero[i].toString()) "" else endTexto[i])
            o.diferencas(endX.size) { dm(endX[it]) }; o.diferencas(endY.size) { dm(endY[it]) }
        }
    }

    companion object {
        private const val MAGICO = 0x524F5441 // "ROTA"
        const val VERSAO_ARQUIVO = 2

        fun carregar(arquivo: File): Cidade = arquivo.inputStream().use { carregar(it) }

        fun carregar(entrada: InputStream): Cidade {
            // descompacta tudo de uma vez: ler byte a byte da memória é bem mais rápido
            DataInputStream(Bytes(GZIPInputStream(entrada, 1 shl 16).use { it.readBytes() })).use { i ->
                if (i.readInt() != MAGICO) throw java.io.IOException("Arquivo de cidade inválido")
                val v = i.readInt()
                if (v != 1 && v != VERSAO_ARQUIVO) throw java.io.IOException("Arquivo de cidade de outra versão ($v): prepare a cidade de novo")
                val nome = i.readUTF()
                val proj = Projecao(i.readDouble(), i.readDouble())
                val cx = i.readFloat(); val cy = i.readFloat()
                val nomes = i.lerStrings(); val bairros = i.lerStrings()
                if (v == 2) return i.lerVersao2(nome, proj, cx, cy, nomes, bairros)
                val noX = i.lerFloats(); val noY = i.lerFloats()
                val segA = i.lerInts(); val segB = i.lerInts(); val segComp = i.lerFloats()
                val mao = BooleanArray(i.readInt()) { i.readBoolean() }
                val classe = ByteArray(i.readInt()).also { i.readFully(it) }
                val segNome = i.lerInts(); val segBairro = i.lerInts(); val segRua = i.lerInts()
                val conectado = BooleanArray(i.readInt()) { i.readBoolean() }
                val geoInicio = i.lerInts(); val geoX = i.lerFloats(); val geoY = i.lerFloats()
                val ruaNome = i.lerInts(); val ruaEndInicio = i.lerInts()
                val endNumero = i.lerInts(); val endTexto = i.lerStrings(); val endX = i.lerFloats(); val endY = i.lerFloats()
                return Cidade(
                    nome, proj, noX, noY, segA, segB, segComp, mao, classe, segNome, segBairro, segRua, conectado,
                    geoInicio, geoX, geoY, nomes, bairros, ruaNome, ruaEndInicio, endNumero, endTexto, endX, endY, cx, cy,
                )
            }
        }

        /** Como o ByteArrayInputStream, mas sem a sincronização em cada leitura. */
        private class Bytes(private val a: ByteArray) : InputStream() {
            private var p = 0
            override fun read(): Int = if (p < a.size) a[p++].toInt() and 0xFF else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                val n = minOf(len, a.size - p)
                if (n <= 0) return -1
                a.copyInto(b, off, p, p + n); p += n
                return n
            }
        }

        private fun DataInputStream.lerVersao2(nome: String, proj: Projecao, cx: Float, cy: Float, nomes: Array<String>, bairros: Array<String>): Cidade {
            val noX = lerMetros(); val noY = lerMetros()
            val segA = lerDiferencas(); val m = segA.size
            val segB = IntArray(m) { segA[it] + lerComSinal() }
            val segComp = FloatArray(m) { lerSemSinal() / 10f }
            val mao = BooleanArray(m); val conectado = BooleanArray(m); val classe = ByteArray(m)
            for (s in 0 until m) { val b = readUnsignedByte(); mao[s] = b and 1 != 0; conectado[s] = b and 2 != 0; classe[s] = (b shr 2).toByte() }
            val segNome = lerDiferencas(); val segBairro = lerDiferencas(); val segRua = lerDiferencas()
            val geoInicio = IntArray(m + 1)
            for (s in 0 until m) geoInicio[s + 1] = geoInicio[s] + lerSemSinal() + 2
            val geo = Array(2) { eixo ->
                val no = if (eixo == 0) noX else noY
                val g = FloatArray(geoInicio[m])
                for (s in 0 until m) {
                    g[geoInicio[s]] = no[segA[s]]; g[geoInicio[s + 1] - 1] = no[segB[s]]
                    var ant = dm(no[segA[s]])
                    for (k in geoInicio[s] + 1 until geoInicio[s + 1] - 1) { ant += lerComSinal(); g[k] = ant / 10f }
                }
                g
            }
            val ruaNome = lerDiferencas()
            val ruaEndInicio = IntArray(ruaNome.size + 1)
            for (r in ruaNome.indices) ruaEndInicio[r + 1] = ruaEndInicio[r] + lerSemSinal()
            val endNumero = lerDiferencas()
            val endTexto = Array(endNumero.size) { i -> readUTF().ifEmpty { endNumero[i].toString() } }
            val endX = lerMetros(); val endY = lerMetros()
            return Cidade(
                nome, proj, noX, noY, segA, segB, segComp, mao, classe, segNome, segBairro, segRua, conectado,
                geoInicio, geo[0], geo[1], nomes, bairros, ruaNome, ruaEndInicio, endNumero, endTexto, endX, endY, cx, cy,
            )
        }

        /** Metros em decímetros inteiros: 5 cm de erro no máximo, bem menos que a precisão do mapa. */
        private fun dm(v: Float) = Math.round(v * 10)

        private fun DataOutputStream.semSinal(v: Int) {
            var x = v
            while (x and 0x7F.inv() != 0) { writeByte((x and 0x7F) or 0x80); x = x ushr 7 }
            writeByte(x)
        }
        private fun DataOutputStream.comSinal(v: Int) = semSinal((v shl 1) xor (v shr 31))
        /** Tamanho e valores, cada um como diferença para o anterior. */
        private inline fun DataOutputStream.diferencas(n: Int, valor: (Int) -> Int) {
            semSinal(n)
            var ant = 0
            for (i in 0 until n) { val v = valor(i); comSinal(v - ant); ant = v }
        }
        private fun DataInputStream.lerSemSinal(): Int {
            var v = 0; var desl = 0
            while (true) { val b = readUnsignedByte(); v = v or ((b and 0x7F) shl desl); if (b and 0x80 == 0) return v; desl += 7 }
        }
        private fun DataInputStream.lerComSinal() = lerSemSinal().let { (it ushr 1) xor -(it and 1) }
        private fun DataInputStream.lerDiferencas(): IntArray { var ant = 0; return IntArray(lerSemSinal()) { ant += lerComSinal(); ant } }
        private fun DataInputStream.lerMetros(): FloatArray { var ant = 0; return FloatArray(lerSemSinal()) { ant += lerComSinal(); ant / 10f } }

        private fun DataOutputStream.escreverStrings(a: Array<String>) { writeInt(a.size); a.forEach { writeUTF(it) } }
        private fun DataInputStream.lerInts() = IntArray(readInt()) { readInt() }
        private fun DataInputStream.lerFloats() = FloatArray(readInt()) { readFloat() }
        private fun DataInputStream.lerStrings() = Array(readInt()) { readUTF() }
    }
}

/**
 * Índice em grade dos segmentos: cada célula guarda os segmentos que passam por ela. Serve para achar
 * rápido o trecho de rua mais próximo de um ponto (encaixe) e para o mapa só olhar o que está na tela.
 */
class Grade(private val c: Cidade, val tamanho: Float = 200f) {
    val minX: Float
    val minY: Float
    val colunas: Int
    val linhas: Int
    private val inicio: IntArray
    private val lista: IntArray

    init {
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        for (k in c.geoX.indices) {
            val x = c.geoX[k]; val y = c.geoY[k]
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        if (c.geoX.isEmpty()) { x0 = 0f; y0 = 0f; x1 = 0f; y1 = 0f }
        minX = x0; minY = y0
        colunas = ((x1 - x0) / tamanho).toInt() + 1
        linhas = ((y1 - y0) / tamanho).toInt() + 1
        val cont = IntArray(colunas * linhas + 1)
        percorrer { cel, _ -> cont[cel + 1]++ }
        for (i in 0 until colunas * linhas) cont[i + 1] += cont[i]
        inicio = cont.copyOf()
        lista = IntArray(cont.last())
        percorrer { cel, s -> lista[cont[cel]++] = s }
    }

    /** Chama f(célula, segmento) uma vez para cada célula tocada pela caixa de cada pedaço de cada segmento. */
    private inline fun percorrer(f: (Int, Int) -> Unit) {
        val marca = IntArray(colunas * linhas) { -1 }
        for (s in 0 until c.totalSegmentos) {
            for (k in c.geoInicio[s] until c.geoInicio[s + 1] - 1) {
                val ax = col(c.geoX[k]); val bx = col(c.geoX[k + 1])
                val ay = lin(c.geoY[k]); val by = lin(c.geoY[k + 1])
                for (cx in minOf(ax, bx)..maxOf(ax, bx)) for (cy in minOf(ay, by)..maxOf(ay, by)) {
                    val cel = cy * colunas + cx
                    if (marca[cel] != s) { marca[cel] = s; f(cel, s) }
                }
            }
        }
    }

    fun col(x: Float) = ((x - minX) / tamanho).toInt().coerceIn(0, colunas - 1)
    fun lin(y: Float) = ((y - minY) / tamanho).toInt().coerceIn(0, linhas - 1)

    inline fun segmentosNaCelula(cx: Int, cy: Int, f: (Int) -> Unit) {
        if (cx < 0 || cy < 0 || cx >= colunas || cy >= linhas) return
        val cel = cy * colunas + cx
        for (k in inicioDe(cel) until inicioDe(cel + 1)) f(segDe(k))
    }

    fun inicioDe(cel: Int) = inicio[cel]
    fun segDe(k: Int) = lista[k]
}
