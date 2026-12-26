package io.github.andrexagris.rotas

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import io.github.andrexagris.rotas.rede.DownloadOverpass
import io.github.andrexagris.rotas.rede.ErroRede
import io.github.andrexagris.rotas.rede.EstadoDownload
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** O preparo fora das telas, com um download de mentira. */
class PreparadorTest : BaseTelas() {
    private val pedido = PedidoPreparo("Blumenau", "Santa Catarina", 1, -27.0, -49.2, -26.8, -49.0, -26.9, -49.1, false)
    private val cidades get() = runBlocking { banco.cidades().lista() }
    private fun arquivos() = Preparador.pastaCidades(app).list()!!.toSet()
    private var solta = CompletableDeferred<Unit>()

    /** Um pedaço de cidade, só para montar um mapa de verdade. */
    private val mapa by lazy {
        val nos = (0 until 6).flatMap { i -> (0 until 6).map { j -> """{"type":"node","id":${i * 6 + j + 1},"lat":${-26.9 + i * 0.001},"lon":${-49.1 + j * 0.001}}""" } }
        val vias = (0 until 6).flatMap { i ->
            listOf(
                """{"type":"way","id":${100 + i},"nodes":[${(0 until 6).joinToString(",") { "${i * 6 + it + 1}" }}],"tags":{"highway":"residential","name":"Rua $i"}}""",
                """{"type":"way","id":${200 + i},"nodes":[${(0 until 6).joinToString(",") { "${it * 6 + i + 1}" }}],"tags":{"highway":"residential","name":"Travessa $i"}}""",
            )
        }
        """{"elements":[${(nos + vias).joinToString(",")}]}"""
    }

    private fun baixarDeMentira() {
        Preparador.baixar = { _, f, avancar -> avancar(EstadoDownload.Baixando(1_500_000, false)); solta.await(); f.writeText(mapa) }
    }

    @After fun devolver() { Preparador.baixar = { a, f, av -> DownloadOverpass.baixar(a, f, aoAvancar = av) } }

    private fun avisos() = app.getSystemService(NotificationManager::class.java).activeNotifications.map { it.notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString() }

    @Test fun usarOAppEnquantoACidadeFicaPronta() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        prepararCidade(); ajustes.modo = "partida"; gravar(listOf(parada(-1, "UDESC", 0.0, 900.0), parada(0, "A", 700.0, 500.0)))
        baixarDeMentira()
        val p = Preparador.de(app); p.naFrente = true
        abrir(); esperarTexto("Calcular")
        assertTrue(p.iniciar(pedido)); assertFalse("uma por vez", p.iniciar(pedido))
        tocar("Configurações"); tocar("Preparando Blumenau", parte = true)
        esperarTexto("Passo 1 de 2"); esperarTexto("1,5 MB"); foto("40-preparo")
        tocar("Continuar usando o app"); tocar("Início"); esperarTexto("Calcular")
        solta.complete(Unit)
        esperarTexto("Mapa de Blumenau pronto")
        assertTrue("a tela não muda sozinha", existe("Calcular"))
        assertEquals(setOf("Joinville", "Blumenau"), cidades.map { it.nome }.toSet())
        assertEquals("", ajustes.preparoPendente)
        tocar("Usar agora"); esperar("trocou") { ajustes.cidadeAtiva == cidades.first { it.nome == "Blumenau" }.id }
        assertTrue("com o app na frente, sem aviso de fim", avisos().isEmpty())
    }

    @Test fun naPrimeiraCidadeAbreSozinho() {
        baixarDeMentira(); solta.complete(Unit)
        abrir(); esperarTexto("Bem-vindo")
        val antes = arquivos()
        Preparador.de(app).iniciar(pedido)
        esperarTexto("Que tipo de rota?")
        assertEquals(1, cidades.size); assertEquals(1, (arquivos() - antes).size)
    }

    @Test fun cancelarNaoDeixaResto() {
        baixarDeMentira(); abrir(); esperarTexto("Bem-vindo")
        val p = Preparador.de(app); p.iniciar(pedido)
        esperarTexto("Passo 1 de 2"); tocar("Cancelar")
        esperarTexto("Bem-vindo")
        assertNull(p.estado.value); assertEquals("", ajustes.preparoPendente)
        solta.complete(Unit); Thread.sleep(100); tela.waitForIdle()
        assertTrue(cidades.isEmpty()); assertTrue(arquivos().isEmpty())
        assertTrue(app.cacheDir.list()!!.none { it.startsWith("download") })
    }

    @Test fun erroDeixaTentarDeNovo() {
        var vezes = 0
        Preparador.baixar = { _, f, _ -> if (vezes++ == 0) throw ErroRede("Os servidores de mapas não responderam.") else f.writeText(mapa) }
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        abrir(); esperarTexto("Bem-vindo")
        Preparador.de(app).iniciar(pedido)
        esperarTexto("não responderam"); foto("41-preparo-erro")
        assertEquals(listOf("Não foi possível preparar Blumenau"), avisos())
        tocar("Tentar de novo"); esperarTexto("Que tipo de rota?")
    }

    @Test fun dadosEstragadosNaoTravam() {
        Preparador.baixar = { _, f, _ -> f.writeText("""{"elements":[{"type":"node","id":""") }
        abrir(); esperarTexto("Bem-vindo")
        Preparador.de(app).iniciar(pedido)
        esperar("erro") { Preparador.de(app).estado.value is Preparo.Erro }
        assertTrue(arquivos().isEmpty())
    }

    /** O Android fechou o app no meio: ao abrir, conta o que houve e oferece tentar de novo, sem sobras no disco. */
    @Test fun interrompidoPeloSistema() {
        ajustes.preparoPendente = pedido.json()
        val resto = File(app.cacheDir, "download-overpass-1.json").apply { writeText("x") }
        val mapaSolto = File(Preparador.pastaCidades(app), "cidade-1000.rotas").apply { writeText("x") }
        abrir(); esperarTexto("o Android fechou o app"); esperarTexto("Tentar de novo")
        assertFalse(resto.exists()); esperar("limpou") { !mapaSolto.exists() }
        tocar("Voltar"); esperarTexto("Bem-vindo")
        assertEquals("", ajustes.preparoPendente)
    }

    @Test fun naoApagaMapaEmUso() {
        prepararCidade()
        val c = cidades.single(); val novo = "cidade-2000.rotas"
        File(Preparador.pastaCidades(app), c.arquivo).copyTo(File(Preparador.pastaCidades(app), novo))
        runBlocking { banco.cidades().atualizar(c.copy(arquivo = novo)) }
        abrir(); esperarTexto("Que tipo de rota?"); Thread.sleep(200)
        assertTrue(novo in arquivos())
    }

    @Test fun atualizarTrocaOMapaNoMesmoLugar() {
        prepararCidade(); baixarDeMentira(); solta.complete(Unit)
        val c = cidades.single()
        abrir(); esperarTexto("Que tipo de rota?")
        Preparador.de(app).iniciar(pedido.copy(nome = "Joinville", substituir = c.id))
        esperar("atualizada") { cidades.single().arquivo != c.arquivo }
        esperar("arquivo antigo apagado") { c.arquivo !in arquivos() }
        assertEquals(c.id, cidades.single().id)
    }

    @Test fun pedidoVaiEVolta() {
        assertEquals(pedido, PedidoPreparo.ler(pedido.json()))
        assertEquals(pedido.copy(substituir = 7, porArea = true), PedidoPreparo.ler(pedido.copy(substituir = 7, porArea = true).json()))
        assertNull(PedidoPreparo.ler("")); assertNull(PedidoPreparo.ler("{}"))
    }

    @Test fun servicoMostraOAndamentoECancelaPelaNotificacao() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        baixarDeMentira()
        val p = Preparador.de(app); p.iniciar(pedido)
        assertEquals(ServicoPreparo::class.java.name, shadowOf(app).nextStartedService.component!!.className)
        val s = Robolectric.buildService(ServicoPreparo::class.java, Intent(app, ServicoPreparo::class.java)).create().startCommand(0, 1)
        val n = shadowOf(s.get()).lastForegroundNotification
        assertNotNull(n); assertEquals("Preparando Blumenau", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("Cancelar", n.actions.single().title.toString())
        s.get().onStartCommand(Intent(app, ServicoPreparo::class.java).setAction(ServicoPreparo.CANCELAR), 0, 2)
        esperar("parou") { shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1)); shadowOf(s.get()).isStoppedBySelf }
        assertNull(p.estado.value)
        s.destroy()
    }
}
