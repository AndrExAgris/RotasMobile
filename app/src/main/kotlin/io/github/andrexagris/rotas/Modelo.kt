package io.github.andrexagris.rotas

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.andrexagris.rotas.dados.Ajustes
import io.github.andrexagris.rotas.dados.Banco
import io.github.andrexagris.rotas.dados.CidadeSalva
import io.github.andrexagris.rotas.dados.Grupo
import io.github.andrexagris.rotas.dados.GrupoSalvo
import io.github.andrexagris.rotas.dados.Lugar
import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.dados.ParadaGrupo
import io.github.andrexagris.rotas.mapa.DesenhoMapa
import io.github.andrexagris.rotas.nucleo.BuscaEndereco
import io.github.andrexagris.rotas.nucleo.Cidade
import io.github.andrexagris.rotas.nucleo.Distancias
import io.github.andrexagris.rotas.nucleo.Encaixador
import io.github.andrexagris.rotas.nucleo.Encaixe
import io.github.andrexagris.rotas.nucleo.Geo
import io.github.andrexagris.rotas.nucleo.OrdemManual
import io.github.andrexagris.rotas.nucleo.Otimizador
import io.github.andrexagris.rotas.nucleo.PontoLink
import io.github.andrexagris.rotas.nucleo.Problema
import io.github.andrexagris.rotas.nucleo.ProblemaInvalido
import io.github.andrexagris.rotas.nucleo.Resultado
import io.github.andrexagris.rotas.nucleo.RotaCarro
import io.github.andrexagris.rotas.nucleo.Solucao
import io.github.andrexagris.rotas.rede.Municipio
import io.github.andrexagris.rotas.rede.Nominatim
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** A cidade carregada na memória, com os índices e o desenho do mapa. */
class CidadeAberta(val salva: CidadeSalva, val cidade: Cidade) {
    val busca = BuscaEndereco(cidade)
    val desenho = DesenhoMapa(cidade)
    fun x(lon: Double) = cidade.projecao.x(lon)
    fun y(lat: Double) = cidade.projecao.y(lat)
}

/** Um cálculo feito: as paradas usadas, o resultado e o trajeto de cada carro em cada alternativa. */
class Calculo(
    val partida: Parada,
    val paradas: List<Parada>,
    val resultado: Resultado,
    /** trajetos[solução][rota] = pontos x, y do caminho inteiro do carro */
    val trajetos: List<List<FloatArray>>,
    val modo: Modo,
    /** Entrega com volta à partida no fim. */
    val volta: Boolean = false,
    /** O problema resolvido, na numeração de [paradas]. */
    val problema: Problema? = null,
    /** Trajeto (pontos x, y) de um carro com as paradas nesta ordem. */
    val tracar: (List<Int>) -> FloatArray = { FloatArray(0) },
) {
    val entrega get() = modo.entrega
}

/** A ordem que a pessoa montou arrastando, com o trajeto de cada carro. */
class OrdemFeita(val solucao: Solucao, val trajetos: List<FloatArray>)

/** Os pontos por onde um carro passa, do começo ao fim, para abrir em outro app. */
fun Calculo.pontosDoCarro(r: RotaCarro): List<PontoLink> {
    fun ponto(p: Parada) = PontoLink(p.lat, p.lon, p.titulo, p.endereco)
    val meio = r.paradas.map { ponto(paradas[it]) }; val fixo = ponto(partida)
    val todos = if (modo.destino) meio + fixo else listOf(fixo) + meio + if (volta) listOf(fixo) else emptyList()
    // duas paradas seguidas no mesmo ponto (vizinhos no mesmo prédio) são uma só para o motorista
    val sem = todos.filterIndexed { i, p -> i == 0 || p.lat != todos[i - 1].lat || p.lon != todos[i - 1].lon }
    return if (sem.size >= 2) sem else todos.take(2)
}

data class Configuracao(
    val lotacaoPadrao: Int, val lotacao: Int, val carrosManual: Int, val modo: Modo,
    /** Escolha da Entrega: terminar de volta na partida. */
    val voltar: Boolean = false,
) {
    val volta get() = modo.entrega && voltar
    val lotacaoAtual get() = if (lotacao > 0) lotacao else lotacaoPadrao
    val entrega get() = modo.entrega
}

class Modelo(app: Application) : AndroidViewModel(app) {
    private val banco = Banco.de(app)
    private val ajustes = Ajustes(app)
    private val pastaCidades = Preparador.pastaCidades(app)
    private val preparador = Preparador.de(app)

    val cidades: StateFlow<List<CidadeSalva>?> = banco.cidades().todas().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val lugares: StateFlow<List<Lugar>> = banco.lugares().todos().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val paradasTodas: StateFlow<List<Parada>?> = banco.paradas().todas().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val grupos: StateFlow<List<GrupoSalvo>> = banco.grupos().todos().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _aberta = MutableStateFlow<CidadeAberta?>(null)
    val aberta = _aberta.asStateFlow()
    private val _abrindo = MutableStateFlow(false)
    val abrindo = _abrindo.asStateFlow()
    private val _erroAbrir = MutableStateFlow<String?>(null)
    val erroAbrir = _erroAbrir.asStateFlow()

    val preparo = preparador.estado
    /** A tela do preparo está à frente; false = a pessoa seguiu usando o app enquanto a cidade fica pronta. */
    private val _vendoPreparo = MutableStateFlow(preparador.estado.value != null)
    val vendoPreparo = _vendoPreparo.asStateFlow()
    /** Uma cidade que ficou pronta com a pessoa em outra tela, para avisar. */
    private val _avisoPronta = MutableStateFlow<CidadeSalva?>(null)
    val avisoPronta = _avisoPronta.asStateFlow()
    /** A cidade em uso foi atualizada enquanto um resultado estava aberto: troca o mapa quando ele fechar. */
    private var trocarDepois: CidadeSalva? = null

    private val _config = MutableStateFlow(lerConfig())
    val config = _config.asStateFlow()

    private val _calculo = MutableStateFlow<Calculo?>(null)
    val calculo = _calculo.asStateFlow()
    private val _calculando = MutableStateFlow(false)
    val calculando = _calculando.asStateFlow()
    /** Paradas cujo endereço já foi copiado no resultado atual (para seguir a ordem no Uber). */
    private val _copiadas = MutableStateFlow<Set<Long>>(emptySet())
    val copiadas = _copiadas.asStateFlow()
    private val _alternativa = MutableStateFlow(0)
    val alternativa = _alternativa.asStateFlow()
    private val _vendoResultado = MutableStateFlow(false)
    val vendoResultado = _vendoResultado.asStateFlow()
    /** Ordem mudada à mão no resultado aberto, ou null se vale a da alternativa escolhida. */
    private val _ordemFeita = MutableStateFlow<OrdemFeita?>(null)
    val ordemFeita = _ordemFeita.asStateFlow()

    /** A lista ou os ajustes mudaram: o resultado não vale mais. */
    private fun invalidar() { _calculo.value = null; guardarOrdem(null); fecharResultado() }

    fun abrirResultado() { if (_calculo.value != null) { _vendoResultado.value = true; ajustes.resultadoEm = System.currentTimeMillis() } }
    fun fecharResultado() {
        _vendoResultado.value = false; ajustes.resultadoEm = 0
        trocarDepois?.let { trocarDepois = null; abrir(it) }
    }
    /** Mostra uma das soluções calculadas; a ordem feita à mão, se houver, é descartada. */
    fun escolherAlternativa(i: Int) { _alternativa.value = i; ajustes.alternativa = i; guardarOrdem(null) }

    /**
     * Quem copia um endereço vai para o Uber, e o Android pode fechar o Rotas nesse meio tempo: ao voltar (em até
     * 3 horas), refaz o cálculo e retoma a mesma alternativa, com o que já foi copiado.
     */
    private suspend fun retomarResultado() {
        if (_calculo.value != null || System.currentTimeMillis() - ajustes.resultadoEm > 3 * 3_600_000L) return
        val alt = ajustes.alternativa; val cop = ajustes.copiadas; val ordem = ajustes.ordemManual
        if (calcular() != null || ajustes.resultadoEm == 0L) return
        escolherAlternativa(alt.coerceIn(0, _calculo.value?.resultado?.solucoes?.lastIndex ?: 0))
        refazerOrdem(ordem)
        _copiadas.value = cop; ajustes.copiadas = cop
        abrirResultado()
    }

    init {
        viewModelScope.launch { preparador.prontas.collect { aoFicarPronta(it) } }
        viewModelScope.launch {
            val id = ajustes.cidadeAtiva
            if (id != 0L) banco.cidades().porId(id)?.let { abrir(it) }
        }
    }

    private fun lerConfig() = Configuracao(ajustes.lotacaoPadrao, ajustes.lotacao, ajustes.carros, Modo.de(ajustes.modo), ajustes.voltar)

    // ---------------- Cidades ----------------

    fun abrir(c: CidadeSalva) {
        if (_aberta.value?.salva?.id == c.id && _aberta.value?.salva?.preparadaEm == c.preparadaEm) return
        viewModelScope.launch {
            _abrindo.value = true; _erroAbrir.value = null
            try {
                val aberta = withContext(Dispatchers.Default) { CidadeAberta(c, Cidade.carregar(File(pastaCidades, c.arquivo))) }
                if (_aberta.value != null) invalidar()
                _aberta.value = aberta
                ajustes.cidadeAtiva = c.id
                _abrindo.value = false
                retomarResultado()
            } catch (e: Exception) {
                _erroAbrir.value = "Não foi possível abrir o mapa de ${c.nome}. Prepare a cidade de novo nas Configurações."
            } finally {
                _abrindo.value = false
            }
        }
    }

    suspend fun buscarMunicipios(texto: String): List<Municipio> = withContext(Dispatchers.IO) { Nominatim.buscar(texto) }

    fun pedidoMunicipio(m: Municipio) = PedidoPreparo(
        m.nome, m.estado, m.relacao, m.sul, m.oeste, m.norte, m.leste, m.lat, m.lon, porArea = false,
    )

    fun pedidoArea(m: Municipio, sul: Double, oeste: Double, norte: Double, leste: Double) = PedidoPreparo(
        m.nome, "Área escolhida", m.relacao, sul, oeste, norte, leste, m.lat, m.lon, porArea = true,
    )

    fun pedidoAtualizar(c: CidadeSalva) = PedidoPreparo(
        c.nome, c.descricao, c.relacao, c.sul, c.oeste, c.norte, c.leste, c.centroLat, c.centroLon, c.porArea, substituir = c.id,
    )

    /** Começa a preparar em segundo plano; false se já há outra cidade em preparo. */
    fun preparar(p: PedidoPreparo): Boolean {
        if (!preparador.iniciar(p)) return false
        verPreparo(true)
        return true
    }

    fun verPreparo(ver: Boolean) { _vendoPreparo.value = ver; preparador.usarAoTerminar = ver }
    fun cancelarPreparo() { preparador.cancelar(); verPreparo(true) }
    fun fecharErroPreparo() = preparador.fecharErro()
    fun vistoAviso() { _avisoPronta.value = null }

    private fun aoFicarPronta(c: CidadeSalva) {
        val emUso = _aberta.value?.salva?.id
        if (_vendoPreparo.value || emUso == null) {
            invalidar()
            _aberta.value = null
            abrir(c)
            return
        }
        // a pessoa está usando o app: não muda a tela por baixo dela
        if (emUso == c.id) { if (_vendoResultado.value) trocarDepois = c else abrir(c) }
        _avisoPronta.value = c
        verPreparo(true)
    }

    fun apagarCidade(c: CidadeSalva) {
        viewModelScope.launch {
            if (trocarDepois?.id == c.id) trocarDepois = null
            banco.cidades().apagar(c)
            File(pastaCidades, c.arquivo).delete()
            if (_aberta.value?.salva?.id == c.id) {
                _aberta.value = null; invalidar()
                ajustes.cidadeAtiva = 0
                cidades.value?.firstOrNull { it.id != c.id }?.let { abrir(it) }
            }
        }
    }

    // ---------------- Paradas ----------------

    val partida get() = paradasTodas.value?.firstOrNull { it.partida }
    val paradas get() = paradasTodas.value.orEmpty().filter { !it.partida }

    fun definirPartida(nome: String, lat: Double, lon: Double, endereco: String) {
        viewModelScope.launch {
            val atual = banco.paradas().lista().firstOrNull { it.partida }
            if (atual != null) banco.paradas().atualizar(atual.copy(nome = nome, lat = lat, lon = lon, endereco = endereco))
            else banco.paradas().inserir(Parada(ordem = -1, nome = nome, lat = lat, lon = lon, endereco = endereco))
            invalidar()
        }
    }

    fun adicionarParada(nome: String, lat: Double, lon: Double, endereco: String, pessoas: Int) {
        viewModelScope.launch {
            val ordem = maxOf(0, banco.paradas().maiorOrdem() + 1)
            banco.paradas().inserir(Parada(ordem = ordem, nome = nome, lat = lat, lon = lon, endereco = endereco, pessoas = pessoas))
            invalidar()
        }
    }

    fun atualizarParada(p: Parada) {
        viewModelScope.launch { banco.paradas().atualizar(p); invalidar() }
    }

    fun removerParada(p: Parada) {
        viewModelScope.launch { banco.paradas().apagar(p); invalidar() }
    }

    fun restaurarParada(p: Parada) {
        viewModelScope.launch { banco.paradas().inserir(p); invalidar() }
    }

    /** O que sai numa limpeza, para o Desfazer: as paradas e as escolhas de carros que valiam para elas. */
    class ListaAntes(val paradas: List<Parada>, val config: Configuracao, val trocar: Boolean = false)

    /** Limpa a lista (mantém a partida e os lugares por carro) e devolve o que foi apagado. */
    fun limparParadas(): ListaAntes {
        val antes = ListaAntes(paradas, _config.value)
        mudarConfig(antes.config.copy(carrosManual = 0))
        viewModelScope.launch { banco.paradas().limparParadas() }
        return antes
    }

    /** Começa um cálculo novo: ponto fixo, paradas, lotação e carros voltam ao começo. Devolve o que foi apagado. */
    fun novoCalculo(): ListaAntes {
        val antes = ListaAntes(paradasTodas.value.orEmpty(), _config.value)
        mudarConfig(antes.config.copy(lotacao = 0, carrosManual = 0))
        viewModelScope.launch { banco.paradas().limparTudo() }
        return antes
    }

    fun desfazer(antes: ListaAntes) {
        // a lotação padrão pode ter mudado nas Configurações nesse meio tempo: ela fica
        mudarConfig(antes.config.copy(lotacaoPadrao = _config.value.lotacaoPadrao))
        viewModelScope.launch { if (antes.trocar) banco.paradas().substituir(antes.paradas) else banco.paradas().inserirVarias(antes.paradas); invalidar() }
    }

    // ---------------- Lugares ----------------

    fun salvarLugar(nome: String, lat: Double, lon: Double, endereco: String) {
        viewModelScope.launch {
            // salvar de novo o mesmo lugar não cria outro igual
            val igual = banco.lugares().lista().firstOrNull { it.nome.equals(nome, ignoreCase = true) && Geo.distancia(it.lat, it.lon, lat, lon) < 30 }
            if (igual == null) banco.lugares().inserir(Lugar(nome = nome, lat = lat, lon = lon, endereco = endereco))
        }
    }

    fun atualizarLugar(l: Lugar) { viewModelScope.launch { banco.lugares().atualizar(l) } }
    fun apagarLugar(l: Lugar) { viewModelScope.launch { banco.lugares().apagar(l) } }
    fun restaurarLugar(l: Lugar) { viewModelScope.launch { banco.lugares().inserir(l) } }

    // ---------------- Grupos ----------------

    /** Guarda as paradas da lista como um grupo, com nomes e pessoas; com [substituir], troca as de um que já existe. */
    fun salvarGrupo(nome: String, lista: List<Parada>, substituir: GrupoSalvo? = null) {
        val itens = lista.mapIndexed { i, p -> ParadaGrupo(grupoId = 0, ordem = i, nome = p.nome, lat = p.lat, lon = p.lon, endereco = p.endereco, pessoas = p.pessoas) }
        viewModelScope.launch { banco.grupos().gravar(nome, itens, substituir?.grupo?.id) }
    }

    fun renomearGrupo(g: GrupoSalvo, nome: String) { viewModelScope.launch { banco.grupos().atualizar(g.grupo.copy(nome = nome)) } }
    fun apagarGrupo(g: GrupoSalvo) { viewModelScope.launch { banco.grupos().apagar(g.grupo.id) } }
    fun restaurarGrupo(g: GrupoSalvo) { viewModelScope.launch { banco.grupos().gravar(g.nome, g.paradas) } }

    /** As paradas de um grupo que ainda não estão na lista (mesmo nome e mesmo ponto). */
    fun novasDoGrupo(g: GrupoSalvo): List<ParadaGrupo> = g.paradas.filter { p -> paradas.none { it.nome == p.nome && it.lat == p.lat && it.lon == p.lon } }

    /** Põe o grupo na lista, no lugar das paradas de agora ([trocar]) ou junto com elas. Devolve como estava, para o Desfazer. */
    fun usarGrupo(g: GrupoSalvo, trocar: Boolean): ListaAntes {
        val antes = ListaAntes(paradasTodas.value.orEmpty(), _config.value, trocar = true)
        val novas = if (trocar) g.paradas else novasDoGrupo(g)
        if (trocar) mudarConfig(antes.config.copy(carrosManual = 0))
        viewModelScope.launch {
            val primeira = if (trocar) 0 else maxOf(0, banco.paradas().maiorOrdem() + 1)
            val lista = novas.mapIndexed { i, p -> Parada(ordem = primeira + i, nome = p.nome, lat = p.lat, lon = p.lon, endereco = p.endereco, pessoas = p.pessoas) }
            if (trocar) banco.paradas().substituir(antes.paradas.filter { it.partida } + lista) else banco.paradas().inserirVarias(lista)
            invalidar()
        }
        return antes
    }

    /** Põe várias paradas de uma vez no fim da lista (a lista de endereços colada). */
    fun adicionarVarias(novas: List<Parada>) {
        viewModelScope.launch {
            val primeira = maxOf(0, banco.paradas().maiorOrdem() + 1)
            banco.paradas().inserirVarias(novas.mapIndexed { i, p -> p.copy(id = 0, ordem = primeira + i) })
            invalidar()
        }
    }

    // ---------------- Carros e lotação ----------------

    fun mudarConfig(c: Configuracao) {
        ajustes.lotacaoPadrao = c.lotacaoPadrao; ajustes.lotacao = c.lotacao; ajustes.carros = c.carrosManual; ajustes.modo = c.modo.chave; ajustes.voltar = c.voltar
        _config.value = c
        invalidar()
    }

    /** Carros calculados: o menor número em que o grupo cabe, sem separar quem desce (ou sobe) junto e respeitando as travas. */
    fun carrosAutomaticos(lista: List<Parada> = paradas, cfg: Configuracao = _config.value): Int {
        if (lista.isEmpty()) return 1
        return Otimizador.carrosMinimos(
            IntArray(lista.size) { lista[it].pessoas }, cfg.lotacaoAtual,
            IntArray(lista.size) { lista[it].trava }, BooleanArray(lista.size) { !cfg.modo.destino && lista[it].ultima },
            IntArray(lista.size) { lista[it].posicao },
        )
    }

    /** O problema desta lista, com a matriz de distâncias [d] (vazia quando só se quer conferir as travas e a lotação). */
    private fun problema(d: Array<DoubleArray>, lista: List<Parada>, cfg: Configuracao): Problema {
        val n = lista.size
        return Problema(
            d, IntArray(n) { if (cfg.entrega) 1 else lista[it].pessoas }, carrosEmUso(lista, cfg), if (cfg.entrega) Int.MAX_VALUE else cfg.lotacaoAtual,
            travas = IntArray(n) { if (cfg.entrega) 0 else lista[it].trava },
            ultimas = BooleanArray(n) { !cfg.modo.destino && lista[it].ultima },
            destino = cfg.modo.destino, posicoes = IntArray(n) { lista[it].posicao }, volta = cfg.volta, nomes = lista.map { it.titulo },
        )
    }

    fun carrosEmUso(lista: List<Parada> = paradas, cfg: Configuracao = _config.value): Int =
        if (cfg.entrega) 1 else if (cfg.carrosManual > 0) cfg.carrosManual.coerceAtMost(maxOf(1, lista.size)) else carrosAutomaticos(lista, cfg)

    /** O que impede o cálculo (o grupo não cabe nos carros, travas que se contradizem), para avisar já na lista; null se está tudo certo. */
    fun avisoDosCarros(lista: List<Parada>, cfg: Configuracao): String? {
        if (lista.isEmpty()) return null
        return try { Otimizador.validarGrupo(problema(emptyArray(), lista, cfg)); null } catch (e: ProblemaInvalido) { e.message }
    }

    /** O tipo usado da última vez, ou null se nenhum foi escolhido ainda. */
    val ultimoModo: Modo? get() = if (ajustes.escolheuModo) _config.value.modo else null

    // ---------------- Cálculo ----------------

    /** Calcula a ordem e a divisão. Devolve uma mensagem de erro, ou null se deu certo. */
    suspend fun calcular(): String? {
        val ab = _aberta.value ?: return "Prepare uma cidade primeiro."
        // lê do banco, e não do fluxo, para pegar uma trava que acabou de ser gravada
        val todas = banco.paradas().lista()
        val partida = todas.firstOrNull { it.partida } ?: return if (_config.value.modo.destino) "Escolha o destino." else "Escolha o ponto de partida."
        val lista = todas.filter { !it.partida }
        if (lista.isEmpty()) return "Adicione pelo menos uma parada."
        val cfg = _config.value
        _calculando.value = true
        try {
            return withContext(Dispatchers.Default) {
                val c = ab.cidade
                val pontos = ArrayList<Encaixe>()
                for ((i, p) in (listOf(partida) + lista).withIndex()) {
                    val e = Encaixador.encaixar(c, c.projecao.x(p.lon), c.projecao.y(p.lat))
                    if (e == null || e.distancia > 2000) {
                        val quem = if (i == 0) (if (cfg.modo.destino) "O destino" else "O ponto de partida") else "A parada \"${p.titulo}\""
                        return@withContext "$quem está fora do mapa de ${ab.salva.nome}. Ajuste o pino."
                    }
                    pontos.add(e)
                }
                val dist = Distancias(c)
                val m = dist.matriz(pontos)
                val problema = problema(m.d, lista, cfg)
                val r = try { Otimizador.resolver(problema) } catch (e: ProblemaInvalido) { return@withContext e.message }
                fun tracar(ordem: List<Int>): FloatArray {
                    // pontos na ordem do trajeto: partida → paradas (→ partida, com a volta), ou paradas → destino
                    val nos = if (problema.destino) ordem.map { it + 1 } + 0 else listOf(0) + ordem.map { it + 1 } + if (problema.volta) listOf(0) else emptyList()
                    val pts = ArrayList<Float>()
                    for (k in 0 until nos.size - 1) dist.geometria(m.caminho(nos[k], nos[k + 1])!!).forEach { pts.add(it) }
                    return pts.toFloatArray()
                }
                val trajetos = r.solucoes.map { s -> s.rotas.map { tracar(it.paradas) } }
                _calculo.value = Calculo(partida, lista, r, trajetos, cfg.modo, cfg.volta, problema, ::tracar)
                _copiadas.value = emptySet(); ajustes.copiadas = emptySet()
                escolherAlternativa(0)
                null
            }
        } finally {
            _calculando.value = false
        }
    }

    /**
     * Muda as travas da parada (carro, última e/ou posição). Se já há um resultado, recalcula na hora; se as travas
     * deixarem a divisão impossível, desfaz a mudança e devolve o motivo.
     */
    suspend fun mudarTravas(p: Parada, trava: Int? = null, ultima: Boolean? = null, posicao: Int? = null): String? {
        // a parada pode vir de um cálculo antigo: parte do que está gravado agora
        val atual = banco.paradas().lista().firstOrNull { it.id == p.id } ?: return null
        banco.paradas().atualizar(atual.copy(trava = trava ?: atual.trava, ultima = ultima ?: atual.ultima, posicao = posicao ?: atual.posicao))
        if (_calculo.value == null) return null
        val erro = calcular()
        if (erro != null) banco.paradas().atualizar(atual)
        return erro
    }

    /** Solta todas as travas da lista e devolve as paradas como estavam, para o Desfazer. */
    fun destravarTodas(): List<Parada> {
        val antes = paradas.filter { it.trava != 0 || it.ultima || it.posicao != 0 }
        viewModelScope.launch { banco.paradas().atualizarVarias(antes.map { it.copy(trava = 0, ultima = false, posicao = 0) }); invalidar() }
        return antes
    }

    fun restaurarTravas(antes: List<Parada>) {
        viewModelScope.launch {
            val agora = banco.paradas().lista().associateBy { it.id }
            banco.paradas().atualizarVarias(antes.mapNotNull { a -> agora[a.id]?.copy(trava = a.trava, ultima = a.ultima, posicao = a.posicao) })
            invalidar()
        }
    }

    // ---------------- Ordem manual ----------------

    /**
     * Leva a parada da posição [de] para a [para] no [carro], a partir da ordem que está na tela. Devolve o motivo se
     * uma trava não deixa. Se a ordem ficar igual à de uma das soluções calculadas, volta a ser ela.
     */
    fun moverParada(carro: Int, de: Int, para: Int): String? {
        val calc = _calculo.value ?: return null
        val p = calc.problema ?: return null
        val base = _ordemFeita.value?.solucao ?: calc.resultado.solucoes[_alternativa.value]
        val rota = base.rotas.firstOrNull { it.carro == carro } ?: return null
        if (de == para || de !in rota.paradas.indices || para !in rota.paradas.indices) return null
        val ordem = OrdemManual.mover(rota.paradas, de, para)
        OrdemManual.travaContrariada(p, ordem)?.let { return it }
        aplicarOrdem(calc, OrdemManual.comOrdem(p, base, carro, ordem))
        return null
    }

    /**
     * Leva a parada da posição [de] do [carro] para o carro [para], no [lugar] ou, sem ele, onde o total fica menor.
     * Devolve o motivo se não couber ou se uma trava não deixa.
     */
    fun moverParaCarro(carro: Int, de: Int, para: Int, lugar: Int? = null): String? {
        val calc = _calculo.value ?: return null
        val p = calc.problema ?: return null
        val base = _ordemFeita.value?.solucao ?: calc.resultado.solucoes[_alternativa.value]
        val parada = base.rotas.firstOrNull { it.carro == carro }?.paradas?.getOrNull(de) ?: return null
        if (para == carro || base.rotas.none { it.carro == para }) return null
        val troca = if (lugar == null) OrdemManual.melhorTroca(p, base, parada, para) else OrdemManual.trocarDeCarro(p, base, parada, para, lugar)
        troca.solucao?.let { aplicarOrdem(calc, it) }
        return troca.motivo
    }

    fun voltarAMelhorOrdem() = escolherAlternativa(0)

    private fun aplicarOrdem(calc: Calculo, s: Solucao) {
        val igual = calc.resultado.solucoes.indexOfFirst { it.rotas.map { r -> r.carro to r.paradas } == s.rotas.map { r -> r.carro to r.paradas } }
        if (igual >= 0) { escolherAlternativa(igual); return }
        guardarOrdem(OrdemFeita(s, s.rotas.map { calc.tracar(it.paradas) }))
    }

    private fun guardarOrdem(o: OrdemFeita?) {
        _ordemFeita.value = o
        val c = _calculo.value
        ajustes.ordemManual = if (o == null || c == null) "" else o.solucao.rotas.joinToString(";") { r -> "${r.carro}:${r.paradas.joinToString(",") { "${c.paradas[it].id}" }}" }
    }

    /** Refaz a ordem gravada, se ela ainda serve para o cálculo de agora. */
    private fun refazerOrdem(texto: String) {
        val calc = _calculo.value ?: return
        val p = calc.problema ?: return
        if (texto.isEmpty()) return
        val indice = calc.paradas.withIndex().associate { (i, x) -> x.id to i }
        val rotas = texto.split(';').map { t ->
            val carro = t.substringBefore(':').toIntOrNull() ?: return
            val ordem = t.substringAfter(':').split(',').map { indice[it.toLongOrNull()] ?: return }
            RotaCarro(carro, ordem, Otimizador.custo(p, ordem))
        }
        if (!OrdemManual.valida(p, rotas)) return
        aplicarOrdem(calc, Solucao(rotas, rotas.sumOf { it.metros }))
    }

    fun marcarCopiada(id: Long) { _copiadas.value = _copiadas.value + id; ajustes.copiadas = _copiadas.value }

    // ---------------- Backup ----------------

    suspend fun exportar(uri: Uri) = withContext(Dispatchers.IO) {
        val texto = textoBackup()
        getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(texto.toByteArray()) }
            ?: throw java.io.IOException("Não foi possível gravar o arquivo.")
    }

    internal suspend fun textoBackup(): String {
        val o = JSONObject()
        o.put("app", "Rotas"); o.put("versao", 2)
        o.put("lugares", JSONArray().apply {
            banco.lugares().lista().forEach { put(JSONObject().put("nome", it.nome).put("lat", it.lat).put("lon", it.lon).put("endereco", it.endereco)) }
        })
        o.put("paradas", JSONArray().apply {
            banco.paradas().lista().forEach {
                put(JSONObject().put("ordem", it.ordem).put("nome", it.nome).put("lat", it.lat).put("lon", it.lon)
                    .put("endereco", it.endereco).put("pessoas", it.pessoas).put("trava", it.trava).put("ultima", it.ultima).put("posicao", it.posicao))
            }
        })
        o.put("grupos", JSONArray().apply {
            banco.grupos().lista().forEach { g ->
                put(JSONObject().put("nome", g.nome).put("paradas", JSONArray().apply {
                    g.paradas.forEach { put(JSONObject().put("nome", it.nome).put("lat", it.lat).put("lon", it.lon).put("endereco", it.endereco).put("pessoas", it.pessoas)) }
                }))
            }
        })
        o.put("ajustes", JSONObject(ajustes.exportar()))
        return o.toString(2)
    }

    /** Lê e confere o arquivo inteiro, sem mudar nada ainda. */
    suspend fun lerBackup(uri: Uri): Backup = withContext(Dispatchers.IO) {
        val texto = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw java.io.IOException("Não foi possível ler o arquivo.")
        Backup.ler(texto)
    }

    /** Junta os lugares e os grupos (sem repetir) e, com [comParadas], troca a lista de paradas e os ajustes pelos do arquivo. */
    suspend fun importar(b: Backup, comParadas: Boolean): String {
        val existentes = banco.lugares().lista().map { Triple(it.nome, it.lat, it.lon) }.toSet()
        val novos = b.lugares.filter { Triple(it.nome, it.lat, it.lon) !in existentes }.distinctBy { Triple(it.nome, it.lat, it.lon) }
        banco.lugares().inserirVarios(novos)
        val lugares = "${novos.size} ${if (novos.size == 1) "lugar novo" else "lugares novos"}"
            .let { l ->
                val jaTem = banco.grupos().lista()
                val gruposNovos = b.grupos.filter { g -> jaTem.none { it.mesmoConteudo(g) } }
                gruposNovos.forEach { banco.grupos().gravar(it.nome, it.paradas) }
                if (b.grupos.isEmpty()) l else "$l, ${gruposNovos.size} ${if (gruposNovos.size == 1) "grupo novo" else "grupos novos"}"
            }
        if (!comParadas) return "Backup importado: $lugares."
        if (b.paradas.isNotEmpty()) banco.paradas().substituir(b.paradas)
        ajustes.importar(b.ajustes)
        _config.value = lerConfig()
        invalidar()
        val n = b.paradas.count { !it.partida }
        return "Backup importado: $lugares e $n ${if (n == 1) "parada" else "paradas"}."
    }
}

/** Conteúdo de um arquivo de backup, já conferido. */
class Backup(val lugares: List<Lugar>, val paradas: List<Parada>, val ajustes: Map<String, Any?>, val grupos: List<GrupoSalvo> = emptyList()) {
    companion object {
        /** Lança IOException com uma mensagem clara se o arquivo não é um backup ou está estragado. */
        fun ler(texto: String): Backup {
            val o = try { JSONObject(texto) } catch (e: JSONException) { throw java.io.IOException("O arquivo não é um backup do Rotas.") }
            if (o.optString("app") != "Rotas") throw java.io.IOException("O arquivo não é um backup do Rotas.")
            try {
                val lugares = itens(o, "lugares") { Lugar(nome = it.getString("nome"), lat = lat(it), lon = lon(it), endereco = it.optString("endereco")) }
                val paradas = itens(o, "paradas") {
                    Parada(
                        ordem = it.getInt("ordem"), nome = it.optString("nome"), lat = lat(it), lon = lon(it), endereco = it.optString("endereco"),
                        pessoas = it.optInt("pessoas", 1).coerceIn(1, 20), trava = it.optInt("trava", 0).coerceIn(0, 40), ultima = it.optBoolean("ultima", false),
                        posicao = it.optInt("posicao", 0).coerceIn(0, Otimizador.LIMITE_PARADAS),
                    )
                }
                if (paradas.count { it.partida } > 1) throw JSONException("mais de uma partida")
                val grupos = itens(o, "grupos") { g ->
                    GrupoSalvo(
                        Grupo(nome = g.getString("nome")),
                        itens(g, "paradas") {
                            ParadaGrupo(grupoId = 0, ordem = 0, nome = it.optString("nome"), lat = lat(it), lon = lon(it), endereco = it.optString("endereco"), pessoas = it.optInt("pessoas", 1).coerceIn(1, 20))
                        }.mapIndexed { i, p -> p.copy(ordem = i) },
                    )
                }.filter { it.soltas.isNotEmpty() }
                val a = o.optJSONObject("ajustes")
                return Backup(lugares, paradas, a?.keys()?.asSequence()?.associateWith { a.opt(it) }.orEmpty(), grupos)
            } catch (e: JSONException) {
                throw java.io.IOException("O backup está incompleto ou estragado. Nada foi mudado.")
            }
        }

        private fun <T> itens(o: JSONObject, nome: String, ler: (JSONObject) -> T): List<T> =
            o.optJSONArray(nome)?.let { a -> (0 until a.length()).map { ler(a.getJSONObject(it)) } }.orEmpty()
        private fun lat(o: JSONObject) = o.getDouble("lat").also { if (it !in -90.0..90.0) throw JSONException("latitude") }
        private fun lon(o: JSONObject) = o.getDouble("lon").also { if (it !in -180.0..180.0) throw JSONException("longitude") }
    }
}
