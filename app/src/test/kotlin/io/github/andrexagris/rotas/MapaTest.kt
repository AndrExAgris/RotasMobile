package io.github.andrexagris.rotas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import io.github.andrexagris.rotas.mapa.CameraMapa
import io.github.andrexagris.rotas.mapa.DesenhoMapa
import io.github.andrexagris.rotas.mapa.QuadroMapa
import io.github.andrexagris.rotas.mapa.Tinta
import io.github.andrexagris.rotas.mapa.VistaFixa
import io.github.andrexagris.rotas.mapa.desenharRuas
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapaTest : BaseTelas() {
    private fun tinta() = Tinta(0xFF181818.toInt(), intArrayOf(-0xcccccd, -0xaaaaab, -0x888889, -0x666667), -1, -1, 2.75f)

    @Test fun quadroServeEnquantoCobreATela() {
        val b = Bitmap.createBitmap(1, 1, Bitmap.Config.RGB_565)
        val q = QuadroMapa(b, VistaFixa(0f, 0f, 0.5f, 1500, 3000), tinta(), false)
        val v = VistaFixa(0f, 0f, 0.5f, 1000, 2000)
        assertTrue(q.serve(v))
        assertTrue("arrastou 150 px", q.serve(v.copy(cx = 300f)))
        assertFalse("arrastou 240 px, quase na borda", q.serve(v.copy(cx = 480f)))
        assertFalse("mudou o zoom", q.serve(v.copy(escala = 0.6f)))
    }

    @Test fun zoomMantemOPontoSobODedo() {
        val c = CameraMapa().apply { tamanho(1000, 2000); escala = 0.5f }
        val dedo = Offset(300f, 700f)
        val x = c.mundoX(dedo.x); val y = c.mundoY(dedo.y)
        c.mover(Offset.Zero, 2f, dedo)
        assertEquals(1f, c.escala); assertEquals(dedo.x, c.telaX(x), 0.1f); assertEquals(dedo.y, c.telaY(y), 0.1f)
    }

    /** Custo de um quadro na linha principal: antes, as ruas todas; agora, só mover o bitmap pronto. */
    @Test fun tempoDeDesenho() {
        prepararCidade()
        val d = DesenhoMapa(cidade); val t = tinta()
        val tela = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888); val cv = Canvas(tela)
        fun ms(f: () -> Unit) = (1..6).map { val a = System.nanoTime(); f(); (System.nanoTime() - a) / 1e6 }.drop(2).min()
        for (e in listOf(0.06f, 0.2f, 0.5f, 1.5f)) {
            val v = VistaFixa(cidade.centroX, cidade.centroY, e, 1080, 2340)
            val ruas = ms { desenharRuas(cv, v, d, t, false) }
            val q = runBlocking { d.quadros.fazer(v, t, false) }
            val pronto = ms { cv.drawBitmap(q.bitmap, null, RectF(-270f, -585f, 1350f, 2925f), t.filtro) }
            println("Mapa na escala $e: ruas ${"%.1f".format(ruas)} ms | quadro pronto ${"%.1f".format(pronto)} ms")
        }
    }
}
