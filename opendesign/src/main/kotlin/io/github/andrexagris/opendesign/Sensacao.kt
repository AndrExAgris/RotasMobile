package io.github.andrexagris.opendesign

import android.content.Context
import android.os.Build
import android.os.Vibrator
import android.os.VibrationEffect
import android.os.VibratorManager

/*
 * Vibração com o vocabulário do Minijogos (o mesmo de OpenDesign.vibrar na web). O app decide se a vibração está
 * ligada (preferência "Vibração", ligada por padrão) e passa [ligada]. O app precisa da permissão VIBRATE no manifesto.
 */

/** Eventos que vibram. */
enum class OdEvento(internal val padrao: LongArray) {
    /** Toque em botão ou cartão (leve, só no app nativo). */
    Toque(longArrayOf(0, 8)),
    /** Peça encaixada, jogada feita. */
    Peca(longArrayOf(0, 15)),
    /** Erro: três pulsos curtos. */
    Erro(longArrayOf(0, 40, 40, 40, 40, 40)),
    /** Vitória. */
    Vitoria(longArrayOf(0, 30, 60, 30, 60, 60)),
    /** Derrota. */
    Derrota(longArrayOf(0, 80)),
    /** Fim de tempo (ampulheta, cronômetro). */
    FimDeTempo(longArrayOf(0, 600)),
}

/** Vibra o [evento]. Sem motor de vibração ou com [ligada] falso, não faz nada. */
@androidx.annotation.RequiresPermission(android.Manifest.permission.VIBRATE)
fun odVibrar(contexto: Context, evento: OdEvento, ligada: Boolean = true) {
    if (!ligada) return
    val v: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (contexto.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        contexto.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    } ?: return
    if (!v.hasVibrator()) return
    v.vibrate(VibrationEffect.createWaveform(evento.padrao, -1))
}
