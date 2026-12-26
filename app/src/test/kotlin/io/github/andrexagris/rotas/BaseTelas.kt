package io.github.andrexagris.rotas

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OpenDesignTema
import io.github.andrexagris.rotas.dados.Ajustes
import io.github.andrexagris.rotas.dados.Banco
import io.github.andrexagris.rotas.dados.CidadeSalva
import io.github.andrexagris.rotas.dados.Lugar
import io.github.andrexagris.rotas.dados.Parada
import io.github.andrexagris.rotas.nucleo.Cidade
import io.github.andrexagris.rotas.nucleo.Ponto
import io.github.andrexagris.rotas.nucleo.Preparacao
import io.github.andrexagris.rotas.ui.RotasApp
import java.io.File
import java.io.StringReader
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tamanho do Galaxy A24 (o menor dos aparelhos-alvo), com densidade menor para as imagens ficarem leves. */
const val TELA_A24 = "w384dp-h832dp-xhdpi"

/**
 * Base dos testes de tela: abre o app inteiro com o banco de verdade (novo a cada teste) e uma cidade pronta,
 * sem emulador.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = TELA_A24, application = Application::class)
abstract class BaseTelas {
    @get:Rule val tela = createAndroidComposeRule<ComponentActivity>()

    private fun fecharInstancia() {
        Preparador.recomecar()
        val campo = Banco::class.java.getDeclaredField("instancia").apply { isAccessible = true }
        // sem close(): uma leitura já cancelada ainda pode estar terminando em outra linha, e fechar o banco a derrubaria.
        // Cada teste tem a sua pasta, então o banco anterior não atrapalha o seguinte.
        campo.set(null, null)
        // a fábrica de ViewModel do AndroidX guarda o Application do primeiro teste: recomeça a cada um
        val fabrica = androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory::class.java
        fabrica.declaredFields.filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == fabrica }
            .forEach { it.isAccessible = true; it.set(null, null) }
    }

    val app: Application get() = RuntimeEnvironment.getApplication()
    val banco get() = Banco.de(app)
    lateinit var cidade: Cidade

    @Before fun bancoNovo() {
        fecharInstancia()
        runBlocking { banco.lugares().lista() } // abre o banco antes da tela
    }
    @After fun fecharBanco() {
        // para o que o app ainda estava fazendo antes de largar o banco
        tela.runOnIdle { tela.activity.viewModelStore.clear() }
        Thread.sleep(60); tela.waitForIdle()
        fecharInstancia()
    }

    /** Grava a cidade como já preparada e em uso. */
    fun prepararCidade() {
        val pasta = File(app.filesDir, "cidades").apply { mkdirs() }
        val arquivo = File(pasta, "teste.rotas")
        val pronta = System.getProperty("cidadePronta").orEmpty()
        if (pronta.isNotEmpty()) File(pronta).copyTo(arquivo, overwrite = true)
        else CidadeInventada.cidade.salvar(arquivo)
        cidade = Cidade.carregar(arquivo)
        val id = runBlocking {
            banco.cidades().inserir(
                CidadeSalva(
                    nome = "Joinville", descricao = "Santa Catarina", relacao = 296650, sul = -26.4, oeste = -49.0, norte = -26.2, leste = -48.8,
                    porArea = false, centroLat = -26.3045, centroLon = -48.8487, arquivo = "teste.rotas", bytes = arquivo.length(), preparadaEm = 1_766_000_000_000,
                ),
            )
        }
        Ajustes(app).cidadeAtiva = id
    }

    /** Um ponto a (leste, norte) metros do centro, com o endereço que o app daria a ele. */
    private fun ponto(leste: Double, norte: Double): Ponto = cidade.ponto(cidade.centroX + leste.toFloat(), cidade.centroY + norte.toFloat())

    fun parada(ordem: Int, nome: String, leste: Double, norte: Double, endereco: String = "Rua Quinze de Novembro, ${100 + ordem * 37} - Centro", pessoas: Int = 1, trava: Int = 0, ultima: Boolean = false, posicao: Int = 0) =
        ponto(leste, norte).let { Parada(ordem = ordem, nome = nome, lat = it.lat, lon = it.lon, endereco = endereco, pessoas = pessoas, trava = trava, ultima = ultima, posicao = posicao) }

    fun lugar(nome: String, leste: Double, norte: Double, endereco: String) = ponto(leste, norte).let { Lugar(nome = nome, lat = it.lat, lon = it.lon, endereco = endereco) }

    fun gravar(paradas: List<Parada> = emptyList(), lugares: List<Lugar> = emptyList()) = runBlocking {
        paradas.forEach { banco.paradas().inserir(it) }
        lugares.forEach { banco.lugares().inserir(it) }
    }

    val ajustes get() = Ajustes(app)

    fun abrir() {
        tela.setContent {
            var prefs by remember { mutableStateOf(OdPreferencias()) }
            OpenDesignTema(prefs) { RotasApp(prefs, aoMudarAparencia = { prefs = it }) }
        }
        tela.waitForIdle()
    }

    /** O banco e os cálculos respondem em outra linha de execução: espera até a condição valer (até 15 s). */
    fun esperar(oQue: String = "condição", condicao: () -> Boolean) {
        val fim = System.currentTimeMillis() + 15_000
        while (true) {
            tela.waitForIdle()
            if (condicao()) return
            check(System.currentTimeMillis() < fim) { "Tempo esgotado esperando: $oQue. Na tela: ${naTela()}" }
            Thread.sleep(20)
            tela.mainClock.advanceTimeBy(100) // o relógio do teste não anda sozinho nas esperas (delay)
        }
    }

    private fun naTela() = tela.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes(false)
        .joinToString(" | ") { it.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.joinToString("/") }

    fun existe(texto: String, parte: Boolean = true) =
        tela.onAllNodes(hasText(texto, substring = parte) or hasContentDescription(texto, substring = parte)).fetchSemanticsNodes(false).isNotEmpty()

    fun esperarTexto(texto: String) = esperar("\"$texto\"") { existe(texto) }

    /** Toca no elemento tocável com este texto ou descrição, rolando a tela até ele se for preciso. */
    fun tocar(texto: String, parte: Boolean = false, indice: Int = 0) {
        val m = (hasText(texto, substring = parte) or hasContentDescription(texto, substring = parte)) and hasClickAction() and !hasSetTextAction()
        esperar("tocável \"$texto\"") { tela.onAllNodes(m).fetchSemanticsNodes(false).size > indice }
        val n = tela.onAllNodes(m)[indice]
        try { n.performScrollTo() } catch (_: AssertionError) {} catch (_: IllegalStateException) {}
        n.performClick()
        tela.waitForIdle()
    }

    /** Toca numa ação pelo rótulo do clique (o que o TalkBack fala em "toque duas vezes para…"). */
    fun tocarAcao(rotulo: String, parte: Boolean = false) {
        val m = androidx.compose.ui.test.SemanticsMatcher("ação \"$rotulo\"") {
            it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick) { null }?.label.orEmpty().let { l -> if (parte) l.startsWith(rotulo) else l == rotulo }
        }
        esperar("ação \"$rotulo\"") { tela.onAllNodes(m).fetchSemanticsNodes(false).isNotEmpty() }
        val n = tela.onAllNodes(m).onFirst()
        try { n.performScrollTo() } catch (_: AssertionError) {} catch (_: IllegalStateException) {}
        n.performClick()
        tela.waitForIdle()
    }

    fun digitar(rotulo: String, texto: String) {
        tela.onAllNodes(hasSetTextAction() and hasText(rotulo, substring = true)).onFirst().performTextInput(texto)
        tela.waitForIdle()
    }

    fun copiado(): String? {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        return cm.primaryClip?.getItemAt(0)?.text?.toString()
    }

    /** Grava a tela em -Pfotos=<pasta>; sem a opção, só confere que a tela desenha. */
    @OptIn(ExperimentalRoborazziApi::class)
    fun foto(nome: String) {
        repeat(8) { tela.waitForIdle(); Thread.sleep(40) } // as ruas são desenhadas em outra linha de execução
        val pasta = System.getProperty("fotos").orEmpty()
        if (pasta.isNotEmpty()) captureScreenRoboImage(File(pasta, "$nome.png").path)
    }
}

/** Uma cidade em grade (ruas a cada 150 m, avenidas a cada 600 m), com números, para os testes de tela. */
object CidadeInventada {
    val cidade: Cidade by lazy { Preparacao.preparar("Joinville", StringReader(json()), centro = Ponto(LAT, LON)) }
    private const val LAT = -26.3045
    private const val LON = -48.8487
    private const val N = 41 // ruas em cada sentido
    private const val PASSO = 0.00135 // uns 150 m

    private val nomes = listOf("Quinze de Novembro", "das Palmeiras", "João Colin", "Blumenau", "Dona Francisca", "Getúlio Vargas", "São Paulo", "do Príncipe")

    fun json(): String {
        val e = ArrayList<String>()
        fun id(i: Int, j: Int) = 1L + i * N + j
        fun lat(i: Int) = LAT + (i - N / 2) * PASSO
        fun lon(j: Int) = LON + (j - N / 2) * PASSO * 1.11
        for (i in 0 until N) for (j in 0 until N) e.add("""{"type":"node","id":${id(i, j)},"lat":${lat(i)},"lon":${lon(j)}}""")
        for (i in 0 until N) {
            val principal = i % 4 == 0
            val tipo = if (i == N / 2) "primary" else if (principal) "secondary" else "residential"
            fun nome(k: Int) = (if (principal) "Avenida " else "Rua ") + nomes[k % nomes.size] + if (k >= nomes.size) " ${k / nomes.size + 1}" else ""
            val mao = if (i % 5 == 1) ""","oneway":"yes"""" else ""
            e.add("""{"type":"way","id":${10_000 + i},"nodes":[${(0 until N).joinToString(",") { id(i, it).toString() }}],"tags":{"highway":"$tipo","name":"${nome(i)}"$mao}}""")
            e.add("""{"type":"way","id":${20_000 + i},"nodes":[${(0 until N).joinToString(",") { id(it, i).toString() }}],"tags":{"highway":"$tipo","name":"${nome(i + N)}"$mao}}""")
            for (j in 0 until N step 2) e.add("""{"type":"node","id":${30_000 + i * N + j},"lat":${lat(i) + 0.00005},"lon":${lon(j)},"tags":{"addr:street":"${nome(i)}","addr:housenumber":"${j * 150 + 10}"}}""")
        }
        e.add("""{"type":"node","id":90001,"lat":$LAT,"lon":$LON,"tags":{"name":"Centro","place":"suburb"}}""")
        return """{"elements":[${e.joinToString(",")}]}"""
    }
}
