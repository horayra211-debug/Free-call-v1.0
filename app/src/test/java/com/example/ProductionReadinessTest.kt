package com.example

import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.calling.FcmCallEvent
import com.example.calling.FeeCallMessagingService
import com.example.calling.IceServerConfig
import com.example.calling.IceServerSpec
import com.example.telecom.DeviceTokenRequest
import com.example.telecom.IceServerDto
import com.example.telecom.IceServersResponse
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProductionReadinessTest {

    // --- STUN / TURN Configuration ---

    @Test
    fun `validates stun and turn uris strictly and rejects insecure or malformed values`() {
        assertTrue(IceServerConfig.isValidIceUri("stun:stun.l.google.com:19302"))
        assertTrue(IceServerConfig.isValidIceUri("stuns:stun.example.com:5349"))
        assertTrue(IceServerConfig.isValidIceUri("turn:turn.example.com:3478?transport=udp"))
        assertTrue(IceServerConfig.isValidIceUri("turns:turn.example.com:5349?transport=tcp"))

        assertFalse(IceServerConfig.isValidIceUri(""))
        assertFalse(IceServerConfig.isValidIceUri("http://turn.example.com:3478"))
        assertFalse(IceServerConfig.isValidIceUri("stun://stun.example.com:19302"))
        assertFalse(IceServerConfig.isValidIceUri("stun:"))
        assertFalse(IceServerConfig.isValidIceUri("turn:turn.example.com:99999"))
        assertFalse(IceServerConfig.isValidIceUri("turn:bad host:3478"))
    }

    @Test
    fun `builds public stun fallback when no turn server is configured`() {
        val summary = IceServerConfig.buildSummary(configuredCsv = "")
        assertEquals("PUBLIC_STUN_ONLY", summary.source)
        assertTrue(summary.stunCount >= 2)
        assertEquals(0, summary.turnCount)
        assertFalse(summary.tlsTurnConfigured)
        assertTrue(summary.diagnosticMessage.contains("TURN", ignoreCase = true))
    }

    @Test
    fun `prefers dynamic backend tls turn credentials and keeps stun fallbacks`() {
        val dynamic = listOf(
            IceServerSpec(
                urls = listOf("turns:turn.feecall.example:5349?transport=tcp"),
                username = "1790000000:uid_1",
                credential = "ephemeral-hmac-token"
            )
        )
        val summary = IceServerConfig.buildSummary(
            configuredCsv = "stun:custom.stun.example:3478,http://bad.invalid",
            dynamicTurnServers = dynamic
        )
        assertEquals("DYNAMIC_BACKEND_TURN", summary.source)
        assertTrue(summary.tlsTurnConfigured)
        assertEquals(1, summary.turnCount)
        assertTrue(summary.stunCount >= 3)
        assertTrue(summary.servers.first().username.isNotBlank())
    }

    @Test
    fun `moshi round-trips ice servers and device token payloads`() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val iceAdapter = moshi.adapter(IceServersResponse::class.java)
        val iceResp = IceServersResponse(
            iceServers = listOf(
                IceServerDto(
                    urls = listOf("turns:turn.example.com:5349?transport=tcp"),
                    username = "1790000000:user",
                    credential = "secret-hmac"
                )
            ),
            ttlSeconds = 3600
        )
        val decodedIce = iceAdapter.fromJson(iceAdapter.toJson(iceResp))
        assertEquals(iceResp, decodedIce)

        val tokenAdapter = moshi.adapter(DeviceTokenRequest::class.java)
        val req = DeviceTokenRequest(fcmToken = "sample-fcm-token-1234567890", platform = "android")
        assertEquals(req, tokenAdapter.fromJson(tokenAdapter.toJson(req)))
    }

    // --- Firebase Cloud Messaging Data Payload Parsing & Manifest ---

    @Test
    fun `parses fcm incoming, missed, cancelled, and malformed call events`() {
        val incoming = FeeCallMessagingService.parseDataPayload(
            mapOf(
                "type" to "incoming_call",
                "sessionId" to "call_42",
                "callerName" to "Karim Ahmed",
                "callerFeeCallId" to "FC-82749163"
            )
        )
        assertTrue(incoming is FcmCallEvent.IncomingCall)
        assertEquals("call_42", (incoming as FcmCallEvent.IncomingCall).sessionId)
        assertEquals("FC-82749163", incoming.callerFeeCallId)

        val missingSession = FeeCallMessagingService.parseDataPayload(
            mapOf("type" to "incoming_call", "callerName" to "Ghost")
        )
        assertTrue(missingSession is FcmCallEvent.Ignored)

        val missed = FeeCallMessagingService.parseDataPayload(
            mapOf(
                "type" to "missed_call",
                "callerName" to "Nadia",
                "callerFeeCallId" to "FC-39472851"
            )
        )
        assertTrue(missed is FcmCallEvent.MissedCall)
        assertEquals("FC-39472851", (missed as FcmCallEvent.MissedCall).callerTarget)

        val cancelled = FeeCallMessagingService.parseDataPayload(
            mapOf("type" to "call_cancelled", "sessionId" to "call_42")
        )
        assertTrue(cancelled is FcmCallEvent.CancelCall)

        val unknown = FeeCallMessagingService.parseDataPayload(mapOf("type" to "ping"))
        assertTrue(unknown is FcmCallEvent.Ignored)
    }

    @Test
    fun `manifest registers FeeCallMessagingService as non-exported messaging service`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getServiceInfo(
            ComponentName(context, FeeCallMessagingService::class.java),
            0
        )
        assertNotNull(info)
        assertFalse(info.exported)
    }

    @Test
    fun `auth helper resolves default web client id safely without hardcoding`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        val clientId = com.example.auth.resolveDefaultWebClientId(context)
        if (resId != 0) {
            assertEquals(context.getString(resId).trim(), clientId)
            assertTrue(clientId.isNotBlank())
        } else {
            assertEquals("", clientId)
        }
    }
}
