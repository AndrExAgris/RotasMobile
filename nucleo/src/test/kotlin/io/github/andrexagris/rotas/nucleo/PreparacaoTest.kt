package io.github.andrexagris.rotas.nucleo

import io.github.andrexagris.rotas.nucleo.CidadeTeste.Companion.GRAU_LAT_M
import io.github.andrexagris.rotas.nucleo.CidadeTeste.Companion.GRAU_LON_M
import io.github.andrexagris.rotas.nucleo.CidadeTeste.Companion.LAT0
import io.github.andrexagris.rotas.nucleo.CidadeTeste.Companion.LON0
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader

/**
 * Cidade em grade 4×4, 100 m entre cruzamentos (x para o leste, y para o norte, em metros):
 * ruas H0..H3 (horizontais, y = 0, 100, 200, 300) e V0..V3 (verticais). H1 é mão única para o leste.
 * Uma rua isolada a 2 km e uma rua de mão única sem saída ficam fora das rotas.
 */
object Grade4 {
    fun lat(y: Double) = LAT0 + y * GRAU_LAT_M
    fun lon(x: Double) = LON0 + x * GRAU_LON_M

    fun montar(comEnderecos: Boolean = true): CidadeTeste {
        val t = CidadeTeste()
        val id = Array(4) { i -> LongArray(4) { j -> t.no(lat(j * 100.0), lon(i * 100.0)) } } // id[x][y]
        for (j in 0..3) t.via((0..3).map { id[it][j] }, "Rua H$j", oneway = if (j == 1) "yes" else null)
        for (i in 0..3) t.via((0..3).map { id[i][it] }, "Rua V$i")
        // isolada
        val a = t.no(lat(2000.0), lon(2000.0)); val b = t.no(lat(2000.0), lon(2100.0))
        t.via(listOf(a, b), "Rua Isolada")
        // mão única sem saída saindo de (300, 300) para o leste
        val c = t.no(lat(300.0), lon(400.0))
        t.via(listOf(id[3][3], c), "Rua Sem Saída", oneway = "yes")
        t.bairro("Centro", lat(-50.0), lon(-50.0), lat(150.0), lon(350.0))
        t.bairro("Glória", lat(150.0), lon(-50.0), lat(350.0), lon(450.0))
        if (comEnderecos) {
            // H0 tem números de 10 (x = 0) a 310 (x = 300), um pouco ao sul da rua
            for (k in 0..3) t.endereco(lat(-8.0), lon(k * 100.0), "Rua H0", (10 + k * 100).toString())
            // V2 tem um só número conhecido: 80 em y = 80
            t.endereco(lat(80.0), lon(208.0), "R. V2", "80")
        }
        return t
    }
}

class PreparacaoTest {

    @Test
    fun leitorJson() {
        val j = LeitorJson(StringReader("""{"a":[1,-2.5e1,"x\"y\u00e9",true,null,{"b":{}}],"c":"d"}"""))
        assertEquals(LeitorJson.Token.InicioObjeto, j.proximo())
        assertEquals(LeitorJson.Token.Nome, j.proximo()); assertEquals("a", j.valor)
        assertEquals(LeitorJson.Token.InicioLista, j.proximo())
        assertEquals(1.0, j.lerDouble(), 0.0)
        assertEquals(-25.0, j.lerDouble(), 0.0)
        assertEquals("x\"yé", j.lerTextoValor())
        assertEquals(LeitorJson.Token.Booleano, j.proximo())
        assertEquals(LeitorJson.Token.Nulo, j.proximo())
        j.pularValor()
        assertEquals(LeitorJson.Token.FimLista, j.proximo())
        assertEquals(LeitorJson.Token.Nome, j.proximo()); assertEquals("c", j.valor)
        assertEquals("d", j.lerTextoValor())
        assertEquals(LeitorJson.Token.FimObjeto, j.proximo())
    }

    @Test
    fun montaGrafoComMaoUnicaEConexao() {
        val c = Grade4.montar().preparar()
        // 16 cruzamentos + 2 da isolada + 1 do fim da sem saída
        assertEquals(19, c.totalNos)
        // 4 horizontais × 3 + 4 verticais × 3 + isolada + sem saída
        assertEquals(26, c.totalSegmentos)
        val nome = { s: Int -> c.nomes[c.segNome[s]] }
        for (s in 0 until c.totalSegmentos) {
            when (nome(s)) {
                "Rua Isolada", "Rua Sem Saída" -> assertFalse("${nome(s)} não pode servir para rotas", c.segConectado[s])
                else -> assertTrue(c.segConectado[s])
            }
            assertEquals(nome(s) == "Rua H1" || nome(s) == "Rua Sem Saída", c.segMaoUnica[s])
            if (c.segConectado[s]) assertEquals(100.0, c.segComp[s].toDouble(), 0.5)
        }
        // arcos: 11 mão dupla × 2 + 3 mão única (a isolada e a sem saída não entram)
        assertEquals(21 * 2 + 3, c.arcDestino.size)
        // uma rua por nome
        assertEquals(10, c.totalRuas)
    }

    @Test
    fun bairrosEEnderecos() {
        val c = Grade4.montar().preparar()
        val h0 = (0 until c.totalRuas).first { c.nomes[c.ruaNome[it]] == "Rua H0" }
        val h3 = (0 until c.totalRuas).first { c.nomes[c.ruaNome[it]] == "Rua H3" }
        assertEquals(listOf("Centro"), c.ruaBairros[h0].map { c.bairros[it] })
        assertEquals(listOf("Glória"), c.ruaBairros[h3].map { c.bairros[it] })
        // "R. V2" casa com "Rua V2" pela normalização
        val v2 = (0 until c.totalRuas).first { c.nomes[c.ruaNome[it]] == "Rua V2" }
        assertEquals(1, c.ruaEndInicio[v2 + 1] - c.ruaEndInicio[v2])
        assertEquals(listOf(10, 110, 210, 310), (c.ruaEndInicio[h0] until c.ruaEndInicio[h0 + 1]).map { c.endNumero[it] })
    }

    @Test
    fun arquivoIdaEVolta() {
        val c = Grade4.montar().preparar()
        val bytes = ByteArrayOutputStream().also { c.salvar(it) }.toByteArray()
        conferirIgual(c, Cidade.carregar(ByteArrayInputStream(bytes)))
    }

    private fun conferirIgual(c: Cidade, d: Cidade) {
        fun perto(o: String, a: FloatArray, b: FloatArray) {
            assertEquals(o, a.size, b.size)
            for (i in a.indices) assertEquals("$o[$i]", a[i], b[i], 0.06f)
        }
        assertEquals(c.nome, d.nome)
        assertEquals(c.centroX, d.centroX); assertEquals(c.centroY, d.centroY)
        perto("noX", c.noX, d.noX); perto("noY", c.noY, d.noY); perto("segComp", c.segComp, d.segComp)
        perto("geoX", c.geoX, d.geoX); perto("geoY", c.geoY, d.geoY); perto("endX", c.endX, d.endX); perto("endY", c.endY, d.endY)
        for ((a, b) in listOf(c.segA to d.segA, c.segB to d.segB, c.segNome to d.segNome, c.segBairro to d.segBairro, c.segRua to d.segRua,
            c.geoInicio to d.geoInicio, c.ruaNome to d.ruaNome, c.ruaEndInicio to d.ruaEndInicio, c.endNumero to d.endNumero, c.arcDestino to d.arcDestino)) {
            assertEquals(a.toList(), b.toList())
        }
        assertEquals(c.segClasse.toList(), d.segClasse.toList())
        assertEquals(c.segConectado.toList(), d.segConectado.toList()); assertEquals(c.segMaoUnica.toList(), d.segMaoUnica.toList())
        assertEquals(c.nomes.toList(), d.nomes.toList()); assertEquals(c.bairros.toList(), d.bairros.toList())
        assertEquals(c.endTexto.toList(), d.endTexto.toList())
    }

    /** As cidades preparadas nas versões 0.1 e 0.2 do app continuam abrindo. */
    @Test
    fun leArquivoDaVersao1() {
        val c = Grade4.montar().apply { endereco(Grade4.lat(-8.0), Grade4.lon(120.0), "Rua H0", "131A") }.preparar()
        val saida = ByteArrayOutputStream()
        java.io.DataOutputStream(java.util.zip.GZIPOutputStream(saida)).use { o ->
            fun ints(a: IntArray) { o.writeInt(a.size); a.forEach(o::writeInt) }
            fun floats(a: FloatArray) { o.writeInt(a.size); a.forEach(o::writeFloat) }
            fun textos(a: Array<String>) { o.writeInt(a.size); a.forEach(o::writeUTF) }
            fun logicos(a: BooleanArray) { o.writeInt(a.size); a.forEach(o::writeBoolean) }
            o.writeInt(0x524F5441); o.writeInt(1); o.writeUTF(c.nome)
            o.writeDouble(c.projecao.lat0); o.writeDouble(c.projecao.lon0); o.writeFloat(c.centroX); o.writeFloat(c.centroY)
            textos(c.nomes); textos(c.bairros); floats(c.noX); floats(c.noY); ints(c.segA); ints(c.segB); floats(c.segComp)
            logicos(c.segMaoUnica); o.writeInt(c.segClasse.size); o.write(c.segClasse)
            ints(c.segNome); ints(c.segBairro); ints(c.segRua); logicos(c.segConectado)
            ints(c.geoInicio); floats(c.geoX); floats(c.geoY); ints(c.ruaNome); ints(c.ruaEndInicio)
            ints(c.endNumero); textos(c.endTexto); floats(c.endX); floats(c.endY)
        }
        conferirIgual(c, Cidade.carregar(ByteArrayInputStream(saida.toByteArray())))
    }

    @Test
    fun encaixeNoTrechoMaisProximo() {
        val c = Grade4.montar().preparar()
        val p = c.projecao
        // perto de V1 (x = 100), entre y = 0 e 100, a 20 m para o leste
        val e = Encaixador.encaixar(c, p.x(Grade4.lon(120.0)), p.y(Grade4.lat(40.0)))!!
        assertEquals("Rua V1", c.nomes[c.segNome[e.seg]])
        assertEquals(20.0, e.distancia, 1.0)
        // a rua isolada fica de fora do encaixe para rotas, mesmo estando mais perto
        val e2 = Encaixador.encaixar(c, p.x(Grade4.lon(2050.0)), p.y(Grade4.lat(2000.0)))!!
        assertTrue(c.segConectado[e2.seg])
    }

    @Test
    fun consultaOverpass() {
        val q = Overpass.consulta(AreaDownload.Municipio(296650))
        assertTrue(q.contains("area(id:3600296650)"))
        assertTrue(q.contains("addr:housenumber"))
        val r = Overpass.consulta(AreaDownload.Retangulo(-26.4, -48.9, -26.2, -48.7))
        assertTrue(r.contains("(-26.4,-48.9,-26.2,-48.7)"))
        assertFalse(r.contains("area.a"))
    }

    @Test(expected = PreparacaoException::class)
    fun semRuas() {
        CidadeTeste().also { it.endereco(LAT0, LON0, "Rua X", "1") }.preparar()
    }
}
