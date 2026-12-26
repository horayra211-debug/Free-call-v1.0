package com.example.data

import com.example.model.BlockedUserEntry
import com.example.model.CallLogEntry
import com.example.model.CallSession
import com.example.model.FeeCallDirectoryEntry
import com.example.model.FeeContact
import com.example.model.IceCandidatePayload
import com.example.model.SpamReportEntry
import com.example.model.SponsorFunding
import com.example.model.SubsidyConfig
import com.example.model.TelecomProvider
import com.example.model.UserProfile
import com.example.util.PhoneFormatter
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FeeCallRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must verify their mobile number before accessing Free Call.")

    fun currentEmail(): String = auth.currentUser?.email ?: ""
    fun currentPhoneNumber(): String = auth.currentUser?.phoneNumber ?: ""
    fun currentDisplayName(): String = auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Free Call User"
    fun currentPhotoUrl(): String = auth.currentUser?.photoUrl?.toString() ?: ""

    suspend fun checkIsAdmin(uid: String): Boolean {
        val email = auth.currentUser?.email
        val verified = auth.currentUser?.isEmailVerified == true
        if (verified && email == "horayra211@gmail.com") return true
        return try {
            val snap = db.collection("admins").document(uid).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    // --- User Profile & Unique Fee Call ID ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> =
        db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) snapshot.toObject(UserProfile::class.java, estimate) else null
            }
            .catch { error -> logAndRethrow(error, OperationType.GET, "users/$userId") }

    suspend fun isFeeCallIdAvailable(feeCallId: String): Result<Boolean> {
        val path = "feecall_ids/$feeCallId"
        return try {
            requireUserId()
            require(PhoneFormatter.isValidFeeCallId(feeCallId)) { "Invalid Free Call ID format" }
            val snap = db.collection("feecall_ids").document(feeCallId).get().await()
            Result.success(!snap.exists())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun reserveUniqueFeeCallIdAndCreateProfile(
        feeCallId: String,
        displayName: String
    ): Result<UserProfile> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = displayName.trim().ifEmpty { "Free Call User" }.take(80)
        val cleanEmail = currentEmail().take(160)
        val cleanPhone = currentPhoneNumber().take(24)
        val cleanPhoto = currentPhotoUrl().take(500)
        val phoneStatus = if (cleanPhone.isNotBlank()) "VERIFIED" else "NONE"
        val userRef = db.collection("users").document(uid)
        val idRef = db.collection("feecall_ids").document(feeCallId)

        return try {
            require(PhoneFormatter.isValidFeeCallId(feeCallId)) { "Invalid Free Call ID format" }
            db.runTransaction { tx ->
                val existingUser = tx.get(userRef)
                if (existingUser.exists()) {
                    throw IllegalStateException("Profile already registered for this account.")
                }
                val existingId = tx.get(idRef)
                if (existingId.exists()) {
                    throw IllegalStateException("ID $feeCallId is already claimed. Generating a fresh ID.")
                }
                // Public directory intentionally excludes real mobile numbers to protect user privacy.
                val directoryPayload = mutableMapOf<String, Any>(
                    "ownerUid" to uid,
                    "feeCallId" to feeCallId,
                    "displayName" to cleanName,
                    "onlineStatus" to "ONLINE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).apply {
                    if (cleanPhoto.isNotBlank()) put("avatarUrl", cleanPhoto)
                }

                val profilePayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "feeCallId" to feeCallId,
                    "onlineStatus" to "ONLINE",
                    "verifiedPhoneStatus" to phoneStatus,
                    "callForwardingEnabled" to false,
                    "callWaitingEnabled" to true,
                    "hdAudioEnabled" to true,
                    "dailyPstnMinutesUsed" to 0L,
                    "preferredTheme" to "DARK",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).apply {
                    if (cleanEmail.isNotBlank()) put("email", cleanEmail)
                    if (cleanPhone.isNotBlank()) put("verifiedPhoneNumber", cleanPhone)
                    if (cleanPhoto.isNotBlank()) put("photoUrl", cleanPhoto)
                }

                tx.set(idRef, directoryPayload)
                tx.set(userRef, profilePayload)
            }.await()

            val created = userRef.get().await().toObject(UserProfile::class.java, estimate)
                ?: UserProfile(
                    id = uid,
                    userId = uid,
                    displayName = cleanName,
                    email = cleanEmail,
                    photoUrl = cleanPhoto,
                    feeCallId = feeCallId,
                    verifiedPhoneNumber = cleanPhone,
                    verifiedPhoneStatus = phoneStatus
                )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(
        userId: String,
        feeCallId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Unauthorized profile update" }
            val safeUpdates = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("users").document(uid).update(safeUpdates).await()

            // Mirror presence/name changes to non-PII directory doc
            val directoryUpdates = mutableMapOf<String, Any>()
            updates["displayName"]?.let { directoryUpdates["displayName"] = it }
            updates["onlineStatus"]?.let { directoryUpdates["onlineStatus"] = it }
            if (directoryUpdates.isNotEmpty() && PhoneFormatter.isValidFeeCallId(feeCallId)) {
                directoryUpdates["updatedAt"] = FieldValue.serverTimestamp()
                db.collection("feecall_ids").document(feeCallId).update(directoryUpdates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun lookupFeeCallId(feeCallId: String): Result<FeeCallDirectoryEntry?> {
        val normalized = feeCallId.trim().uppercase()
        val path = "feecall_ids/$normalized"
        return try {
            requireUserId()
            require(PhoneFormatter.isValidFeeCallId(normalized)) { "Free Call ID must be FC- followed by 8 digits" }
            val snap = db.collection("feecall_ids").document(normalized).get().await()
            val entry = if (snap.exists()) snap.toObject(FeeCallDirectoryEntry::class.java, estimate) else null
            Result.success(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    // --- Contacts ---

    fun observeContacts(userId: String): Flow<List<FeeContact>> = flow {
        val path = "users/$userId/contacts"
        emitAll(
            db.collection("users").document(userId).collection("contacts")
                .snapshots()
                .map { snap -> snap.toObjects(FeeContact::class.java, estimate).sortedBy { it.displayName.lowercase() } }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path) }
        )
    }

    suspend fun addContact(userId: String, contact: FeeContact): Result<Unit> {
        var path = "users/$userId/contacts"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(uid).collection("contacts").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "displayName" to contact.displayName.trim().take(80),
                "feeCallId" to contact.feeCallId.trim().uppercase().take(16).ifEmpty { null },
                "phoneNumber" to contact.phoneNumber.trim().take(24).ifEmpty { null },
                "countryCode" to contact.countryCode.trim().take(8).ifEmpty { null },
                "favorite" to contact.favorite,
                "contactType" to contact.contactType,
                "notes" to contact.notes.trim().take(200).ifEmpty { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleFavoriteContact(userId: String, contactId: String, favorite: Boolean): Result<Unit> {
        val path = "users/$userId/contacts/$contactId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("contacts").document(contactId)
                .update(mapOf("favorite" to favorite, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteContact(userId: String, contactId: String): Result<Unit> {
        val path = "users/$userId/contacts/$contactId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("contacts").document(contactId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Call Logs ---

    fun observeCallLogs(userId: String): Flow<List<CallLogEntry>> = flow {
        val path = "users/$userId/call_logs"
        emitAll(
            db.collection("users").document(userId).collection("call_logs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallLogEntry::class.java, estimate)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path) }
        )
    }

    suspend fun recordCallLog(userId: String, entry: CallLogEntry): Result<Unit> {
        var path = "users/$userId/call_logs"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(uid).collection("call_logs").document()
            path = docRef.path
            val validOutcome = when (entry.outcome.uppercase()) {
                "COMPLETED", "MISSED", "DECLINED", "BUSY", "FAILED", "UNREACHABLE", "SUBSIDY_UNAVAILABLE" ->
                    entry.outcome.uppercase()
                "ENDED" -> if (entry.durationSeconds > 0L) "COMPLETED" else "FAILED"
                else -> "FAILED"
            }
            val payload = mapOf(
                "userId" to uid,
                "peerName" to entry.peerName.trim().ifEmpty { entry.peerTarget }.take(80),
                "peerTarget" to entry.peerTarget.trim().ifEmpty { "Unknown" }.take(64),
                "callMode" to entry.callMode,
                "direction" to entry.direction,
                "outcome" to validOutcome,
                "durationSeconds" to entry.durationSeconds.coerceIn(0L, 86400L),
                "qualityLabel" to entry.qualityLabel.take(32).ifEmpty { null },
                "subsidyCostUsd" to entry.subsidyCostUsd.coerceIn(0.0, 500.0),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCallLog(userId: String, logId: String): Result<Unit> {
        val path = "users/$userId/call_logs/$logId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("call_logs").document(logId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Blocked Users & Spam Reports ---

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUserEntry>> = flow {
        val path = "users/$userId/blocked"
        emitAll(
            db.collection("users").document(userId).collection("blocked")
                .snapshots()
                .map { snap -> snap.toObjects(BlockedUserEntry::class.java, estimate) }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path) }
        )
    }

    suspend fun blockUser(userId: String, target: String, displayName: String, reason: String): Result<Unit> {
        var path = "users/$userId/blocked"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(uid).collection("blocked").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "blockedTarget" to target.trim().take(64),
                "displayName" to displayName.trim().ifEmpty { target }.take(80),
                "reason" to reason.trim().take(200).ifEmpty { null },
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(userId: String, blockedId: String): Result<Unit> {
        val path = "users/$userId/blocked/$blockedId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("blocked").document(blockedId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMySpamReports(userId: String): Flow<List<SpamReportEntry>> = flow {
        val path = "spam_reports"
        emitAll(
            db.collection("spam_reports")
                .whereEqualTo("reporterUid", userId)
                .snapshots()
                .map { snap -> snap.toObjects(SpamReportEntry::class.java, estimate) }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path) }
        )
    }

    suspend fun reportSpam(targetIdentifier: String, reason: String): Result<Unit> {
        var path = "spam_reports"
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().ifEmpty { "Suspected spam call" }.take(240)
            require(cleanReason.length >= 3) { "Reason must be at least 3 characters" }
            val docRef = db.collection("spam_reports").document()
            path = docRef.path
            val payload = mapOf(
                "reporterUid" to uid,
                "targetIdentifier" to targetIdentifier.trim().take(64),
                "reason" to cleanReason,
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Real-time WebRTC App-to-App Signaling ---

    fun observeIncomingCalls(userId: String): Flow<List<CallSession>> = flow {
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSession::class.java, estimate)
                        .filter { it.status in listOf("RINGING", "ACCEPTED") }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path) }
        )
    }

    fun observeCallSession(callId: String): Flow<CallSession?> =
        db.collection("calls").document(callId)
            .snapshots()
            .map { snap -> if (snap.exists()) snap.toObject(CallSession::class.java, estimate) else null }
            .catch { error -> logAndRethrow(error, OperationType.GET, "calls/$callId") }

    suspend fun createAppToAppCallSession(
        callerProfile: UserProfile,
        calleeEntry: FeeCallDirectoryEntry,
        offerSdp: String
    ): Result<String> {
        var path = "calls"
        return try {
            val uid = requireUserId()
            check(uid == callerProfile.userId)
            val docRef = db.collection("calls").document()
            path = docRef.path
            val payload = mapOf(
                "callerUid" to uid,
                "calleeUid" to calleeEntry.ownerUid,
                "callerFeeCallId" to callerProfile.feeCallId,
                "calleeFeeCallId" to calleeEntry.feeCallId,
                "callerName" to callerProfile.displayName.take(80),
                "calleeName" to calleeEntry.displayName.take(80),
                "participantUids" to listOf(uid, calleeEntry.ownerUid),
                "callMode" to "APP_TO_APP",
                "status" to "RINGING",
                "offerSdp" to offerSdp.take(32000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallSessionStatus(
        callId: String,
        status: String,
        answerSdp: String? = null,
        durationSeconds: Long? = null,
        qualityScore: Long? = null
    ): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            val payload = mutableMapOf<String, Any>(
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (answerSdp != null) payload["answerSdp"] = answerSdp.take(32000)
            if (durationSeconds != null) payload["durationSeconds"] = durationSeconds.coerceIn(0L, 86400L)
            if (qualityScore != null) payload["qualityScore"] = qualityScore.coerceIn(0L, 100L)
            db.collection("calls").document(callId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addIceCandidate(
        callId: String,
        participantUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        var path = "calls/$callId/candidates"
        return try {
            val uid = requireUserId()
            require(participantUids.size == 2 && uid in participantUids) { "Invalid call participants" }
            val cleanCandidate = candidate.trim().take(4096)
            require(cleanCandidate.isNotEmpty()) { "ICE candidate must not be empty" }
            val docRef = db.collection("calls").document(callId).collection("candidates").document()
            path = docRef.path
            val payload = mapOf(
                "senderUid" to uid,
                "participantUids" to participantUids,
                "sdpMid" to sdpMid.take(64),
                "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 16),
                "candidate" to cleanCandidate,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeIceCandidates(callId: String, userId: String): Flow<List<IceCandidatePayload>> = flow {
        val path = "calls/$callId/candidates"
        emitAll(
            db.collection("calls").document(callId).collection("candidates")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap -> snap.toObjects(IceCandidatePayload::class.java, estimate) }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path) }
        )
    }

    // --- Subsidy Config (readable by signed-in users, writable by Admin) ---

    fun observeSubsidyConfig(): Flow<SubsidyConfig> =
        db.collection("system_config").document("subsidy")
            .snapshots()
            .map { snap ->
                if (snap.exists()) snap.toObject(SubsidyConfig::class.java, estimate) ?: SubsidyConfig()
                else SubsidyConfig()
            }
            .catch { error ->
                // Return unconfigured safe default rather than crashing caller UI
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (firestoreError != null) handleFirestoreError(firestoreError, OperationType.GET, "system_config/subsidy")
                emit(SubsidyConfig())
            }

    // --- Admin-only Queries & Mutations ---

    suspend fun adminSaveSubsidyConfig(config: SubsidyConfig): Result<Unit> {
        val path = "system_config/subsidy"
        return try {
            requireUserId()
            val payload = mapOf(
                "pstnEnabled" to config.pstnEnabled,
                "internationalEnabled" to config.internationalEnabled,
                "dailyBudgetUsd" to config.dailyBudgetUsd.coerceIn(0.0, 1_000_000.0),
                "dailySpentUsd" to config.dailySpentUsd.coerceIn(0.0, 1_000_000.0),
                "monthlyBudgetUsd" to config.monthlyBudgetUsd.coerceIn(0.0, 10_000_000.0),
                "monthlySpentUsd" to config.monthlySpentUsd.coerceIn(0.0, 10_000_000.0),
                "perUserDailyMinuteCap" to config.perUserDailyMinuteCap.coerceIn(0L, 1440L),
                "activeProviderName" to config.activeProviderName.trim().take(80),
                "gatewayStatus" to config.gatewayStatus,
                "fraudProtectionActive" to config.fraudProtectionActive,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("system_config").document("subsidy").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeAllUsersAdmin(): Flow<List<UserProfile>> =
        db.collection("users").snapshots()
            .map { snap -> snap.toObjects(UserProfile::class.java, estimate) }
            .catch { error -> logAndRethrow(error, OperationType.LIST, "users") }

    fun observeSponsorsAdmin(): Flow<List<SponsorFunding>> =
        db.collection("sponsors").snapshots()
            .map { snap -> snap.toObjects(SponsorFunding::class.java, estimate) }
            .catch { error -> logAndRethrow(error, OperationType.LIST, "sponsors") }

    suspend fun adminAddSponsor(sponsor: SponsorFunding): Result<Unit> {
        var path = "sponsors"
        return try {
            requireUserId()
            val ref = db.collection("sponsors").document()
            path = ref.path
            ref.set(
                mapOf(
                    "sponsorName" to sponsor.sponsorName.trim().take(80),
                    "pledgedAmountUsd" to sponsor.pledgedAmountUsd.coerceIn(0.0, 10_000_000.0),
                    "remainingAmountUsd" to sponsor.remainingAmountUsd.coerceIn(0.0, 10_000_000.0),
                    "regionScope" to sponsor.regionScope.trim().take(80),
                    "active" to sponsor.active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeTelecomProvidersAdmin(): Flow<List<TelecomProvider>> =
        db.collection("telecom_providers").snapshots()
            .map { snap -> snap.toObjects(TelecomProvider::class.java, estimate) }
            .catch { error -> logAndRethrow(error, OperationType.LIST, "telecom_providers") }

    suspend fun adminAddTelecomProvider(provider: TelecomProvider): Result<Unit> {
        var path = "telecom_providers"
        return try {
            requireUserId()
            val ref = db.collection("telecom_providers").document()
            path = ref.path
            ref.set(
                mapOf(
                    "providerName" to provider.providerName.trim().take(80),
                    "protocol" to provider.protocol,
                    "regionCoverage" to provider.regionCoverage.trim().take(120),
                    "ratePerMinuteUsd" to provider.ratePerMinuteUsd.coerceIn(0.0, 50.0),
                    "healthStatus" to provider.healthStatus,
                    "active" to provider.active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeAllSpamReportsAdmin(): Flow<List<SpamReportEntry>> =
        db.collection("spam_reports").snapshots()
            .map { snap -> snap.toObjects(SpamReportEntry::class.java, estimate) }
            .catch { error -> logAndRethrow(error, OperationType.LIST, "spam_reports") }

    suspend fun adminUpdateSpamReportStatus(reportId: String, status: String): Result<Unit> {
        val path = "spam_reports/$reportId"
        return try {
            requireUserId()
            db.collection("spam_reports").document(reportId).update("status", status).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun logAndRethrow(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val target = firestoreError ?: (error as? Exception)
        if (target != null && auth.currentUser != null) {
            handleFirestoreError(target, op, path)
        }
        throw error
    }
}
