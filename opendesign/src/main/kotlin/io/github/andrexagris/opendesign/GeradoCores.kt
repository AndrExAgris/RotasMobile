// Gerado por android/ferramentas/gerar_compose.py a partir de tokens/tokens.css e componentes/open-design.css. Não edite à mão.
package io.github.andrexagris.opendesign

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Uma família de cor (2.3 a 2.5 da especificação): ação (preenchimento, com hover e pressionado), acento (texto e ícone),
 * container (seleção, chip, cartão de categoria) com o texto dele, e o texto sobre a ação.
 */
@Immutable
data class OdFamilia(
    val cor: Color,
    val texto: Color,
    val fundo: Color,
    val sobre: Color,
    val fundoTexto: Color,
    val hover: Color,
    val pressionado: Color,
)

/** As 12 famílias de cor de destaque, que a pessoa escolhe na Aparência. id igual ao da Web (data-familia). */
enum class OdCor(val id: String, val nome: String) {
    Laranja("orange", "Laranja"),
    VerdePetroleo("teal", "Verde-petróleo"),
    Violeta("violet", "Violeta"),
    Ameixa("plum", "Ameixa"),
    Esmeralda("emerald", "Esmeralda"),
    Samambaia("fern", "Samambaia"),
    Cobre("copper", "Cobre"),
    Dourado("gold", "Dourado"),
    Aco("steel", "Aço"),
    Grafite("graphite", "Grafite"),
    Vinho("wine", "Vinho"),
    AzulAbissal("abyssal", "Azul abissal");

    companion object {
        fun deId(id: String?): OdCor? = entries.firstOrNull { it.id == id }
    }
}

/** O fundo que a pessoa escolhe na Aparência (3.2). id igual ao da Web (data-superficie). */
enum class OdFundo(val id: String, val nome: String) {
    Cinza("padrao", "Cinza"),
    Ardosia("ardosia", "Ardósia"),
    Oled("oled", "OLED");

    companion object {
        fun deId(id: String?): OdFundo? = entries.firstOrNull { it.id == id }
    }
}

/** Todas as cores do tema, já com a família escolhida e o fundo (Cinza, Ardósia ou OLED). */
@Immutable
data class OdCores(
    /** O fundo escolhido na Aparência ([fundo] é a cor do fundo do app). */
    val opcaoFundo: OdFundo,
    /** Fundo do app (surface.base). */
    val fundo: Color,
    /** Cartão, painel, grupo e barra (surface.container). */
    val superficie: Color,
    /** Dentro de um container: trilho, chip, cabeçalho (surface.container-high). */
    val superficieAlta: Color,
    /** Menu, diálogo, folha, snackbar, dica (surface.elevated). */
    val superficieElevada: Color,
    /** Apelido de superficieAlta, mantido para os componentes. */
    val superficieSutil: Color,
    /** Bloco de código (= superficieAlta). */
    val superficieCodigo: Color,
    /** Fundo de controle desabilitado. */
    val superficieDesabilitada: Color,
    /** Divisor e contorno decorativo (border.subtle). */
    val borda: Color,
    /** Separação visível (border.default). */
    val bordaPadrao: Color,
    /** Limite de controle, 3:1 (border.control). */
    val bordaControle: Color,
    /** Hover de controle (border.emphasis). */
    val bordaEnfatizada: Color,
    /** Contorno de 1 dp do que flutua. */
    val bordaSobreposta: Color,
    /** Texto principal (text.primary). */
    val texto: Color,
    /** Texto de apoio (text.secondary). */
    val texto2: Color,
    /** Metadados e placeholder (text.tertiary). */
    val texto3: Color,
    /** Desabilitado: 38% do texto. */
    val textoDesabilitado: Color,
    /** Camada de hover. */
    val sobreposicaoHover: Color,
    /** Camada de pressionado. */
    val sobreposicaoPressionado: Color,
    /** Véu dos modais (56%). */
    val sobreposicaoModal: Color,
    val vidro: Color,
    val vidroBorda: Color,
    val vidroTexto: Color,
    /** Anel de foco: branco, independente da família. */
    val foco: Color,
    val graficoX: Color,
    val graficoY: Color,
    val graficoZ: Color,
    val graficoResultante: Color,
    val graficoGrade: Color,
    val graficoEixo: Color,
    val graficoRotulo: Color,
    val escalaFaixaOk: Color,
    val escalaFaixaAtencao: Color,
    val escalaFaixaPerigo: Color,
    val escalaTrilho: Color,
    val escalaMarca: Color,
    val escalaMarcaMenor: Color,
    val escalaPonteiro: Color,
    val escalaDentro: Color,
    val tintaEscura: Color,
    val tintaClara: Color,
    val quadroIcone: Color,
    /** Referência das escalas de instrumento: o acento da família. */
    val escalaReferencia: Color,
    val primaria: OdFamilia,
    /** Família secundária fixa (Verde-petróleo), para o segundo destaque de uma tela. */
    val secundaria: OdFamilia,
    val sucesso: OdFamilia,
    val erro: OdFamilia,
    val aviso: OdFamilia,
    val info: OdFamilia,
    /** As 12 famílias, na ordem de [OdCor] (amostras da Aparência, cores de categoria). */
    val familias: List<OdFamilia>,
    /** Paleta categórica de gráficos (10.1): 7 cores, a última é o cinza de "Outros". */
    val graficoCategorica: List<Color>,
    val graficoSequencial: List<Color>,
    val graficoDivergente: List<Color>,
    val graficoTermica: List<Color>,
) {
    /** true no fundo OLED (preto absoluto). */
    val oled: Boolean get() = opcaoFundo == OdFundo.Oled
}

private val familias = listOf(
    OdFamilia(cor = Color(0xFFE85D02), texto = Color(0xFFFF996B), fundo = Color(0xFF823B15), sobre = Color(0xFFFFFFFF), fundoTexto = Color(0xFFFEDFD1), hover = Color(0xFFE15A01), pressionado = Color(0xFFD55202)), // orange
    OdFamilia(cor = Color(0xFF01A796), texto = Color(0xFF35D2BD), fundo = Color(0xFF215E55), sobre = Color(0xFFFFFFFF), fundoTexto = Color(0xFFBDEFE6), hover = Color(0xFF03A291), pressionado = Color(0xFF059888)), // teal
    OdFamilia(cor = Color(0xFF8462C6), texto = Color(0xFFC1A5FF), fundo = Color(0xFF564671), sobre = Color(0xFFFFFFFF), fundoTexto = Color(0xFFEDE0FF), hover = Color(0xFF805DC1), pressionado = Color(0xFF7754B7)), // violet
    OdFamilia(cor = Color(0xFFAC579A), texto = Color(0xFFEE94DA), fundo = Color(0xFF6A4060), sobre = Color(0xFFFFFFFF), fundoTexto = Color(0xFFFEDBF5), hover = Color(0xFFA75395), pressionado = Color(0xFF9D4A8C)), // plum
    OdFamilia(cor = Color(0xFF18865B), texto = Color(0xFF6ECEA0), fundo = Color(0xFF265740), sobre = Color(0xFFFFFFFF), fundoTexto = Color(0xFFC7EED9), hover = Color(0xFF0E8157), pressionado = Color(0xFF00784F)), // emerald
    OdFamilia(cor = Color(0xFF657D50), texto = Color(0xFFA9C095), fundo = Color(0xFF435234), sobre = Color(0xFFFFFFFF), fundoTexto = Color(0xFFDAEBCA), hover = Color(0xFF61794C), pressionado = Color(0xFF587043)), // fern
    OdFamilia(cor = Color(0xFFAC604C), texto = Color(0xFFF19F8A), fundo = Color(0xFF77493C), sobre = Color(0xFFFFFFFF), fundoTexto = Color(0xFFFFDED5), hover = Color(0xFFA75C48), pressionado = Color(0xFF9D533F)), // copper
    OdFamilia(cor = Color(0xFFAC821F), texto = Color(0xFFDAB250), fundo = Color(0xFF69542D), sobre = Color(0xFFFFFFFF), fundoTexto = Color(0xFFF7E3C3), hover = Color(0xFFA77D18), pressionado = Color(0xFF9E7401)), // gold
    OdFamilia(cor = Color(0xFF5E7793), texto = Color(0xFF9EBBD9), fundo = Color(0xFF475668), sobre = Color(0xFFFFFFFF), fundoTexto = Color(0xFFD5E7FF), hover = Color(0xFF5A738E), pressionado = Color(0xFF516A85)), // steel
    OdFamilia(cor = Color(0xFF6B7681), texto = Color(0xFFADB9C5), fundo = Color(0xFF444A4F), sobre = Color(0xFFFFFFFF), fundoTexto = Color(0xFFDDE6F0), hover = Color(0xFF67727D), pressionado = Color(0xFF5E6974)), // graphite
    OdFamilia(cor = Color(0xFFBE5169), texto = Color(0xFFE58A9F), fundo = Color(0xFF7D444E), sobre = Color(0xFFFFFFFF), fundoTexto = Color(0xFFFFDDE1), hover = Color(0xFFB94C65), pressionado = Color(0xFFAF435C)), // wine
    OdFamilia(cor = Color(0xFF3E7AA8), texto = Color(0xFF79B4DA), fundo = Color(0xFF245173), sobre = Color(0xFFFFFFFF), fundoTexto = Color(0xFFD3E8FE), hover = Color(0xFF3976A3), pressionado = Color(0xFF306D9A)), // abyssal
)

private val graficoCategorica = listOf(Color(0xFFEE7733), Color(0xFF007DC5), Color(0xFF33BBEE), Color(0xFFEE3377), Color(0xFFDF3813), Color(0xFF009988), Color(0xFFBBBBBB))
private val graficoSequencial = listOf(Color(0xFF481D6F), Color(0xFF414487), Color(0xFF306A8E), Color(0xFF21918C), Color(0xFF32B67A), Color(0xFF86D549), Color(0xFFE5E419))
private val graficoDivergente = listOf(Color(0xFF457ABA), Color(0xFF578CB8), Color(0xFF8FB9CF), Color(0xFFC4C9C5), Color(0xFFE5B477), Color(0xFFDF8051), Color(0xFFC0574E))
private val graficoTermica = listOf(Color(0xFF4178C2), Color(0xFF4D9AC6), Color(0xFF69B9B1), Color(0xFFA7C96B), Color(0xFFE6C35C), Color(0xFFE88A45), Color(0xFFD94F45))

/**
 * Monta as cores com a família e o fundo escolhidos (3.2): Cinza (padrão), Ardósia (cinza azulado) ou OLED (preto).
 * secundaria é a família complementar (padrão: Verde-petróleo), escolhida na Aparência desde a 2.2.0.
 */
fun odCores(familia: OdCor = OdCor.Laranja, fundo: OdFundo = OdFundo.Cinza, familiaPersonalizada: OdFamilia? = null, secundaria: OdCor = OdCor.VerdePetroleo): OdCores {
    val p = familiaPersonalizada ?: familias[familia.ordinal]
    return when (fundo) {
        OdFundo.Cinza -> OdCores(
        opcaoFundo = OdFundo.Cinza,
        fundo = Color(0xFF181818),
        superficie = Color(0xFF2A2A2A),
        superficieAlta = Color(0xFF343434),
        superficieElevada = Color(0xFF404040),
        superficieSutil = Color(0xFF343434),
        superficieCodigo = Color(0xFF343434),
        superficieDesabilitada = Color(0x1FF4F4F4),
        borda = Color(0xFF3B3B3B),
        bordaPadrao = Color(0xFF525252),
        bordaControle = Color(0xFF7A7A7A),
        bordaEnfatizada = Color(0xFF9E9E9E),
        bordaSobreposta = Color(0x1FFFFFFF),
        texto = Color(0xFFF4F4F4),
        texto2 = Color(0xFFC7C7C7),
        texto3 = Color(0xFFADADAD),
        textoDesabilitado = Color(0x61F4F4F4),
        sobreposicaoHover = Color(0x14FFFFFF),
        sobreposicaoPressionado = Color(0x1FFFFFFF),
        sobreposicaoModal = Color(0x8F000000),
        vidro = Color(0x8C292C30),
        vidroBorda = Color(0x1FFFFFFF),
        vidroTexto = Color(0xFFFFFFFF),
        foco = Color(0xFFFFFFFF),
        graficoX = Color(0xFFDF3813),
        graficoY = Color(0xFF009988),
        graficoZ = Color(0xFF007DC5),
        graficoResultante = Color(0xFFF4F4F4),
        graficoGrade = Color(0xFF3B3B3B),
        graficoEixo = Color(0xFF7A7A7A),
        graficoRotulo = Color(0xFFC7C7C7),
        escalaFaixaOk = Color(0xFF385B43),
        escalaFaixaAtencao = Color(0xFF635843),
        escalaFaixaPerigo = Color(0xFF683C40),
        escalaTrilho = Color(0xFF3B3B3B),
        escalaMarca = Color(0xFFC7C7C7),
        escalaMarcaMenor = Color(0xFF7A7A7A),
        escalaPonteiro = Color(0xFFF4F4F4),
        escalaDentro = Color(0xFF5AD477),
        tintaEscura = Color(0xFF14181C),
        tintaClara = Color(0xFFFFFFFF),
        quadroIcone = Color(0xFF343434),
        escalaReferencia = p.texto,
        primaria = p,
        secundaria = familias[secundaria.ordinal],
        sucesso = OdFamilia(cor = Color(0xFF5AD477), texto = Color(0xFF5AD477), fundo = Color(0xFF344236), sobre = Color(0xFF181818), fundoTexto = Color(0xFFF4F4F4), hover = Color(0xFF5AD477), pressionado = Color(0xFF5AD477)),
        erro = OdFamilia(cor = Color(0xFFFF6478), texto = Color(0xFFFF6478), fundo = Color(0xFF4A3536), sobre = Color(0xFF181818), fundoTexto = Color(0xFFF4F4F4), hover = Color(0xFFFF6478), pressionado = Color(0xFFFF6478)),
        aviso = OdFamilia(cor = Color(0xFFFFD45A), texto = Color(0xFFFFD45A), fundo = Color(0xFF474235), sobre = Color(0xFF181818), fundoTexto = Color(0xFFF4F4F4), hover = Color(0xFFFFD45A), pressionado = Color(0xFFFFD45A)),
        info = OdFamilia(cor = Color(0xFF55B2FF), texto = Color(0xFF55B2FF), fundo = Color(0xFF333E48), sobre = Color(0xFF181818), fundoTexto = Color(0xFFF4F4F4), hover = Color(0xFF55B2FF), pressionado = Color(0xFF55B2FF)),
        familias = familias,
        graficoCategorica = graficoCategorica, graficoSequencial = graficoSequencial, graficoDivergente = graficoDivergente, graficoTermica = graficoTermica,
    )
        OdFundo.Ardosia -> OdCores(
        opcaoFundo = OdFundo.Ardosia,
        fundo = Color(0xFF15181C),
        superficie = Color(0xFF272A2F),
        superficieAlta = Color(0xFF30343A),
        superficieElevada = Color(0xFF3C4147),
        superficieSutil = Color(0xFF30343A),
        superficieCodigo = Color(0xFF30343A),
        superficieDesabilitada = Color(0x1FF4F4F4),
        borda = Color(0xFF373C41),
        bordaPadrao = Color(0xFF4D5359),
        bordaControle = Color(0xFF757B83),
        bordaEnfatizada = Color(0xFF989FA7),
        bordaSobreposta = Color(0x1FFFFFFF),
        texto = Color(0xFFF4F4F4),
        texto2 = Color(0xFFC7C7C7),
        texto3 = Color(0xFFADADAD),
        textoDesabilitado = Color(0x61F4F4F4),
        sobreposicaoHover = Color(0x14FFFFFF),
        sobreposicaoPressionado = Color(0x1FFFFFFF),
        sobreposicaoModal = Color(0x8F000000),
        vidro = Color(0x8C292C30),
        vidroBorda = Color(0x1FFFFFFF),
        vidroTexto = Color(0xFFFFFFFF),
        foco = Color(0xFFFFFFFF),
        graficoX = Color(0xFFDF3813),
        graficoY = Color(0xFF009988),
        graficoZ = Color(0xFF007DC5),
        graficoResultante = Color(0xFFF4F4F4),
        graficoGrade = Color(0xFF373C41),
        graficoEixo = Color(0xFF757B83),
        graficoRotulo = Color(0xFFC7C7C7),
        escalaFaixaOk = Color(0xFF385B43),
        escalaFaixaAtencao = Color(0xFF635843),
        escalaFaixaPerigo = Color(0xFF683C40),
        escalaTrilho = Color(0xFF373C41),
        escalaMarca = Color(0xFFC7C7C7),
        escalaMarcaMenor = Color(0xFF757B83),
        escalaPonteiro = Color(0xFFF4F4F4),
        escalaDentro = Color(0xFF5AD477),
        tintaEscura = Color(0xFF14181C),
        tintaClara = Color(0xFFFFFFFF),
        quadroIcone = Color(0xFF30343A),
        escalaReferencia = p.texto,
        primaria = p,
        secundaria = familias[secundaria.ordinal],
        sucesso = OdFamilia(cor = Color(0xFF5AD477), texto = Color(0xFF5AD477), fundo = Color(0xFF31423B), sobre = Color(0xFF181818), fundoTexto = Color(0xFFF4F4F4), hover = Color(0xFF5AD477), pressionado = Color(0xFF5AD477)),
        erro = OdFamilia(cor = Color(0xFFFF6478), texto = Color(0xFFFF6478), fundo = Color(0xFF47353A), sobre = Color(0xFF181818), fundoTexto = Color(0xFFF4F4F4), hover = Color(0xFFFF6478), pressionado = Color(0xFFFF6478)),
        aviso = OdFamilia(cor = Color(0xFFFFD45A), texto = Color(0xFFFFD45A), fundo = Color(0xFF45423A), sobre = Color(0xFF181818), fundoTexto = Color(0xFFF4F4F4), hover = Color(0xFFFFD45A), pressionado = Color(0xFFFFD45A)),
        info = OdFamilia(cor = Color(0xFF55B2FF), texto = Color(0xFF55B2FF), fundo = Color(0xFF303E4C), sobre = Color(0xFF181818), fundoTexto = Color(0xFFF4F4F4), hover = Color(0xFF55B2FF), pressionado = Color(0xFF55B2FF)),
        familias = familias,
        graficoCategorica = graficoCategorica, graficoSequencial = graficoSequencial, graficoDivergente = graficoDivergente, graficoTermica = graficoTermica,
    )
        OdFundo.Oled -> OdCores(
        opcaoFundo = OdFundo.Oled,
        fundo = Color(0xFF000000),
        superficie = Color(0xFF151515),
        superficieAlta = Color(0xFF1F1F1F),
        superficieElevada = Color(0xFF2E2E2E),
        superficieSutil = Color(0xFF1F1F1F),
        superficieCodigo = Color(0xFF1F1F1F),
        superficieDesabilitada = Color(0x1FF4F4F4),
        borda = Color(0xFF3B3B3B),
        bordaPadrao = Color(0xFF525252),
        bordaControle = Color(0xFF7A7A7A),
        bordaEnfatizada = Color(0xFF9E9E9E),
        bordaSobreposta = Color(0x29FFFFFF),
        texto = Color(0xFFF4F4F4),
        texto2 = Color(0xFFC7C7C7),
        texto3 = Color(0xFFADADAD),
        textoDesabilitado = Color(0x61F4F4F4),
        sobreposicaoHover = Color(0x14FFFFFF),
        sobreposicaoPressionado = Color(0x1FFFFFFF),
        sobreposicaoModal = Color(0x8F000000),
        vidro = Color(0x8C292C30),
        vidroBorda = Color(0x1FFFFFFF),
        vidroTexto = Color(0xFFFFFFFF),
        foco = Color(0xFFFFFFFF),
        graficoX = Color(0xFFDF3813),
        graficoY = Color(0xFF009988),
        graficoZ = Color(0xFF007DC5),
        graficoResultante = Color(0xFFF4F4F4),
        graficoGrade = Color(0xFF3B3B3B),
        graficoEixo = Color(0xFF7A7A7A),
        graficoRotulo = Color(0xFFC7C7C7),
        escalaFaixaOk = Color(0xFF385B43),
        escalaFaixaAtencao = Color(0xFF635843),
        escalaFaixaPerigo = Color(0xFF683C40),
        escalaTrilho = Color(0xFF3B3B3B),
        escalaMarca = Color(0xFFC7C7C7),
        escalaMarcaMenor = Color(0xFF7A7A7A),
        escalaPonteiro = Color(0xFFF4F4F4),
        escalaDentro = Color(0xFF5AD477),
        tintaEscura = Color(0xFF14181C),
        tintaClara = Color(0xFFFFFFFF),
        quadroIcone = Color(0xFF1F1F1F),
        escalaReferencia = p.texto,
        primaria = p,
        secundaria = familias[secundaria.ordinal],
        sucesso = OdFamilia(cor = Color(0xFF5AD477), texto = Color(0xFF5AD477), fundo = Color(0xFF222F24), sobre = Color(0xFF181818), fundoTexto = Color(0xFFF4F4F4), hover = Color(0xFF5AD477), pressionado = Color(0xFF5AD477)),
        erro = OdFamilia(cor = Color(0xFFFF6478), texto = Color(0xFFFF6478), fundo = Color(0xFF362223), sobre = Color(0xFF181818), fundoTexto = Color(0xFFF4F4F4), hover = Color(0xFFFF6478), pressionado = Color(0xFFFF6478)),
        aviso = OdFamilia(cor = Color(0xFFFFD45A), texto = Color(0xFFFFD45A), fundo = Color(0xFF342F22), sobre = Color(0xFF181818), fundoTexto = Color(0xFFF4F4F4), hover = Color(0xFFFFD45A), pressionado = Color(0xFFFFD45A)),
        info = OdFamilia(cor = Color(0xFF55B2FF), texto = Color(0xFF55B2FF), fundo = Color(0xFF202B34), sobre = Color(0xFF181818), fundoTexto = Color(0xFFF4F4F4), hover = Color(0xFF55B2FF), pressionado = Color(0xFF55B2FF)),
        familias = familias,
        graficoCategorica = graficoCategorica, graficoSequencial = graficoSequencial, graficoDivergente = graficoDivergente, graficoTermica = graficoTermica,
    )
    }
}

/** Forma da 2.0: oled = true é o fundo OLED; false, o Cinza. */
fun odCores(familia: OdCor, oled: Boolean, familiaPersonalizada: OdFamilia? = null, secundaria: OdCor = OdCor.VerdePetroleo): OdCores =
    odCores(familia, if (oled) OdFundo.Oled else OdFundo.Cinza, familiaPersonalizada, secundaria)
