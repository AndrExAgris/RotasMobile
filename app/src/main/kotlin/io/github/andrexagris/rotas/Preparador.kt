package io.github.andrexagris.rotas

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import io.github.andrexagris.rotas.dados.Ajustes
import io.github.andrexagris.rotas.dados.Banco
import io.github.andrexagris.rotas.dados.CidadeSalva
import io.github.andrexagris.rotas.nucleo.AreaDownload
import io.github.andrexagris.rotas.nucleo.Ponto
import io.github.andrexagris.rotas.nucleo.Preparacao
import io.github.andrexagris.rotas.nucleo.PreparacaoException
import io.github.andrexagris.rotas.rede.DownloadOverpass
import io.github.andrexagris.rotas.rede.ErroRede
import io.github.andrexagris.rotas.rede.EstadoDownload
import io.github.andrexagris.rotas.ui.LOCALE_BR
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** Andamento da preparação de uma cidade, para a tela e para a notificação. */
sealed class Preparo {
    abstract val nome: String
    data class Baixando(override val nome: String, val megabytes: Float, val reserva: Boolean = false) : Preparo()
    data class Esperando(override val nome: String, val segundos: Int, val reserva: Boolean = false) : Preparo()
    data class Processando(override val nome: String, val etapa: String, val fracao: Float) : Preparo()
    data class Erro(override val nome: String, val mensagem: String, val pedido: PedidoPreparo) : Preparo()

    val texto: String get() = when (this) {
        is Baixando -> if (megabytes < 0.05f) (if (reserva) "Pedindo os dados ao servidor reserva…" else "Pedindo os dados ao servidor do OpenStreetMap…")
        else String.format(LOCALE_BR, "Baixando o mapa: %.1f MB", megabytes)
        is Esperando -> "Servidor ocupado. Nova tentativa em $segundos s."
        is Processando -> etapa
        is Erro -> mensagem
    }
    /** De 0 a 1, ou null quando não dá para saber quanto falta (o servidor não diz o tamanho do download). */
    val parte: Float? get() = (this as? Processando)?.fracao
}

/** O que preparar: um município inteiro, uma área desenhada, ou atualizar uma cidade já salva. */
data class PedidoPreparo(
    val nome: String,
    val descricao: String,
    val relacao: Long,
    val sul: Double, val oeste: Double, val norte: Double, val leste: Double,
    val centroLat: Double, val centroLon: Double,
    val porArea: Boolean,
    /** Número da cidade salva que está sendo atualizada, ou null se é uma nova. */
    val substituir: Long? = null,
) {
    val area get() = if (porArea) AreaDownload.Retangulo(sul, oeste, norte, leste) else AreaDownload.Municipio(relacao)

    fun json(): String = JSONObject().put("nome", nome).put("descricao", descricao).put("relacao", relacao)
        .put("sul", sul).put("oeste", oeste).put("norte", norte).put("leste", leste)
        .put("centroLat", centroLat).put("centroLon", centroLon).put("porArea", porArea).put("substituir", substituir ?: 0L).toString()

    companion object {
        fun ler(texto: String): PedidoPreparo? = try {
            val o = JSONObject(texto)
            PedidoPreparo(
                o.getString("nome"), o.getString("descricao"), o.getLong("relacao"), o.getDouble("sul"), o.getDouble("oeste"), o.getDouble("norte"), o.getDouble("leste"),
                o.getDouble("centroLat"), o.getDouble("centroLon"), o.getBoolean("porArea"), o.getLong("substituir").takeIf { it != 0L },
            )
        } catch (e: JSONException) { null }
    }
}

/**
 * Prepara uma cidade (baixar, montar e salvar) fora das telas: continua com o app em segundo plano ou fechado da lista
 * de recentes, enquanto o [ServicoPreparo] mostra a notificação. Um só por processo, uma cidade por vez.
 */
class Preparador(private val app: Context) {
    private val banco = Banco.de(app)
    private val ajustes = Ajustes(app)
    private val pastaCidades = pastaCidades(app)
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _estado = MutableStateFlow<Preparo?>(null)
    val estado = _estado.asStateFlow()
    /** Cada cidade que acabou de ficar pronta. */
    private val _prontas = MutableSharedFlow<CidadeSalva>(extraBufferCapacity = 4)
    val prontas = _prontas.asSharedFlow()

    /** Sem nenhuma tela aberta quando terminar, a cidade nova já fica em uso na próxima abertura. */
    var usarAoTerminar = true
    /** O app está na frente: não precisa de notificação para avisar que terminou. */
    var naFrente = false

    private var trabalho: Job? = null
    private var vez = 0

    init {
        // um pedido ainda gravado aqui é de um processo que o Android fechou no meio
        PedidoPreparo.ler(ajustes.preparoPendente)?.let {
            _estado.value = Preparo.Erro(it.nome, "O preparo parou porque o Android fechou o app. Tente de novo.", it)
        }
        app.cacheDir.listFiles { f -> f.name.startsWith(BRUTO) }?.forEach { it.delete() }
        // mapas de um preparo interrompido, que nenhuma cidade usa (os criados daqui para a frente são deste processo)
        val agora = System.currentTimeMillis()
        escopo.launch(Dispatchers.IO) {
            val usados = banco.cidades().lista().mapTo(HashSet()) { it.arquivo }
            pastaCidades.listFiles { f -> f.name.removePrefix("cidade-").removeSuffix(".rotas").toLongOrNull()?.let { it < agora } == true && f.name !in usados }?.forEach { it.delete() }
        }
    }

    /** Começa a preparar; false se já há outra cidade em preparo. */
    fun iniciar(p: PedidoPreparo): Boolean {
        if (trabalho?.isActive == true) return false
        val minha = ++vez
        // um preparo cancelado ainda pode terminar a etapa em que está: ele não mexe mais na tela
        fun mostrar(estado: Preparo?) { if (minha == vez) _estado.value = estado }
        fun terminar(estado: Preparo?) { if (minha == vez) ajustes.preparoPendente = ""; mostrar(estado) }
        ajustes.preparoPendente = p.json()
        mostrar(Preparo.Baixando(p.nome, 0f))
        trabalho = escopo.launch {
            val bruto = File(app.cacheDir, "$BRUTO$minha.json")
            try {
                withContext(Dispatchers.IO) {
                    baixar(p.area, bruto) { e ->
                        mostrar(
                            when (e) {
                                is EstadoDownload.Baixando -> Preparo.Baixando(p.nome, e.bytes / 1_000_000f, e.reserva)
                                is EstadoDownload.Esperando -> Preparo.Esperando(p.nome, e.segundos, e.reserva)
                            },
                        )
                    }
                }
                val pronta = montarESalvar(p, bruto, ::mostrar)
                if (usarAoTerminar || ajustes.cidadeAtiva == 0L) ajustes.cidadeAtiva = pronta.id
                terminar(null)
                if (!naFrente) Avisos.pronta(app, p.nome)
                _prontas.emit(pronta)
            } catch (e: CancellationException) {
                terminar(null)
                throw e
            } catch (e: Throwable) {
                if (e is Error && e !is OutOfMemoryError) throw e
                val mensagem = when (e) {
                    is ErroRede, is PreparacaoException -> e.message ?: "Erro ao preparar a cidade."
                    is OutOfMemoryError -> "A área é grande demais para este celular. Use \"Escolher área no mapa\" com uma região menor."
                    else -> "Não foi possível preparar a cidade (${e.javaClass.simpleName}). Tente de novo."
                }
                terminar(Preparo.Erro(p.nome, mensagem, p))
                if (!naFrente) Avisos.erro(app, p.nome, mensagem)
            } finally {
                bruto.delete()
            }
        }
        // se o sistema não deixar abrir o serviço, o preparo segue enquanto o app estiver aberto
        if (trabalho?.isActive == true) runCatching { ContextCompat.startForegroundService(app, Intent(app, ServicoPreparo::class.java)) }
        return true
    }

    private suspend fun montarESalvar(p: PedidoPreparo, bruto: File, mostrar: (Preparo) -> Unit): CidadeSalva {
        mostrar(Preparo.Processando(p.nome, "Lendo os dados baixados", 0f))
        val nomeArquivo = "cidade-${System.currentTimeMillis()}.rotas"
        val destino = File(pastaCidades, nomeArquivo)
        var gravada = false
        try {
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
            // sem cancelamento no meio: o banco e o arquivo têm que mudar juntos, para a cidade nunca ficar sem mapa
            return withContext(NonCancellable) {
                // a cidade que estava sendo atualizada pode ter sido apagada nesse meio tempo: então entra como nova
                val antiga = p.substituir?.let { banco.cidades().porId(it) }
                val nova = CidadeSalva(
                    id = antiga?.id ?: 0, nome = p.nome, descricao = p.descricao, relacao = p.relacao,
                    sul = p.sul, oeste = p.oeste, norte = p.norte, leste = p.leste, porArea = p.porArea,
                    centroLat = p.centroLat, centroLon = p.centroLon, arquivo = nomeArquivo, bytes = destino.length(),
                    preparadaEm = System.currentTimeMillis(),
                )
                val id = if (antiga != null) nova.id.also { banco.cidades().atualizar(nova) } else banco.cidades().inserir(nova)
                gravada = true
                antiga?.let { File(pastaCidades, it.arquivo).delete() }
                nova.copy(id = id)
            }
        } finally {
            if (!gravada) destino.delete()
        }
    }

    fun cancelar() { vez++; trabalho?.cancel(); ajustes.preparoPendente = ""; _estado.value = null }
    fun fecharErro() { if (_estado.value is Preparo.Erro) { ajustes.preparoPendente = ""; _estado.value = null } }

    companion object {
        private const val BRUTO = "download-overpass-"

        /** Trocado nos testes, para não usar a internet. */
        internal var baixar: suspend (AreaDownload, File, (EstadoDownload) -> Unit) -> Unit = { a, f, av -> DownloadOverpass.baixar(a, f, aoAvancar = av) }

        fun pastaCidades(contexto: Context) = File(contexto.filesDir, "cidades").apply { mkdirs() }

        @Volatile private var instancia: Preparador? = null
        fun de(contexto: Context): Preparador = instancia ?: synchronized(this) {
            instancia ?: Preparador(contexto.applicationContext).also { instancia = it }
        }

        /** Só para os testes: cada um tem o seu banco. */
        internal fun recomecar() { instancia?.escopo?.cancel(); instancia = null }
    }
}
