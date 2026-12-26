package com.example.calling

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

data class NetworkQualitySnapshot(
    val connected: Boolean,
    val transportLabel: String,
    val qualityLabel: String,
    val signalBars: Int,
    val estimatedRttMs: Int
)

class CallAudioManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val callsChannelId = "feecall_voice_calls"
    private val missedChannelId = "feecall_missed_calls"

    init {
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
                val incomingChannel = NotificationChannel(
                    callsChannelId,
                    appContext.getString(R.string.notification_channel_calls),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = appContext.getString(R.string.notification_channel_calls_desc)
                    enableVibration(true)
                }
                val missedChannel = NotificationChannel(
                    missedChannelId,
                    "Missed Calls",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Alerts when you miss an incoming Free Call"
                    enableVibration(true)
                }
                manager.createNotificationChannel(incomingChannel)
                manager.createNotificationChannel(missedChannel)
            } catch (_: Exception) {
                // Ignore vendor-specific notification service restrictions during initialization
            }
        }
    }

    fun applyVoiceCallAudioMode(inCall: Boolean) {
        try {
            val am = audioManager ?: return
            am.mode = if (inCall) AudioManager.MODE_IN_COMMUNICATION else AudioManager.MODE_NORMAL
            if (!inCall) {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = false
                am.isMicrophoneMute = false
            }
        } catch (_: SecurityException) {
        }
    }

    fun startBackgroundCallService(peerName: String, modeLabel: String) {
        ActiveCallService.start(appContext, peerName, modeLabel)
    }

    fun stopBackgroundCallService() {
        ActiveCallService.stop(appContext)
    }

    fun setMicrophoneMuted(muted: Boolean) {
        try {
            audioManager?.isMicrophoneMute = muted
        } catch (_: SecurityException) {
        }
    }

    fun setSpeakerphone(enabled: Boolean) {
        try {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = enabled
        } catch (_: SecurityException) {
        }
    }

    fun setBluetoothSco(enabled: Boolean) {
        val am = audioManager ?: return
        try {
            if (enabled) {
                @Suppress("DEPRECATION")
                am.startBluetoothSco()
                @Suppress("DEPRECATION")
                am.isBluetoothScoOn = true
            } else {
                @Suppress("DEPRECATION")
                am.isBluetoothScoOn = false
                @Suppress("DEPRECATION")
                am.stopBluetoothSco()
            }
        } catch (_: SecurityException) {
            // Ignored if BLUETOOTH_CONNECT not granted
        }
    }

    fun triggerIncomingVibration() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(450, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(450)
            }
        } catch (_: Exception) {
            // Ignore devices without vibrator
        }
    }

    fun showIncomingCallNotification(callerName: String, feeCallId: String) {
        if (!canPostNotifications()) return
        val notification = NotificationCompat.Builder(appContext, callsChannelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Incoming Free Call")
            .setContentText("$callerName ($feeCallId) · Free HD Voice")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(appContext).notify(INCOMING_NOTIFICATION_ID, notification)
    }

    fun showMissedCallNotification(callerName: String, callerTarget: String) {
        if (!canPostNotifications()) return
        val notification = NotificationCompat.Builder(appContext, missedChannelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Missed Free Call")
            .setContentText("Missed call from $callerName ($callerTarget)")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(appContext).notify(MISSED_NOTIFICATION_ID, notification)
    }

    fun clearCallNotification() {
        NotificationManagerCompat.from(appContext).cancel(INCOMING_NOTIFICATION_ID)
    }

    private fun canPostNotifications(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /**
     * Reactive network monitor for instant Wi-Fi / Cellular / Offline transitions and auto-reconnect.
     */
    fun observeNetworkQuality(): Flow<NetworkQualitySnapshot> = callbackFlow {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            trySend(NetworkQualitySnapshot(false, "Offline", "No Network", 0, 0))
            close()
            return@callbackFlow
        }
        trySend(inspectNetworkQuality())
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(inspectNetworkQuality())
            }

            override fun onLost(network: Network) {
                trySend(inspectNetworkQuality())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(inspectNetworkQuality())
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        try {
            cm.registerNetworkCallback(request, callback)
        } catch (_: Exception) {
            trySend(inspectNetworkQuality())
        }
        awaitClose {
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }.distinctUntilChanged()

    fun inspectNetworkQuality(): NetworkQualitySnapshot {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkQualitySnapshot(false, "Offline", "No Network", 0, 0)
        val network = cm.activeNetwork
            ?: return NetworkQualitySnapshot(false, "Offline", "No Network", 0, 0)
        val caps = cm.getNetworkCapabilities(network)
            ?: return NetworkQualitySnapshot(false, "Offline", "No Network", 0, 0)
        val downKbps = caps.linkDownstreamBandwidthKbps
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Network"
        }
        val (quality, bars, rtt) = when {
            downKbps >= 25_000 -> Triple("HD Opus · Excellent", 4, 24)
            downKbps >= 6_000 -> Triple("HD Voice · Good", 3, 48)
            downKbps >= 500 -> Triple("Standard · Fair", 2, 95)
            else -> Triple("Low Bandwidth", 1, 180)
        }
        return NetworkQualitySnapshot(true, transport, quality, bars, rtt)
    }

    companion object {
        const val INCOMING_NOTIFICATION_ID = 2026
        const val MISSED_NOTIFICATION_ID = 2027
    }
}
