package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.getFirebaseAuthOrNull
import com.example.auth.getFirebaseFirestoreOrNull
import com.example.auth.isFirebaseAvailable
import com.example.auth.performSignOut
import com.example.calling.CallAudioManager
import com.example.calling.NearbyMeshEngine
import com.example.data.FeeCallRepository
import com.example.data.ThemePreferences
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.telecom.TelecomGatewayClient
import com.example.ui.components.DockNavItem
import com.example.ui.components.FloatingGlassBottomDock
import com.example.ui.components.GlassCard
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.screens.AdminSubsidyDashboardScreen
import com.example.ui.screens.AppToAppCallingScreen
import com.example.ui.screens.AppToPhoneCallingScreen
import com.example.ui.screens.AuthLoginScreen
import com.example.ui.screens.CallOverlayScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.FeeCallIdGenerationScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.OfflineNearbyCallingScreen
import com.example.ui.screens.PrivacySecurityScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RecentCallsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmartDialerScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.FeeCallTheme
import com.example.ui.theme.LocalGlassPalette
import com.example.util.PhoneFormatter
import com.example.viewmodel.FeeCallViewModel
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private const val ROUTE_HOME = "home"
private const val ROUTE_DIALER = "dialer"
private const val ROUTE_CONTACTS = "contacts"
private const val ROUTE_RECENTS = "recents"
private const val ROUTE_PROFILE = "profile"
private const val ROUTE_APP_TO_APP = "app_to_app"
private const val ROUTE_APP_TO_PHONE = "app_to_phone"
private const val ROUTE_NEARBY = "nearby"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_PRIVACY = "privacy"
private const val ROUTE_ADMIN = "admin"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FeeCallRootApp()
        }
    }
}

private fun resolveTelecomGatewayUrl(): String {
    return try {
        val field = BuildConfig::class.java.fields.firstOrNull { it.name == "TELECOM_GATEWAY_URL" }
        (field?.get(null) as? String)?.trim() ?: ""
    } catch (_: Exception) {
        ""
    }
}

@Composable
private fun FeeCallRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themePrefs = remember(context) { ThemePreferences(context) }
    val themeMode by themePrefs.themeMode.collectAsStateWithLifecycle(initialValue = "DARK")
    val hasSeenWelcome by themePrefs.hasSeenWelcome.collectAsStateWithLifecycle(initialValue = false)

    val firebaseReady = remember(context) { isFirebaseAvailable(context) }
    val auth = remember(firebaseReady) { if (firebaseReady) getFirebaseAuthOrNull(context) else null }
    val authStateFlow = remember(auth) { auth?.authStateFlow() ?: flowOf<FirebaseUser?>(null) }
    val currentUser by authStateFlow.collectAsStateWithLifecycle(initialValue = auth?.currentUser)
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }

    var showSplash by remember { mutableStateOf(true) }
    var welcomeCompleted by remember { mutableStateOf(false) }
    var showOfflineNearby by remember { mutableStateOf(false) }

    LaunchedEffect(auth) {
        delay(1000L)
        if (auth == null) {
            showSplash = false
        } else if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { showSplash = false },
                onUnauthenticated = { showSplash = false }
            )
        } else {
            showSplash = false
        }
    }

    FeeCallTheme(themeMode = themeMode) {
        when {
            showSplash -> SplashScreen()
            showOfflineNearby -> StandaloneOfflineNearbyHost(
                onBack = { showOfflineNearby = false }
            )
            currentUser == null -> {
                if (!hasSeenWelcome && !welcomeCompleted) {
                    WelcomeScreen(
                        onContinue = {
                            welcomeCompleted = true
                            scope.launch { themePrefs.markWelcomeSeen() }
                        }
                    )
                } else {
                    AuthLoginScreen(
                        onAuthSuccess = { },
                        firebaseConfigured = auth != null,
                        onOpenOfflineNearby = { showOfflineNearby = true }
                    )
                }
            }
            else -> {
                val uid = currentUser?.uid.orEmpty()
                key(uid) {
                    AuthenticatedFeeCallShell(
                        currentUserId = uid,
                        themeMode = themeMode,
                        onSelectTheme = { mode ->
                            scope.launch { themePrefs.setThemeMode(mode) }
                        },
                        onSignOut = {
                            performSignOut(credentialManager, scope)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StandaloneOfflineNearbyHost(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nearbyEngine = remember(context) { NearbyMeshEngine(context) }
    val localFeeCallId = remember { PhoneFormatter.generateRandomFeeCallId() }
    val isScanning by nearbyEngine.isScanning.collectAsStateWithLifecycle()
    val isAdvertising by nearbyEngine.isAdvertising.collectAsStateWithLifecycle()
    val statusText by nearbyEngine.statusText.collectAsStateWithLifecycle()
    val peers by nearbyEngine.discoveredPeers.collectAsStateWithLifecycle()

    LiquidGlassBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter
        ) {
            OfflineNearbyCallingScreen(
                localFeeCallId = localFeeCallId,
                isScanning = isScanning,
                isAdvertising = isAdvertising,
                statusText = statusText,
                peers = peers,
                onStartScan = { nearbyEngine.startDiscovery(localFeeCallId) },
                onStopScan = { nearbyEngine.stopDiscovery() },
                onToggleBeacon = { enable -> nearbyEngine.toggleAdvertising(localFeeCallId, enable) },
                onCallPeer = { peer ->
                    if (peer.hostAddress.isNotBlank()) {
                        nearbyEngine.startLocalP2pAudio(scope, peer.hostAddress)
                    } else {
                        nearbyEngine.connectWifiDirectPeer(peer) { success, _, hostIp ->
                            if (success && hostIp.isNotBlank()) {
                                nearbyEngine.startLocalP2pAudio(scope, hostIp)
                            }
                        }
                    }
                },
                onBack = {
                    nearbyEngine.disconnectAll()
                    onBack()
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedFeeCallShell(
    currentUserId: String,
    themeMode: String,
    onSelectTheme: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val db = remember(context) { getFirebaseFirestoreOrNull(context) }
    if (db == null) {
        val palette = LocalGlassPalette.current
        LiquidGlassBackdrop {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                GlassCard(elevated = true, contentPadding = 24.dp) {
                    Text(
                        text = "Cloud database is unavailable in this build. Please verify Firebase configuration (google-services.json and firestore_database_id).",
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.mutedText,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        return
    }

    val vm: FeeCallViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val repo = FeeCallRepository(db)
                val audioManager = CallAudioManager(app)
                val nearbyEngine = NearbyMeshEngine(app)
                val gateway = TelecomGatewayClient(resolveTelecomGatewayUrl())
                FeeCallViewModel(repo, audioManager, nearbyEngine, gateway, currentUserId)
            }
        }
    )

    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val contactsState by vm.contactsState.collectAsStateWithLifecycle()
    val callLogsState by vm.callLogsState.collectAsStateWithLifecycle()
    val blockedState by vm.blockedUsersState.collectAsStateWithLifecycle()
    val mySpamReports by vm.mySpamReports.collectAsStateWithLifecycle()
    val subsidy by vm.subsidyConfig.collectAsStateWithLifecycle()
    val activeCall by vm.activeCall.collectAsStateWithLifecycle()
    val networkQuality by vm.networkQuality.collectAsStateWithLifecycle()
    val isAdmin by vm.isAdmin.collectAsStateWithLifecycle()
    val candidateId by vm.generatedIdCandidate.collectAsStateWithLifecycle()
    val isClaimingId by vm.isClaimingId.collectAsStateWithLifecycle()
    val feedback by vm.feedbackMessage.collectAsStateWithLifecycle()
    val lookupResult by vm.lookupResult.collectAsStateWithLifecycle()
    val lookupStatus by vm.lookupStatus.collectAsStateWithLifecycle()

    val nearbyScanning by vm.nearbyEngine.isScanning.collectAsStateWithLifecycle()
    val nearbyAdvertising by vm.nearbyEngine.isAdvertising.collectAsStateWithLifecycle()
    val nearbyStatus by vm.nearbyEngine.statusText.collectAsStateWithLifecycle()
    val nearbyPeers by vm.nearbyEngine.discoveredPeers.collectAsStateWithLifecycle()

    val adminUsers by vm.adminUsers.collectAsStateWithLifecycle()
    val adminSponsors by vm.adminSponsors.collectAsStateWithLifecycle()
    val adminProviders by vm.adminProviders.collectAsStateWithLifecycle()
    val adminSpamReports by vm.adminSpamReports.collectAsStateWithLifecycle()

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()
    var pendingCallAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingCallAction
        pendingCallAction = null
        if (granted) {
            action?.invoke()
        } else {
            uiScope.launch {
                snackbarHostState.showSnackbar("Microphone permission is required for voice calls.")
            }
        }
    }

    val runWithMicPermission: (() -> Unit) -> Unit = { action ->
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            action()
        } else {
            pendingCallAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    var pendingNearbyAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val nearbyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingNearbyAction
        pendingNearbyAction = null
        if (results.values.any { it }) {
            action?.invoke()
        } else {
            uiScope.launch {
                snackbarHostState.showSnackbar("Nearby Bluetooth / Wi-Fi permissions are required for offline calling.")
            }
        }
    }

    val runWithNearbyPermissions: (() -> Unit) -> Unit = { action ->
        val required = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }
        val missing = required.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            action()
        } else {
            pendingNearbyAction = action
            nearbyPermissionLauncher.launch(missing.toTypedArray())
        }
    }

    LaunchedEffect(feedback) {
        val msg = feedback
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.clearFeedback()
        }
    }

    var currentRoute by remember { mutableStateOf(ROUTE_HOME) }
    val mainTabs = remember {
        listOf(
            DockNavItem(ROUTE_HOME, "Home", Icons.Outlined.Home, Icons.Rounded.Home),
            DockNavItem(ROUTE_DIALER, "Dialer", Icons.Outlined.Dialpad, Icons.Rounded.Dialpad),
            DockNavItem(ROUTE_CONTACTS, "Contacts", Icons.Outlined.Contacts, Icons.Rounded.Contacts),
            DockNavItem(ROUTE_RECENTS, "Recents", Icons.Outlined.History, Icons.Rounded.History),
            DockNavItem(ROUTE_PROFILE, "Profile", Icons.Outlined.Person, Icons.Rounded.Person)
        )
    }

    // Active / Incoming / Unavailable Full-Screen Call Overlay
    if (activeCall.status != "IDLE") {
        CallOverlayScreen(
            call = activeCall,
            onAccept = { runWithMicPermission { vm.acceptIncomingCall() } },
            onDecline = vm::declineIncomingCall,
            onEnd = vm::endOrDismissCall,
            onToggleMute = vm::toggleMute,
            onToggleSpeaker = vm::toggleSpeaker,
            onToggleBluetooth = vm::toggleBluetooth,
            onToggleHold = vm::toggleHold,
            onReportSpam = { target -> vm.reportSpam(target, "Reported during call") }
        )
        return
    }

    when (val state = profileState) {
        is UiState.Loading -> SplashScreen()
        is UiState.Error -> {
            LiquidGlassBackdrop {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    FeeCallIdGenerationScreen(
                        candidateId = candidateId,
                        defaultName = vm.defaultDisplayName(),
                        isClaiming = isClaimingId,
                        feedback = state.message,
                        onRegenerate = vm::regenerateFeeCallId,
                        onClaim = vm::claimFeeCallId
                    )
                }
            }
        }
        is UiState.Success -> {
            val profile: UserProfile? = state.data
            if (profile == null) {
                FeeCallIdGenerationScreen(
                    candidateId = candidateId,
                    defaultName = vm.defaultDisplayName(),
                    isClaiming = isClaimingId,
                    feedback = feedback,
                    onRegenerate = vm::regenerateFeeCallId,
                    onClaim = vm::claimFeeCallId
                )
            } else {
                val contacts = (contactsState as? UiState.Success)?.data ?: emptyList()
                val logs = (callLogsState as? UiState.Success)?.data ?: emptyList()
                val blocked = (blockedState as? UiState.Success)?.data ?: emptyList()
                val showDock = currentRoute in mainTabs.map { it.route }

                LiquidGlassBackdrop {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            when (currentRoute) {
                                ROUTE_HOME -> HomeDashboardScreen(
                                    profile = profile,
                                    contacts = contacts,
                                    recentLogs = logs,
                                    subsidy = subsidy,
                                    networkQuality = networkQuality,
                                    gatewayConfigured = vm.isGatewayConfigured,
                                    onTogglePresence = {
                                        val next = if (profile.onlineStatus == "ONLINE") "AWAY" else "ONLINE"
                                        vm.updatePresence(next)
                                    },
                                    onOpenDialer = { currentRoute = ROUTE_DIALER },
                                    onOpenAppToApp = { currentRoute = ROUTE_APP_TO_APP },
                                    onOpenAppToPhone = { currentRoute = ROUTE_APP_TO_PHONE },
                                    onOpenNearby = { currentRoute = ROUTE_NEARBY },
                                    onOpenContacts = { currentRoute = ROUTE_CONTACTS },
                                    onOpenRecents = { currentRoute = ROUTE_RECENTS },
                                    onOpenProfile = { currentRoute = ROUTE_PROFILE },
                                    onCallFeeId = { id, name -> runWithMicPermission { vm.startAppToAppCall(id, name) } },
                                    onCallPhone = { phone, name -> runWithMicPermission { vm.startPstnCall(phone, name) } },
                                    onCopiedNotice = { msg ->
                                        uiScope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )
                                ROUTE_DIALER -> SmartDialerScreen(
                                    subsidy = subsidy,
                                    gatewayConfigured = vm.isGatewayConfigured,
                                    onCallFeeId = { id -> runWithMicPermission { vm.startSmartCall(id) } },
                                    onCallPhone = { phone -> runWithMicPermission { vm.startSmartCall(phone) } }
                                )
                                ROUTE_CONTACTS -> ContactsScreen(
                                    contacts = contacts,
                                    onAddContact = vm::addContact,
                                    onToggleFavorite = vm::toggleFavorite,
                                    onDeleteContact = vm::deleteContact,
                                    onBlockTarget = { target, name -> vm.blockTarget(target, name) },
                                    onReportSpam = vm::reportSpam,
                                    onCallFeeId = { id, name -> runWithMicPermission { vm.startSmartCall(id, name) } },
                                    onCallPhone = { phone, name -> runWithMicPermission { vm.startSmartCall(phone, name) } }
                                )
                                ROUTE_RECENTS -> RecentCallsScreen(
                                    logs = logs,
                                    onRedial = { log ->
                                        runWithMicPermission {
                                            if (log.callMode == "APP_TO_APP" || log.callMode == "OFFLINE_NEARBY") {
                                                vm.startSmartCall(log.peerTarget, log.peerName)
                                            } else {
                                                vm.startPstnCall(log.peerTarget, log.peerName)
                                            }
                                        }
                                    },
                                    onDeleteLog = vm::deleteCallLog
                                )
                                ROUTE_PROFILE -> ProfileScreen(
                                    profile = profile,
                                    isAdmin = isAdmin,
                                    onUpdateName = vm::updateDisplayName,
                                    onUpdatePresence = vm::updatePresence,
                                    onRequestVerifiedPhone = vm::requestVerifiedPhoneNumber,
                                    onOpenSettings = { currentRoute = ROUTE_SETTINGS },
                                    onOpenPrivacy = { currentRoute = ROUTE_PRIVACY },
                                    onOpenAdmin = { currentRoute = ROUTE_ADMIN }
                                )
                                ROUTE_APP_TO_APP -> AppToAppCallingScreen(
                                    lookupResult = lookupResult,
                                    lookupStatus = lookupStatus,
                                    networkQuality = networkQuality,
                                    onLookup = vm::lookupByFeeCallId,
                                    onCallPeer = { id, name -> runWithMicPermission { vm.startAppToAppCall(id, name) } },
                                    onBack = { currentRoute = ROUTE_HOME }
                                )
                                ROUTE_APP_TO_PHONE -> AppToPhoneCallingScreen(
                                    subsidy = subsidy,
                                    gatewayConfigured = vm.isGatewayConfigured,
                                    verifiedCallerId = profile.verifiedPhoneNumber,
                                    onCallPstn = { phone, name -> runWithMicPermission { vm.startPstnCall(phone, name) } },
                                    onBack = { currentRoute = ROUTE_HOME }
                                )
                                ROUTE_NEARBY -> OfflineNearbyCallingScreen(
                                    localFeeCallId = profile.feeCallId,
                                    isScanning = nearbyScanning,
                                    isAdvertising = nearbyAdvertising,
                                    statusText = nearbyStatus,
                                    peers = nearbyPeers,
                                    onStartScan = { runWithNearbyPermissions { vm.nearbyEngine.startDiscovery(profile.feeCallId) } },
                                    onStopScan = { vm.nearbyEngine.stopDiscovery() },
                                    onToggleBeacon = { enable ->
                                        if (enable) runWithNearbyPermissions { vm.nearbyEngine.toggleAdvertising(profile.feeCallId, true) }
                                        else vm.nearbyEngine.toggleAdvertising(profile.feeCallId, false)
                                    },
                                    onCallPeer = { peer -> runWithMicPermission { vm.startNearbyPeerCall(peer) } },
                                    onBack = { currentRoute = ROUTE_HOME }
                                )
                                ROUTE_SETTINGS -> SettingsScreen(
                                    themeMode = themeMode,
                                    profile = profile,
                                    onSelectTheme = { mode ->
                                        onSelectTheme(mode)
                                        vm.updateCallSettings(preferredTheme = mode)
                                    },
                                    onUpdateCallSettings = { cw, hd, fwEn, fwNum ->
                                        vm.updateCallSettings(cw, hd, fwEn, fwNum, null)
                                    },
                                    onSignOut = onSignOut,
                                    onBack = { currentRoute = ROUTE_PROFILE }
                                )
                                ROUTE_PRIVACY -> PrivacySecurityScreen(
                                    blockedUsers = blocked,
                                    spamReports = mySpamReports,
                                    onUnblock = vm::unblockTarget,
                                    onBack = { currentRoute = ROUTE_PROFILE }
                                )
                                ROUTE_ADMIN -> AdminSubsidyDashboardScreen(
                                    isAdmin = isAdmin,
                                    subsidy = subsidy,
                                    users = adminUsers,
                                    callLogs = logs,
                                    sponsors = adminSponsors,
                                    providers = adminProviders,
                                    spamReports = adminSpamReports,
                                    onSaveSubsidy = vm::adminSaveSubsidy,
                                    onAddSponsor = vm::adminAddSponsor,
                                    onAddProvider = vm::adminAddProvider,
                                    onResolveSpam = vm::adminResolveSpamReport,
                                    onBack = { currentRoute = ROUTE_PROFILE }
                                )
                            }

                            if (showDock) {
                                FloatingGlassBottomDock(
                                    items = mainTabs,
                                    currentRoute = currentRoute,
                                    onSelect = { currentRoute = it },
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
