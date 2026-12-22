package io.github.andrexagris.rotas.nucleo

import java.io.Reader

/**
 * Leitor de JSON em fluxo (pull parser), sem dependências: lê o download da Overpass, que pode ter dezenas
 * de MB, sem montar a árvore inteira na memória. Só o necessário para o formato da Overpass.
 */
class LeitorJson(private val entrada: Reader) {
    enum class Token { InicioObjeto, FimObjeto, InicioLista, FimLista, Nome, Texto, Numero, Booleano, Nulo, Fim }

    private val buf = CharArray(1 shl 16)
    private var pos = 0
    private var lim = 0
    private val sb = StringBuilder()

    /** Pilha de contexto: true = objeto, false = lista. */
    private val pilha = ArrayList<Boolean>()
    private var esperaNome = false
    private var espiado: Token? = null

    /** Valor do último Nome, Texto ou Numero lido. */
    var valor: String = ""
        private set
    var booleano = false
        private set

    var caracteresLidos = 0L
        private set

    private fun ler(): Int {
        if (pos >= lim) {
            lim = entrada.read(buf, 0, buf.size)
            pos = 0
            if (lim <= 0) { lim = 0; return -1 }
            caracteresLidos += lim
        }
        return buf[pos++].code
    }

    private fun lerSemEspaco(): Int {
        while (true) {
            val c = ler()
            if (c != ' '.code && c != '\n'.code && c != '\r'.code && c != '\t'.code) return c
        }
    }

    fun espiar(): Token {
        if (espiado == null) espiado = lerToken()
        return espiado!!
    }

    fun proximo(): Token {
        val t = espiar()
        espiado = null
        return t
    }

    private fun lerToken(): Token {
        var c = lerSemEspaco()
        if (c == ','.code) c = lerSemEspaco()
        if (c == -1) return Token.Fim
        val emObjeto = pilha.isNotEmpty() && pilha.last()
        if (emObjeto && esperaNome && c == '"'.code) {
            valor = lerTexto()
            val dois = lerSemEspaco()
            if (dois != ':'.code) throw IllegalStateException("JSON inválido: esperava ':'")
            esperaNome = false
            return Token.Nome
        }
        esperaNome = false
        return when (c) {
            '{'.code -> { pilha.add(true); esperaNome = true; Token.InicioObjeto }
            '['.code -> { pilha.add(false); Token.InicioLista }
            '}'.code -> { pilha.removeAt(pilha.lastIndex); aposValor(); Token.FimObjeto }
            ']'.code -> { pilha.removeAt(pilha.lastIndex); aposValor(); Token.FimLista }
            '"'.code -> { valor = lerTexto(); aposValor(); Token.Texto }
            't'.code -> { pular(3); booleano = true; aposValor(); Token.Booleano }
            'f'.code -> { pular(4); booleano = false; aposValor(); Token.Booleano }
            'n'.code -> { pular(3); aposValor(); Token.Nulo }
            else -> { valor = lerNumero(c); aposValor(); Token.Numero }
        }
    }

    private fun aposValor() {
        if (pilha.isNotEmpty() && pilha.last()) esperaNome = true
    }

    private fun pular(n: Int) { repeat(n) { ler() } }

    private fun lerNumero(primeiro: Int): String {
        sb.setLength(0)
        sb.append(primeiro.toChar())
        while (true) {
            if (pos >= lim && ler().also { if (it != -1) pos-- } == -1) break
            val c = buf[pos]
            if (c in '0'..'9' || c == '.' || c == '-' || c == '+' || c == 'e' || c == 'E') { sb.append(c); pos++ } else break
        }
        return sb.toString()
    }

    private fun lerTexto(): String {
        sb.setLength(0)
        while (true) {
            val c = ler()
            if (c == -1) throw IllegalStateException("JSON inválido: texto sem fim")
            if (c == '"'.code) break
            if (c == '\\'.code) {
                when (val e = ler()) {
                    'n'.code -> sb.append('\n'); 't'.code -> sb.append('\t'); 'r'.code -> sb.append('\r')
                    'b'.code -> sb.append('\b'); 'f'.code -> sb.append('\u000C')
                    'u'.code -> {
                        var v = 0
                        repeat(4) { v = v * 16 + Character.digit(ler(), 16) }
                        sb.append(v.toChar())
                    }
                    else -> sb.append(e.toChar())
                }
            } else sb.append(c.toChar())
        }
        return sb.toString()
    }

    /** Pula o próximo valor inteiro (objeto, lista ou simples). */
    fun pularValor() {
        when (proximo()) {
            Token.InicioObjeto, Token.InicioLista -> {
                var nivel = 1
                while (nivel > 0) {
                    when (proximo()) {
                        Token.InicioObjeto, Token.InicioLista -> nivel++
                        Token.FimObjeto, Token.FimLista -> nivel--
                        Token.Fim -> return
                        else -> {}
                    }
                }
            }
            else -> {}
        }
    }

    fun lerDouble(): Double { proximo(); return valor.toDouble() }
    fun lerLong(): Long { proximo(); return valor.toLong() }
    fun lerTextoValor(): String? = when (proximo()) { Token.Texto, Token.Numero -> valor; else -> null }
}
