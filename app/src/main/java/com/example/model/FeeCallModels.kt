package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val feeCallId: String = "",
    val onlineStatus: String = "ONLINE",
    val verifiedPhoneNumber: String = "",
    val verifiedPhoneStatus: String = "NONE",
    val callForwardingNumber: String = "",
    val callForwardingEnabled: Boolean = false,
    val callWaitingEnabled: Boolean = true,
    val hdAudioEnabled: Boolean = true,
    val dailyPstnMinutesUsed: Long = 0L,
    val preferredTheme: String = "SYSTEM",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FeeCallDirectoryEntry(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val feeCallId: String = "",
    val displayName: String = "",
    val avatarUrl: String = "",
    val onlineStatus: String = "ONLINE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FeeContact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val feeCallId: String = "",
    val phoneNumber: String = "",
    val countryCode: String = "+880",
    val favorite: Boolean = false,
    val contactType: String = "FEE_CALL",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallLogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val peerName: String = "",
    val peerTarget: String = "",
    val callMode: String = "APP_TO_APP",
    val direction: String = "OUTGOING",
    val outcome: String = "COMPLETED",
    val durationSeconds: Long = 0L,
    val qualityLabel: String = "HD",
    val subsidyCostUsd: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedUserEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val blockedTarget: String = "",
    val displayName: String = "",
    val reason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerUid: String = "",
    val calleeUid: String = "",
    val callerFeeCallId: String = "",
    val calleeFeeCallId: String = "",
    val callerName: String = "",
    val calleeName: String = "",
    val participantUids: List<String> = emptyList(),
    val callMode: String = "APP_TO_APP",
    val status: String = "RINGING",
    val offerSdp: String = "",
    val answerSdp: String = "",
    val durationSeconds: Long = 0L,
    val qualityScore: Long = 96L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IceCandidatePayload(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val participantUids: List<String> = emptyList(),
    val sdpMid: String = "0",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SpamReportEntry(
    @DocumentId val id: String = "",
    val reporterUid: String = "",
    val targetIdentifier: String = "",
    val reason: String = "",
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubsidyConfig(
    @DocumentId val id: String = "",
    val pstnEnabled: Boolean = false,
    val internationalEnabled: Boolean = false,
    val dailyBudgetUsd: Double = 0.0,
    val dailySpentUsd: Double = 0.0,
    val monthlyBudgetUsd: Double = 0.0,
    val monthlySpentUsd: Double = 0.0,
    val perUserDailyMinuteCap: Long = 10L,
    val activeProviderName: String = "No SIP Trunk Connected",
    val gatewayStatus: String = "NOT_CONFIGURED",
    val fraudProtectionActive: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val dailyRemainingUsd: Double get() = (dailyBudgetUsd - dailySpentUsd).coerceAtLeast(0.0)
    val monthlyRemainingUsd: Double get() = (monthlyBudgetUsd - monthlySpentUsd).coerceAtLeast(0.0)
    val isFundingAvailable: Boolean
        get() = pstnEnabled && gatewayStatus == "ONLINE" && dailyRemainingUsd > 0.05 && monthlyRemainingUsd > 0.05
}

@Keep
@IgnoreExtraProperties
data class SponsorFunding(
    @DocumentId val id: String = "",
    val sponsorName: String = "",
    val pledgedAmountUsd: Double = 0.0,
    val remainingAmountUsd: Double = 0.0,
    val regionScope: String = "Global",
    val active: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TelecomProvider(
    @DocumentId val id: String = "",
    val providerName: String = "",
    val protocol: String = "SIP_TLS",
    val regionCoverage: String = "Bangladesh & Global",
    val ratePerMinuteUsd: Double = 0.02,
    val healthStatus: String = "UNCONFIGURED",
    val active: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class CallMode(val key: String, val label: String) {
    APP_TO_APP("APP_TO_APP", "App-to-App HD"),
    PSTN_LOCAL("PSTN_LOCAL", "BD / Local PSTN"),
    PSTN_INTERNATIONAL("PSTN_INTERNATIONAL", "International PSTN"),
    OFFLINE_NEARBY("OFFLINE_NEARBY", "Offline Nearby")
}

data class ActiveCallUiState(
    val sessionId: String = "",
    val peerName: String = "",
    val peerTarget: String = "",
    val peerUid: String = "",
    val mode: CallMode = CallMode.APP_TO_APP,
    val direction: String = "OUTGOING",
    val status: String = "IDLE", // IDLE, DIALING, RINGING, INCOMING, CONNECTING, CONNECTED, HOLD, RECONNECTING, ENDED, UNAVAILABLE
    val statusMessage: String = "",
    val durationSeconds: Long = 0L,
    val muted: Boolean = false,
    val speakerOn: Boolean = false,
    val bluetoothOn: Boolean = false,
    val qualityLabel: String = "HD Opus",
    val rttMs: Int = 28,
    val signalBars: Int = 4,
    val spamWarning: Boolean = false,
    val callerIdDisplay: String = "",
    val forwardedTo: String = "",
    val waitingCall: IncomingWaitingCall? = null
)

data class IncomingWaitingCall(
    val sessionId: String,
    val callerName: String,
    val callerFeeCallId: String
)

data class NearbyPeer(
    val id: String,
    val name: String,
    val feeCallId: String,
    val transport: String, // "BLE" or "WIFI_DIRECT"
    val rssiDbm: Int,
    val paired: Boolean = false,
    val hostAddress: String = "",
    val pairingCode: String = ""
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
