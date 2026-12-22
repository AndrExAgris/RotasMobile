package io.github.andrexagris.rotas.nucleo

import java.text.Normalizer
import java.util.Locale

object Texto {
    private val acentos = Regex("\\p{Mn}+")
    private val naoAlfanumerico = Regex("[^a-z0-9]+")

    /** Abreviações comuns em nomes de rua, expandidas para casar "Av." com "avenida". */
    private val abreviacoes = mapOf(
        "r" to "rua", "av" to "avenida", "avda" to "avenida", "tv" to "travessa", "trav" to "travessa",
        "rod" to "rodovia", "estr" to "estrada", "al" to "alameda", "pca" to "praca", "pc" to "praca",
        "dr" to "doutor", "dra" to "doutora", "prof" to "professor", "profa" to "professora", "sen" to "senador",
        "dep" to "deputado", "cel" to "coronel", "gov" to "governador", "pres" to "presidente", "gen" to "general",
        "mal" to "marechal", "cap" to "capitao", "ten" to "tenente", "eng" to "engenheiro", "sta" to "santa",
        "sto" to "santo", "pe" to "padre", "vig" to "vigario", "com" to "comendador", "maj" to "major",
    )

    /** Tipos de logradouro: quem busca muitas vezes não digita. */
    val tiposLogradouro = setOf("rua", "avenida", "travessa", "rodovia", "estrada", "alameda", "praca", "servidao", "via", "largo", "beco", "viela")

    /** Sem acento, minúsculo, só letras e números separados por um espaço, abreviações expandidas. */
    fun normalizar(s: String): String = tokens(s).joinToString(" ")

    fun tokens(s: String): List<String> {
        val base = Normalizer.normalize(s, Normalizer.Form.NFD).replace(acentos, "").lowercase(Locale.ROOT)
        return base.split(naoAlfanumerico).filter { it.isNotEmpty() }.map { abreviacoes[it] ?: it }
    }

    /** Primeiro número inteiro do texto ("123A" → 123, "10-20" → 10), ou null. */
    fun numeroCasa(s: String?): Int? {
        if (s == null) return null
        var i = 0
        while (i < s.length && !s[i].isDigit()) i++
        if (i == s.length) return null
        var v = 0L
        while (i < s.length && s[i].isDigit() && v < 1_000_000) { v = v * 10 + (s[i] - '0'); i++ }
        return v.toInt()
    }

    /** Distância em metros no formato do Brasil: "850 m" ou "12,3 km". */
    fun distancia(metros: Double): String =
        if (metros < 1000) "${Math.round(metros)} m"
        else String.format(Locale.forLanguageTag("pt-BR"), "%.1f km", metros / 1000)
}
