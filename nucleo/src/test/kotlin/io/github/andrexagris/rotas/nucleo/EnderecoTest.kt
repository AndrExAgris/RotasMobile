package io.github.andrexagris.rotas.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnderecoTest {
    private val c = Grade4.montar().preparar(centro = Ponto(Grade4.lat(0.0), Grade4.lon(0.0)))
    private val busca = BuscaEndereco(c)
    private fun x(m: Double) = c.projecao.x(Grade4.lon(m))
    private fun y(m: Double) = c.projecao.y(Grade4.lat(m))

    @Test
    fun normalizacao() {
        assertEquals("avenida doutor joao colin", Texto.normalizar("Av. Dr. João Colin"))
        assertEquals("rua xv de novembro", Texto.normalizar("R. XV de Novembro"))
        assertEquals(123, Texto.numeroCasa("123A"))
        assertEquals(10, Texto.numeroCasa("10-20"))
        assertEquals(null, Texto.numeroCasa("s/n"))
        assertEquals("850 m", Texto.distancia(849.6))
        assertEquals("12,3 km", Texto.distancia(12_340.0))
    }

    @Test
    fun buscaPorPalavrasSemAcentoESemTipo() {
        val r = busca.buscarRuas("h0")
        assertEquals("Rua H0", r.first().nome)
        assertEquals(listOf("Centro"), r.first().bairros)
        assertTrue(busca.buscarRuas("rua sem saida").any { it.nome == "Rua Sem Saída" })
        assertTrue(busca.buscarRuas("xyz").isEmpty())
    }

    private fun rua(nome: String) = (0 until c.totalRuas).first { c.nomes[c.ruaNome[it]] == nome }

    @Test
    fun interpolaEntreNumerosConhecidos() {
        // H0: 10 em x = 0, 110 em x = 100, …: o 160 fica em x = 150
        val e = busca.localizar(rua("Rua H0"), 160)
        assertEquals(Precisao.Interpolado, e.precisao)
        assertEquals(x(150.0), e.x, 1.5f)
        assertEquals(y(0.0), e.y, 1.5f)
        assertEquals("Rua H0, 160", e.texto)
        val exato = busca.localizar(rua("Rua H0"), 210)
        assertEquals(Precisao.Conhecido, exato.precisao)
        assertEquals(x(200.0), exato.x, 1.5f)
    }

    @Test
    fun regraMetricaOrientadaPeloNumeroConhecido() {
        // V2 tem só o 80 em y = 80: a rua começa em y = 0; o 60 fica em y = 60
        val e = busca.localizar(rua("Rua V2"), 60)
        assertEquals(Precisao.Metrico, e.precisao)
        assertEquals(x(200.0), e.x, 1.5f)
        assertEquals(y(60.0), e.y, 2f)
    }

    @Test
    fun regraMetricaOrientadaPeloCentro() {
        // V3 não tem números; o centro da cidade fica em (0, 0), então a rua começa em y = 0
        val e = busca.localizar(rua("Rua V3"), 250)
        assertEquals(Precisao.Metrico, e.precisao)
        assertEquals(y(250.0), e.y, 2f)
    }

    @Test
    fun semPistaNoMeioDaRua() {
        val sem = busca.localizar(rua("Rua V3"), null)
        assertEquals(Precisao.MeioDaRua, sem.precisao)
        assertEquals(y(150.0), sem.y, 2f)
        // número maior que a rua (300 m), sem números conhecidos: meio
        val longe = busca.localizar(rua("Rua V3"), 5000)
        assertEquals(Precisao.MeioDaRua, longe.precisao)
        assertEquals("Rua V3, 5000", longe.texto)
    }

    @Test
    fun descreverPonto() {
        assertEquals("Rua H0, 110 - Centro", busca.descrever(x(102.0), y(-3.0)))
        assertEquals("Rua H3 - Glória", busca.descrever(x(150.0), y(305.0)))
    }
}
