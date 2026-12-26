package io.github.andrexagris.rotas.dados

import android.content.Context

/** Preferências simples do app (fora a aparência, que o Open Design guarda). */
class Ajustes(contexto: Context) {
    private val sp = contexto.getSharedPreferences("rotas", Context.MODE_PRIVATE)

    var cidadeAtiva: Long
        get() = sp.getLong("cidade", 0)
        set(v) = sp.edit().putLong("cidade", v).apply()

    var lotacaoPadrao: Int
        get() = sp.getInt("lotacaoPadrao", 4)
        set(v) = sp.edit().putInt("lotacaoPadrao", v).apply()

    /** Lotação da lista atual (0 = usar a padrão). */
    var lotacao: Int
        get() = sp.getInt("lotacao", 0)
        set(v) = sp.edit().putInt("lotacao", v).apply()

    /** Carros escolhidos à mão (0 = automático). */
    var carros: Int
        get() = sp.getInt("carros", 0)
        set(v) = sp.edit().putInt("carros", v).apply()

    /** Tipo de cálculo: "partida", "destino" ou "entrega" (versões antigas guardavam só "entrega" = true). */
    var modo: String
        get() = sp.getString("modo", null) ?: if (sp.getBoolean("entrega", false)) "entrega" else "partida"
        set(v) = sp.edit().putString("modo", v).apply()

    /** Entrega: voltar ao ponto de partida no fim. */
    var voltar: Boolean
        get() = sp.getBoolean("voltar", false)
        set(v) = sp.edit().putBoolean("voltar", v).apply()

    /** Resultado na tela quando o app saiu: hora do cálculo (0 = nenhum), alternativa e o que já foi copiado. */
    var resultadoEm: Long
        get() = sp.getLong("resultadoEm", 0)
        set(v) = sp.edit().putLong("resultadoEm", v).apply()
    var alternativa: Int
        get() = sp.getInt("alternativa", 0)
        set(v) = sp.edit().putInt("alternativa", v).apply()
    var copiadas: Set<Long>
        get() = sp.getStringSet("copiadas", null).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
        set(v) = sp.edit().putStringSet("copiadas", v.map { "$it" }.toSet()).apply()

    /** Ordem mudada à mão no resultado: "carro:parada,parada;carro:parada" (vazio = nenhuma). */
    var ordemManual: String
        get() = sp.getString("ordemManual", null).orEmpty()
        set(v) = sp.edit().putString("ordemManual", v).apply()

    /** Pedido da cidade em preparo (JSON), para avisar se o Android fechar o app no meio; vazio = nenhum. */
    var preparoPendente: String
        get() = sp.getString("preparoPendente", null).orEmpty()
        set(v) = sp.edit().putString("preparoPendente", v).apply()

    val escolheuModo get() = sp.contains("modo") || sp.contains("entrega")

    fun exportar(): Map<String, Any> = mapOf("lotacaoPadrao" to lotacaoPadrao, "lotacao" to lotacao, "carros" to carros, "modo" to modo, "voltar" to voltar)

    fun importar(m: Map<String, Any?>) {
        (m["lotacaoPadrao"] as? Number)?.let { lotacaoPadrao = it.toInt().coerceIn(1, 20) }
        (m["lotacao"] as? Number)?.let { lotacao = it.toInt().coerceIn(0, 20) }
        (m["carros"] as? Number)?.let { carros = it.toInt().coerceIn(0, 40) }
        (m["voltar"] as? Boolean)?.let { voltar = it }
        (m["modo"] as? String)?.takeIf { it in setOf("partida", "destino", "entrega") }?.let { modo = it }
            ?: (m["entrega"] as? Boolean)?.let { modo = if (it) "entrega" else "partida" }
    }
}
