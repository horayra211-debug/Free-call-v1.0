package com.example.calling

import android.util.Log
import com.example.BuildConfig
import com.example.data.ThemePreferences
import com.example.telecom.TelecomGatewayClient
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed interface FcmCallEvent {
    data class IncomingCall(
        val sessionId: String,
        val callerName: String,
        val callerFeeCallId: String
    ) : FcmCallEvent

    data class MissedCall(
        val callerName: String,
        val callerTarget: String
    ) : FcmCallEvent

    data class CancelCall(val sessionId: String) : FcmCallEvent
    data object Ignored : FcmCallEvent
}

/**
 * Firebase Cloud Messaging service for background incoming/missed call wake-up notifications.
 * Data-only high-priority FCM messages are parsed deterministically without leaking PII.
 */
class FeeCallMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        val prefs = ThemePreferences(applicationContext)
        serviceScope.launch {
            try {
                prefs.saveFcmToken(token)
                val gatewayUrl = resolveGatewayUrl()
                val client = TelecomGatewayClient(gatewayUrl)
                val user = Firebase.auth.currentUser
                if (client.isConfigured && user != null) {
                    val idToken = user.getIdToken(false).await()?.token.orEmpty()
                    if (idToken.isNotBlank()) {
                        client.registerDeviceToken(idToken, token)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to sync refreshed FCM token", e)
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val audioManager = CallAudioManager(applicationContext)
        when (val event = parseDataPayload(remoteMessage.data)) {
            is FcmCallEvent.IncomingCall -> {
                audioManager.triggerIncomingVibration()
                audioManager.showIncomingCallNotification(event.callerName, event.callerFeeCallId)
            }
            is FcmCallEvent.MissedCall -> {
                audioManager.clearCallNotification()
                audioManager.showMissedCallNotification(event.callerName, event.callerTarget)
            }
            is FcmCallEvent.CancelCall -> {
                audioManager.clearCallNotification()
            }
            FcmCallEvent.Ignored -> Unit
        }
    }

    private fun resolveGatewayUrl(): String {
        return try {
            val field = BuildConfig::class.java.fields.firstOrNull { it.name == "TELECOM_GATEWAY_URL" }
            (field?.get(null) as? String)?.trim() ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    companion object {
        private const val TAG = "FeeCallFCM"

        fun parseDataPayload(data: Map<String, String>): FcmCallEvent {
            val type = data["type"]?.trim()?.lowercase().orEmpty()
            return when (type) {
                "incoming_call" -> {
                    val sessionId = data["sessionId"]?.trim().orEmpty()
                    val callerName = data["callerName"]?.trim().orEmpty().ifBlank { "Free Call User" }.take(80)
                    val callerId = data["callerFeeCallId"]?.trim().orEmpty().ifBlank { "FC-UNKNOWN" }.take(24)
                    if (sessionId.isEmpty()) FcmCallEvent.Ignored
                    else FcmCallEvent.IncomingCall(sessionId, callerName, callerId)
                }
                "missed_call" -> {
                    val callerName = data["callerName"]?.trim().orEmpty().ifBlank { "Free Call User" }.take(80)
                    val callerTarget = data["callerTarget"]?.trim()
                        ?: data["callerFeeCallId"]?.trim().orEmpty().ifBlank { "Unknown" }
                    FcmCallEvent.MissedCall(callerName, callerTarget.take(32))
                }
                "call_ended", "call_cancelled" -> {
                    FcmCallEvent.CancelCall(data["sessionId"]?.trim().orEmpty())
                }
                else -> FcmCallEvent.Ignored
            }
        }
    }
}
