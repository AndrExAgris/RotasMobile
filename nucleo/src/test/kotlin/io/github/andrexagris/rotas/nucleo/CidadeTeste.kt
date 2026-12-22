package io.github.andrexagris.rotas.nucleo

import java.io.StringReader

/** Monta uma resposta da Overpass de mentira, para testes. */
class CidadeTeste {
    private val elementos = ArrayList<String>()
    private var proxId = 1L

    /** Nó sem tags (geometria de via). */
    fun no(lat: Double, lon: Double, id: Long = proxId++): Long {
        elementos.add("""{"type":"node","id":$id,"lat":$lat,"lon":$lon}""")
        return id
    }

    fun via(nos: List<Long>, nome: String? = null, highway: String = "residential", oneway: String? = null) {
        val tags = buildList {
            add("\"highway\":\"$highway\"")
            if (nome != null) add("\"name\":\"$nome\"")
            if (oneway != null) add("\"oneway\":\"$oneway\"")
        }.joinToString(",")
        elementos.add("""{"type":"way","id":${proxId++},"nodes":[${nos.joinToString(",")}],"tags":{$tags}}""")
    }

    fun endereco(lat: Double, lon: Double, rua: String, numero: String) {
        elementos.add("""{"type":"node","id":${proxId++},"lat":$lat,"lon":$lon,"tags":{"addr:street":"$rua","addr:housenumber":"$numero"}}""")
    }

    /** Bairro retangular, como relação com um membro fechado. */
    fun bairro(nome: String, sul: Double, oeste: Double, norte: Double, leste: Double) {
        val g = listOf(sul to oeste, sul to leste, norte to leste, norte to oeste, sul to oeste)
            .joinToString(",") { """{"lat":${it.first},"lon":${it.second}}""" }
        elementos.add(
            """{"type":"relation","id":${proxId++},"members":[{"type":"way","ref":1,"role":"outer","geometry":[$g]}],
               "tags":{"boundary":"administrative","admin_level":"10","name":"$nome"}}""",
        )
    }

    fun json() = """{"version":0.6,"generator":"teste","elements":[${elementos.joinToString(",\n")}]}"""

    fun preparar(nome: String = "Teste", centro: Ponto? = null) = Preparacao.preparar(nome, StringReader(json()), centro = centro)

    companion object {
        const val LAT0 = -26.30
        const val LON0 = -48.85
        /** graus por metro, aproximado, para montar as cidades de teste */
        const val GRAU_LAT_M = 1.0 / 111_195.0
        val GRAU_LON_M = 1.0 / (111_195.0 * kotlin.math.cos(Math.toRadians(LAT0)))
    }
}
