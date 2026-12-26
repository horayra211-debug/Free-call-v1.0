package com.example.calling

import java.net.URI

data class IceServerSpec(
    val urls: List<String>,
    val username: String = "",
    val credential: String = "",
    val isTurn: Boolean = false,
    val isTls: Boolean = false
)

data class IceServerSummary(
    val servers: List<IceServerSpec>,
    val stunCount: Int,
    val turnCount: Int,
    val tlsTurnConfigured: Boolean,
    val source: String,
    val diagnosticMessage: String
)

/**
 * Production-ready WebRTC STUN/TURN configuration & validator.
 *
 * Security rule: NEVER embed static long-lived TURN passwords in the Android APK.
 * Configure public STUN fallbacks directly, optional STUN/TURN endpoints via
 * BuildConfig.STUN_TURN_URLS (or CI secrets), and fetch short-lived HMAC TURN
 * credentials dynamically from the owner backend (`GET /v1/ice-servers`).
 */
object IceServerConfig {
    val defaultStunUrls: List<String> = listOf(
        "stun:stun.l.google.com:19302",
        "stun:stun1.l.google.com:19302"
    )

    private val allowedSchemes = setOf("stun", "stuns", "turn", "turns")

    fun isValidIceUri(rawUri: String): Boolean {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty() || trimmed.contains(" ")) return false
        val colonIdx = trimmed.indexOf(':')
        if (colonIdx <= 0) return false
        val scheme = trimmed.substring(0, colonIdx).lowercase()
        if (scheme !in allowedSchemes) return false
        // Reject scheme-only or malformed authority such as "stun:" or "turn://:3478"
        val afterScheme = trimmed.substring(colonIdx + 1)
        if (afterScheme.startsWith("//")) return false
        val hostPart = afterScheme.substringBefore('?').substringBefore(':')
        if (hostPart.isBlank()) return false
        return try {
            val portStr = afterScheme.substringBefore('?').substringAfter(':', "")
            val portOk = portStr.isEmpty() || (portStr.toIntOrNull()?.let { it in 1..65535 } == true)
            portOk && URI("https://$hostPart").host?.isNotBlank() == true
        } catch (_: Exception) {
            false
        }
    }

    fun parseConfiguredUrls(rawCsv: String): List<String> {
        if (rawCsv.isBlank()) return emptyList()
        return rawCsv.split(',', ';', '\n')
            .map { it.trim() }
            .filter { isValidIceUri(it) }
            .distinct()
    }

    fun buildSummary(
        configuredCsv: String = "",
        dynamicTurnServers: List<IceServerSpec> = emptyList()
    ): IceServerSummary {
        val result = mutableListOf<IceServerSpec>()
        val seenUrls = mutableSetOf<String>()

        // 1. Dynamic ephemeral TURN/STUN servers from authenticated backend (highest priority)
        var hasDynamicTurn = false
        dynamicTurnServers.forEach { spec ->
            val validUrls = spec.urls.filter { isValidIceUri(it) }.distinct()
            if (validUrls.isNotEmpty()) {
                val hasTurn = validUrls.any { it.startsWith("turn:", true) || it.startsWith("turns:", true) }
                val hasTls = validUrls.any { it.startsWith("turns:", true) || it.startsWith("stuns:", true) }
                if (hasTurn) hasDynamicTurn = true
                result.add(spec.copy(urls = validUrls, isTurn = hasTurn, isTls = hasTls))
                seenUrls.addAll(validUrls)
            }
        }

        // 2. Optional static build-time endpoints (STUN or TURN URLs without embedded passwords)
        parseConfiguredUrls(configuredCsv).forEach { url ->
            if (url !in seenUrls) {
                val isTurn = url.startsWith("turn:", true) || url.startsWith("turns:", true)
                val isTls = url.startsWith("turns:", true) || url.startsWith("stuns:", true)
                result.add(IceServerSpec(urls = listOf(url), isTurn = isTurn, isTls = isTls))
                seenUrls.add(url)
            }
        }

        // 3. Always ensure baseline STUN servers exist for peer reflexive discovery
        val fallbackUrls = defaultStunUrls.filter { it !in seenUrls }
        if (fallbackUrls.isNotEmpty()) {
            result.add(IceServerSpec(urls = fallbackUrls, isTurn = false, isTls = false))
            seenUrls.addAll(fallbackUrls)
        }

        val stunCount = result.sumOf { spec -> spec.urls.count { it.startsWith("stun", true) } }
        val turnCount = result.sumOf { spec -> spec.urls.count { it.startsWith("turn", true) } }
        val tlsTurn = result.any { spec -> spec.urls.any { it.startsWith("turns:", true) } }

        val source = when {
            hasDynamicTurn -> "DYNAMIC_BACKEND_TURN"
            turnCount > 0 -> "STATIC_BUILD_CONFIG"
            else -> "PUBLIC_STUN_ONLY"
        }

        val diagnostic = when {
            tlsTurn -> "TLS TURN relay active ($turnCount TURN, $stunCount STUN)"
            turnCount > 0 -> "TURN relay configured without TLS (prefer turns:// for production)"
            else -> "STUN-only mode ($stunCount STUN). Configure coturn/TURN server for strict carrier NAT calls."
        }

        return IceServerSummary(
            servers = result,
            stunCount = stunCount,
            turnCount = turnCount,
            tlsTurnConfigured = tlsTurn,
            source = source,
            diagnosticMessage = diagnostic
        )
    }
}
