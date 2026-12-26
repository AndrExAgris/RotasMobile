package io.github.andrexagris.rotas.nucleo

/** Ordem mudada à mão: as paradas de um carro em outra sequência ou uma parada levada para outro carro. */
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

    /** Uma troca de carro: a [solucao] pronta ou o [motivo] por que não dá. */
    class Troca(val solucao: Solucao?, val motivo: String?)

    /** Leva a [parada] para o carro [para], no [lugar] (0 = primeira). As outras paradas ficam na ordem em que estavam. */
    fun trocarDeCarro(p: Problema, s: Solucao, parada: Int, para: Int, lugar: Int): Troca {
        val (origem, destino) = carrosDaTroca(s, parada, para) ?: return Troca(null, "A parada já está neste carro.")
        motivoDaTroca(p, origem, destino, parada)?.let { return Troca(null, it) }
        val saiu = origem.paradas - parada
        val entrou = destino.paradas.toMutableList().apply { add(lugar.coerceIn(0, size), parada) }
        (travaContrariada(p, saiu) ?: travaContrariada(p, entrou))?.let { return Troca(null, it) }
        val rotas = s.rotas.map { r ->
            when (r.carro) {
                origem.carro -> RotaCarro(r.carro, saiu, Otimizador.custo(p, saiu))
                para -> RotaCarro(para, entrou, Otimizador.custo(p, entrou))
                else -> r
            }
        }
        return Troca(Solucao(rotas, rotas.sumOf { it.metros }), null)
    }

    /** A mesma troca no lugar em que o total fica menor, sem mudar a ordem das outras paradas. */
    fun melhorTroca(p: Problema, s: Solucao, parada: Int, para: Int): Troca {
        val (_, destino) = carrosDaTroca(s, parada, para) ?: return Troca(null, "A parada já está neste carro.")
        val trocas = (0..destino.paradas.size).map { trocarDeCarro(p, s, parada, para, it) }
        return trocas.filter { it.solucao != null }.minByOrNull { it.solucao!!.metros } ?: trocas.first()
    }

    private fun carrosDaTroca(s: Solucao, parada: Int, para: Int): Pair<RotaCarro, RotaCarro>? {
        val origem = s.rotas.first { parada in it.paradas }
        return if (origem.carro == para) null else origem to s.rotas.first { it.carro == para }
    }

    /** O que impede a troca em qualquer lugar do outro carro. */
    private fun motivoDaTroca(p: Problema, origem: RotaCarro, destino: RotaCarro, parada: Int): String? {
        val lugares = p.lotacao - destino.paradas.sumOf { p.pessoas[it] }
        return when {
            p.travas[parada] > 0 && p.travas[parada] != destino.carro -> "A parada ${p.nome(parada)} está travada no carro ${p.travas[parada]}. Solte a trava para mudar de carro."
            origem.paradas.size == 1 -> "O carro ${origem.carro} ficaria sem nenhuma parada. Para usar menos carros, mude o número de carros na lista."
            p.pessoas[parada] > lugares -> "Não cabe no carro ${destino.carro}: ${if (lugares <= 0) "ele está cheio" else "sobra${if (lugares == 1) "" else "m"} $lugares ${if (lugares == 1) "lugar" else "lugares"} e a parada tem ${p.pessoas[parada]} pessoas"}."
            else -> null
        }
    }

    /** A divisão inteira cumpre o que foi pedido? Para conferir uma ordem gravada antes de usá-la de novo. */
    fun valida(p: Problema, rotas: List<RotaCarro>): Boolean =
        rotas.map { it.carro }.sorted() == (1..p.carros).toList() && rotas.flatMap { it.paradas }.sorted() == (0 until p.n).toList() &&
            rotas.all { r ->
                r.paradas.isNotEmpty() && r.paradas.sumOf { p.pessoas[it].toLong() } <= p.lotacao &&
                    r.paradas.all { p.travas[it] == 0 || p.travas[it] == r.carro } && travaContrariada(p, r.paradas) == null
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
