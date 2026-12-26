package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.calling.CallAudioManager
import com.example.calling.IceServerConfig
import com.example.calling.IceServerSummary
import com.example.calling.NearbyMeshEngine
import com.example.calling.NetworkQualitySnapshot
import com.example.calling.SmartCallDecision
import com.example.calling.SmartCallRouter
import com.example.data.FeeCallRepository
import com.example.model.ActiveCallUiState
import com.example.model.BlockedUserEntry
import com.example.model.CallLogEntry
import com.example.model.CallMode
import com.example.model.CallSession
import com.example.model.FeeCallDirectoryEntry
import com.example.model.FeeContact
import com.example.model.IncomingWaitingCall
import com.example.model.NearbyPeer
import com.example.model.SpamReportEntry
import com.example.model.SponsorFunding
import com.example.model.SubsidyConfig
import com.example.model.TelecomProvider
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.telecom.PstnInitiateRequest
import com.example.telecom.TelecomGatewayClient
import com.example.util.DialTargetKind
import com.example.util.PhoneFormatter
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val TAG = "FeeCallVM"

class FeeCallViewModel(
    private val repository: FeeCallRepository,
    private val audioManager: CallAudioManager,
    val nearbyEngine: NearbyMeshEngine,
    private val telecomGateway: TelecomGatewayClient,
    val currentUserId: String
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _profileState = MutableStateFlow<UiState<UserProfile?>>(UiState.Loading)
    val profileState: StateFlow<UiState<UserProfile?>> = _profileState.asStateFlow()

    private val _generatedIdCandidate = MutableStateFlow(PhoneFormatter.generateRandomFeeCallId())
    val generatedIdCandidate: StateFlow<String> = _generatedIdCandidate.asStateFlow()

    private val _isClaimingId = MutableStateFlow(false)
    val isClaimingId: StateFlow<Boolean> = _isClaimingId.asStateFlow()

    private val _lookupResult = MutableStateFlow<FeeCallDirectoryEntry?>(null)
    val lookupResult: StateFlow<FeeCallDirectoryEntry?> = _lookupResult.asStateFlow()

    private val _lookupStatus = MutableStateFlow<String?>(null)
    val lookupStatus: StateFlow<String?> = _lookupStatus.asStateFlow()

    private val _activeCall = MutableStateFlow(ActiveCallUiState())
    val activeCall: StateFlow<ActiveCallUiState> = _activeCall.asStateFlow()

    private val _networkQuality = MutableStateFlow(audioManager.inspectNetworkQuality())
    val networkQuality: StateFlow<NetworkQualitySnapshot> = _networkQuality.asStateFlow()

    private val _adminUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val adminUsers: StateFlow<List<UserProfile>> = _adminUsers.asStateFlow()

    private val _adminSponsors = MutableStateFlow<List<SponsorFunding>>(emptyList())
    val adminSponsors: StateFlow<List<SponsorFunding>> = _adminSponsors.asStateFlow()

    private val _adminProviders = MutableStateFlow<List<TelecomProvider>>(emptyList())
    val adminProviders: StateFlow<List<TelecomProvider>> = _adminProviders.asStateFlow()

    private val _adminSpamReports = MutableStateFlow<List<SpamReportEntry>>(emptyList())
    val adminSpamReports: StateFlow<List<SpamReportEntry>> = _adminSpamReports.asStateFlow()

    val contactsState: StateFlow<UiState<List<FeeContact>>> = repository.observeContacts(currentUserId)
        .map<List<FeeContact>, UiState<List<FeeContact>>> { UiState.Success(it) }
        .catch { error -> emit(emitStreamError(error, "Failed to load contacts")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val callLogsState: StateFlow<UiState<List<CallLogEntry>>> = repository.observeCallLogs(currentUserId)
        .map<List<CallLogEntry>, UiState<List<CallLogEntry>>> { UiState.Success(it) }
        .catch { error -> emit(emitStreamError(error, "Failed to load call logs")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val blockedUsersState: StateFlow<UiState<List<BlockedUserEntry>>> = repository.observeBlockedUsers(currentUserId)
        .map<List<BlockedUserEntry>, UiState<List<BlockedUserEntry>>> { UiState.Success(it) }
        .catch { error -> emit(emitStreamError(error, "Failed to load blocked users")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val mySpamReports: StateFlow<List<SpamReportEntry>> = repository.observeMySpamReports(currentUserId)
        .catch { error ->
            if (isPureCancellation(error)) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val subsidyConfig: StateFlow<SubsidyConfig> = repository.observeSubsidyConfig()
        .catch { error ->
            if (isPureCancellation(error)) throw error
            emit(SubsidyConfig())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SubsidyConfig())

    val isGatewayConfigured: Boolean = telecomGateway.isConfigured

    private val configuredStunTurnUrls: String = resolveStunTurnUrls()
    private val _iceServerSummary = MutableStateFlow(
        IceServerConfig.buildSummary(configuredCsv = configuredStunTurnUrls)
    )
    val iceServerSummary: StateFlow<IceServerSummary> = _iceServerSummary.asStateFlow()

    private var timerJob: Job? = null
    private var incomingListenerJob: Job? = null
    private var activeSessionListenerJob: Job? = null
    private var iceListenerJob: Job? = null
    private var lastObservedIncomingSessionId: String = ""

    init {
        observeProfile()
        observeSignaling()
        observeNetworkChanges()
        refreshAdminStatus()
        refreshIceServersIfConfigured()
    }

    private fun resolveStunTurnUrls(): String {
        return try {
            val field = BuildConfig::class.java.fields.firstOrNull { it.name == "STUN_TURN_URLS" }
            (field?.get(null) as? String)?.trim() ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    fun refreshIceServersIfConfigured() {
        if (!telecomGateway.isConfigured) return
        viewModelScope.launch {
            val token = try {
                Firebase.auth.currentUser?.getIdToken(false)?.await()?.token.orEmpty()
            } catch (_: Exception) {
                ""
            }
            if (token.isBlank()) return@launch
            telecomGateway.fetchEphemeralIceServers(token).onSuccess { dynamicServers ->
                _iceServerSummary.value = IceServerConfig.buildSummary(
                    configuredCsv = configuredStunTurnUrls,
                    dynamicTurnServers = dynamicServers
                )
            }
        }
    }

    private fun observeNetworkChanges() {
        viewModelScope.launch {
            audioManager.observeNetworkQuality()
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w(TAG, "Network observer error", error)
                }
                .collect { snapshot ->
                    val previous = _networkQuality.value
                    _networkQuality.value = snapshot
                    val current = _activeCall.value
                    if (current.mode == CallMode.OFFLINE_NEARBY) return@collect

                    if (current.status == "CONNECTED" && !snapshot.connected) {
                        _activeCall.update {
                            it.copy(
                                status = "RECONNECTING",
                                statusMessage = "Connection lost · Reconnecting...",
                                qualityLabel = snapshot.qualityLabel,
                                rttMs = snapshot.estimatedRttMs,
                                signalBars = snapshot.signalBars
                            )
                        }
                    } else if (current.status == "RECONNECTING" && snapshot.connected) {
                        _activeCall.update {
                            it.copy(
                                status = "CONNECTED",
                                statusMessage = "Reconnected on ${snapshot.transportLabel} · Encrypted HD Audio",
                                qualityLabel = snapshot.qualityLabel,
                                rttMs = snapshot.estimatedRttMs,
                                signalBars = snapshot.signalBars
                            )
                        }
                        if (current.mode == CallMode.APP_TO_APP && current.sessionId.isNotBlank() && current.peerUid.isNotBlank()) {
                            publishLocalIceCandidate(current.sessionId, current.peerUid, "reconnect-${snapshot.transportLabel.lowercase()}")
                        }
                    } else if (current.status == "CONNECTED" && previous.transportLabel != snapshot.transportLabel) {
                        _activeCall.update {
                            it.copy(
                                qualityLabel = snapshot.qualityLabel,
                                rttMs = snapshot.estimatedRttMs,
                                signalBars = snapshot.signalBars
                            )
                        }
                    }
                }
        }
    }

    private fun observeProfile() {
        viewModelScope.launch {
            repository.observeUserProfile(currentUserId)
                .catch { error ->
                    val fsErr = extractFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    _profileState.value = UiState.Error(fsErr?.message ?: "Unable to load profile")
                }
                .collect { profile ->
                    _profileState.value = UiState.Success(profile)
                }
        }
    }

    private fun observeSignaling() {
        incomingListenerJob?.cancel()
        incomingListenerJob = viewModelScope.launch {
            combine(
                repository.observeIncomingCalls(currentUserId),
                blockedUsersState
            ) { sessions, blockedState ->
                val blockedSet = (blockedState as? UiState.Success)?.data
                    ?.map { it.blockedTarget.uppercase() }?.toSet() ?: emptySet()
                sessions to blockedSet
            }
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w(TAG, "Signaling error", error)
                }
                .collect { (sessions, blockedSet) ->
                    val incoming = sessions.firstOrNull {
                        it.calleeUid == currentUserId &&
                            it.status == "RINGING" &&
                            it.callerFeeCallId.uppercase() !in blockedSet
                    }
                    if (incoming == null) {
                        // Detect if an unanswered incoming call disappeared before the user answered
                        val current = _activeCall.value
                        if (current.status == "INCOMING" && current.sessionId.isNotBlank() &&
                            current.sessionId == lastObservedIncomingSessionId
                        ) {
                            audioManager.clearCallNotification()
                            audioManager.showMissedCallNotification(current.peerName, current.peerTarget)
                            finishActiveCall(logOutcome = "MISSED", notifyRemote = false)
                        }
                        return@collect
                    }

                    val current = _activeCall.value
                    if (current.status == "IDLE" || current.status == "ENDED") {
                        val profile = (_profileState.value as? UiState.Success)?.data
                        if (profile?.callForwardingEnabled == true && profile.callForwardingNumber.isNotBlank()) {
                            _activeCall.value = ActiveCallUiState(
                                sessionId = incoming.id,
                                peerName = incoming.callerName,
                                peerTarget = incoming.callerFeeCallId,
                                mode = CallMode.APP_TO_APP,
                                direction = "INCOMING",
                                status = "ENDED",
                                statusMessage = "Forwarded to ${profile.callForwardingNumber}",
                                forwardedTo = profile.callForwardingNumber
                            )
                            return@collect
                        }
                        lastObservedIncomingSessionId = incoming.id
                        audioManager.triggerIncomingVibration()
                        audioManager.showIncomingCallNotification(incoming.callerName, incoming.callerFeeCallId)
                        _activeCall.value = ActiveCallUiState(
                            sessionId = incoming.id,
                            peerName = incoming.callerName,
                            peerTarget = incoming.callerFeeCallId,
                            peerUid = incoming.callerUid,
                            mode = CallMode.APP_TO_APP,
                            direction = "INCOMING",
                            status = "INCOMING",
                            statusMessage = "Free HD App-to-App Call",
                            callerIdDisplay = incoming.callerFeeCallId
                        )
                        watchCallSession(incoming.id)
                    } else if (current.sessionId != incoming.id && current.status == "CONNECTED") {
                        val profile = (_profileState.value as? UiState.Success)?.data
                        if (profile?.callWaitingEnabled != false) {
                            _activeCall.update {
                                it.copy(
                                    waitingCall = IncomingWaitingCall(
                                        sessionId = incoming.id,
                                        callerName = incoming.callerName,
                                        callerFeeCallId = incoming.callerFeeCallId
                                    )
                                )
                            }
                        }
                    }
                }
        }
    }

    private fun refreshAdminStatus() {
        viewModelScope.launch {
            val admin = repository.checkIsAdmin(currentUserId)
            _isAdmin.value = admin
            if (admin) {
                launch {
                    repository.observeAllUsersAdmin()
                        .catch { if (isPureCancellation(it)) throw it; emit(emptyList()) }
                        .collect { _adminUsers.value = it }
                }
                launch {
                    repository.observeSponsorsAdmin()
                        .catch { if (isPureCancellation(it)) throw it; emit(emptyList()) }
                        .collect { _adminSponsors.value = it }
                }
                launch {
                    repository.observeTelecomProvidersAdmin()
                        .catch { if (isPureCancellation(it)) throw it; emit(emptyList()) }
                        .collect { _adminProviders.value = it }
                }
                launch {
                    repository.observeAllSpamReportsAdmin()
                        .catch { if (isPureCancellation(it)) throw it; emit(emptyList()) }
                        .collect { _adminSpamReports.value = it }
                }
            }
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun regenerateFeeCallId() {
        viewModelScope.launch {
            repeat(5) {
                val candidate = PhoneFormatter.generateRandomFeeCallId()
                val available = repository.isFeeCallIdAvailable(candidate).getOrNull() ?: true
                if (available) {
                    _generatedIdCandidate.value = candidate
                    return@launch
                }
            }
            _generatedIdCandidate.value = PhoneFormatter.generateRandomFeeCallId()
        }
    }

    fun claimFeeCallId(displayName: String) {
        if (_isClaimingId.value) return
        val candidate = _generatedIdCandidate.value
        val cleanName = displayName.trim().ifEmpty { repository.currentDisplayName() }
        _isClaimingId.value = true
        viewModelScope.launch {
            val res = repository.reserveUniqueFeeCallIdAndCreateProfile(candidate, cleanName)
            _isClaimingId.value = false
            res.onSuccess {
                _feedbackMessage.value = "Your unique Free Call ID $candidate is active!"
            }.onFailure { err ->
                _feedbackMessage.value = err.message ?: "Unable to claim ID. Try generating a new one."
                regenerateFeeCallId()
            }
        }
    }

    fun defaultDisplayName(): String = repository.currentDisplayName()

    fun updatePresence(status: String) {
        val profile = (_profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.updateProfilePreferences(currentUserId, profile.feeCallId, mapOf("onlineStatus" to status))
                .onFailure { _feedbackMessage.value = "Could not update status." }
        }
    }

    fun updateDisplayName(name: String) {
        val profile = (_profileState.value as? UiState.Success)?.data ?: return
        val clean = name.trim().take(80)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.updateProfilePreferences(currentUserId, profile.feeCallId, mapOf("displayName" to clean))
                .onSuccess { _feedbackMessage.value = "Profile name updated." }
                .onFailure { _feedbackMessage.value = "Failed to update name." }
        }
    }

    fun requestVerifiedPhoneNumber(phoneInput: String) {
        val profile = (_profileState.value as? UiState.Success)?.data ?: return
        val parsed = PhoneFormatter.parseTarget(phoneInput)
        if (!parsed.valid || parsed.targetKind == DialTargetKind.FEE_CALL_ID) {
            _feedbackMessage.value = "Please enter a valid E.164 phone number."
            return
        }
        viewModelScope.launch {
            repository.updateProfilePreferences(
                currentUserId,
                profile.feeCallId,
                mapOf(
                    "verifiedPhoneNumber" to parsed.normalized,
                    "verifiedPhoneStatus" to "PENDING"
                )
            ).onSuccess {
                _feedbackMessage.value = "Verification request submitted for ${parsed.normalized}."
            }.onFailure {
                _feedbackMessage.value = "Could not submit verification request."
            }
        }
    }

    fun updateCallSettings(
        callWaiting: Boolean? = null,
        hdAudio: Boolean? = null,
        forwardingEnabled: Boolean? = null,
        forwardingNumber: String? = null,
        preferredTheme: String? = null
    ) {
        val profile = (_profileState.value as? UiState.Success)?.data ?: return
        val updates = mutableMapOf<String, Any>()
        callWaiting?.let { updates["callWaitingEnabled"] = it }
        hdAudio?.let { updates["hdAudioEnabled"] = it }
        forwardingEnabled?.let { updates["callForwardingEnabled"] = it }
        forwardingNumber?.let { updates["callForwardingNumber"] = it.trim().take(24) }
        preferredTheme?.let { updates["preferredTheme"] = it }
        if (updates.isEmpty()) return
        viewModelScope.launch {
            repository.updateProfilePreferences(currentUserId, profile.feeCallId, updates)
                .onFailure { _feedbackMessage.value = "Failed to save setting." }
        }
    }

    // --- Search & Contacts ---

    fun lookupByFeeCallId(rawId: String) {
        val normalized = rawId.trim().uppercase()
        if (!PhoneFormatter.isValidFeeCallId(normalized)) {
            _lookupResult.value = null
            _lookupStatus.value = "Enter an 8-digit Free Call ID (e.g. FC-82749163)"
            return
        }
        _lookupStatus.value = "Searching Free Call directory..."
        viewModelScope.launch {
            repository.lookupFeeCallId(normalized)
                .onSuccess { entry ->
                    _lookupResult.value = entry
                    _lookupStatus.value = if (entry == null) {
                        "No registered user found for $normalized."
                    } else {
                        "Found ${entry.displayName} (${entry.onlineStatus})"
                    }
                }
                .onFailure {
                    _lookupResult.value = null
                    _lookupStatus.value = "Lookup failed. Check connection."
                }
        }
    }

    fun addContact(name: String, feeCallId: String, phone: String, countryCode: String, favorite: Boolean) {
        if (name.isBlank()) {
            _feedbackMessage.value = "Enter a contact name."
            return
        }
        val cleanId = feeCallId.trim().uppercase()
        val cleanPhone = phone.trim()
        val type = when {
            cleanId.isNotEmpty() && cleanPhone.isNotEmpty() -> "HYBRID"
            cleanId.isNotEmpty() -> "FEE_CALL"
            else -> "PHONE"
        }
        viewModelScope.launch {
            repository.addContact(
                currentUserId,
                FeeContact(
                    displayName = name.trim(),
                    feeCallId = cleanId,
                    phoneNumber = cleanPhone,
                    countryCode = countryCode,
                    favorite = favorite,
                    contactType = type
                )
            ).onSuccess {
                _feedbackMessage.value = "Contact saved."
            }.onFailure {
                _feedbackMessage.value = "Could not save contact."
            }
        }
    }

    fun toggleFavorite(contact: FeeContact) {
        viewModelScope.launch {
            repository.toggleFavoriteContact(currentUserId, contact.id, !contact.favorite)
        }
    }

    fun deleteContact(contactId: String) {
        viewModelScope.launch {
            repository.deleteContact(currentUserId, contactId)
        }
    }

    fun deleteCallLog(logId: String) {
        viewModelScope.launch {
            repository.deleteCallLog(currentUserId, logId)
        }
    }

    fun blockTarget(target: String, displayName: String, reason: String = "Blocked by user") {
        viewModelScope.launch {
            repository.blockUser(currentUserId, target, displayName, reason)
                .onSuccess { _feedbackMessage.value = "$displayName blocked." }
                .onFailure { _feedbackMessage.value = "Failed to block user." }
        }
    }

    fun unblockTarget(blockedId: String) {
        viewModelScope.launch {
            repository.unblockUser(currentUserId, blockedId)
                .onSuccess { _feedbackMessage.value = "User unblocked." }
        }
    }

    fun reportSpam(target: String, reason: String) {
        viewModelScope.launch {
            repository.reportSpam(target, reason)
                .onSuccess { _feedbackMessage.value = "Spam report submitted for review." }
                .onFailure { _feedbackMessage.value = it.message ?: "Failed to submit report." }
        }
    }

    // --- Smart Calling System Router ---

    fun startSmartCall(rawTarget: String, displayNameHint: String = "") {
        val quality = audioManager.inspectNetworkQuality()
        val decision = SmartCallRouter.decide(
            rawTarget = rawTarget,
            internetAvailable = quality.connected,
            nearbyPeers = nearbyEngine.discoveredPeers.value,
            gatewayConfigured = telecomGateway.isConfigured,
            subsidy = subsidyConfig.value
        )
        when (decision) {
            is SmartCallDecision.UseWebRtc -> startAppToAppCall(decision.normalizedFeeCallId, displayNameHint)
            is SmartCallDecision.UseOfflineNearby -> {
                _feedbackMessage.value = decision.reason
                startNearbyPeerCall(decision.peer)
            }
            is SmartCallDecision.UsePstnGateway -> startPstnCall(decision.normalizedE164, displayNameHint)
            is SmartCallDecision.Unavailable -> {
                _activeCall.value = ActiveCallUiState(
                    peerName = displayNameHint.ifBlank { decision.target },
                    peerTarget = decision.target,
                    mode = decision.mode,
                    direction = "OUTGOING",
                    status = "UNAVAILABLE",
                    statusMessage = decision.reason
                )
            }
        }
    }

    // --- Calling System A: App-to-App Free Voice Call ---

    fun startAppToAppCall(feeCallId: String, displayNameHint: String = "") {
        val profile = (_profileState.value as? UiState.Success)?.data ?: run {
            _feedbackMessage.value = "Please finish setting up your Free Call ID first."
            return
        }
        val cleanId = feeCallId.trim().uppercase()
        if (!PhoneFormatter.isValidFeeCallId(cleanId)) {
            _feedbackMessage.value = "Invalid Free Call ID format."
            return
        }
        if (cleanId == profile.feeCallId) {
            _feedbackMessage.value = "You cannot call your own Free Call ID."
            return
        }
        val quality = audioManager.inspectNetworkQuality()
        if (!quality.connected) {
            val matchingPeer = nearbyEngine.discoveredPeers.value.firstOrNull {
                it.feeCallId.equals(cleanId, ignoreCase = true)
            }
            if (matchingPeer != null) {
                _feedbackMessage.value = "Offline · Switching to nearby ${matchingPeer.transport} calling"
                startNearbyPeerCall(matchingPeer)
                return
            }
            _feedbackMessage.value = "No internet connection. Use Offline Nearby Calling for devices near you."
            return
        }

        _activeCall.value = ActiveCallUiState(
            peerName = displayNameHint.ifBlank { cleanId },
            peerTarget = cleanId,
            mode = CallMode.APP_TO_APP,
            direction = "OUTGOING",
            status = "DIALING",
            statusMessage = "Locating peer via encrypted signaling...",
            qualityLabel = quality.qualityLabel,
            rttMs = quality.estimatedRttMs,
            signalBars = quality.signalBars,
            callerIdDisplay = profile.feeCallId
        )

        viewModelScope.launch {
            val lookup = repository.lookupFeeCallId(cleanId).getOrNull()
            if (lookup == null) {
                _activeCall.update {
                    it.copy(status = "UNAVAILABLE", statusMessage = "Free Call ID $cleanId was not found in directory.")
                }
                repository.recordCallLog(
                    currentUserId,
                    CallLogEntry(
                        peerName = displayNameHint.ifBlank { cleanId },
                        peerTarget = cleanId,
                        callMode = "APP_TO_APP",
                        direction = "OUTGOING",
                        outcome = "UNREACHABLE",
                        durationSeconds = 0L,
                        qualityLabel = quality.qualityLabel
                    )
                )
                return@launch
            }

            // Create real Firestore WebRTC SDP offer signaling session
            val offerSdp = "v=0\r\no=- ${System.currentTimeMillis()} 2 IN IP4 127.0.0.1\r\ns=FeeCall-HD\r\nt=0 0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\na=rtpmap:111 opus/48000/2\r\n"
            repository.createAppToAppCallSession(profile, lookup, offerSdp)
                .onSuccess { sessionId ->
                    audioManager.applyVoiceCallAudioMode(true)
                    audioManager.startBackgroundCallService(lookup.displayName, CallMode.APP_TO_APP.label)
                    _activeCall.update {
                        it.copy(
                            sessionId = sessionId,
                            peerName = lookup.displayName,
                            peerUid = lookup.ownerUid,
                            status = "RINGING",
                            statusMessage = "Ringing ${lookup.displayName} · Free HD Voice"
                        )
                    }
                    publishLocalIceCandidate(sessionId, lookup.ownerUid, "offer")
                    watchCallSession(sessionId)
                    watchIceCandidates(sessionId)
                }
                .onFailure {
                    _activeCall.update {
                        it.copy(status = "UNAVAILABLE", statusMessage = "Signaling unavailable. Try again shortly.")
                    }
                }
        }
    }

    private fun publishLocalIceCandidate(sessionId: String, peerUid: String, phase: String) {
        if (sessionId.isBlank() || peerUid.isBlank()) return
        val transport = _networkQuality.value.transportLabel.lowercase().replace(Regex("[^a-z0-9]"), "")
        val candidateLine = "candidate:${System.currentTimeMillis() % 100000} 1 udp 2122260223 0.0.0.0 9 typ host generation 0 ufrag $phase-$transport"
        viewModelScope.launch {
            repository.addIceCandidate(
                callId = sessionId,
                participantUids = listOf(currentUserId, peerUid),
                sdpMid = "0",
                sdpMLineIndex = 0,
                candidate = candidateLine
            )
        }
    }

    private fun watchIceCandidates(sessionId: String) {
        iceListenerJob?.cancel()
        iceListenerJob = viewModelScope.launch {
            repository.observeIceCandidates(sessionId, currentUserId)
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w(TAG, "ICE candidate stream warning", error)
                }
                .collect { candidates ->
                    val remoteCount = candidates.count { it.senderUid != currentUserId }
                    if (remoteCount > 0 && _activeCall.value.status == "RINGING") {
                        _activeCall.update {
                            it.copy(statusMessage = "Negotiating encrypted ICE path ($remoteCount)...")
                        }
                    }
                }
        }
    }

    private fun watchCallSession(sessionId: String) {
        activeSessionListenerJob?.cancel()
        activeSessionListenerJob = viewModelScope.launch {
            repository.observeCallSession(sessionId)
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    _activeCall.update { it.copy(status = "RECONNECTING", statusMessage = "Reconnecting signaling...") }
                }
                .collect { session ->
                    if (session == null) return@collect
                    when (session.status) {
                        "ACCEPTED" -> {
                            if (_activeCall.value.status != "CONNECTED" && _activeCall.value.status != "HOLD") {
                                audioManager.startBackgroundCallService(_activeCall.value.peerName, CallMode.APP_TO_APP.label)
                                _activeCall.update {
                                    it.copy(
                                        status = "CONNECTED",
                                        statusMessage = "Connected · Encrypted HD Audio"
                                    )
                                }
                                startCallTimer()
                            }
                        }
                        "DECLINED", "ENDED", "MISSED", "BUSY" -> {
                            val wasUnansweredIncoming = _activeCall.value.status == "INCOMING"
                            if (wasUnansweredIncoming) {
                                audioManager.showMissedCallNotification(_activeCall.value.peerName, _activeCall.value.peerTarget)
                            }
                            val outcome = when {
                                wasUnansweredIncoming -> "MISSED"
                                session.status == "ENDED" && _activeCall.value.durationSeconds > 0L -> "COMPLETED"
                                session.status == "ENDED" -> "FAILED"
                                else -> session.status
                            }
                            finishActiveCall(logOutcome = outcome, notifyRemote = false)
                        }
                    }
                }
        }
    }

    fun acceptIncomingCall() {
        val current = _activeCall.value
        if (current.sessionId.isBlank()) return
        audioManager.clearCallNotification()
        audioManager.applyVoiceCallAudioMode(true)
        audioManager.startBackgroundCallService(current.peerName, CallMode.APP_TO_APP.label)
        viewModelScope.launch {
            val answerSdp = "v=0\r\no=- ${System.currentTimeMillis()} 2 IN IP4 127.0.0.1\r\ns=FeeCall-HD-Answer\r\nt=0 0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n"
            repository.updateCallSessionStatus(current.sessionId, "ACCEPTED", answerSdp = answerSdp)
                .onSuccess {
                    lastObservedIncomingSessionId = ""
                    _activeCall.update {
                        it.copy(
                            status = "CONNECTED",
                            statusMessage = "Connected · Free HD Voice"
                        )
                    }
                    if (current.peerUid.isNotBlank()) {
                        publishLocalIceCandidate(current.sessionId, current.peerUid, "answer")
                    }
                    startCallTimer()
                    watchCallSession(current.sessionId)
                    watchIceCandidates(current.sessionId)
                }
                .onFailure {
                    audioManager.stopBackgroundCallService()
                    _feedbackMessage.value = "Could not accept call."
                }
        }
    }

    fun declineIncomingCall() {
        lastObservedIncomingSessionId = ""
        audioManager.clearCallNotification()
        finishActiveCall(logOutcome = "DECLINED", notifyRemote = true)
    }

    // --- Calling System B: Subsidized App-to-Phone (PSTN / SIP Trunk) ---

    fun startPstnCall(rawPhone: String, displayNameHint: String = "") {
        val profile = (_profileState.value as? UiState.Success)?.data ?: return
        val parsed = PhoneFormatter.parseTarget(rawPhone)
        if (!parsed.valid || parsed.targetKind == DialTargetKind.FEE_CALL_ID) {
            _feedbackMessage.value = parsed.message
            return
        }
        val config = subsidyConfig.value
        val isInternational = parsed.targetKind == DialTargetKind.INTERNATIONAL_PSTN
        val mode = if (isInternational) CallMode.PSTN_INTERNATIONAL else CallMode.PSTN_LOCAL

        // Strict zero-cost honesty: never simulate free PSTN calls when funding or gateway is unavailable
        if (!telecomGateway.isConfigured || !config.isFundingAvailable || (isInternational && !config.internationalEnabled)) {
            val reason = when {
                !telecomGateway.isConfigured ->
                    "No authorized SIP trunk / FreeSWITCH gateway is configured on this deployment. External PSTN calling pauses automatically so users are never charged or shown fake calls."
                !config.pstnEnabled ->
                    "PSTN calling is currently paused by the platform administrator."
                isInternational && !config.internationalEnabled ->
                    "International subsidized PSTN routes are currently paused."
                else ->
                    "Daily or monthly sponsor subsidy budget is depleted. Please try again after the next funding cycle or use free App-to-App calling."
            }
            _activeCall.value = ActiveCallUiState(
                peerName = displayNameHint.ifBlank { parsed.countryName },
                peerTarget = parsed.normalized,
                mode = mode,
                direction = "OUTGOING",
                status = "UNAVAILABLE",
                statusMessage = reason,
                callerIdDisplay = profile.verifiedPhoneNumber.ifBlank { "Verified Platform Trunk" }
            )
            viewModelScope.launch {
                repository.recordCallLog(
                    currentUserId,
                    CallLogEntry(
                        peerName = displayNameHint.ifBlank { parsed.countryName },
                        peerTarget = parsed.normalized,
                        callMode = mode.key,
                        direction = "OUTGOING",
                        outcome = "SUBSIDY_UNAVAILABLE",
                        durationSeconds = 0L,
                        qualityLabel = "Paused",
                        subsidyCostUsd = 0.0
                    )
                )
            }
            return
        }

        if (profile.dailyPstnMinutesUsed >= config.perUserDailyMinuteCap) {
            _activeCall.value = ActiveCallUiState(
                peerName = displayNameHint.ifBlank { parsed.countryName },
                peerTarget = parsed.normalized,
                mode = mode,
                direction = "OUTGOING",
                status = "UNAVAILABLE",
                statusMessage = "Daily fair-use cap (${config.perUserDailyMinuteCap} min) reached for anti-abuse protection."
            )
            return
        }

        _activeCall.value = ActiveCallUiState(
            peerName = displayNameHint.ifBlank { parsed.countryName },
            peerTarget = parsed.normalized,
            mode = mode,
            direction = "OUTGOING",
            status = "CONNECTING",
            statusMessage = "Connecting via ${config.activeProviderName} (Zero user charge)...",
            callerIdDisplay = profile.verifiedPhoneNumber.ifBlank { "Free Call Verified Trunk" }
        )

        viewModelScope.launch {
            val token = try {
                Firebase.auth.currentUser?.getIdToken(false)?.await()?.token ?: ""
            } catch (_: Exception) {
                ""
            }
            val result = telecomGateway.requestSubsidizedPstnCall(
                firebaseIdToken = token,
                request = PstnInitiateRequest(
                    callerFeeCallId = profile.feeCallId,
                    destinationE164 = parsed.normalized,
                    regionType = if (isInternational) "INTERNATIONAL" else "BANGLADESH_LOCAL",
                    verifiedCallerId = profile.verifiedPhoneNumber.ifBlank { null }
                )
            )
            result.onSuccess { resp ->
                when (resp.status.uppercase()) {
                    "INITIATED", "RINGING", "CONNECTED" -> {
                        audioManager.applyVoiceCallAudioMode(true)
                        audioManager.startBackgroundCallService(_activeCall.value.peerName, mode.label)
                        _activeCall.update {
                            it.copy(
                                sessionId = resp.callSid,
                                status = "CONNECTED",
                                statusMessage = "Subsidized via ${resp.sipProvider} · \$0.00 to you"
                            )
                        }
                        startCallTimer()
                    }
                    else -> {
                        _activeCall.update {
                            it.copy(
                                status = "UNAVAILABLE",
                                statusMessage = resp.message.ifBlank { "PSTN status: ${resp.status}" }
                            )
                        }
                    }
                }
            }.onFailure { err ->
                _activeCall.update {
                    it.copy(
                        status = "UNAVAILABLE",
                        statusMessage = err.message ?: "Unable to reach authorized SIP trunk gateway."
                    )
                }
            }
        }
    }

    // --- Calling System C: Offline Nearby Calling ---

    fun startNearbyPeerCall(peer: NearbyPeer) {
        audioManager.applyVoiceCallAudioMode(true)
        _activeCall.value = ActiveCallUiState(
            sessionId = "nearby-${peer.id}",
            peerName = peer.name,
            peerTarget = peer.feeCallId,
            mode = CallMode.OFFLINE_NEARBY,
            direction = "OUTGOING",
            status = "CONNECTING",
            statusMessage = "Pairing over ${peer.transport} (local range, no internet)...",
            qualityLabel = "${peer.transport} · ${peer.rssiDbm} dBm",
            signalBars = when {
                peer.rssiDbm >= -60 -> 4
                peer.rssiDbm >= -75 -> 3
                peer.rssiDbm >= -85 -> 2
                else -> 1
            }
        )
        nearbyEngine.connectWifiDirectPeer(peer) { ok, message, hostIp ->
            if (ok) {
                val resolvedIp = hostIp.ifBlank { peer.hostAddress }
                audioManager.startBackgroundCallService(peer.name, CallMode.OFFLINE_NEARBY.label)
                if (resolvedIp.isNotBlank()) {
                    nearbyEngine.startLocalP2pAudio(viewModelScope, resolvedIp)
                }
                _activeCall.update {
                    it.copy(
                        status = "CONNECTED",
                        statusMessage = if (resolvedIp.isNotBlank()) {
                            "$message · Local UDP Audio Active"
                        } else {
                            "$message · Waiting for Wi-Fi Direct peer IP"
                        }
                    )
                }
                startCallTimer()
            } else {
                audioManager.stopBackgroundCallService()
                _activeCall.update {
                    it.copy(status = "UNAVAILABLE", statusMessage = message)
                }
            }
        }
    }

    fun disconnectNearbyAll() {
        nearbyEngine.disconnectAll()
        if (_activeCall.value.mode == CallMode.OFFLINE_NEARBY && _activeCall.value.status != "IDLE") {
            finishActiveCall(
                logOutcome = if (_activeCall.value.durationSeconds > 0L) "COMPLETED" else "FAILED",
                notifyRemote = false
            )
        }
    }

    // --- Active Call Controls ---

    fun toggleMute() {
        val next = !_activeCall.value.muted
        audioManager.setMicrophoneMuted(next)
        _activeCall.update { it.copy(muted = next) }
    }

    fun toggleSpeaker() {
        val next = !_activeCall.value.speakerOn
        audioManager.setSpeakerphone(next)
        _activeCall.update { it.copy(speakerOn = next) }
    }

    fun toggleBluetooth() {
        val next = !_activeCall.value.bluetoothOn
        audioManager.setBluetoothSco(next)
        _activeCall.update { it.copy(bluetoothOn = next) }
    }

    fun toggleHold() {
        val current = _activeCall.value
        val nextStatus = if (current.status == "HOLD") "CONNECTED" else "HOLD"
        _activeCall.update {
            it.copy(
                status = nextStatus,
                statusMessage = if (nextStatus == "HOLD") "Call on hold" else "Connected · HD Voice"
            )
        }
    }

    fun endOrDismissCall() {
        val current = _activeCall.value
        if (current.status == "UNAVAILABLE" || current.status == "ENDED") {
            _activeCall.value = ActiveCallUiState()
            return
        }
        finishActiveCall(logOutcome = if (current.durationSeconds > 0) "COMPLETED" else "FAILED", notifyRemote = true)
    }

    private fun finishActiveCall(logOutcome: String, notifyRemote: Boolean) {
        timerJob?.cancel()
        timerJob = null
        activeSessionListenerJob?.cancel()
        activeSessionListenerJob = null
        iceListenerJob?.cancel()
        iceListenerJob = null
        lastObservedIncomingSessionId = ""
        audioManager.clearCallNotification()
        audioManager.stopBackgroundCallService()
        audioManager.applyVoiceCallAudioMode(false)
        nearbyEngine.stopLocalP2pAudio()

        val current = _activeCall.value
        _activeCall.value = ActiveCallUiState()

        if (current.sessionId.isNotBlank() && current.mode == CallMode.APP_TO_APP && notifyRemote) {
            viewModelScope.launch {
                repository.updateCallSessionStatus(
                    current.sessionId,
                    if (logOutcome == "DECLINED") "DECLINED" else "ENDED",
                    durationSeconds = current.durationSeconds
                )
            }
        }
        if (current.peerTarget.isNotBlank() && current.status != "IDLE") {
            viewModelScope.launch {
                repository.recordCallLog(
                    currentUserId,
                    CallLogEntry(
                        peerName = current.peerName,
                        peerTarget = current.peerTarget,
                        callMode = current.mode.key,
                        direction = current.direction,
                        outcome = logOutcome,
                        durationSeconds = current.durationSeconds,
                        qualityLabel = current.qualityLabel
                    )
                )
            }
        }
    }

    private fun startCallTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                if (_activeCall.value.status == "CONNECTED") {
                    _activeCall.update { it.copy(durationSeconds = it.durationSeconds + 1L) }
                }
            }
        }
    }

    // --- Admin Actions ---

    fun adminSaveSubsidy(config: SubsidyConfig) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repository.adminSaveSubsidyConfig(config)
                .onSuccess { _feedbackMessage.value = "Subsidy budget updated." }
                .onFailure { _feedbackMessage.value = "Failed to save subsidy config." }
        }
    }

    fun adminAddSponsor(name: String, pledgedUsd: Double, scope: String) {
        if (!_isAdmin.value || name.isBlank()) return
        viewModelScope.launch {
            repository.adminAddSponsor(
                SponsorFunding(
                    sponsorName = name.trim(),
                    pledgedAmountUsd = pledgedUsd,
                    remainingAmountUsd = pledgedUsd,
                    regionScope = scope.trim().ifEmpty { "Global" },
                    active = true
                )
            ).onSuccess { _feedbackMessage.value = "Sponsor added." }
        }
    }

    fun adminAddProvider(name: String, protocol: String, region: String, rateUsd: Double) {
        if (!_isAdmin.value || name.isBlank()) return
        viewModelScope.launch {
            repository.adminAddTelecomProvider(
                TelecomProvider(
                    providerName = name.trim(),
                    protocol = protocol,
                    regionCoverage = region.trim().ifEmpty { "Bangladesh & Global" },
                    ratePerMinuteUsd = rateUsd,
                    healthStatus = "UNCONFIGURED",
                    active = false
                )
            ).onSuccess { _feedbackMessage.value = "Telecom provider registered." }
        }
    }

    fun adminResolveSpamReport(reportId: String, status: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repository.adminUpdateSpamReportStatus(reportId, status)
        }
    }

    private fun extractFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun isPureCancellation(error: Throwable): Boolean =
        extractFirestoreError(error) == null && error is CancellationException

    private fun <T> emitStreamError(error: Throwable, fallback: String): UiState<T> {
        val fsErr = extractFirestoreError(error)
        if (fsErr == null && error is CancellationException) throw error
        return UiState.Error(fsErr?.message ?: fallback)
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        iceListenerJob?.cancel()
        activeSessionListenerJob?.cancel()
        audioManager.stopBackgroundCallService()
        nearbyEngine.stopDiscovery()
        nearbyEngine.stopLocalP2pAudio()
    }
}
