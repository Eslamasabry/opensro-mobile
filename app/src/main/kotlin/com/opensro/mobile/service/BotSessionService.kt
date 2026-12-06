package com.opensro.mobile.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.opensro.core.world.WorldState
import com.opensro.mobile.MainActivity
import com.opensro.mobile.OpenSroApplication
import com.opensro.mobile.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

class BotSessionService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotifyAtMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) {
            val controller = (application as OpenSroApplication).sessionController
            controller.disconnectToRoster()
            stopSelf()
            return START_NOT_STICKY
        }

        val controller = (application as OpenSroApplication).sessionController
        val notification = buildNotification(controller.worldStore.state.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (collectorJob == null) {
            collectorJob = serviceScope.launch {
                controller.worldStore.state.collect { state ->
                    val now = System.currentTimeMillis()
                    if (now - lastNotifyAtMs >= 2_000L) {
                        lastNotifyAtMs = now
                        val mgr = getSystemService(NotificationManager::class.java)
                        mgr.notify(NOTIFICATION_ID, buildNotification(state))
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        collectorJob?.cancel()
        serviceScope.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OpenSRO:NativeSessionWakeLock").apply {
            setReferenceCounted(false)
            acquire(12 * 60 * 60 * 1000L)
        }
    }

    private fun ensureChannel() {
        val mgr = getSystemService(NotificationManager::class.java)
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "OpenSRO Native Session",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps the clientless OpenSRO session connected in background"
            setShowBadge(false)
        }
        mgr.createNotificationChannel(channel)
    }

    private fun buildNotification(state: WorldState): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, BotSessionService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val local = state.local
        val hpPct = (local.hpFraction * 100).toInt()
        val goldStr = NumberFormat.getNumberInstance(Locale.US).format(local.gold)
        val title = if (local.name.isNotBlank()) {
            "OpenSRO • ${local.name} Lv.${local.level}"
        } else {
            "OpenSRO • Native Session"
        }
        val body = if (state.inWorld) {
            "HP $hpPct% • Gold $goldStr • Kills ${state.diagnostics.kills} • ${state.entities.size} nearby"
        } else {
            state.phaseDetail
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sro)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "Disconnect", disconnectIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "opensro_native_session"
        private const val NOTIFICATION_ID = 2001
        const val ACTION_DISCONNECT = "com.opensro.mobile.ACTION_DISCONNECT"
    }
}
