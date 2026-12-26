package io.github.andrexagris.rotas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.github.andrexagris.opendesign.OpenDesignTema
import io.github.andrexagris.opendesign.rememberOdPreferencias
import io.github.andrexagris.rotas.ui.RotasApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            var prefs by rememberOdPreferencias()
            OpenDesignTema(prefs) { RotasApp(prefs, aoMudarAparencia = { prefs = it }) }
        }
    }

    override fun onStart() { super.onStart(); Preparador.de(this).naFrente = true; Avisos.limparFim(this) }
    override fun onStop() { Preparador.de(this).naFrente = false; super.onStop() }
}
