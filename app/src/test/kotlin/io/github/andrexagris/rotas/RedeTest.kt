package io.github.andrexagris.rotas

import io.github.andrexagris.rotas.nucleo.EtapaPreparacao
import io.github.andrexagris.rotas.rede.Nominatim
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedeTest {
    @Test fun soCidadesNaBusca() {
        assertTrue(Nominatim.ehCidade("municipality", "Joinville"))
        assertTrue(Nominatim.ehCidade("town", "Pirabeiraba"))
        assertTrue("Brasília vem como o Distrito Federal", Nominatim.ehCidade("state", "Distrito Federal"))
        assertFalse(Nominatim.ehCidade("state", "Santa Catarina"))
        assertFalse(Nominatim.ehCidade("suburb", "São Paulo"))
    }

    @Test fun barraDoPreparoSoAndaParaAFrente() {
        val v = EtapaPreparacao.entries.flatMap { e -> listOf(0f, 0.5f, 1f).map { e.geral(it) } }
        assertEquals(v.sorted(), v)
        assertEquals(0f, v.first()); assertTrue(v.last() < 0.95f)
    }
}
