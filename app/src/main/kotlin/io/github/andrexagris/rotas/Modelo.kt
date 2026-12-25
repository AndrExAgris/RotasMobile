package io.github.andrexagris.rotas

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.andrexagris.rotas.dados.Ajustes
import io.github.andrexagris.rotas.dados.Banco
import io.github.andrexagris.rotas.dados.CidadeSalva
import io.github.andrexagris.rotas.dados.Lugar
import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.mapa.DesenhoMapa
import io.github.andrexagris.rotas.nucleo.AreaDownload
import io.github.andrexagris.rotas.nucleo.BuscaEndereco
import io.github.andrexagris.rotas.nucleo.Cidade
import io.github.andrexagris.rotas.nucleo.Distancias
import io.github.andrexagris.rotas.nucleo.Encaixador
import io.github.andrexagris.rotas.nucleo.Encaixe
import io.github.andrexagris.rotas.nucleo.Geo
import io.github.andrexagris.rotas.nucleo.Otimizador
import io.github.andrexagris.rotas.nucleo.Ponto
import io.github.andrexagris.rotas.nucleo.Preparacao
import io.github.andrexagris.rotas.nucleo.PreparacaoException
import io.github.andrexagris.rotas.nucleo.Problema
import io.github.andrexagris.rotas.nucleo.ProblemaInvalido
import io.github.andrexagris.rotas.nucleo.Resultado
import io.github.andrexagris.rotas.rede.DownloadOverpass
import io.github.andrexagris.rotas.rede.ErroRede
import io.github.andrexagris.rotas.rede.EstadoDownload
import io.github.andrexagris.rotas.rede.Municipio
import io.github.andrexagris.rotas.rede.Nominatim
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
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
import java.io.File

/** A cidade carregada na memória, com os índices e o desenho do mapa. */
class CidadeAberta(val salva: CidadeSalva, val cidade: Cidade) {
    val busca = BuscaEndereco(cidade)
    val desenho = DesenhoMapa(cidade)
    fun x(lon: Double) = cidade.projecao.x(lon)
    fun y(lat: Double) = cidade.projecao.y(lat)
}

/** Andamento da preparação de uma cidade, para a tela. */
sealed class Preparo {
    abstract val nome: String
    data class Baixando(override val nome: String, val megabytes: Float) : Preparo()
    data class Esperando(override val nome: String, val segundos: Int, val tentativa: Int) : Preparo()
    data class Processando(override val nome: String, val etapa: String, val fracao: Float) : Preparo()
    data class Erro(override val nome: String, val mensagem: String, val pedido: PedidoPreparo) : Preparo()
}

/** O que preparar: um município inteiro, uma área desenhada, ou atualizar uma cidade já salva. */
data class PedidoPreparo(
    val nome: String,
    val descricao: String,
    val relacao: Long,
    val area: AreaDownload,
    val sul: Double, val oeste: Double, val norte: Double, val leste: Double,
    val centroLat: Double, val centroLon: Double,
    val porArea: Boolean,
    val substituir: CidadeSalva? = null,
)

/** Um cálculo feito: as paradas usadas, o resultado e o trajeto de cada carro em cada alternativa. */
class Calculo(
    val partida: Parada,
    val paradas: List<Parada>,
    val resultado: Resultado,
    /** trajetos[solução][rota] = pontos x, y do caminho inteiro do carro */
    val trajetos: List<List<FloatArray>>,
    val modo: Modo,
) {
    val entrega get() = modo.entrega
}

data class Configuracao(val lotacaoPadrao: Int, val lotacao: Int, val carrosManual: Int, val modo: Modo) {
    val lotacaoAtual get() = if (lotacao > 0) lotacao else lotacaoPadrao
    val entrega get() = modo.entrega
}

class Modelo(app: Application) : AndroidViewModel(app) {
    private val banco = Banco.de(app)
    private val ajustes = Ajustes(app)
    private val pastaCidades = File(app.filesDir, "cidades").apply { mkdirs() }

    val cidades: StateFlow<List<CidadeSalva>?> = banco.cidades().todas().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val lugares: StateFlow<List<Lugar>> = banco.lugares().todos().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val paradasTodas: StateFlow<List<Parada>?> = banco.paradas().todas().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _aberta = MutableStateFlow<CidadeAberta?>(null)
    val aberta = _aberta.asStateFlow()
    private val _abrindo = MutableStateFlow(false)
    val abrindo = _abrindo.asStateFlow()
    private val _erroAbrir = MutableStateFlow<String?>(null)
    val erroAbrir = _erroAbrir.asStateFlow()

    private val _preparo = MutableStateFlow<Preparo?>(null)
    val preparo = _preparo.asStateFlow()
    private var trabalhoPreparo: Job? = null
    private var vezPreparo = 0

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

    /** A lista ou os ajustes mudaram: o resultado não vale mais. */
    private fun invalidar() { _calculo.value = null; fecharResultado() }

    fun abrirResultado() { if (_calculo.value != null) { _vendoResultado.value = true; ajustes.resultadoEm = System.currentTimeMillis() } }
    fun fecharResultado() { _vendoResultado.value = false; ajustes.resultadoEm = 0 }
    fun escolherAlternativa(i: Int) { _alternativa.value = i; ajustes.alternativa = i }

    /**
     * Quem copia um endereço vai para o Uber, e o Android pode fechar o Rotas nesse meio tempo: ao voltar (em até
     * 3 horas), refaz o cálculo e retoma a mesma alternativa, com o que já foi copiado.
     */
    private suspend fun retomarResultado() {
        if (_calculo.value != null || System.currentTimeMillis() - ajustes.resultadoEm > 3 * 3_600_000L) return
        val alt = ajustes.alternativa; val cop = ajustes.copiadas
        if (calcular() != null || ajustes.resultadoEm == 0L) return
        escolherAlternativa(alt.coerceIn(0, _calculo.value?.resultado?.solucoes?.lastIndex ?: 0))
        _copiadas.value = cop; ajustes.copiadas = cop
        abrirResultado()
    }

    init {
        viewModelScope.launch {
            val id = ajustes.cidadeAtiva
            if (id != 0L) banco.cidades().porId(id)?.let { abrir(it) }
        }
    }

    private fun lerConfig() = Configuracao(ajustes.lotacaoPadrao, ajustes.lotacao, ajustes.carros, Modo.de(ajustes.modo))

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
        m.nome, m.estado, m.relacao, AreaDownload.Municipio(m.relacao), m.sul, m.oeste, m.norte, m.leste, m.lat, m.lon, porArea = false,
    )

    fun pedidoArea(m: Municipio, sul: Double, oeste: Double, norte: Double, leste: Double) = PedidoPreparo(
        m.nome, "Área escolhida", m.relacao, AreaDownload.Retangulo(sul, oeste, norte, leste), sul, oeste, norte, leste, m.lat, m.lon, porArea = true,
    )

    fun pedidoAtualizar(c: CidadeSalva) = PedidoPreparo(
        c.nome, c.descricao, c.relacao,
        if (c.porArea) AreaDownload.Retangulo(c.sul, c.oeste, c.norte, c.leste) else AreaDownload.Municipio(c.relacao),
        c.sul, c.oeste, c.norte, c.leste, c.centroLat, c.centroLon, c.porArea, substituir = c,
    )

    fun preparar(p: PedidoPreparo) {
        if (trabalhoPreparo?.isActive == true) return
        val vez = ++vezPreparo
        // um preparo cancelado ainda pode terminar a etapa em que está: ele não mexe mais na tela
        fun mostrar(estado: Preparo?) { if (vez == vezPreparo) _preparo.value = estado }
        trabalhoPreparo = viewModelScope.launch {
            val bruto = File(getApplication<Application>().cacheDir, "download-overpass-$vez.json")
            var arquivo: File? = null
            try {
                mostrar(Preparo.Baixando(p.nome, 0f))
                withContext(Dispatchers.IO) {
                    DownloadOverpass.baixar(p.area, bruto) { e ->
                        mostrar(
                            when (e) {
                                is EstadoDownload.Baixando -> Preparo.Baixando(p.nome, e.bytes / 1_000_000f)
                                is EstadoDownload.Esperando -> Preparo.Esperando(p.nome, e.segundos, e.tentativa)
                            },
                        )
                    }
                }
                mostrar(Preparo.Processando(p.nome, "Lendo os dados baixados", 0f))
                val nomeArquivo = "cidade-${System.currentTimeMillis()}.rotas"
                val destino = File(pastaCidades, nomeArquivo).also { arquivo = it }
                withContext(Dispatchers.Default) {
                    val cidade = bruto.bufferedReader(Charsets.UTF_8, 1 shl 16).use { r ->
                        Preparacao.preparar(p.nome, r, bruto.length(), Ponto(p.centroLat, p.centroLon)) { etapa, f ->
                            ensureActive()
                            mostrar(Preparo.Processando(p.nome, etapa.texto, etapa.geral(f)))
                        }
                    }
                    mostrar(Preparo.Processando(p.nome, "Salvando o mapa", 0.95f))
                    cidade.salvar(destino)
                }
                bruto.delete()
                val nova = CidadeSalva(
                    id = p.substituir?.id ?: 0, nome = p.nome, descricao = p.descricao, relacao = p.relacao,
                    sul = p.sul, oeste = p.oeste, norte = p.norte, leste = p.leste, porArea = p.porArea,
                    centroLat = p.centroLat, centroLon = p.centroLon, arquivo = nomeArquivo, bytes = destino.length(),
                    preparadaEm = System.currentTimeMillis(),
                )
                // sem cancelamento no meio: o banco e o arquivo têm que mudar juntos, para a cidade nunca ficar sem mapa
                val salva = withContext(NonCancellable) {
                    if (p.substituir != null) banco.cidades().atualizar(nova)
                    val id = if (p.substituir != null) nova.id else banco.cidades().inserir(nova)
                    arquivo = null // já é da cidade salva
                    p.substituir?.let { File(pastaCidades, it.arquivo).delete() }
                    nova.copy(id = id)
                }
                mostrar(null)
                invalidar()
                _aberta.value = null
                abrir(salva)
            } catch (e: CancellationException) {
                mostrar(null)
                throw e
            } catch (e: ErroRede) {
                mostrar(Preparo.Erro(p.nome, e.message ?: "Erro no download.", p))
            } catch (e: PreparacaoException) {
                mostrar(Preparo.Erro(p.nome, e.message ?: "Erro ao preparar a cidade.", p))
            } catch (e: OutOfMemoryError) {
                mostrar(Preparo.Erro(p.nome, "A área é grande demais para este celular. Use \"Escolher área no mapa\" com uma região menor.", p))
            } catch (e: Exception) {
                mostrar(Preparo.Erro(p.nome, "Não foi possível preparar a cidade (${e.javaClass.simpleName}). Tente de novo.", p))
            } finally {
                bruto.delete()
                arquivo?.delete()
            }
        }
    }

    fun cancelarPreparo() { vezPreparo++; trabalhoPreparo?.cancel(); _preparo.value = null }
    fun fecharErroPreparo() { if (_preparo.value is Preparo.Erro) _preparo.value = null }

    fun apagarCidade(c: CidadeSalva) {
        viewModelScope.launch {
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
    class ListaAntes(val paradas: List<Parada>, val config: Configuracao)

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
        viewModelScope.launch { banco.paradas().inserirVarias(antes.paradas) }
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

    // ---------------- Carros e lotação ----------------

    fun mudarConfig(c: Configuracao) {
        ajustes.lotacaoPadrao = c.lotacaoPadrao; ajustes.lotacao = c.lotacao; ajustes.carros = c.carrosManual; ajustes.modo = c.modo.chave
        _config.value = c
        invalidar()
    }

    /** Carros calculados: o menor número em que o grupo cabe, sem separar quem desce (ou sobe) junto e respeitando as travas. */
    fun carrosAutomaticos(lista: List<Parada> = paradas, cfg: Configuracao = _config.value): Int {
        if (lista.isEmpty()) return 1
        return Otimizador.carrosMinimos(
            IntArray(lista.size) { lista[it].pessoas }, cfg.lotacaoAtual,
            IntArray(lista.size) { lista[it].trava }, BooleanArray(lista.size) { !cfg.modo.destino && lista[it].ultima },
        )
    }

    fun carrosEmUso(lista: List<Parada> = paradas, cfg: Configuracao = _config.value): Int =
        if (cfg.entrega) 1 else if (cfg.carrosManual > 0) cfg.carrosManual.coerceAtMost(maxOf(1, lista.size)) else carrosAutomaticos(lista, cfg)

    /** O que impede o grupo de caber nos carros, para avisar já na lista; null se está tudo certo. */
    fun avisoDosCarros(lista: List<Parada>, cfg: Configuracao): String? {
        if (lista.isEmpty() || cfg.entrega) return null
        return try {
            Otimizador.validarGrupo(
                Problema(
                    emptyArray(), IntArray(lista.size) { lista[it].pessoas }, carrosEmUso(lista, cfg), cfg.lotacaoAtual,
                    IntArray(lista.size) { lista[it].trava }, BooleanArray(lista.size) { !cfg.modo.destino && lista[it].ultima }, cfg.modo.destino,
                ),
            )
            null
        } catch (e: ProblemaInvalido) { e.message }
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
                val ultimas = BooleanArray(lista.size) { !cfg.modo.destino && lista[it].ultima }
                val problema = if (cfg.entrega) Problema(m.d, IntArray(lista.size) { 1 }, 1, Int.MAX_VALUE, ultimas = ultimas)
                else Problema(
                    m.d, IntArray(lista.size) { lista[it].pessoas }, carrosEmUso(lista, cfg), cfg.lotacaoAtual,
                    IntArray(lista.size) { lista[it].trava }, ultimas, destino = cfg.modo.destino,
                )
                val r = try { Otimizador.resolver(problema) } catch (e: ProblemaInvalido) { return@withContext e.message }
                val trajetos = r.solucoes.map { s ->
                    s.rotas.map { rota ->
                        // pontos na ordem do trajeto: partida → paradas, ou paradas → destino
                        val nos = if (problema.destino) rota.paradas.map { it + 1 } + 0 else listOf(0) + rota.paradas.map { it + 1 }
                        val pts = ArrayList<Float>()
                        for (k in 0 until nos.size - 1) dist.geometria(m.caminho(nos[k], nos[k + 1])!!).forEach { pts.add(it) }
                        pts.toFloatArray()
                    }
                }
                _calculo.value = Calculo(partida, lista, r, trajetos, cfg.modo)
                _copiadas.value = emptySet(); ajustes.copiadas = emptySet()
                escolherAlternativa(0)
                null
            }
        } finally {
            _calculando.value = false
        }
    }

    /**
     * Muda as travas da parada (carro e/ou última). Se já há um resultado, recalcula na hora; se as travas
     * deixarem a divisão impossível, desfaz a mudança e devolve o motivo.
     */
    suspend fun mudarTravas(p: Parada, trava: Int? = null, ultima: Boolean? = null): String? {
        // a parada pode vir de um cálculo antigo: parte do que está gravado agora
        val atual = banco.paradas().lista().firstOrNull { it.id == p.id } ?: return null
        banco.paradas().atualizar(atual.copy(trava = trava ?: atual.trava, ultima = ultima ?: atual.ultima))
        if (_calculo.value == null) return null
        val erro = calcular()
        if (erro != null) banco.paradas().atualizar(atual)
        return erro
    }

    /** Solta todas as travas da lista e devolve as paradas como estavam, para o Desfazer. */
    fun destravarTodas(): List<Parada> {
        val antes = paradas.filter { it.trava != 0 || it.ultima }
        viewModelScope.launch { banco.paradas().atualizarVarias(antes.map { it.copy(trava = 0, ultima = false) }); invalidar() }
        return antes
    }

    fun restaurarTravas(antes: List<Parada>) {
        viewModelScope.launch {
            val agora = banco.paradas().lista().associateBy { it.id }
            banco.paradas().atualizarVarias(antes.mapNotNull { a -> agora[a.id]?.copy(trava = a.trava, ultima = a.ultima) })
            invalidar()
        }
    }

    fun marcarCopiada(id: Long) { _copiadas.value = _copiadas.value + id; ajustes.copiadas = _copiadas.value }

    // ---------------- Backup ----------------

    suspend fun exportar(uri: Uri) = withContext(Dispatchers.IO) {
        val o = JSONObject()
        o.put("app", "Rotas"); o.put("versao", 1)
        o.put("lugares", JSONArray().apply {
            banco.lugares().lista().forEach { put(JSONObject().put("nome", it.nome).put("lat", it.lat).put("lon", it.lon).put("endereco", it.endereco)) }
        })
        o.put("paradas", JSONArray().apply {
            banco.paradas().lista().forEach {
                put(JSONObject().put("ordem", it.ordem).put("nome", it.nome).put("lat", it.lat).put("lon", it.lon)
                    .put("endereco", it.endereco).put("pessoas", it.pessoas).put("trava", it.trava).put("ultima", it.ultima))
            }
        })
        o.put("ajustes", JSONObject(ajustes.exportar()))
        getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(o.toString(2).toByteArray()) }
            ?: throw java.io.IOException("Não foi possível gravar o arquivo.")
    }

    /** Lê e confere o arquivo inteiro, sem mudar nada ainda. */
    suspend fun lerBackup(uri: Uri): Backup = withContext(Dispatchers.IO) {
        val texto = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw java.io.IOException("Não foi possível ler o arquivo.")
        Backup.ler(texto)
    }

    /** Junta os lugares (sem repetir) e, com [comParadas], troca a lista de paradas e os ajustes pelos do arquivo. */
    suspend fun importar(b: Backup, comParadas: Boolean): String {
        val existentes = banco.lugares().lista().map { Triple(it.nome, it.lat, it.lon) }.toSet()
        val novos = b.lugares.filter { Triple(it.nome, it.lat, it.lon) !in existentes }.distinctBy { Triple(it.nome, it.lat, it.lon) }
        banco.lugares().inserirVarios(novos)
        val lugares = "${novos.size} ${if (novos.size == 1) "lugar novo" else "lugares novos"}"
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
class Backup(val lugares: List<Lugar>, val paradas: List<Parada>, val ajustes: Map<String, Any?>) {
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
                    )
                }
                if (paradas.count { it.partida } > 1) throw JSONException("mais de uma partida")
                val a = o.optJSONObject("ajustes")
                return Backup(lugares, paradas, a?.keys()?.asSequence()?.associateWith { a.opt(it) }.orEmpty())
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
