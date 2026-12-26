package com.example.calling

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
import com.example.MainActivity
import com.example.R

/**
 * Play-policy-compliant foreground service keeping active voice calls alive in the background.
 * Uses foregroundServiceType="microphone" with immutable notification actions.
 */
class ActiveCallService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, ACTION_UPDATE -> {
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME).orEmpty().ifBlank { "Free Call" }
                val modeLabel = intent.getStringExtra(EXTRA_MODE_LABEL).orEmpty().ifBlank { "HD Voice" }
                val notification = buildOngoingNotification(peerName, modeLabel)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                            } else {
                                0
                            }
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (_: SecurityException) {
                    // Microphone permission revoked or background start restricted on Android 14+
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_calls),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.notification_channel_calls_desc)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildOngoingNotification(peerName: String, modeLabel: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val endIntent = Intent(this, ActiveCallService::class.java).apply {
            action = ACTION_STOP
        }
        val endPending = PendingIntent.getService(
            this,
            101,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Ongoing Call · $peerName")
            .setContentText("$modeLabel · Tap to return to call")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "End", endPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "feecall_ongoing_call"
        const val NOTIFICATION_ID = 3026
        const val ACTION_START = "com.example.calling.ACTION_START_CALL"
        const val ACTION_UPDATE = "com.example.calling.ACTION_UPDATE_CALL"
        const val ACTION_STOP = "com.example.calling.ACTION_STOP_CALL"
        const val EXTRA_PEER_NAME = "extra_peer_name"
        const val EXTRA_MODE_LABEL = "extra_mode_label"

        fun start(context: Context, peerName: String, modeLabel: String) {
            val intent = Intent(context, ActiveCallService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PEER_NAME, peerName)
                putExtra(EXTRA_MODE_LABEL, modeLabel)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // Gracefully skip on restricted background launches
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ActiveCallService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
