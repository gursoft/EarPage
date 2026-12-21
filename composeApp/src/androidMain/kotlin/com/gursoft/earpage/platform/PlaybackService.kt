package com.gursoft.earpage.platform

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
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.gursoft.earpage.MainActivity
import com.gursoft.earpage.R
import com.gursoft.earpage.i18n.I18n

/**
 * Sesli okuma sürerken uygulamanın arka planda kapatılmaması için ön plan hizmeti.
 * Bildirimde Geri / Oynat-Duraklat / İleri / Durdur düğmeleri vardır.
 */
class PlaybackService : Service() {

    companion object {
        private const val CHANNEL = "playback"
        private const val NOTIF_ID = 42
        private const val ACTION_UPDATE = "update"
        private const val ACTION_TOGGLE = "toggle"
        private const val ACTION_BACK = "back"
        private const val ACTION_FWD = "fwd"
        private const val ACTION_STOP = "stop"
        private var running = false

        fun update(ctx: Context, title: String, subtitle: String, playing: Boolean) {
            if (!playing && !running) return
            val i = Intent(ctx, PlaybackService::class.java).apply {
                action = ACTION_UPDATE
                putExtra("title", title); putExtra("subtitle", subtitle); putExtra("playing", playing)
            }
            runCatching {
                if (!running) ContextCompat.startForegroundService(ctx, i) else ctx.startService(i)
            }
        }

        fun stop(ctx: Context) {
            if (running) ctx.stopService(Intent(ctx, PlaybackService::class.java))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> RemoteCommands.send(RemoteCommand.Toggle)
            ACTION_BACK -> RemoteCommands.send(RemoteCommand.Back)
            ACTION_FWD -> RemoteCommands.send(RemoteCommand.Forward)
            ACTION_STOP -> { RemoteCommands.send(RemoteCommand.Stop); stopSelf(); running = false; return START_NOT_STICKY }
            else -> {
                val title = intent?.getStringExtra("title") ?: "EarPage"
                val sub = intent?.getStringExtra("subtitle").orEmpty()
                val playing = intent?.getBooleanExtra("playing", false) ?: false
                val n = build(title, sub, playing)
                val ok = runCatching {
                    ServiceCompat.startForeground(
                        this, NOTIF_ID, n,
                        if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
                    )
                }.isSuccess
                if (!ok) runCatching { getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n) }
                running = true
                if (!playing) ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    private fun pending(action: String, code: Int): PendingIntent =
        PendingIntent.getService(
            this, code, Intent(this, PlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun build(title: String, subtitle: String, playing: Boolean): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        val t = I18n.current
        if (Build.VERSION.SDK_INT >= 26) {
            // Dil değişmiş olabilir: kanal adını her seferinde güncelle
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, t.notifChannel, NotificationManager.IMPORTANCE_LOW).apply {
                    description = t.notifChannelDesc
                    setShowBadge(false)
                }
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(open)
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(0, t.back15, pending(ACTION_BACK, 1))
            .addAction(0, if (playing) t.pause else t.play, pending(ACTION_TOGGLE, 2))
            .addAction(0, t.forward30, pending(ACTION_FWD, 3))
            .addAction(0, t.stop, pending(ACTION_STOP, 4))
            .setDeleteIntent(pending(ACTION_STOP, 5))
            .build()
    }
}
