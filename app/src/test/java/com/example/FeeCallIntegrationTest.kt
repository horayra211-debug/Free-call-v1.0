package com.example

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.example.calling.ActiveCallService
import com.example.calling.CallAudioManager
import com.example.calling.NearbyMeshEngine
import com.example.model.CallSession
import com.example.model.IceCandidatePayload
import com.example.model.NearbyPeer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeeCallIntegrationTest {

    @Test
    fun `active call service creates ongoing channel and stops cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = Robolectric.buildService(ActiveCallService::class.java).create()
        val service = controller.get()

        val startIntent = Intent(context, ActiveCallService::class.java).apply {
            action = ActiveCallService.ACTION_START
            putExtra(ActiveCallService.EXTRA_PEER_NAME, "Amina Rahman")
            putExtra(ActiveCallService.EXTRA_MODE_LABEL, "App-to-App HD")
        }
        service.onStartCommand(startIntent, 0, 1)

        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            assertNotNull(nm.getNotificationChannel(ActiveCallService.CHANNEL_ID))
        }

        val stopIntent = Intent(context, ActiveCallService::class.java).apply {
            action = ActiveCallService.ACTION_STOP
        }
        service.onStartCommand(stopIntent, 0, 2)
        assertTrue(shadowOf(service).isStoppedBySelf)
        controller.destroy()
    }

    @Test
    fun `call audio manager creates incoming and missed call channels and inspects network safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audioManager = CallAudioManager(context)

        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            assertNotNull(nm.getNotificationChannel("feecall_voice_calls"))
            assertNotNull(nm.getNotificationChannel("feecall_missed_calls"))
        }

        val snapshot = audioManager.inspectNetworkQuality()
        assertNotNull(snapshot.transportLabel)
        assertNotNull(snapshot.qualityLabel)

        audioManager.applyVoiceCallAudioMode(true)
        audioManager.setMicrophoneMuted(true)
        audioManager.setSpeakerphone(true)
        audioManager.applyVoiceCallAudioMode(false)
        audioManager.clearCallNotification()
    }

    @Test
    fun `nearby mesh engine stops discovery and disconnects cleanly without hardware`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = NearbyMeshEngine(context)

        val blePeer = NearbyPeer(
            id = "00:11:22:33:44:55",
            name = "Test BLE Peer",
            feeCallId = "FC-11223344",
            transport = "BLE",
            rssiDbm = -64,
            hostAddress = ""
        )
        var callbackOk = false
        var callbackMsg = ""
        engine.connectWifiDirectPeer(blePeer) { ok, msg, _ ->
            callbackOk = ok
            callbackMsg = msg
        }
        assertTrue(callbackOk)
        assertTrue(callbackMsg.isNotBlank())

        engine.stopDiscovery()
        engine.disconnectAll()
        assertFalse(engine.isScanning.value)
        assertFalse(engine.isAdvertising.value)
    }

    @Test
    fun `firestore signaling models support no-arg deserialization safely`() {
        val session = CallSession()
        assertEquals("APP_TO_APP", session.callMode)
        assertEquals("RINGING", session.status)

        val candidate = IceCandidatePayload()
        assertEquals("0", candidate.sdpMid)
        assertEquals(0L, candidate.sdpMLineIndex)
        assertEquals("", candidate.candidate)
    }

    @Test
    fun `manifest declares ActiveCallService with microphone foreground service type`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Free Call", context.getString(R.string.app_name))

        val serviceInfo = context.packageManager.getServiceInfo(
            android.content.ComponentName(context, ActiveCallService::class.java),
            0
        )
        assertNotNull(serviceInfo)
        assertFalse(serviceInfo.exported)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE, serviceInfo.foregroundServiceType)
        }
    }
}
