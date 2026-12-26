package io.github.andrexagris.rotas.ui

import android.content.Intent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import io.github.andrexagris.opendesign.OdGrupoConfig
import io.github.andrexagris.opendesign.OdLinhaConfig
import io.github.andrexagris.opendesign.OdLinhaValor
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.rotas.BuildConfig

const val URL_REPOSITORIO = "https://github.com/AndrExAgris/RotasMobile"
const val URL_ODBL = "https://www.openstreetmap.org/copyright"
const val URL_SERVIDOR = "https://dev.overpass-api.de/overpass-doc/en/preface/commons.html"
const val URL_SERVIDOR_RESERVA = "https://overpass.private.coffee/"

@Composable
fun ConteudoSobre() {
    val contexto = LocalContext.current
    fun abrir(url: String) = runCatching { contexto.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
    OdGrupoConfig(null) {
        OdLinhaConfig("Idealização e design", descricao = "André")
        OdLinhaConfig("Programação", descricao = "Claude Code")
        OdLinhaConfig("Versão") { Text(BuildConfig.VERSION_NAME, style = OdTema.tipografia.ui) }
        OdLinhaValor("Licença", "GPL-3.0", { abrir("$URL_REPOSITORIO/blob/main/LICENSE") })
        OdLinhaValor("Código-fonte", null, { abrir(URL_REPOSITORIO) })
    }
    OdGrupoConfig("Dados do mapa") {
        OdLinhaConfig(
            "© colaboradores do OpenStreetMap",
            descricao = "Ruas, endereços e bairros vêm do OpenStreetMap, disponíveis sob a licença Open Database License (ODbL).",
        )
        OdLinhaValor("Licença dos dados (ODbL)", null, { abrir(URL_ODBL) })
        OdLinhaValor("Servidor do mapa", null, { abrir(URL_SERVIDOR) }, descricao = "Overpass API (overpass-api.de)")
        OdLinhaValor("Servidor reserva", null, { abrir(URL_SERVIDOR_RESERVA) }, descricao = "Overpass da Private.coffee: termos de uso e política de privacidade")
    }
    OdGrupoConfig("Privacidade") {
        OdLinhaConfig(
            "Sem conta, sem anúncios e sem coleta de dados",
            descricao = "A internet só é usada para buscar a cidade e baixar o mapa dela. Depois disso, tudo funciona sem internet e fica só no celular. Ao tocar em Google Maps ou Uber no resultado, os endereços daquele carro vão para o app que você abriu.",
        )
    }
}
