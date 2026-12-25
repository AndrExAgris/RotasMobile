package io.github.andrexagris.rotas.rede

import io.github.andrexagris.rotas.BuildConfig
import io.github.andrexagris.rotas.nucleo.AreaDownload
import io.github.andrexagris.rotas.nucleo.Overpass
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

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

/** Andamento do download. */
sealed class EstadoDownload {
    data class Baixando(val bytes: Long) : EstadoDownload()
    data class Esperando(val segundos: Int, val tentativa: Int) : EstadoDownload()
}

object DownloadOverpass {
    /**
     * Baixa os dados da área para [destino], numa consulta só. Em caso de servidor ocupado (429 ou 504), espera e
     * tenta de novo (no máximo 3 novas tentativas, com espera crescente), como pede a política de uso da Overpass.
     */
    suspend fun baixar(area: AreaDownload, destino: File, aoAvancar: (EstadoDownload) -> Unit): Unit = coroutineScope {
        val consulta = "data=" + URLEncoder.encode(Overpass.consulta(area), "UTF-8")
        val esperas = intArrayOf(30, 60, 120)
        var tentativa = 0
        while (true) {
            coroutineContext.ensureActive()
            val con = (URL(Overpass.SERVIDOR).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true
                setRequestProperty("User-Agent", AGENTE)
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                connectTimeout = 20_000; readTimeout = 330_000
            }
            var espera = 0
            // a leitura não percebe o cancelamento sozinha (o servidor pode levar minutos para responder): fecha a conexão
            val vigia = launch { try { awaitCancellation() } finally { con.disconnect() } }
            try {
                con.outputStream.use { it.write(consulta.toByteArray()) }
                val codigo = con.responseCode
                when (codigo) {
                    200 -> {
                        aoAvancar(EstadoDownload.Baixando(0))
                        con.inputStream.use { ent ->
                            destino.outputStream().buffered().use { sai ->
                                val buf = ByteArray(1 shl 16); var total = 0L; var ultimo = 0L
                                while (true) {
                                    coroutineContext.ensureActive()
                                    val n = ent.read(buf)
                                    if (n < 0) break
                                    sai.write(buf, 0, n); total += n
                                    if (total - ultimo > 256 * 1024) { ultimo = total; aoAvancar(EstadoDownload.Baixando(total)) }
                                }
                                aoAvancar(EstadoDownload.Baixando(total))
                            }
                        }
                        return@coroutineScope
                    }
                    429, 502, 503, 504 -> espera = con.getHeaderField("Retry-After")?.toIntOrNull()?.coerceIn(10, 300) ?: esperas.getOrElse(tentativa) { 120 }
                    400 -> throw ErroRede("O servidor de mapas recusou o pedido. Tente escolher uma área menor.")
                    else -> throw ErroRede("O servidor de mapas respondeu com erro ($codigo). Tente de novo mais tarde.")
                }
            } catch (e: UnknownHostException) {
                throw ErroRede("Sem internet. Conecte-se ao Wi-Fi para preparar a cidade.")
            } catch (e: SocketTimeoutException) {
                espera = esperas.getOrElse(tentativa) { 120 }
            } catch (e: IOException) {
                coroutineContext.ensureActive() // cancelado pela pessoa: não é erro
                throw ErroRede("O download foi interrompido. Confira a internet e tente de novo.")
            } finally {
                vigia.cancel()
            }
            if (tentativa >= esperas.size) throw ErroRede("O servidor de mapas está ocupado. Tente de novo daqui a alguns minutos.")
            tentativa++
            for (s in espera downTo 1) { aoAvancar(EstadoDownload.Esperando(s, tentativa)); delay(1000) }
        }
    }
}
