package io.github.andrexagris.rotas.nucleo

/** Ordem mudada à mão: a mesma divisão em carros, com as paradas de um carro em outra sequência. */
object OrdemManual {
    /** A lista com o item de [de] levado para [para]. */
    fun <T> mover(lista: List<T>, de: Int, para: Int): List<T> = lista.toMutableList().apply { add(para, removeAt(de)) }

    /** A solução com o [carro] nesta [ordem] (as mesmas paradas dele), com as distâncias refeitas. */
    fun comOrdem(p: Problema, s: Solucao, carro: Int, ordem: List<Int>): Solucao {
        val rotas = s.rotas.map { r ->
            if (r.carro != carro) r else {
                require(r.paradas.sorted() == ordem.sorted()) { "a ordem tem que ter as mesmas paradas do carro" }
                RotaCarro(carro, ordem, Otimizador.custo(p, ordem))
            }
        }
        return Solucao(rotas, rotas.sumOf { it.metros })
    }

    /** O motivo por que esta [ordem] contraria uma trava de posição ou de última; null se está tudo certo. */
    fun travaContrariada(p: Problema, ordem: List<Int>): String? {
        for ((k, i) in ordem.withIndex()) {
            if (p.posicoes[i] > 0 && p.posicoes[i] != k + 1) return "A parada ${p.nome(i)} está travada na posição ${p.posicoes[i]}. Solte a trava para mudar a ordem."
            if (p.ultimas[i] && k != ordem.lastIndex) return "A parada ${p.nome(i)} está travada como última. Solte a trava para mudar a ordem."
        }
        return null
    }

    /** "1,2 km a mais que a melhor ordem", para mostrar ao lado do total. */
    fun diferenca(metros: Double, melhor: Double): String {
        val d = metros - melhor
        return when {
            kotlin.math.abs(d) < 0.5 -> "Mesma distância da melhor ordem"
            d > 0 -> "${Texto.distancia(d)} a mais que a melhor ordem"
            else -> "${Texto.distancia(-d)} a menos que a ordem calculada"
        }
    }
}
