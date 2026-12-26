package com.example.calling

import com.example.model.CallMode
import com.example.model.NearbyPeer
import com.example.model.SubsidyConfig
import com.example.util.CountryDialCode
import com.example.util.DialTargetKind
import com.example.util.PhoneFormatter

sealed interface SmartCallDecision {
    data class UseWebRtc(val normalizedFeeCallId: String, val reason: String) : SmartCallDecision
    data class UseOfflineNearby(val peer: NearbyPeer, val reason: String) : SmartCallDecision
    data class UsePstnGateway(
        val normalizedE164: String,
        val mode: CallMode,
        val countryName: String,
        val reason: String
    ) : SmartCallDecision
    data class Unavailable(
        val target: String,
        val mode: CallMode,
        val reason: String
    ) : SmartCallDecision
}

/**
 * Deterministic Smart Calling System selector:
 * 1. Regular telephone numbers -> Authorized SIP/PSTN gateway (only if gateway + subsidy funding are ready).
 * 2. Fee Call IDs with internet -> Real-time WebRTC App-to-App signaling.
 * 3. Fee Call IDs without internet -> Offline Nearby Calling (BLE / Wi-Fi Direct) if a compatible peer is nearby.
 */
object SmartCallRouter {
    fun decide(
        rawTarget: String,
        internetAvailable: Boolean,
        nearbyPeers: List<NearbyPeer>,
        gatewayConfigured: Boolean,
        subsidy: SubsidyConfig,
        defaultCountry: CountryDialCode = PhoneFormatter.supportedCountries.first()
    ): SmartCallDecision {
        val parsed = PhoneFormatter.parseTarget(rawTarget, defaultCountry)
        if (!parsed.valid) {
            return SmartCallDecision.Unavailable(
                target = rawTarget.trim(),
                mode = CallMode.APP_TO_APP,
                reason = parsed.message
            )
        }

        return when (parsed.targetKind) {
            DialTargetKind.FEE_CALL_ID -> {
                if (internetAvailable) {
                    SmartCallDecision.UseWebRtc(
                        normalizedFeeCallId = parsed.normalized,
                        reason = "Internet available · Routing via encrypted WebRTC signaling"
                    )
                } else {
                    val matchingPeer = nearbyPeers.firstOrNull {
                        it.feeCallId.equals(parsed.normalized, ignoreCase = true)
                    }
                    if (matchingPeer != null) {
                        SmartCallDecision.UseOfflineNearby(
                            peer = matchingPeer,
                            reason = "Offline mode · Compatible peer detected over ${matchingPeer.transport}"
                        )
                    } else {
                        SmartCallDecision.Unavailable(
                            target = parsed.normalized,
                            mode = CallMode.OFFLINE_NEARBY,
                            reason = "No internet connection and ${parsed.normalized} is not detected nearby. Open Offline Nearby Calling to scan local devices."
                        )
                    }
                }
            }
            DialTargetKind.BANGLADESH_PSTN, DialTargetKind.INTERNATIONAL_PSTN -> {
                val isIntl = parsed.targetKind == DialTargetKind.INTERNATIONAL_PSTN
                val mode = if (isIntl) CallMode.PSTN_INTERNATIONAL else CallMode.PSTN_LOCAL
                when {
                    !internetAvailable -> SmartCallDecision.Unavailable(
                        target = parsed.normalized,
                        mode = mode,
                        reason = "Internet is required to reach the authorized SIP/PSTN gateway."
                    )
                    !gatewayConfigured -> SmartCallDecision.Unavailable(
                        target = parsed.normalized,
                        mode = mode,
                        reason = "No authorized SIP trunk / FreeSWITCH gateway is configured. External PSTN calling is unavailable."
                    )
                    !subsidy.pstnEnabled -> SmartCallDecision.Unavailable(
                        target = parsed.normalized,
                        mode = mode,
                        reason = "PSTN calling is currently paused by the platform administrator."
                    )
                    isIntl && !subsidy.internationalEnabled -> SmartCallDecision.Unavailable(
                        target = parsed.normalized,
                        mode = mode,
                        reason = "International subsidized PSTN calling is currently paused."
                    )
                    !subsidy.isFundingAvailable -> SmartCallDecision.Unavailable(
                        target = parsed.normalized,
                        mode = mode,
                        reason = "Sponsor subsidy budget is depleted. External PSTN calls pause automatically so users never get charged."
                    )
                    else -> SmartCallDecision.UsePstnGateway(
                        normalizedE164 = parsed.normalized,
                        mode = mode,
                        countryName = parsed.countryName,
                        reason = "Authorized SIP trunk funded · \$0.00 to caller"
                    )
                }
            }
            DialTargetKind.INVALID -> SmartCallDecision.Unavailable(
                target = rawTarget.trim(),
                mode = CallMode.APP_TO_APP,
                reason = parsed.message
            )
        }
    }
}
