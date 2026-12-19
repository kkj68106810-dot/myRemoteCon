package com.myremotecon.service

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
import androidx.core.content.ContextCompat
import com.myremotecon.MainActivity
import com.myremotecon.MyRemoteConApplication
import com.myremotecon.R
import com.myremotecon.domain.ConnectionPhase
import com.myremotecon.domain.ConnectionSnapshot

class RemoteConnectionService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) {
            (application as MyRemoteConApplication).session.disconnectFromNotification()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "TV 연결 중"
        startInForeground(title)
        return START_STICKY
    }

    private fun startInForeground(title: String) {
        ensureChannel()
        val notification = buildNotification(title)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun buildNotification(title: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val disconnect = PendingIntent.getService(
            this,
            1,
            Intent(this, RemoteConnectionService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_remote)
            .setContentTitle(title)
            .setContentText("리모컨 연결을 유지합니다")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "연결 끊기", disconnect)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "리모컨 연결",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "TV 리모컨 연결 유지"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_DISCONNECT = "com.myremotecon.DISCONNECT"
        private const val EXTRA_TITLE = "title"
        private const val CHANNEL_ID = "remote_connection"
        private const val NOTIFICATION_ID = 42

        fun sync(context: Context, snapshot: ConnectionSnapshot) {
            val active = snapshot.phase == ConnectionPhase.CONNECTED ||
                snapshot.phase == ConnectionPhase.RECONNECTING ||
                snapshot.phase == ConnectionPhase.CONNECTING ||
                snapshot.phase == ConnectionPhase.AWAITING_PAIRING
            if (!active) {
                context.stopService(Intent(context, RemoteConnectionService::class.java))
                return
            }
            val name = snapshot.device?.name ?: "TV"
            val intent = Intent(context, RemoteConnectionService::class.java)
                .putExtra(EXTRA_TITLE, "$name 연결 중")
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // Notification or FGS start can fail if the OS blocks it; the session stays in-process.
            }
        }
    }
}
