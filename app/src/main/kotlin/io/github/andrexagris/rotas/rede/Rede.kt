package io.github.andrexagris.rotas.rede

import io.github.andrexagris.rotas.BuildConfig
import io.github.andrexagris.rotas.nucleo.AreaDownload
import io.github.andrexagris.rotas.nucleo.Overpass
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** Identifica o app para os servidores do OpenStreetMap, como pedem as políticas de uso. */
val AGENTE = "Rotas/${BuildConfig.VERSION_NAME} (app Android; https://github.com/AndrExAgris/RotasMobile)"

class ErroRede(mensagem: String) : Exception(mensagem)

/** Um município encontrado no Nominatim. */
data class Municipio(
    val nome: String,
    val estado: String,
    val relacao: Long,
    val lat: Double, val lon: Double,
    val sul: Double, val oeste: Double, val norte: Double, val leste: Double,
    /** Contorno simplificado (anéis de [lat, lon, lat, lon, …]) para a escolha de área. */
    val contorno: List<DoubleArray>,
)

object Nominatim {
    private const val URL_BUSCA = "https://nominatim.openstreetmap.org/search"
    private val tipos = setOf("city", "town", "village", "municipality", "county")

    /** Só cidades: um estado inteiro seria um download enorme. O Distrito Federal é a exceção, porque é Brasília. */
    fun ehCidade(tipo: String, nome: String) = tipo in tipos || (tipo == "state" && nome == "Distrito Federal")

    fun buscar(texto: String): List<Municipio> {
        val q = URLEncoder.encode(texto.trim(), "UTF-8")
        val url = "$URL_BUSCA?q=$q&countrycodes=br&format=jsonv2&addressdetails=1&limit=10&polygon_geojson=1&polygon_threshold=0.003&accept-language=pt-BR"
        val corpo = lerTexto(url)
        val arr = JSONArray(corpo)
        val saida = ArrayList<Municipio>()
        val vistos = HashSet<Long>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("osm_type") != "relation") continue
            if (!ehCidade(o.optString("addresstype"), o.optString("name"))) continue
            val id = o.getLong("osm_id")
            if (!vistos.add(id)) continue
            val end = o.optJSONObject("address") ?: JSONObject()
            val nome = o.optString("name").ifBlank { o.optString("display_name").substringBefore(",") }
            // o município e a sede dele às vezes vêm separados, com o mesmo nome: fica o primeiro
            if (saida.any { it.nome == nome && it.estado == end.optString("state") }) continue
            val bb = o.getJSONArray("boundingbox")
            saida.add(
                Municipio(
                    nome, end.optString("state"), id, o.getString("lat").toDouble(), o.getString("lon").toDouble(),
                    bb.getString(0).toDouble(), bb.getString(2).toDouble(), bb.getString(1).toDouble(), bb.getString(3).toDouble(),
                    contorno(o.optJSONObject("geojson")),
                ),
            )
        }
        return saida
    }

    private fun contorno(g: JSONObject?): List<DoubleArray> {
        if (g == null) return emptyList()
        val aneis = ArrayList<DoubleArray>()
        fun anel(a: JSONArray) {
            aneis.add(DoubleArray(a.length() * 2) { k -> a.getJSONArray(k / 2).getDouble(if (k % 2 == 0) 1 else 0) })
        }
        val c = g.optJSONArray("coordinates") ?: return emptyList()
        when (g.optString("type")) {
            "Polygon" -> for (i in 0 until c.length()) anel(c.getJSONArray(i))
            "MultiPolygon" -> for (p in 0 until c.length()) { val pol = c.getJSONArray(p); for (i in 0 until pol.length()) anel(pol.getJSONArray(i)) }
        }
        return aneis
    }

    private fun lerTexto(url: String): String {
        val con = (URL(url).openConnection() as HttpURLConnection).apply {
            setRequestProperty("User-Agent", AGENTE)
            connectTimeout = 15_000; readTimeout = 30_000
        }
        try {
            val codigo = con.responseCode
            if (codigo != 200) throw ErroRede("A busca de cidades respondeu com erro ($codigo). Tente de novo em instantes.")
            return con.inputStream.bufferedReader().use { it.readText() }
        } catch (e: UnknownHostException) {
            throw ErroRede("Sem internet. Conecte-se para buscar a cidade.")
        } catch (e: SocketTimeoutException) {
            throw ErroRede("A busca demorou demais. Tente de novo.")
        } finally {
            con.disconnect()
        }
    }
}

/** Um servidor Overpass e quantas vezes esperar quando ele responde que está ocupado, antes de desistir dele. */
class Servidor(val nome: String, val url: String, val esperas: List<Int>, val reserva: Boolean = false)

/**
 * De onde baixar o mapa, na ordem de uso. A reserva só entra quando o principal está fora do ar ou continua ocupado
 * depois da espera. As duas políticas de uso pedem um User-Agent que identifique o app e poucas consultas: é uma por
 * cidade.
 * - Principal: https://dev.overpass-api.de/overpass-doc/en/preface/commons.html
 * - Reserva: https://overpass.private.coffee/ (livre para qualquer projeto, sem limite de consultas)
 */
val SERVIDORES = listOf(
    Servidor("overpass-api.de", Overpass.SERVIDOR, listOf(30)),
    Servidor("overpass.private.coffee", Overpass.SERVIDOR_RESERVA, listOf(30, 60), reserva = true),
)

/** Andamento do download. */
sealed class EstadoDownload {
    data class Baixando(val bytes: Long, val reserva: Boolean) : EstadoDownload()
    data class Esperando(val segundos: Int, val reserva: Boolean) : EstadoDownload()
}

object DownloadOverpass {
    private sealed class Resposta {
        data object Pronto : Resposta()
        /** Respondeu que está ocupado; [segundos] é a espera que ele pediu, se pediu. */
        data class Ocupado(val segundos: Int?) : Resposta()
        data object ForaDoAr : Resposta()
        data object SemInternet : Resposta()
    }

    /**
     * Baixa os dados da área para [destino], numa consulta só. Servidor ocupado (429 ou 504): espera e tenta de novo,
     * como pede a política de uso. Fora do ar, ou ocupado depois das esperas: passa para o próximo de [servidores].
     */
    suspend fun baixar(
        area: AreaDownload, destino: File, servidores: List<Servidor> = SERVIDORES, umSegundo: Long = 1000, aoAvancar: (EstadoDownload) -> Unit,
    ) {
        val consulta = ("data=" + URLEncoder.encode(Overpass.consulta(area), "UTF-8")).toByteArray()
        var ocupado = false; var semInternet = 0
        for (s in servidores) {
            aoAvancar(EstadoDownload.Baixando(0, s.reserva))
            val esperas = s.esperas.iterator()
            tentativas@ while (true) {
                when (val r = tentar(s, consulta, destino, aoAvancar)) {
                    Resposta.Pronto -> return
                    Resposta.ForaDoAr -> break@tentativas
                    Resposta.SemInternet -> { semInternet++; break@tentativas }
                    is Resposta.Ocupado -> {
                        ocupado = true
                        if (!esperas.hasNext()) break@tentativas
                        val padrao = esperas.next()
                        for (t in (r.segundos ?: padrao) downTo 1) { aoAvancar(EstadoDownload.Esperando(t, s.reserva)); delay(umSegundo) }
                        aoAvancar(EstadoDownload.Baixando(0, s.reserva))
                    }
                }
            }
        }
        throw ErroRede(
            when {
                semInternet == servidores.size -> "Sem internet. Conecte-se ao Wi-Fi para preparar a cidade."
                ocupado -> "Os servidores de mapas estão ocupados. Tente de novo daqui a alguns minutos."
                else -> "Os servidores de mapas não responderam. Confira a internet e tente de novo."
            },
        )
    }

    private suspend fun tentar(s: Servidor, consulta: ByteArray, destino: File, aoAvancar: (EstadoDownload) -> Unit): Resposta = coroutineScope {
        val con = (URL(s.url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true
            setRequestProperty("User-Agent", AGENTE)
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            connectTimeout = 20_000; readTimeout = 330_000
        }
        // a leitura não percebe o cancelamento sozinha (o servidor pode levar minutos para responder): fecha a conexão
        val vigia = launch { try { awaitCancellation() } finally { con.disconnect() } }
        try {
            con.outputStream.use { it.write(consulta) }
            when (con.responseCode) {
                200 -> {
                    con.inputStream.use { ent ->
                        gravando { destino.outputStream() }.use { sai ->
                            val buf = ByteArray(1 shl 16); var total = 0L; var ultimo = 0L
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = ent.read(buf)
                                if (n < 0) break
                                gravando { sai.write(buf, 0, n) }; total += n
                                if (total - ultimo > 256 * 1024) { ultimo = total; aoAvancar(EstadoDownload.Baixando(total, s.reserva)) }
                            }
                            aoAvancar(EstadoDownload.Baixando(total, s.reserva))
                        }
                    }
                    if (completa(destino)) Resposta.Pronto else Resposta.ForaDoAr
                }
                429, 504 -> Resposta.Ocupado(con.getHeaderField("Retry-After")?.toIntOrNull()?.coerceIn(10, 120))
                400 -> throw ErroRede("O servidor de mapas recusou o pedido. Tente escolher uma área menor.")
                else -> Resposta.ForaDoAr
            }
        } catch (e: UnknownHostException) {
            Resposta.SemInternet
        } catch (e: IOException) { // sem resposta, demora demais ou queda no meio do download
            coroutineContext.ensureActive() // cancelado pela pessoa: não é erro do servidor
            Resposta.ForaDoAr
        } finally {
            vigia.cancel()
        }
    }

    /** Erro ao gravar é do celular (sem espaço), e não do servidor: não adianta tentar a reserva. */
    private inline fun <T> gravando(f: () -> T): T = try { f() } catch (e: IOException) {
        throw ErroRede("Não foi possível guardar o mapa no celular. Confira o espaço livre e tente de novo.")
    }

    /** É a resposta da Overpass inteira? (Um Wi-Fi com página de entrada responde outra coisa; e ela avisa no fim se parou no meio.) */
    internal fun completa(arquivo: File): Boolean = java.io.RandomAccessFile(arquivo, "r").use { f ->
        if (f.length() < 2 || f.read() != '{'.code) return false
        val fim = ByteArray(minOf(2000L, f.length()).toInt())
        f.seek(f.length() - fim.size); f.readFully(fim)
        val texto = String(fim, Charsets.UTF_8)
        texto.trimEnd().endsWith("}") && !(texto.contains("\"remark\"") && texto.contains("runtime error"))
    }
}
