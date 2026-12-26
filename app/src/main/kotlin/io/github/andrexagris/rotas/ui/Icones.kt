package io.github.andrexagris.rotas.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdMedidas

/**
 * Ícones Tabler (licença MIT) que o Rotas usa e o Open Design ainda não tem, no mesmo traço.
 * Candidatos a entrar no Open Design (ver PENDENCIAS.md).
 */
private fun tabler(nome: String, vararg caminhos: String): ImageVector {
    val b = ImageVector.Builder(name = nome, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    for (d in caminhos) b.addPath(
        pathData = addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = OdMedidas.espessuraIcone,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    )
    return b.build()
}

object Icones {
    val Pino by lazy { tabler("map-pin", "M9 11a3 3 0 1 0 6 0a3 3 0 0 0 -6 0", "M17.657 16.657l-4.243 4.243a2 2 0 0 1 -2.827 0l-4.244 -4.243a8 8 0 1 1 11.314 0z") }
    val Busca by lazy { tabler("search", "M3 10a7 7 0 1 0 14 0a7 7 0 1 0 -14 0", "M21 21l-6 -6") }
    val Localizacao by lazy { tabler("current-location", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0", "M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0", "M12 2l0 2", "M12 20l0 2", "M20 12l2 0", "M2 12l2 0") }
    val Compartilhar by lazy { tabler("share", "M3 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0", "M15 6a3 3 0 1 0 6 0a3 3 0 1 0 -6 0", "M15 18a3 3 0 1 0 6 0a3 3 0 1 0 -6 0", "M8.7 10.7l6.6 -3.4", "M8.7 13.3l6.6 3.4") }
    val Carro by lazy { tabler("car", "M5 17a2 2 0 1 0 4 0a2 2 0 1 0 -4 0", "M15 17a2 2 0 1 0 4 0a2 2 0 1 0 -4 0", "M5 17h-2v-6l2 -5h9l4 5h1a2 2 0 0 1 2 2v4h-2m-4 0h-6m-6 -6h15m-6 0v-5") }
    val Lapis by lazy { tabler("pencil", "M4 20h4l10.5 -10.5a2.828 2.828 0 1 0 -4 -4l-10.5 10.5v4", "M13.5 6.5l4 4") }
    val CadeadoAberto by lazy { tabler("lock-open", "M5 13a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2z", "M11 16a1 1 0 1 0 2 0a1 1 0 1 0 -2 0", "M8 11v-5a4 4 0 0 1 8 0") }
    val Rota by lazy { tabler("route", "M3 19a2 2 0 1 0 4 0a2 2 0 0 0 -4 0", "M19 7a2 2 0 1 0 0 -4a2 2 0 0 0 0 4z", "M11 19h5.5a3.5 3.5 0 0 0 0 -7h-8a3.5 3.5 0 0 1 0 -7h4.5") }
    val Baixar by lazy { tabler("download", "M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-2", "M7 11l5 5l5 -5", "M12 4l0 12") }
    val Enviar by lazy { tabler("upload", "M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-2", "M7 9l5 -5l5 5", "M12 4l0 12") }
    val Bandeira by lazy { tabler("flag", "M5 5a5 5 0 0 1 7 0a5 5 0 0 0 7 0v9a5 5 0 0 1 -7 0a5 5 0 0 0 -7 0v-9z", "M5 21v-7") }
    val Mapa by lazy { tabler("map", "M3 7l6 -3l6 3l6 -3v13l-6 3l-6 -3l-6 3v-13", "M9 4v13", "M15 7v13") }
    val Enquadrar by lazy { tabler("focus-2", "M11.5 12a.5 .5 0 1 0 1 0a.5 .5 0 1 0 -1 0", "M7 12a5 5 0 1 0 10 0a5 5 0 1 0 -10 0", "M12 3l0 2", "M3 12l2 0", "M12 19l0 2", "M19 12l2 0") }
    val Toque by lazy { tabler("hand-finger", "M8 13v-8.5a1.5 1.5 0 0 1 3 0v7.5", "M11 11.5v-2a1.5 1.5 0 1 1 3 0v2.5", "M14 10.5a1.5 1.5 0 0 1 3 0v1.5", "M17 11.5a1.5 1.5 0 0 1 3 0v4.5a6 6 0 0 1 -6 6h-2h.208a6 6 0 0 1 -5.012 -2.7a69.74 69.74 0 0 1 -.196 -.3c-.312 -.479 -1.407 -2.388 -3.286 -5.728a1.5 1.5 0 0 1 .536 -2.022a1.867 1.867 0 0 1 2.28 .28l1.47 1.47") }
    val Retangulo by lazy { tabler("square-dashed", "M8 4h-2a2 2 0 0 0 -2 2v2", "M16 4h2a2 2 0 0 1 2 2v2", "M16 20h2a2 2 0 0 0 2 -2v-2", "M8 20h-2a2 2 0 0 1 -2 -2v-2", "M12 4l0 .01", "M4 12l0 .01", "M20 12l0 .01", "M12 20l0 .01") }
    /** Uma origem, vários destinos (mesma partida). */
    val Dividir by lazy { tabler("arrows-split", "M21 17h-8l-3.5 -5h-6.5", "M21 7h-8l-3.495 5", "M18 10l3 -3l-3 -3", "M18 20l3 -3l-3 -3") }
    /** Várias origens, um destino (mesmo destino). */
    val Juntar by lazy { tabler("arrows-join", "M3 7h5l3.5 5h9.5", "M3 17h5l3.495 -5", "M18 15l3 -3l-3 -3") }
    val Pacote by lazy { tabler("package", "M12 3l8 4.5l0 9l-8 4.5l-8 -4.5l0 -9l8 -4.5", "M12 12l8 -4.5", "M12 12l0 9", "M12 12l-8 -4.5", "M16 5.25l-8 4.5") }
    val Conferido by lazy { tabler("check", "M5 12l5 5l10 -10") }
    val Trocar by lazy { tabler("arrows-exchange", "M7 10h14l-4 -4", "M17 14h-14l4 4") }
    /** Parada travada numa posição. */
    val Fixar by lazy { tabler("pinned", "M9 4v6l-2 4v2h10v-2l-2 -4v-6", "M12 16l0 5", "M8 4l8 0") }
    val Lista by lazy { tabler("clipboard-list", "M9 5h-2a2 2 0 0 0 -2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-12a2 2 0 0 0 -2 -2h-2", "M9 5a2 2 0 0 1 2 -2h2a2 2 0 0 1 2 2a2 2 0 0 1 -2 2h-2a2 2 0 0 1 -2 -2", "M9 12l.01 0", "M13 12l2 0", "M9 16l.01 0", "M13 16l2 0") }
    val VoltarPartida by lazy { tabler("arrow-back-up", "M9 14l-4 -4l4 -4", "M5 10h11a4 4 0 1 1 0 8h-1") }
    val Pessoas by lazy { tabler("users", "M5 7a4 4 0 1 0 8 0a4 4 0 1 0 -8 0", "M3 21v-2a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4v2", "M16 3.13a4 4 0 0 1 0 7.75", "M21 21v-2a4 4 0 0 0 -3 -3.85") }
}
