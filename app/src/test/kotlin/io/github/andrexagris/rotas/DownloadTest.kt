package io.github.andrexagris.rotas

import io.github.andrexagris.rotas.nucleo.AreaDownload
import io.github.andrexagris.rotas.rede.AGENTE
import io.github.andrexagris.rotas.rede.DownloadOverpass
import io.github.andrexagris.rotas.rede.ErroRede
import io.github.andrexagris.rotas.rede.EstadoDownload
import io.github.andrexagris.rotas.rede.SERVIDORES
import io.github.andrexagris.rotas.rede.Servidor
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections
import kotlin.concurrent.thread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** O download com o servidor reserva, contra um servidor de mentira nesta máquina: nada sai para a internet. */
class DownloadTest {
    private class R(val codigo: Int, val corpo: String = "", val cabecalho: String = "", val demora: Long = 0)

    private val bom = """{"version":0.6,"elements":[{"type":"node","id":1,"lat":-26.3,"lon":-48.8}]}"""
    private val respostas = HashMap<String, ArrayDeque<R>>()
    private val pedidos: MutableList<String> = Collections.synchronizedList(ArrayList())
    private val agentes: MutableList<String> = Collections.synchronizedList(ArrayList())
    private val porta = ServerSocket(0, 20, InetAddress.getLoopbackAddress())
    private val destino = File.createTempFile("rotas", ".json")

    init {
        thread(isDaemon = true) {
            while (!porta.isClosed) {
                val s = try { porta.accept() } catch (e: java.io.IOException) { break }
                thread(isDaemon = true) { runCatching { s.use { atender(it.getInputStream(), it.getOutputStream()) } } }
            }
        }
    }

    private fun atender(ent: java.io.InputStream, sai: java.io.OutputStream) {
        fun linha(): String { val b = StringBuilder(); while (true) { val c = ent.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) b.append(c.toChar()) }; return b.toString() }
        val caminho = linha().split(" ")[1].removePrefix("/")
        var tamanho = 0
        while (true) {
            val l = linha(); if (l.isEmpty()) break
            if (l.startsWith("Content-Length", true)) tamanho = l.substringAfter(':').trim().toInt()
            if (l.startsWith("User-Agent", true)) agentes.add(l.substringAfter(':').trim())
        }
        repeat(tamanho) { ent.read() }
        pedidos.add(caminho)
        val r = respostas.getValue(caminho).removeFirst()
        Thread.sleep(r.demora)
        val corpo = r.corpo.toByteArray()
        sai.write("HTTP/1.1 ${r.codigo} X\r\nContent-Length: ${corpo.size}\r\nConnection: close\r\n${r.cabecalho}\r\n".toByteArray())
        sai.write(corpo); sai.flush()
    }

    @After fun fechar() { porta.close(); destino.delete() }

    private fun servidor(nome: String, esperas: List<Int>, reserva: Boolean, vararg r: R): Servidor {
        respostas[nome] = ArrayDeque(r.toList())
        return Servidor(nome, "http://127.0.0.1:${porta.localPort}/$nome", esperas, reserva)
    }

    private fun baixar(vararg s: Servidor): List<EstadoDownload> {
        val estados = ArrayList<EstadoDownload>()
        runBlocking(Dispatchers.IO) { withTimeout(20_000) { DownloadOverpass.baixar(AreaDownload.Municipio(296650), destino, s.toList(), umSegundo = 1) { estados.add(it) } } }
        return estados
    }

    @Test fun comOPrincipalNoArSoEleEUsado() {
        val e = baixar(servidor("a", listOf(3), false, R(200, bom)), servidor("b", listOf(3), true))
        assertEquals(listOf("a"), pedidos); assertEquals(bom, destino.readText())
        assertTrue(e.none { it is EstadoDownload.Baixando && it.reserva })
        assertEquals(listOf(AGENTE), agentes)
        assertTrue(AGENTE.startsWith("Rotas/") && '@' !in AGENTE)
    }

    @Test fun foraDoArVaiParaAReserva() {
        for (r in listOf(R(502), R(500), R(403), R(200, "<html>Entre no Wi-Fi</html>"), R(200, ""), R(200, bom.dropLast(10)), R(200, """{"elements":[],"remark":"runtime error: Query timed out"}"""))) {
            pedidos.clear()
            val e = baixar(servidor("a", listOf(3), false, r), servidor("b", listOf(3), true, R(200, bom)))
            assertEquals("${r.codigo} ${r.corpo}", listOf("a", "b"), pedidos); assertEquals(bom, destino.readText())
            assertTrue(e.any { it is EstadoDownload.Baixando && it.reserva })
        }
    }

    @Test fun ocupadoEsperaAntesDeTentarDeNovo() {
        val e = baixar(servidor("a", listOf(3), false, R(429), R(200, bom)), servidor("b", listOf(3), true))
        assertEquals(listOf("a", "a"), pedidos)
        assertEquals(listOf(3, 2, 1), e.filterIsInstance<EstadoDownload.Esperando>().map { it.segundos })
    }

    @Test fun respeitaAEsperaPedidaPeloServidor() {
        val e = baixar(servidor("a", listOf(3), false, R(429, cabecalho = "Retry-After: 15\r\n"), R(200, bom)), servidor("b", listOf(3), true))
        assertEquals(15, e.filterIsInstance<EstadoDownload.Esperando>().size)
    }

    @Test fun ocupadoDemaisVaiParaAReserva() {
        baixar(servidor("a", listOf(3), false, R(504), R(504)), servidor("b", listOf(3), true, R(429), R(200, bom)))
        assertEquals(listOf("a", "a", "b", "b"), pedidos)
    }

    @Test fun semNenhumDosDoisExplica() {
        val ocupados = assertThrows(ErroRede::class.java) { baixar(servidor("a", emptyList(), false, R(429)), servidor("b", emptyList(), true, R(429))) }
        assertTrue(ocupados.message!!.contains("ocupados"))
        val fora = assertThrows(ErroRede::class.java) { baixar(servidor("a", emptyList(), false, R(500)), servidor("b", emptyList(), true, R(500))) }
        assertTrue(fora.message!!.contains("não responderam"))
    }

    @Test fun pedidoRecusadoNaoInsisteNaReserva() {
        assertThrows(ErroRede::class.java) { baixar(servidor("a", listOf(3), false, R(400)), servidor("b", listOf(3), true)) }
        assertEquals(listOf("a"), pedidos)
    }

    @Test fun semEspacoNoCelularNaoCulpaOServidor() {
        val pasta = File.createTempFile("rotas", "").apply { delete(); mkdirs() } // gravar numa pasta falha como um disco cheio
        val a = servidor("a", listOf(3), false, R(200, bom)); val b = servidor("b", listOf(3), true)
        val e = assertThrows(ErroRede::class.java) { runBlocking(Dispatchers.IO) { DownloadOverpass.baixar(AreaDownload.Municipio(1), pasta, listOf(a, b), 1) {} } }
        pasta.delete()
        assertTrue(e.message!!.contains("espaço livre")); assertEquals(listOf("a"), pedidos)
    }

    @Test fun cancelarFechaAConexaoNaHora() {
        val s = servidor("a", listOf(3), false, R(200, bom, demora = 8000)); val b = servidor("b", listOf(3), true)
        val inicio = System.nanoTime()
        runBlocking {
            var erro: Throwable? = null
            val t = launch(Dispatchers.IO) { try { DownloadOverpass.baixar(AreaDownload.Municipio(1), destino, listOf(s, b), 1) {} } catch (e: Throwable) { erro = e; throw e } }
            while (pedidos.isEmpty()) delay(10)
            t.cancel(); t.join()
            assertTrue("$erro", erro is CancellationException)
        }
        assertTrue((System.nanoTime() - inicio) / 1e9 < 4)
        assertEquals("cancelar não chama a reserva", listOf("a"), pedidos)
    }

    @Test fun servidoresDeVerdade() {
        assertEquals(listOf(false, true), SERVIDORES.map { it.reserva })
        assertTrue(SERVIDORES.all { it.url.startsWith("https://") && it.esperas.isNotEmpty() })
        assertFalse(SERVIDORES[0].url == SERVIDORES[1].url)
    }
}
