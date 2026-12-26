package com.example

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.example.auth.attemptAutoSignIn
import com.example.auth.getFirebaseAuthOrNull
import com.example.auth.isFirebaseAvailable
import com.example.auth.onGoogleSignInClicked
import com.example.auth.performSignOut
import com.example.calling.ActiveCallService
import com.example.calling.CallAudioManager
import com.example.calling.FeeCallMessagingService
import com.example.calling.NearbyMeshEngine
import com.example.data.ThemePreferences
import com.example.telecom.TelecomGatewayClient
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies cold startup, Android 12 (API 31) manifest compatibility,
 * and graceful degradation when Firebase (google-services.json), network,
 * Credential Manager, or the optional telecom gateway are unavailable.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class StartupCompatibilityTest {

    @Test
    fun `running on Android 12 API 31`() {
        assertEquals(Build.VERSION_CODES.S, Build.VERSION.SDK_INT)
    }

    @Test
    fun `firebase availability check never throws when unconfigured`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val available = isFirebaseAvailable(context)
        if (!available) {
            assertNull("Expected null FirebaseAuth when FirebaseApp is unavailable", getFirebaseAuthOrNull(context))
        } else {
            assertNotNull("Expected non-null FirebaseAuth when FirebaseApp is initialized", getFirebaseAuthOrNull(context))
        }
    }

    @Test
    fun `uninitialized firebase does not crash auto sign in or manual sign in`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Ensure clean state without FirebaseApp if none exists in CI builds
        FirebaseApp.getApps(context).forEach { runCatching { it.delete() } }

        val scope = CoroutineScope(Dispatchers.Unconfined)
        var unauthenticatedCalled = false
        attemptAutoSignIn(
            context = context,
            credentialManager = null,
            scope = scope,
            onAuthSuccess = { },
            onUnauthenticated = { unauthenticatedCalled = true }
        )
        assertTrue("attemptAutoSignIn should safely fall through to onUnauthenticated", unauthenticatedCalled)

        var errorMessage: String? = null
        onGoogleSignInClicked(
            context = context,
            credentialManager = null,
            scope = scope,
            onAuthSuccess = { },
            onAuthError = { errorMessage = it }
        )
        assertNotNull("onGoogleSignInClicked should report a clear error instead of crashing", errorMessage)

        var signOutCompleted = false
        performSignOut(
            credentialManager = null,
            scope = scope,
            onComplete = { signOutCompleted = true }
        )
        assertTrue("performSignOut should complete gracefully without FirebaseApp", signOutCompleted)
    }

    @Test
    fun `MainActivity launches cleanly on Android 12 without crashing`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
        assertFalse("Activity should remain open after onCreate/onResume", activity.isFinishing)
        controller.pause().stop().destroy()
    }

    @Test
    fun `Android 12 manifest exported flags and microphone foreground service are valid`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager

        val mainActivity = pm.getActivityInfo(
            ComponentName(context, MainActivity::class.java),
            PackageManager.GET_META_DATA
        )
        assertTrue("MainActivity must be exported on Android 12+", mainActivity.exported)

        val callService = pm.getServiceInfo(
            ComponentName(context, ActiveCallService::class.java),
            PackageManager.GET_META_DATA
        )
        assertFalse("ActiveCallService must not be exported", callService.exported)
        assertTrue(
            "ActiveCallService must declare FOREGROUND_SERVICE_TYPE_MICROPHONE",
            (callService.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) != 0
        )

        val fcmService = pm.getServiceInfo(
            ComponentName(context, FeeCallMessagingService::class.java),
            PackageManager.GET_META_DATA
        )
        assertFalse("FeeCallMessagingService must not be exported", fcmService.exported)
    }

    @Test
    fun `offline helpers initialize cleanly without internet or telecom gateway`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ThemePreferences(context)
        assertEquals("DARK", prefs.themeMode.first())
        assertFalse(prefs.hasSeenWelcome.first())

        val audioManager = CallAudioManager(context)
        assertNotNull(audioManager.inspectNetworkQuality())

        val nearbyEngine = NearbyMeshEngine(context)
        assertNotNull(nearbyEngine.statusText.value)

        val gateway = TelecomGatewayClient("")
        assertFalse("Empty optional telecom gateway URL should mark service unconfigured", gateway.isConfigured)
    }
}
