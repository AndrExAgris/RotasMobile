package io.github.andrexagris.rotas

/**
 * Tipo de cálculo. O ponto fixo (gravado como a parada de ordem -1) é a partida nos modos de mesma partida e
 * de entrega, e o destino no modo de mesmo destino.
 */
enum class Modo(val chave: String) {
    /** Todos saem do mesmo lugar e cada um desce na sua parada. */
    Partida("partida"),
    /** Cada um é buscado num lugar e todos vão para o mesmo destino. */
    Destino("destino"),
    /** Um carro só, sem limite de lotação, passando por todas as paradas. */
    Entrega("entrega");

    val destino get() = this == Destino
    val entrega get() = this == Entrega
    /** Os modos com grupo de pessoas e vários carros. */
    val comCarros get() = this != Entrega

    val nome get() = when (this) {
        Partida -> "Mesma partida"
        Destino -> "Mesmo destino"
        Entrega -> "Entrega"
    }

    val explicacao get() = when (this) {
        Partida -> "Todos saem do mesmo lugar e cada um desce na sua parada."
        Destino -> "Cada um é buscado num lugar diferente e todos vão para o mesmo destino."
        Entrega -> "Um carro só, sem limite de lotação, saindo de um ponto e passando por todas as paradas."
    }

    /** "Partida" ou "Destino", como título de seção. */
    val tituloPonto get() = if (destino) "Destino" else "Partida"
    /** Título da tela de escolha do ponto fixo. */
    val tituloEscolhaPonto get() = if (destino) "Destino" else "Ponto de partida"
    val perguntaPonto get() = when (this) {
        Partida -> "De onde vocês saem?"
        Destino -> "Para onde vocês vão?"
        Entrega -> "De onde o carro sai?"
    }
    val botaoEscolherPonto get() = if (destino) "Escolher o destino" else "Escolher ponto de partida"
    val usarComoPonto get() = if (destino) "Usar como destino" else "Usar como partida"
    val pontoDefinido get() = if (destino) "Destino definido." else "Ponto de partida definido."
    val faltaPonto get() = if (destino) "Falta escolher o destino." else "Falta escolher o ponto de partida."
    /** "a partida" ou "o destino", no meio de frases. */
    val oPonto get() = if (destino) "o destino" else "a partida"

    val pessoasAqui get() = if (destino) "Pessoas que sobem aqui" else "Pessoas que descem aqui"
    fun pessoasNaParada(n: Int) = when {
        destino && n == 1 -> "sobe 1 pessoa"
        destino -> "sobem $n pessoas"
        n == 1 -> "desce 1 pessoa"
        else -> "descem $n pessoas"
    }

    companion object {
        fun de(chave: String?) = entries.firstOrNull { it.chave == chave } ?: Partida
    }
}
