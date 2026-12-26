package io.github.andrexagris.rotas

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Mantém o app vivo enquanto o [Preparador] trabalha e mostra o andamento na notificação. Não faz o preparo: só
 * acompanha, e para sozinho quando ele termina, falha ou é cancelado.
 */
class ServicoPreparo : Service() {
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var acompanhando: Job? = null
    private var acordado: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val preparador = Preparador.de(this)
        if (intent?.action == CANCELAR) preparador.cancelar()
        // o sistema exige a notificação logo no começo, mesmo que o preparo já tenha acabado
        try {
            ServiceCompat.startForeground(
                this, Avisos.ANDAMENTO, Avisos.andamento(this, preparador.estado.value),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
            )
        } catch (e: RuntimeException) { // o sistema não deixou: o preparo segue enquanto o app estiver aberto
            stopSelf(); return START_NOT_STICKY
        }
        if (acompanhando == null) {
            // com a tela apagada o processador dorme, e o preparo pararia no meio
            acordado = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rotas:preparo").apply { setReferenceCounted(false); acquire(LIMITE_MS) }
            acompanhando = escopo.launch {
                preparador.estado.collect { e ->
                    if (e == null || e is Preparo.Erro) { parar(); return@collect }
                    Avisos.atualizar(this@ServicoPreparo, e)
                    delay(1000) // no máximo uma atualização por segundo
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun parar() { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }

    /** O Android 15 limita as horas por dia desse tipo de serviço. */
    override fun onTimeout(startId: Int, fgsType: Int) { Preparador.de(this).cancelar(); parar() }

    override fun onDestroy() {
        escopo.cancel()
        acordado?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        const val CANCELAR = "io.github.andrexagris.rotas.CANCELAR_PREPARO"
        private const val LIMITE_MS = 45 * 60_000L
    }
}

/** As notificações do preparo de cidades. */
object Avisos {
    const val ANDAMENTO = 1
    private const val FIM = 2
    private const val CANAL = "preparo"

    private fun criarCanal(c: Context) {
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, "Preparo de cidades", NotificationManager.IMPORTANCE_LOW).apply { description = "Andamento do download e da montagem do mapa" },
        )
    }

    private fun base(c: Context): NotificationCompat.Builder {
        criarCanal(c)
        // o mesmo que tocar no ícone do app: volta para a tela que já está aberta
        val abrir = c.packageManager.getLaunchIntentForPackage(c.packageName) ?: Intent(c, MainActivity::class.java)
        return NotificationCompat.Builder(c, CANAL).setSmallIcon(R.drawable.ic_aviso_mapa)
            .setContentIntent(PendingIntent.getActivity(c, 0, abrir, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }

    fun andamento(c: Context, e: Preparo?): Notification {
        val b = base(c).setContentTitle(if (e == null) "Preparando o mapa" else "Preparando ${e.nome}").setOngoing(true).setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "Cancelar", PendingIntent.getService(c, 0, Intent(c, ServicoPreparo::class.java).setAction(ServicoPreparo.CANCELAR), PendingIntent.FLAG_IMMUTABLE))
        val parte = e?.parte
        if (e != null) b.setContentText(e.texto)
        return b.setProgress(100, ((parte ?: 0f) * 100).toInt(), parte == null).build()
    }

    fun atualizar(c: Context, e: Preparo) = mostrar(c, ANDAMENTO, andamento(c, e))

    fun pronta(c: Context, nome: String) =
        mostrar(c, FIM, base(c).setContentTitle("Mapa de $nome pronto").setContentText("Toque para abrir o Rotas.").setAutoCancel(true).build())

    fun erro(c: Context, nome: String, mensagem: String) = mostrar(
        c, FIM, base(c).setContentTitle("Não foi possível preparar $nome").setContentText(mensagem)
            .setStyle(NotificationCompat.BigTextStyle().bigText(mensagem)).setAutoCancel(true).build(),
    )

    /** O app abriu: o aviso de que terminou não serve mais. */
    fun limparFim(c: Context) = NotificationManagerCompat.from(c).cancel(FIM)

    @SuppressLint("MissingPermission") // sem a permissão, o Android só não mostra
    private fun mostrar(c: Context, id: Int, n: Notification) {
        val nm = NotificationManagerCompat.from(c)
        if (nm.areNotificationsEnabled()) nm.notify(id, n)
    }
}
