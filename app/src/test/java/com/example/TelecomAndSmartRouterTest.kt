package com.example

import com.example.calling.SmartCallDecision
import com.example.calling.SmartCallRouter
import com.example.model.CallMode
import com.example.model.NearbyPeer
import com.example.model.SubsidyConfig
import com.example.telecom.PstnInitiateRequest
import com.example.telecom.PstnInitiateResponse
import com.example.telecom.TelecomGatewayClient
import com.example.util.DialTargetKind
import com.example.util.PhoneFormatter
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelecomAndSmartRouterTest {

    private val fundedConfig = SubsidyConfig(
        pstnEnabled = true,
        internationalEnabled = true,
        dailyBudgetUsd = 50.0,
        dailySpentUsd = 5.0,
        monthlyBudgetUsd = 1000.0,
        monthlySpentUsd = 100.0,
        perUserDailyMinuteCap = 15L,
        activeProviderName = "Authorized FreeSWITCH Trunk",
        gatewayStatus = "ONLINE",
        fraudProtectionActive = true
    )

    private val nearbyPeer = NearbyPeer(
        id = "AA:BB:CC:DD:EE:FF",
        name = "Nearby Pixel",
        feeCallId = "FC-82749163",
        transport = "WIFI_DIRECT",
        rssiDbm = -52,
        hostAddress = "192.168.49.1"
    )

    // --- E.164 & Virtual ID Formatting ---

    @Test
    fun `parses bangladesh mobile and landline numbers to E164`() {
        val bdMobileIntl = PhoneFormatter.parseTarget("+8801711000000")
        assertTrue(bdMobileIntl.valid)
        assertEquals("+8801711000000", bdMobileIntl.normalized)
        assertEquals(DialTargetKind.BANGLADESH_PSTN, bdMobileIntl.targetKind)

        val bdMobileLocal = PhoneFormatter.parseTarget("01711000000")
        assertTrue(bdMobileLocal.valid)
        assertEquals("+8801711000000", bdMobileLocal.normalized)
        assertEquals(DialTargetKind.BANGLADESH_PSTN, bdMobileLocal.targetKind)

        val bdLandline = PhoneFormatter.parseTarget("+88029880000")
        assertTrue(bdLandline.valid)
        assertEquals("+88029880000", bdLandline.normalized)
        assertEquals(DialTargetKind.BANGLADESH_PSTN, bdLandline.targetKind)
    }

    @Test
    fun `parses international E164 numbers and rejects invalid inputs`() {
        val us = PhoneFormatter.parseTarget("+14155550100")
        assertTrue(us.valid)
        assertEquals(DialTargetKind.INTERNATIONAL_PSTN, us.targetKind)

        val uk = PhoneFormatter.parseTarget("+442079460958")
        assertTrue(uk.valid)
        assertEquals(DialTargetKind.INTERNATIONAL_PSTN, uk.targetKind)

        val badId = PhoneFormatter.parseTarget("FC-123")
        assertFalse(badId.valid)
        assertEquals(DialTargetKind.INVALID, badId.targetKind)

        val blank = PhoneFormatter.parseTarget("   ")
        assertFalse(blank.valid)
        assertEquals(DialTargetKind.INVALID, blank.targetKind)

        val shortBd = PhoneFormatter.parseTarget("+8801711")
        assertFalse(shortBd.valid)
        assertEquals(DialTargetKind.INVALID, shortBd.targetKind)
    }

    @Test
    fun `generates unique valid FC-XXXXXXXX random virtual IDs without collisions`() {
        val generated = mutableSetOf<String>()
        repeat(500) {
            val id = PhoneFormatter.generateRandomFeeCallId()
            assertTrue("Invalid format: $id", PhoneFormatter.isValidFeeCallId(id))
            generated.add(id)
        }
        assertEquals("Expected zero collisions in 500 random 8-digit IDs", 500, generated.size)
    }

    @Test
    fun `masks real phone numbers while keeping virtual IDs visible`() {
        assertEquals("FC-82749163", PhoneFormatter.maskNumberForPrivacy("FC-82749163"))
        assertEquals("+880••••000", PhoneFormatter.maskNumberForPrivacy("+8801711000000"))
    }

    // --- Smart Calling System Router ---

    @Test
    fun `routes Fee Call ID to WebRTC when internet is available`() {
        val decision = SmartCallRouter.decide(
            rawTarget = "FC-82749163",
            internetAvailable = true,
            nearbyPeers = emptyList(),
            gatewayConfigured = false,
            subsidy = SubsidyConfig()
        )
        assertTrue(decision is SmartCallDecision.UseWebRtc)
        assertEquals("FC-82749163", (decision as SmartCallDecision.UseWebRtc).normalizedFeeCallId)
    }

    @Test
    fun `routes Fee Call ID to offline nearby peer when internet is unavailable`() {
        val decision = SmartCallRouter.decide(
            rawTarget = "fc-82749163",
            internetAvailable = false,
            nearbyPeers = listOf(nearbyPeer),
            gatewayConfigured = true,
            subsidy = fundedConfig
        )
        assertTrue(decision is SmartCallDecision.UseOfflineNearby)
        assertEquals(nearbyPeer.id, (decision as SmartCallDecision.UseOfflineNearby).peer.id)
    }

    @Test
    fun `returns unavailable when offline and no matching nearby peer exists`() {
        val decision = SmartCallRouter.decide(
            rawTarget = "FC-99998888",
            internetAvailable = false,
            nearbyPeers = listOf(nearbyPeer),
            gatewayConfigured = true,
            subsidy = fundedConfig
        )
        assertTrue(decision is SmartCallDecision.Unavailable)
        assertEquals(CallMode.OFFLINE_NEARBY, (decision as SmartCallDecision.Unavailable).mode)
    }

    @Test
    fun `routes BD and international numbers to PSTN gateway only when configured and funded`() {
        val bdOk = SmartCallRouter.decide(
            rawTarget = "+8801711000000",
            internetAvailable = true,
            nearbyPeers = emptyList(),
            gatewayConfigured = true,
            subsidy = fundedConfig
        )
        assertTrue(bdOk is SmartCallDecision.UsePstnGateway)
        assertEquals(CallMode.PSTN_LOCAL, (bdOk as SmartCallDecision.UsePstnGateway).mode)

        val intlOk = SmartCallRouter.decide(
            rawTarget = "+14155550100",
            internetAvailable = true,
            nearbyPeers = emptyList(),
            gatewayConfigured = true,
            subsidy = fundedConfig
        )
        assertTrue(intlOk is SmartCallDecision.UsePstnGateway)
        assertEquals(CallMode.PSTN_INTERNATIONAL, (intlOk as SmartCallDecision.UsePstnGateway).mode)
    }

    @Test
    fun `honestly blocks PSTN calls when gateway unconfigured, budget depleted, or international disabled`() {
        val noGateway = SmartCallRouter.decide(
            rawTarget = "+8801711000000",
            internetAvailable = true,
            nearbyPeers = emptyList(),
            gatewayConfigured = false,
            subsidy = fundedConfig
        )
        assertTrue(noGateway is SmartCallDecision.Unavailable)

        val depleted = SmartCallRouter.decide(
            rawTarget = "+8801711000000",
            internetAvailable = true,
            nearbyPeers = emptyList(),
            gatewayConfigured = true,
            subsidy = fundedConfig.copy(dailySpentUsd = 50.0)
        )
        assertTrue(depleted is SmartCallDecision.Unavailable)

        val intlPaused = SmartCallRouter.decide(
            rawTarget = "+442079460958",
            internetAvailable = true,
            nearbyPeers = emptyList(),
            gatewayConfigured = true,
            subsidy = fundedConfig.copy(internationalEnabled = false)
        )
        assertTrue(intlPaused is SmartCallDecision.Unavailable)

        val offlinePstn = SmartCallRouter.decide(
            rawTarget = "+8801711000000",
            internetAvailable = false,
            nearbyPeers = emptyList(),
            gatewayConfigured = true,
            subsidy = fundedConfig
        )
        assertTrue(offlinePstn is SmartCallDecision.Unavailable)
    }

    // --- Telecom Gateway Client & Moshi Serialization ---

    @Test
    fun `telecom gateway rejects blank or insecure http urls and fails honestly`() = runTest {
        val blankClient = TelecomGatewayClient("")
        assertFalse(blankClient.isConfigured)

        val insecureClient = TelecomGatewayClient("http://insecure-gateway.example.com")
        assertFalse(insecureClient.isConfigured)

        val secureClient = TelecomGatewayClient("https://sip-gateway.example.com")
        assertTrue(secureClient.isConfigured)

        val res = blankClient.requestSubsidizedPstnCall(
            firebaseIdToken = "token",
            request = PstnInitiateRequest("FC-12345678", "+8801711000000", "BANGLADESH_LOCAL")
        )
        assertTrue(res.isFailure)
    }

    @Test
    fun `moshi round-trips PSTN request and all gateway status responses`() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val reqAdapter = moshi.adapter(PstnInitiateRequest::class.java)
        val respAdapter = moshi.adapter(PstnInitiateResponse::class.java)

        val req = PstnInitiateRequest(
            callerFeeCallId = "FC-82749163",
            destinationE164 = "+8801711000000",
            regionType = "BANGLADESH_LOCAL",
            verifiedCallerId = "+8809612000000"
        )
        val decodedReq = reqAdapter.fromJson(reqAdapter.toJson(req))
        assertEquals(req, decodedReq)

        val statuses = listOf("INITIATED", "BUSY", "REJECTED", "UNREACHABLE", "SUBSIDY_DEPLETED", "UNAVAILABLE")
        statuses.forEach { st ->
            val resp = PstnInitiateResponse(
                callSid = "sid-$st",
                status = st,
                sipProvider = "FreeSWITCH-BD",
                estimatedRatePerMinuteUsd = 0.015,
                message = "Status $st"
            )
            val decoded = respAdapter.fromJson(respAdapter.toJson(resp))
            assertNotNull(decoded)
            assertEquals(st, decoded?.status)
            assertEquals(resp.callSid, decoded?.callSid)
        }
    }
}
