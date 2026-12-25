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

    // ---------- busca numa linha só ----------

    /** Ruas com nomes de verdade, uma por linha, com números. "Rua Blumenau" existe em dois bairros. */
    private val ruasReais = CidadeTeste().run {
        fun rua(nome: String, y: Double, x0: Double = 0.0, numeros: IntRange? = null) {
            via((0..5).map { no(Grade4.lat(y), Grade4.lon(x0 + it * 100.0)) }, nome)
            numeros?.let { for (n in it step 100) endereco(Grade4.lat(y + 5), Grade4.lon(x0 + n), nome, "$n") }
        }
        bairro("Centro", Grade4.lat(-50.0), Grade4.lon(-50.0), Grade4.lat(2000.0), Grade4.lon(1000.0))
        bairro("Vila Nova", Grade4.lat(-50.0), Grade4.lon(4000.0), Grade4.lat(2000.0), Grade4.lon(6000.0))
        rua("Rua XV de Novembro", 0.0, numeros = 10..410)
        rua("Avenida Getúlio Vargas", 100.0, numeros = 10..410)
        rua("Rua Otto Boehm", 200.0)
        rua("Rua Blumenau", 300.0, numeros = 10..410)
        rua("Rua Blumenau", 300.0, x0 = 5000.0)
        rua("Rua Sete de Setembro", 400.0)
        rua("Rua 25 de Agosto", 500.0)
        rua("Rua Iririú", 600.0)
        BuscaEndereco(preparar())
    }

    private fun conferirBusca(consulta: String, nome: String, numero: Int? = null, bairro: String? = null) {
        val r = ruasReais.buscar(consulta)
        assertEquals("\"$consulta\"", nome, r.ruas.firstOrNull()?.nome)
        assertEquals("número de \"$consulta\"", numero, r.numero)
        if (bairro != null) assertEquals("bairro de \"$consulta\"", listOf(bairro), r.ruas.first().bairros)
    }

    @Test
    fun ruaENumeroNaMesmaLinha() {
        conferirBusca("Rua XV de Novembro, 210", "Rua XV de Novembro", 210)
        conferirBusca("xv novembro 210", "Rua XV de Novembro", 210)
        conferirBusca("otto boehm nº 48", "Rua Otto Boehm", 48)
        conferirBusca("otto boehm 48a", "Rua Otto Boehm", 48)
        conferirBusca("25 de agosto", "Rua 25 de Agosto", null)
        conferirBusca("25 de agosto 25", "Rua 25 de Agosto", null) // o 25 já está no nome
        conferirBusca("rua 25 de agosto 300", "Rua 25 de Agosto", 300)
    }

    @Test
    fun numerosPorExtensoERomanos() {
        conferirBusca("quinze de novembro", "Rua XV de Novembro")
        conferirBusca("15 de novembro 300", "Rua XV de Novembro", 300)
        conferirBusca("7 de setembro", "Rua Sete de Setembro")
        conferirBusca("VII de setembro 20", "Rua Sete de Setembro", 20)
    }

    @Test
    fun tipoErradoEErroDeDigitacao() {
        conferirBusca("rua getulio vargas", "Avenida Getúlio Vargas")
        conferirBusca("otto bohem 48", "Rua Otto Boehm", 48)
        conferirBusca("iririuu", "Rua Iririú")
        conferirBusca("blumeanu", "Rua Blumenau")
        assertTrue(ruasReais.buscar("copacabana").ruas.isEmpty())
        assertTrue(ruasReais.buscar("rua").ruas.isNotEmpty())
    }

    @Test
    fun bairroDesempataENumeroEscolheORuaCerta() {
        assertEquals(2, ruasReais.buscar("rua blumenau").ruas.size)
        conferirBusca("blumenau vila nova", "Rua Blumenau", bairro = "Vila Nova")
        conferirBusca("blumenau 210 centro", "Rua Blumenau", 210, "Centro")
        conferirBusca("blumenau 210", "Rua Blumenau", 210, "Centro") // só a do Centro tem o 210
    }

    @Test
    fun errosDeDigitacao() {
        assertEquals(0, Texto.errosAteComeco("blum", "blumenau"))
        assertEquals(1, Texto.errosAteComeco("bohem", "boehm"))
        assertEquals(1, Texto.errosAteComeco("getlio", "getulio"))
    }
}
