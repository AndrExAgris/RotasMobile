package io.github.andrexagris.rotas.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class LinksTest {
    private fun ponto(i: Int) = PontoLink(-26.3 - i / 1000.0, -48.8 + i / 1000.0, "Parada $i", "Rua São José, $i - Centro")
    private fun pontos(n: Int) = List(n) { ponto(it) }
    private fun parametros(url: String) = url.substringAfter('?').split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }

    @Test fun mapsComParadasNaOrdem() {
        val partes = Links.googleMaps(pontos(4))
        assertEquals(1, partes.size)
        assertTrue(partes[0].url.startsWith("https://www.google.com/maps/dir/?api=1&"))
        val p = parametros(partes[0].url)
        assertEquals("-26.300000,-48.800000", p["origin"]); assertEquals("-26.303000,-48.797000", p["destination"])
        assertEquals("-26.301000,-48.799000|-26.302000,-48.798000", p["waypoints"]); assertEquals("driving", p["travelmode"])
        assertFalse(parametros(Links.googleMaps(pontos(2))[0].url).containsKey("waypoints"))
    }

    @Test fun mapsDivideAcimaDeNoveNoMeio() {
        assertEquals(1, Links.googleMaps(pontos(11)).size) // partida + 9 no meio + fim
        assertEquals(listOf(0 to 10, 10 to 11), Links.googleMaps(pontos(12)).map { it.de to it.ate })
        for (n in 2..43) for (max in listOf(Links.PARADAS_MAPS_APP, Links.PARADAS_MAPS_NAVEGADOR)) {
            val partes = Links.googleMaps(pontos(n), max)
            // nenhum trecho falta nem se repete, e cada link cabe no limite de 2.048 caracteres
            assertEquals((0 until n).toList(), listOf(0) + partes.flatMap { it.de + 1..it.ate })
            assertTrue(partes.zipWithNext().all { (a, b) -> a.ate == b.de })
            for (x in partes) {
                assertTrue((parametros(x.url)["waypoints"]?.split('|')?.size ?: 0) <= max)
                assertTrue("${x.url.length}", x.url.length < 2048)
            }
        }
    }

    @Test fun uberComVariasParadas() {
        val url = Links.uber(listOf(ponto(0), PontoLink(-26.31, -48.81, "Casa \"da\" Ana & cia", "Rua A, 1"), ponto(2)))
        assertTrue(url.startsWith("https://m.uber.com/looking?pickup=%7B%22latitude%22%3A-26.300000"))
        val p = parametros(url)
        assertEquals(setOf("pickup", "drop[0]", "drop[1]"), p.keys)
        assertEquals("""{"latitude":-26.310000,"longitude":-48.810000,"addressLine1":"Casa \"da\" Ana & cia","addressLine2":"Rua A, 1"}""", p["drop[0]"])
        assertTrue(p["drop[1]"]!!.contains("Rua São José, 2"))
        assertFalse(url.contains(' '))
    }
}
