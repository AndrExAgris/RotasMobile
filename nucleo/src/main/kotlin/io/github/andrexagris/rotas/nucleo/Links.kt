package io.github.andrexagris.rotas.nucleo

import java.net.URLEncoder
import java.util.Locale

/** Um ponto do trajeto para abrir em outro app. */
data class PontoLink(val lat: Double, val lon: Double, val nome: String, val endereco: String)

/** Um pedaço do trajeto que cabe num link: os pontos [de] até [ate] (índices do trajeto inteiro) e o endereço. */
data class ParteLink(val de: Int, val ate: Int, val url: String)

/** Links para abrir o trajeto pronto em outros apps. */
object Links {
    /**
     * Paradas entre a partida e o fim que o link do Google Maps aceita: nove no app e três quando ele abre no
     * navegador do celular (https://developers.google.com/maps/documentation/urls/get-started).
     */
    const val PARADAS_MAPS_APP = 9
    const val PARADAS_MAPS_NAVEGADOR = 3

    private fun cod(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun coord(p: PontoLink) = String.format(Locale.ROOT, "%.6f,%.6f", p.lat, p.lon)

    /**
     * O trajeto no Google Maps, na ordem dada. Quando há mais paradas do que cabe, divide em partes: cada uma começa
     * onde a anterior terminou, para não faltar nenhum trecho.
     */
    fun googleMaps(pontos: List<PontoLink>, maxNoMeio: Int = PARADAS_MAPS_APP): List<ParteLink> {
        require(pontos.size >= 2) { "o trajeto precisa de pelo menos dois pontos" }
        val partes = ArrayList<ParteLink>()
        var de = 0
        while (de < pontos.lastIndex) {
            val ate = minOf(de + maxNoMeio + 1, pontos.lastIndex)
            val meio = pontos.subList(de + 1, ate)
            val url = "https://www.google.com/maps/dir/?api=1&travelmode=driving&origin=${cod(coord(pontos[de]))}&destination=${cod(coord(pontos[ate]))}" +
                if (meio.isEmpty()) "" else "&waypoints=" + cod(meio.joinToString("|") { coord(it) })
            partes.add(ParteLink(de, ate, url))
            de = ate
        }
        return partes
    }

    /**
     * Pedido de viagem no Uber com a partida e as paradas em ordem, uma por parâmetro drop, como na documentação
     * (https://developer.uber.com/docs/riders/ride-requests/tutorials/deep-links/introduction). Ela não diz quantas
     * paradas o app aceita.
     */
    fun uber(pontos: List<PontoLink>): String {
        require(pontos.size >= 2) { "o trajeto precisa de pelo menos dois pontos" }
        fun local(p: PontoLink) = cod(
            String.format(Locale.ROOT, "{\"latitude\":%.6f,\"longitude\":%.6f,\"addressLine1\":", p.lat, p.lon) +
                "${json(p.nome)},\"addressLine2\":${json(p.endereco)}}",
        )
        return "https://m.uber.com/looking?pickup=${local(pontos.first())}" +
            pontos.drop(1).mapIndexed { i, p -> "&drop[$i]=${local(p)}" }.joinToString("")
    }

    private fun json(s: String) = buildString {
        append('"')
        for (c in s) when {
            c == '"' || c == '\\' -> append('\\').append(c)
            c < ' ' -> append(' ')
            else -> append(c)
        }
        append('"')
    }
}
