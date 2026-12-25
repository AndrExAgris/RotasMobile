package io.github.andrexagris.rotas.mapa

import android.graphics.Bitmap
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.roundToInt
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.rotas.nucleo.Cidade
import io.github.andrexagris.rotas.nucleo.ClasseVia
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Câmera do mapa: centro (cx, cy) em metros da projeção da cidade e escala em pixels por metro.
 * Tela: sx = (x − cx)·escala + largura/2; sy = altura/2 − (y − cy)·escala (y do mundo cresce para o norte).
 */
interface Vista {
    val cx: Float; val cy: Float
    val escala: Float
    val largura: Int; val altura: Int
    fun telaX(x: Float) = (x - cx) * escala + largura / 2f
    fun telaY(y: Float) = altura / 2f - (y - cy) * escala
    fun mundoX(sx: Float) = (sx - largura / 2f) / escala + cx
    fun mundoY(sy: Float) = (altura / 2f - sy) / escala + cy
}

/** Uma vista parada, para desenhar fora da linha principal. */
internal data class VistaFixa(override val cx: Float, override val cy: Float, override val escala: Float, override val largura: Int, override val altura: Int) : Vista

@Stable
class CameraMapa : Vista {
    override var cx by mutableFloatStateOf(0f)
    override var cy by mutableFloatStateOf(0f)
    override var escala by mutableFloatStateOf(0.05f)
    override var largura by mutableIntStateOf(0)
    override var altura by mutableIntStateOf(0)
    /** Muda a cada movimento, para quem precisa saber que a câmera mexeu. */
    var versao by mutableIntStateOf(0)

    private var pendente: FloatArray? = null

    /**
     * Enquadra a caixa (em metros) com uma margem em pixels, na faixa visível da tela: sem os [cima] pixels do
     * topo (botões) e os [baixo] do pé (folha inferior). Se o tamanho da tela ainda não é conhecido, espera.
     */
    fun enquadrar(minX: Float, minY: Float, maxX: Float, maxY: Float, margem: Float = 80f, escalaMax: Float = 1.5f, cima: Float = 0f, baixo: Float = 0f) {
        if (largura == 0 || altura == 0) { pendente = floatArrayOf(minX, minY, maxX, maxY, margem, escalaMax, cima, baixo); return }
        val visivel = (altura - cima - baixo).coerceAtLeast(altura * 0.2f)
        val w = max(maxX - minX, 1f); val h = max(maxY - minY, 1f)
        escala = min((largura - 2 * margem).coerceAtLeast(50f) / w, (visivel - 2 * margem).coerceAtLeast(50f) / h).coerceIn(ESCALA_MIN, escalaMax)
        cx = (minX + maxX) / 2
        cy = (minY + maxY) / 2 - (altura / 2f - cima - visivel / 2f) / escala
        versao++
    }

    fun centralizar(x: Float, y: Float, escalaMinima: Float? = null) {
        cx = x; cy = y
        if (escalaMinima != null && escala < escalaMinima) escala = escalaMinima
        versao++
    }

    internal fun tamanho(w: Int, h: Int) {
        largura = w; altura = h
        pendente?.let { pendente = null; enquadrar(it[0], it[1], it[2], it[3], it[4], it[5], it[6], it[7]) }
    }

    internal fun mover(pan: Offset, zoom: Float, centro: Offset) {
        // o ponto sob o centro do gesto fica parado
        val wx = mundoX(centro.x); val wy = mundoY(centro.y)
        escala = (escala * zoom).coerceIn(ESCALA_MIN, ESCALA_MAX)
        cx = wx - (centro.x - largura / 2f) / escala
        cy = wy + (centro.y - altura / 2f) / escala
        cx -= pan.x / escala
        cy += pan.y / escala
        versao++
    }

    /** Continua o movimento do dedo, freando aos poucos. */
    internal suspend fun deslizar(vx: Float, vy: Float) {
        var ant = Offset.Zero
        AnimationState(Offset.VectorConverter, Offset.Zero, Offset(vx, vy)).animateDecay(exponentialDecay(frictionMultiplier = 1.6f)) {
            mover(value - ant, 1f, Offset(largura / 2f, altura / 2f)); ant = value
        }
    }

    /** Aproxima aos poucos em torno de um ponto da tela (toque duplo). */
    internal suspend fun aproximar(vezes: Float, centro: Offset) {
        var ant = 1f
        animate(1f, vezes, animationSpec = tween(220)) { v, _ -> mover(Offset.Zero, v / ant, centro); ant = v }
    }

    companion object {
        const val ESCALA_MIN = 0.004f
        const val ESCALA_MAX = 8f
    }
}

/**
 * Ruas da cidade agrupadas em blocos de 1,5 km e por tipo de via, já como Path em metros: o mapa só desenha
 * os blocos que aparecem na tela e só os tipos de via que fazem sentido no zoom atual.
 */
class DesenhoMapa(val cidade: Cidade) {
    val minX = cidade.grade.minX
    val minY = cidade.grade.minY
    val maxX = minX + cidade.grade.colunas * cidade.grade.tamanho
    val maxY = minY + cidade.grade.linhas * cidade.grade.tamanho
    private val bloco = 1500f
    val colunas = ((maxX - minX) / bloco).toInt() + 1
    val linhas = ((maxY - minY) / bloco).toInt() + 1

    /** caminhos[bloco][grupo]: grupo 0 = serviço, 1 = locais, 2 = terciárias, 3 = principais. */
    val caminhos: Array<Array<Path?>>
    /** Segmentos com nome de cada bloco (para os rótulos). */
    val nomeados: Array<IntArray>
    val caixas: Array<RectF>

    init {
        val n = colunas * linhas
        caminhos = Array(n) { arrayOfNulls(4) }
        caixas = Array(n) { RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE) }
        val listas = Array(n) { ArrayList<Int>() }
        val c = cidade
        for (s in 0 until c.totalSegmentos) {
            val i0 = c.geoInicio[s]; val i1 = c.geoInicio[s + 1]
            val b = blocoDe(c.geoX[i0], c.geoY[i0])
            val g = grupo(c.segClasse[s].toInt())
            val p = caminhos[b][g] ?: Path().also { caminhos[b][g] = it }
            p.moveTo(c.geoX[i0], c.geoY[i0])
            val cx = caixas[b]
            for (k in i0 until i1) {
                if (k > i0) p.lineTo(c.geoX[k], c.geoY[k])
                val x = c.geoX[k]; val y = c.geoY[k]
                if (x < cx.left) cx.left = x; if (x > cx.right) cx.right = x
                if (y < cx.top) cx.top = y; if (y > cx.bottom) cx.bottom = y
            }
            if (c.segNome[s] >= 0 && c.segClasse[s] <= ClasseVia.LOCAL) listas[b].add(s)
        }
        nomeados = Array(n) { listas[it].toIntArray() }
    }

    internal val quadros = QuadrosMapa(this)

    /** Onde fica a maior parte das ruas (sem os extremos rurais): o que mostrar quando não há nada marcado. */
    val urbana: RectF

    /** Centro de cada bairro (média das ruas dele) e o total de metros, para escrever os maiores primeiro. */
    internal class Bairro(val nome: String, val x: Float, val y: Float, val metros: Float)
    internal val bairros: List<Bairro>

    init {
        val c = cidade
        val locais = (0 until c.totalSegmentos).filter { c.segClasse[it] <= ClasseVia.LOCAL }.ifEmpty { (0 until c.totalSegmentos).toList() }
        val xs = FloatArray(locais.size) { c.noX[c.segA[locais[it]]] }.also { it.sort() }
        val ys = FloatArray(locais.size) { c.noY[c.segA[locais[it]]] }.also { it.sort() }
        urbana = if (locais.isEmpty()) RectF(minX, minY, maxX, maxY)
        else RectF(xs[(xs.size * 0.08f).toInt()], ys[(ys.size * 0.08f).toInt()], xs[(xs.size * 0.96f).toInt()], ys[(ys.size * 0.96f).toInt()])
        val sx = DoubleArray(c.bairros.size); val sy = DoubleArray(c.bairros.size); val m = DoubleArray(c.bairros.size)
        for (s in 0 until c.totalSegmentos) {
            val b = c.segBairro[s]
            if (b < 0) continue
            val k = (c.geoInicio[s] + c.geoInicio[s + 1]) / 2
            sx[b] += c.geoX[k] * c.segComp[s].toDouble(); sy[b] += c.geoY[k] * c.segComp[s].toDouble(); m[b] += c.segComp[s].toDouble()
        }
        bairros = c.bairros.indices.filter { m[it] > 0 }.map { Bairro(c.bairros[it], (sx[it] / m[it]).toFloat(), (sy[it] / m[it]).toFloat(), m[it].toFloat()) }
            .sortedByDescending { it.metros }
    }

    private fun blocoDe(x: Float, y: Float): Int {
        val bx = ((x - minX) / bloco).toInt().coerceIn(0, colunas - 1)
        val by = ((y - minY) / bloco).toInt().coerceIn(0, linhas - 1)
        return by * colunas + bx
    }

    companion object {
        fun grupo(classe: Int) = when (classe) {
            ClasseVia.SERVICO -> 0
            ClasseVia.LOCAL -> 1
            ClasseVia.TERCIARIA -> 2
            else -> 3
        }
    }
}

/** O mapa das ruas já desenhado num bitmap um pouco maior que a tela, na [vista] em que foi feito. */
internal class QuadroMapa(val bitmap: Bitmap, val vista: VistaFixa, val tinta: Tinta, val apagado: Boolean) {
    /** Cobre a tela da câmera, na mesma escala e ainda com alguma folga? Senão, é hora de fazer outro. */
    fun serve(v: Vista): Boolean {
        if (v.escala != vista.escala) return false
        val sobraX = (vista.largura - v.largura) / 2f - abs(v.cx - vista.cx) * v.escala
        val sobraY = (vista.altura - v.altura) / 2f - abs(v.cy - vista.cy) * v.escala
        return sobraX >= v.largura * 0.08f && sobraY >= v.altura * 0.08f
    }
}

/**
 * Desenha as ruas e os nomes fora da linha principal. Enquanto o dedo arrasta ou aproxima, a tela só move e estica
 * o último quadro pronto, o que é leve em qualquer celular; o quadro novo entra quando fica pronto.
 */
internal class QuadrosMapa(private val desenho: DesenhoMapa) {
    private val vez = Mutex()
    private val bitmaps = arrayOfNulls<Bitmap>(3) // um na tela, um que pode ainda estar saindo dela e um sendo feito
    private var proximo = 0
    /** O último quadro, para o mapa já aparecer ao trocar de tela. */
    @Volatile var ultimo: QuadroMapa? = null
        private set

    suspend fun fazer(v: VistaFixa, tinta: Tinta, apagado: Boolean): QuadroMapa = withContext(Dispatchers.Default) {
        vez.withLock {
            val w = (v.largura * FOLGA).toInt(); val h = (v.altura * FOLGA).toInt()
            val b = bitmaps[proximo]?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565).also { bitmaps[proximo] = it }
            proximo = (proximo + 1) % bitmaps.size
            val maior = v.copy(largura = w, altura = h)
            b.eraseColor(tinta.fundo)
            desenharRuas(android.graphics.Canvas(b), maior, desenho, tinta, apagado)
            QuadroMapa(b, maior, tinta, apagado).also { ultimo = it }
        }
    }

    private companion object { const val FOLGA = 1.5f }
}

/** Marcador numerado (parada) ou de partida/destino (quadrado). [ultima]: selo de parada travada como a última. */
data class Marcador(
    val x: Float, val y: Float, val rotulo: String, val cor: Color,
    val partida: Boolean = false, val destaque: Boolean = false, val ultima: Boolean = false, val apagado: Boolean = false,
)

/** Linha desenhada sobre o mapa (trajeto de um carro): pontos x, y alternados, em metros. */
class Linha(val pontos: FloatArray, val cor: Color, val apagada: Boolean = false) {
    internal val caminho by lazy(LazyThreadSafetyMode.NONE) {
        Path().apply { moveTo(pontos[0], pontos[1]); for (k in 2 until pontos.size step 2) lineTo(pontos[k], pontos[k + 1]) }
    }
}

/** Ponto que o dedo pode arrastar (pino em edição ou canto do retângulo). */
data class Arrastavel(val x: Float, val y: Float, val pino: Boolean)

/**
 * Mapa desenhado pelo app a partir das ruas da cidade preparada: arrastar e zoom com os dedos, nomes das ruas
 * principais com zoom suficiente, marcadores, trajetos, contornos e um retângulo opcionais.
 * Crédito fixo do OpenStreetMap no canto, como pede a licença ODbL.
 */
@Composable
fun Mapa(
    camera: CameraMapa,
    desenho: DesenhoMapa?,
    modifier: Modifier = Modifier,
    marcadores: List<Marcador> = emptyList(),
    linhas: List<Linha> = emptyList(),
    contornos: List<FloatArray> = emptyList(),
    retangulo: RectF? = null,
    arrastaveis: List<Arrastavel> = emptyList(),
    aoArrastar: (indice: Int, x: Float, y: Float) -> Unit = { _, _, _ -> },
    aoSoltar: () -> Unit = {},
    aoTocar: ((x: Float, y: Float) -> Unit)? = null,
    aoTocarMarcador: ((indice: Int) -> Unit)? = null,
    /** Tocar e segurar num ponto do mapa. */
    aoSegurar: ((x: Float, y: Float) -> Unit)? = null,
    /** Distância, em pixels, do crédito do OpenStreetMap até o pé do mapa (para ficar acima de uma folha inferior). */
    creditoBaixo: () -> Int = { 0 },
    descricao: String = "Mapa",
    sobre: @Composable BoxScope.() -> Unit = {},
) {
    val c = OdTema.cores
    val dens = LocalDensity.current.density
    val arrast by rememberUpdatedState(arrastaveis)
    val aoArr by rememberUpdatedState(aoArrastar)
    val aoSol by rememberUpdatedState(aoSoltar)
    val aoToq by rememberUpdatedState(aoTocar)
    val aoToqM by rememberUpdatedState(aoTocarMarcador)
    val aoSeg by rememberUpdatedState(aoSegurar)
    val tato = LocalHapticFeedback.current
    val marc by rememberUpdatedState(marcadores)

    val tinta = remember(c, dens) {
        Tinta(
            fundo = c.fundo.toArgb(),
            // vias em tons discretos: o que chama a atenção são os marcadores e os trajetos
            vias = intArrayOf(
                c.borda.copy(alpha = 0.7f).toArgb(), c.borda.toArgb(),
                androidx.compose.ui.graphics.lerp(c.borda, c.texto3, 0.3f).toArgb(), androidx.compose.ui.graphics.lerp(c.borda, c.texto3, 0.6f).toArgb(),
            ),
            texto = c.texto2.toArgb(),
            contorno = c.primaria.texto.toArgb(),
            densidade = dens,
        )
    }

    val apagado = linhas.isNotEmpty() // com trajetos por cima, as ruas ficam mais discretas
    var quadro by remember(desenho) { mutableStateOf(desenho?.quadros?.ultimo) }
    LaunchedEffect(camera, desenho, tinta, apagado) {
        if (desenho == null) return@LaunchedEffect
        snapshotFlow { VistaFixa(camera.cx, camera.cy, camera.escala, camera.largura, camera.altura) }.conflate().collect { v ->
            if (v.largura == 0 || v.altura == 0) return@collect
            val q = quadro
            if (q == null || q.tinta !== tinta || q.apagado != apagado || !q.serve(v)) quadro = desenho.quadros.fazer(v, tinta, apagado)
        }
    }
    val escopo = rememberCoroutineScope()
    val andando = remember { arrayOfNulls<Job>(1) }

    Box(modifier.clipToBounds().background(c.fundo).semantics { contentDescription = descricao }) {
        Canvas(
            Modifier.fillMaxSize()
                .onSizeChanged { camera.tamanho(it.width, it.height) }
                .pointerInput(camera) {
                    val slop = viewConfiguration.touchSlop
                    var toqueAntes = 0L; var lugarAntes = Offset.Zero
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        andando[0]?.cancel() // tocar para o mapa que ainda estava deslizando
                        // arrastar um pino ou canto?
                        val alvo = arrast.indices.minByOrNull { i ->
                            val a = arrast[i]
                            val sy = camera.telaY(a.y) - if (a.pino) 30 * dens else 0f
                            hypot(camera.telaX(a.x) - down.position.x, sy - down.position.y)
                        }?.takeIf { i ->
                            val a = arrast[i]
                            val sy = camera.telaY(a.y) - if (a.pino) 30 * dens else 0f
                            hypot(camera.telaX(a.x) - down.position.x, sy - down.position.y) < 36 * dens
                        }
                        if (alvo != null) {
                            val a = arrast[alvo]
                            val dx = camera.telaX(a.x) - down.position.x
                            val dy = camera.telaY(a.y) - down.position.y
                            down.consume()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.first()
                                if (!ch.pressed) break
                                aoArr(alvo, camera.mundoX(ch.position.x + dx), camera.mundoY(ch.position.y + dy))
                                ch.consume()
                            }
                            aoSol()
                            return@awaitEachGesture
                        }
                        var moveu = false
                        var total = Offset.Zero
                        var multi = false
                        val veloz = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
                        var segurou = false
                        var agora = down.uptimeMillis
                        val prazo = agora + viewConfiguration.longPressTimeoutMillis
                        while (true) {
                            val ev = if (aoSeg != null && !moveu && !multi && !segurou) {
                                // o dedo treme e manda eventos o tempo todo: o prazo conta desde que ele encostou
                                (if (agora >= prazo) null else withTimeoutOrNull(prazo - agora) { awaitPointerEvent() })
                                    .also { if (it == null) segurou = true else agora = it.changes.first().uptimeMillis }
                            } else awaitPointerEvent()
                            if (ev == null) {
                                tato.performHapticFeedback(HapticFeedbackType.LongPress)
                                aoSeg?.invoke(camera.mundoX(down.position.x), camera.mundoY(down.position.y))
                                continue
                            }
                            if (ev.changes.none { it.pressed }) break
                            if (segurou) { ev.changes.forEach { it.consume() }; continue }
                            if (ev.changes.count { it.pressed } > 1) multi = true
                            else ev.changes.first { it.pressed }.let { veloz.addPosition(it.uptimeMillis, it.position) }
                            val zoom = ev.calculateZoom(); val pan = ev.calculatePan(); val centro = ev.calculateCentroid(useCurrent = true)
                            total += pan
                            if (!moveu && (total.getDistance() > slop || abs(zoom - 1f) > 0.01f)) moveu = true
                            if (moveu) {
                                camera.mover(pan, zoom, if (centro == Offset.Unspecified) down.position else centro)
                                ev.changes.forEach { it.consume() }
                            }
                        }
                        if (moveu && !multi) {
                            val v = veloz.calculateVelocity()
                            if (hypot(v.x, v.y) > 250 * dens) andando[0] = escopo.launch { camera.deslizar(v.x, v.y) }
                        }
                        if (!moveu && !multi && !segurou) {
                            // o toque vale na hora; um segundo toque no mesmo lugar também aproxima
                            if (down.uptimeMillis - toqueAntes < viewConfiguration.doubleTapTimeoutMillis && (down.position - lugarAntes).getDistance() < 40 * dens) {
                                toqueAntes = 0
                                andando[0] = escopo.launch { camera.aproximar(2f, down.position) }
                                return@awaitEachGesture
                            }
                            toqueAntes = down.uptimeMillis; lugarAntes = down.position
                            val m = marc
                            val toque = aoToqM
                            val perto = if (toque == null) null else m.indices.filter { !m[it].apagado }.minByOrNull { i ->
                                hypot(camera.telaX(m[i].x) - down.position.x, camera.telaY(m[i].y) - down.position.y)
                            }?.takeIf { i -> hypot(camera.telaX(m[i].x) - down.position.x, camera.telaY(m[i].y) - down.position.y) < 26 * dens }
                            if (perto != null) toque?.invoke(perto)
                            else aoToq?.invoke(camera.mundoX(down.position.x), camera.mundoY(down.position.y))
                        }
                    }
                },
        ) {
            camera.versao // redesenha quando a câmera muda
            drawIntoCanvas { cv ->
                val nc = cv.nativeCanvas
                quadro?.let { q ->
                    val e = camera.escala / q.vista.escala
                    val x = camera.telaX(q.vista.cx); val y = camera.telaY(q.vista.cy)
                    val mw = q.vista.largura * e / 2; val mh = q.vista.altura * e / 2
                    tinta.destino.set(x - mw, y - mh, x + mw, y + mh)
                    // na mesma escala, alinha aos pixels para as linhas não borrarem
                    if (e == 1f) tinta.destino.offsetTo(tinta.destino.left.roundToInt().toFloat(), tinta.destino.top.roundToInt().toFloat())
                    nc.drawBitmap(q.bitmap, null, tinta.destino, tinta.filtro)
                }
                desenharSobre(nc, camera, tinta, contornos, retangulo, linhas, marcadores, arrastaveis)
            }
        }
        sobre()
        Text(
            "© colaboradores do OpenStreetMap",
            style = OdTema.tipografia.labelSm, color = c.texto2,
            modifier = Modifier.align(Alignment.BottomEnd).offset { IntOffset(0, -creditoBaixo()) }.padding(OdEspacos.e1)
                .background(c.fundo.copy(alpha = 0.75f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

internal class Tinta(val fundo: Int, val vias: IntArray, val texto: Int, val contorno: Int, val densidade: Float) {
    val via = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    val rotulo = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11.5f * densidade; color = texto }
    val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11.5f * densidade; color = fundo; style = Paint.Style.STROKE; strokeWidth = 3f * densidade }
    val linha = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    val cheio = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val numero = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12.5f * densidade; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    val bairro = Paint(rotulo).apply { textSize = 12.5f * densidade; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    val haloBairro = Paint(halo).apply { textSize = 12.5f * densidade; textAlign = Paint.Align.CENTER; isFakeBoldText = true; strokeWidth = 4f * densidade }
    val seta = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = 1.7f * densidade }
    val caminho = Path()
    val destino = RectF()
    val filtro = Paint(Paint.FILTER_BITMAP_FLAG)
    // as ruas são desenhadas em outra linha de execução: tintas só delas
    val ruas = Paint(via)
}

/** As ruas e os nomes delas. Roda fora da linha principal. */
internal fun desenharRuas(nc: android.graphics.Canvas, v: Vista, desenho: DesenhoMapa, t: Tinta, apagado: Boolean) {
    val d = t.densidade
    val w = v.largura.toFloat(); val h = v.altura.toFloat()
    val e = v.escala
    // área visível em metros (com folga)
    val folga = 400f
    val vx0 = v.mundoX(0f) - folga; val vx1 = v.mundoX(w) + folga
    val vy0 = v.mundoY(h) - folga; val vy1 = v.mundoY(0f) + folga
    nc.save()
    nc.translate(w / 2, h / 2)
    nc.scale(e, -e)
    nc.translate(-v.cx, -v.cy)
    val zoomLargura = when { e > 2f -> 2.2f; e > 0.8f -> 1.6f; else -> 1f }
    val larguras = floatArrayOf(1f, 1.4f, 2f, 3f)
    val minimo = floatArrayOf(0.35f, 0.05f, 0f, 0f) // escala mínima de cada grupo
    for (g in 0..3) {
        if (e < minimo[g]) continue
        t.ruas.color = if (!apagado) t.vias[g] else (t.vias[g] and 0x00FFFFFF) or (((t.vias[g] ushr 24) * 0.6f).toInt() shl 24)
        t.ruas.strokeWidth = larguras[g] * zoomLargura * d / e
        for (b in desenho.caminhos.indices) {
            val p = desenho.caminhos[b][g] ?: continue
            val cx = desenho.caixas[b]
            // nas caixas, top é o menor y e bottom o maior
            if (cx.right < vx0 || cx.left > vx1 || cx.bottom < vy0 || cx.top > vy1) continue
            nc.drawPath(p, t.ruas)
        }
    }
    nc.restore()
    if (e in 0.03f..0.35f) desenharBairros(nc, v, desenho, t)
    if (e > 0.35f) desenharRotulos(nc, v, desenho, t, vx0, vx1, vy0, vy1)
}

/** Tudo o que fica por cima das ruas: contornos, trajetos, marcadores e pinos. */
private fun desenharSobre(
    nc: android.graphics.Canvas, cam: CameraMapa, t: Tinta, contornos: List<FloatArray>, retangulo: RectF?,
    linhas: List<Linha>, marcadores: List<Marcador>, arrastaveis: List<Arrastavel>,
) {
    val d = t.densidade
    val w = cam.largura.toFloat(); val h = cam.altura.toFloat()
    if (w == 0f) return
    val e = cam.escala
    nc.save()
    nc.translate(w / 2, h / 2)
    nc.scale(e, -e)
    nc.translate(-cam.cx, -cam.cy)

    // contornos (município) e retângulo (área escolhida)
    if (contornos.isNotEmpty()) {
        t.linha.color = t.contorno; t.linha.strokeWidth = 2f * d / e
        for (anel in contornos) {
            if (anel.size < 4) continue
            t.caminho.reset(); t.caminho.moveTo(anel[0], anel[1])
            for (k in 2 until anel.size step 2) t.caminho.lineTo(anel[k], anel[k + 1])
            t.caminho.close()
            nc.drawPath(t.caminho, t.linha)
        }
    }
    if (retangulo != null) {
        t.cheio.color = (t.contorno and 0x00FFFFFF) or 0x33000000
        nc.drawRect(retangulo, t.cheio)
        t.linha.color = t.contorno; t.linha.strokeWidth = 2.5f * d / e
        nc.drawRect(retangulo, t.linha)
    }

    // trajetos: contorno na cor do fundo e a cor do carro por cima. Os de baixo são mais largos: onde dois carros
    // passam pela mesma rua, as duas cores aparecem
    val ordem = linhas.filter { it.pontos.size >= 4 }.sortedBy { !it.apagada }
    ordem.forEachIndexed { i, l ->
        val extra = if (l.apagada) 0f else 3.5f * min(ordem.lastIndex - i, 3)
        t.linha.color = t.fundo; t.linha.strokeWidth = (9.5f + extra) * d / e
        nc.drawPath(l.caminho, t.linha)
        t.linha.color = l.cor.toArgb().let { if (l.apagada) (it and 0x00FFFFFF) or 0x50000000 else it }; t.linha.strokeWidth = (6f + extra) * d / e
        nc.drawPath(l.caminho, t.linha)
    }
    nc.restore()

    for (l in ordem) if (!l.apagada) desenharSetas(nc, cam, l, t)

    // marcadores
    // os apagados primeiro, o destacado por último (fica por cima)
    for (m in marcadores.sortedBy { (if (m2(it)) 0 else 1) + (if (it.destaque) 2 else 0) }) {
        val sx = cam.telaX(m.x); val sy = cam.telaY(m.y)
        if (sx < -40 || sx > w + 40 || sy < -40 || sy > h + 40) continue
        val r = (if (m.destaque) 18f else 14.5f) * d
        val cor = if (m.apagado) (m.cor.toArgb() and 0x00FFFFFF) or 0x66000000 else m.cor.toArgb()
        t.cheio.color = if (m.destaque) t.texto else t.fundo
        val borda = if (m.destaque) 3f * d else 2f * d
        if (m.partida) nc.drawRoundRect(sx - r - borda, sy - r - borda, sx + r + borda, sy + r + borda, 6 * d, 6 * d, t.cheio)
        else nc.drawCircle(sx, sy, r + borda, t.cheio)
        t.cheio.color = cor
        if (m.partida) nc.drawRoundRect(sx - r, sy - r, sx + r, sy + r, 5 * d, 5 * d, t.cheio) else nc.drawCircle(sx, sy, r, t.cheio)
        t.numero.color = if (androidx.core.graphics.ColorUtils.calculateLuminance(m.cor.toArgb()) > 0.4) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
        t.numero.textSize = (if (m.destaque) 16f else 14f) * d
        nc.drawText(m.rotulo, sx, sy + t.numero.textSize * 0.36f, t.numero)
        if (m.ultima) {
            // selo de "última parada": bandeirinha num círculo no canto de cima à direita
            val bx = sx + r * 0.8f; val by = sy - r * 0.8f; val br = 7.5f * d
            t.cheio.color = t.fundo; nc.drawCircle(bx, by, br + 1.5f * d, t.cheio)
            t.cheio.color = t.texto; nc.drawCircle(bx, by, br, t.cheio)
            t.cheio.color = t.fundo
            nc.drawRect(bx - 3f * d, by - 4f * d, bx - 2f * d, by + 4.5f * d, t.cheio)
            nc.drawRect(bx - 2f * d, by - 4f * d, bx + 3.5f * d, by + 0.5f * d, t.cheio)
        }
    }

    // pinos e cantos arrastáveis
    for (a in arrastaveis) {
        val sx = cam.telaX(a.x); val sy = cam.telaY(a.y)
        if (a.pino) {
            // gota com a ponta no ponto
            t.cheio.color = t.fundo
            nc.drawCircle(sx, sy - 30 * d, 15 * d, t.cheio)
            t.caminho.reset()
            t.caminho.moveTo(sx, sy)
            t.caminho.lineTo(sx - 11 * d, sy - 22 * d)
            t.caminho.lineTo(sx + 11 * d, sy - 22 * d)
            t.caminho.close()
            t.cheio.color = t.contorno
            nc.drawPath(t.caminho, t.cheio)
            nc.drawCircle(sx, sy - 30 * d, 13 * d, t.cheio)
            t.cheio.color = t.fundo
            nc.drawCircle(sx, sy - 30 * d, 5 * d, t.cheio)
            nc.drawCircle(sx, sy, 3 * d, t.cheio)
        } else {
            t.cheio.color = t.fundo
            nc.drawCircle(sx, sy, 12 * d, t.cheio)
            t.cheio.color = t.contorno
            nc.drawCircle(sx, sy, 9 * d, t.cheio)
        }
    }
}

private fun m2(m: Marcador) = m.apagado

/** Setas do sentido ao longo do trajeto, a cada 60 dp. */
private fun desenharSetas(nc: android.graphics.Canvas, cam: CameraMapa, l: Linha, t: Tinta) {
    val d = t.densidade
    val passo = 60 * d
    var falta = passo / 2
    val p = l.pontos
    t.seta.color = if (androidx.core.graphics.ColorUtils.calculateLuminance(l.cor.toArgb()) > 0.4) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
    var ax = cam.telaX(p[0]); var ay = cam.telaY(p[1])
    for (k in 2 until p.size step 2) {
        val bx = cam.telaX(p[k]); val by = cam.telaY(p[k + 1])
        val comp = hypot(bx - ax, by - ay)
        while (comp > 0 && falta <= comp) {
            val x = ax + (bx - ax) * falta / comp; val y = ay + (by - ay) * falta / comp
            if (x > 0 && y > 0 && x < cam.largura && y < cam.altura) {
                val ux = (bx - ax) / comp * 2.2f * d; val uy = (by - ay) / comp * 2.2f * d
                nc.drawLine(x - ux - uy, y - uy + ux, x + ux / 2, y + uy / 2, t.seta)
                nc.drawLine(x - ux + uy, y - uy - ux, x + ux / 2, y + uy / 2, t.seta)
            }
            falta += passo
        }
        falta -= comp
        ax = bx; ay = by
    }
}

/** Nomes dos bairros, com o mapa afastado (perto, entram os nomes das ruas). Os maiores primeiro, sem amontoar. */
private fun desenharBairros(nc: android.graphics.Canvas, v: Vista, desenho: DesenhoMapa, t: Tinta) {
    val d = t.densidade
    val postos = ArrayList<RectF>()
    for (b in desenho.bairros) {
        val x = v.telaX(b.x); val y = v.telaY(b.y)
        if (x < 0 || y < 0 || x > v.largura || y > v.altura) continue
        val meia = t.bairro.measureText(b.nome) / 2
        val caixa = RectF(x - meia - 8 * d, y - 13 * d, x + meia + 8 * d, y + 9 * d)
        if (postos.any { RectF.intersects(it, caixa) }) continue
        postos.add(caixa)
        nc.drawText(b.nome, x, y + 4 * d, t.haloBairro)
        nc.drawText(b.nome, x, y + 4 * d, t.bairro)
    }
}

private fun desenharRotulos(nc: android.graphics.Canvas, cam: Vista, desenho: DesenhoMapa, t: Tinta, vx0: Float, vx1: Float, vy0: Float, vy1: Float) {
    val c = desenho.cidade
    val e = cam.escala
    val d = t.densidade
    val celula = 90 * d
    val ocupadas = HashSet<Long>()
    val nomesUsados = HashMap<Int, Int>()
    // classe máxima que ganha nome conforme o zoom
    val classeMax = when { e > 1.2f -> ClasseVia.LOCAL; e > 0.6f -> ClasseVia.TERCIARIA; else -> ClasseVia.SECUNDARIA }
    var total = 0
    for (classe in 0..classeMax) {
        for (b in desenho.nomeados.indices) {
            val cx = desenho.caixas[b]
            if (cx.right < vx0 || cx.left > vx1 || cx.bottom < vy0 || cx.top > vy1) continue
            for (s in desenho.nomeados[b]) {
                if (c.segClasse[s].toInt() != classe) continue
                if (total >= 90) return
                val nome = c.segNome[s]
                if ((nomesUsados[nome] ?: 0) >= 2) continue
                val i0 = c.geoInicio[s]; val i1 = c.geoInicio[s + 1]
                // o nome vai reto, no meio do trecho, na direção de uma ponta à outra
                var comp = 0f
                for (k in i0 until i1 - 1) comp += hypot(c.geoX[k + 1] - c.geoX[k], c.geoY[k + 1] - c.geoY[k])
                val texto = c.nomes[nome]
                val largura = t.rotulo.measureText(texto)
                if (comp * e < largura * 0.5f) continue
                val reta = hypot(c.geoX[i1 - 1] - c.geoX[i0], c.geoY[i1 - 1] - c.geoY[i0])
                if (reta < comp * 0.85f) continue // trecho curvo demais para um nome reto
                val ax = cam.telaX(c.geoX[i0]); val ay = cam.telaY(c.geoY[i0])
                val bx = cam.telaX(c.geoX[i1 - 1]); val by = cam.telaY(c.geoY[i1 - 1])
                val mx = (ax + bx) / 2; val my = (ay + by) / 2
                if (mx < 0 || my < 0 || mx > cam.largura || my > cam.altura) continue
                // a grade que evita nomes amontoados é presa ao mundo: arrastar o mapa não troca os nomes de lugar
                val gx = floor((mx + cam.cx * e) / celula).toLong(); val gy = floor((my - cam.cy * e) / celula).toLong()
                val chave = (gx shl 32) or (gy and 0xffffffffL)
                if (chave in ocupadas) continue
                ocupadas.add(chave)
                for (dx in -1..1) for (dy in -1..1) ocupadas.add(((gx + dx) shl 32) or ((gy + dy) and 0xffffffffL))
                var ang = Math.toDegrees(atan2((by - ay).toDouble(), (bx - ax).toDouble())).toFloat()
                if (ang > 90) ang -= 180f
                if (ang < -90) ang += 180f
                nc.save()
                nc.rotate(ang, mx, my)
                nc.drawText(texto, mx - largura / 2, my + 4 * d, t.halo)
                nc.drawText(texto, mx - largura / 2, my + 4 * d, t.rotulo)
                nc.restore()
                nomesUsados[nome] = (nomesUsados[nome] ?: 0) + 1
                total++
            }
        }
    }
}
