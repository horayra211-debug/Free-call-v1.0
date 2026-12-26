package com.example.auth

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthMissingActivityForRecaptchaException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

private const val TAG = "FreeCallPhoneAuth"
const val OTP_RESEND_COOLDOWN_SECONDS = 30
const val OTP_TIMEOUT_SECONDS = 60L

sealed interface PhoneAuthUiState {
    data class PhoneEntry(val errorMessage: String? = null) : PhoneAuthUiState

    data class SendingOtp(val e164Phone: String) : PhoneAuthUiState

    data class OtpEntry(
        val e164Phone: String,
        val verificationId: String,
        val resendSecondsLeft: Int,
        val errorMessage: String? = null,
        val infoMessage: String? = null
    ) : PhoneAuthUiState

    data class Verifying(val e164Phone: String) : PhoneAuthUiState

    data class Authenticated(val user: FirebaseUser) : PhoneAuthUiState
}

/**
 * Manages real Firebase Phone Authentication (SMS OTP send, resend cooldown, auto-detection,
 * verification, session errors, and timeout handling).
 *
 * Security invariants:
 * - Never hardcodes or accepts fake OTP codes.
 * - Never stores plaintext OTP codes on disk or in Firestore.
 * - Guards against missing google-services.json so the app never crashes at launch.
 */
class PhoneAuthManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow<PhoneAuthUiState>(PhoneAuthUiState.PhoneEntry())
    val state: StateFlow<PhoneAuthUiState> = _state.asStateFlow()

    private var activeVerificationId: String? = null
    private var activeResendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var activeE164Phone: String = ""
    private var countdownJob: Job? = null
    private var lastOtpRequestTimestampMs: Long = 0L

    fun sendOtp(e164Phone: String, isResend: Boolean = false) {
        val auth = getFirebaseAuthOrNull(context) ?: run {
            _state.value = PhoneAuthUiState.PhoneEntry(
                errorMessage = "Firebase is not configured in this build. Add google-services.json " +
                    "(GOOGLE_SERVICES_JSON_BASE64 in GitHub Secrets) and enable Phone Authentication."
            )
            return
        }

        val activity = context.findActivity() ?: run {
            _state.value = PhoneAuthUiState.PhoneEntry(
                errorMessage = "Unable to start SMS verification without an active screen."
            )
            return
        }

        // Throttle rapid duplicate OTP requests to protect SMS quota.
        val now = System.currentTimeMillis()
        if (isResend && (now - lastOtpRequestTimestampMs) < (OTP_RESEND_COOLDOWN_SECONDS * 1000L)) {
            val remaining = ((OTP_RESEND_COOLDOWN_SECONDS * 1000L - (now - lastOtpRequestTimestampMs)) / 1000L)
                .toInt()
                .coerceAtLeast(1)
            val currentVid = activeVerificationId
            if (!currentVid.isNullOrBlank()) {
                _state.value = PhoneAuthUiState.OtpEntry(
                    e164Phone = activeE164Phone,
                    verificationId = currentVid,
                    resendSecondsLeft = remaining,
                    errorMessage = "Please wait ${remaining}s before requesting another OTP."
                )
            }
            return
        }

        activeE164Phone = e164Phone
        lastOtpRequestTimestampMs = now
        _state.value = PhoneAuthUiState.SendingOtp(e164Phone)

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                // Play Services auto-detected the SMS OTP or instant verification succeeded.
                Log.i(TAG, "Phone verification auto-completed")
                signInWithPhoneCredential(auth, credential, e164Phone)
            }

            override fun onVerificationFailed(exception: FirebaseException) {
                Log.w(TAG, "Phone verification failed: ${exception.javaClass.simpleName}")
                countdownJob?.cancel()
                val message = mapPhoneAuthError(exception)
                val currentVid = activeVerificationId
                if (isResend && !currentVid.isNullOrBlank()) {
                    _state.value = PhoneAuthUiState.OtpEntry(
                        e164Phone = e164Phone,
                        verificationId = currentVid,
                        resendSecondsLeft = 0,
                        errorMessage = message
                    )
                } else {
                    _state.value = PhoneAuthUiState.PhoneEntry(errorMessage = message)
                }
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                activeVerificationId = verificationId
                activeResendToken = token
                startResendCountdown(
                    e164Phone = e164Phone,
                    verificationId = verificationId,
                    infoMessage = "6-digit SMS code sent to ${PhoneCountries.maskPhoneNumber(e164Phone)}. Auto-detection active."
                )
            }

            override fun onCodeAutoRetrievalTimeOut(verificationId: String) {
                activeVerificationId = verificationId
                val current = _state.value
                if (current is PhoneAuthUiState.OtpEntry) {
                    _state.value = current.copy(
                        infoMessage = "Auto-detection timed out. Enter the 6-digit SMS code manually or resend after countdown."
                    )
                }
            }
        }

        val optionsBuilder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(e164Phone)
            .setTimeout(OTP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)

        if (isResend && activeResendToken != null) {
            optionsBuilder.setForceResendingToken(activeResendToken!!)
        }

        try {
            PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
        } catch (e: Exception) {
            Log.e(TAG, "Failed to invoke verifyPhoneNumber", e)
            _state.value = PhoneAuthUiState.PhoneEntry(errorMessage = mapPhoneAuthError(e))
        }
    }

    fun verifyOtp(rawCode: String) {
        val code = rawCode.trim()
        val verificationId = activeVerificationId
        val e164Phone = activeE164Phone

        if (!PhoneCountries.isValidOtpCode(code)) {
            if (!verificationId.isNullOrBlank()) {
                _state.value = PhoneAuthUiState.OtpEntry(
                    e164Phone = e164Phone,
                    verificationId = verificationId,
                    resendSecondsLeft = currentCooldownRemaining(),
                    errorMessage = "Enter the complete 6-digit OTP code."
                )
            }
            return
        }

        if (verificationId.isNullOrBlank()) {
            _state.value = PhoneAuthUiState.PhoneEntry(
                errorMessage = "Your verification session expired. Request a new OTP code."
            )
            return
        }

        val auth = getFirebaseAuthOrNull(context) ?: run {
            _state.value = PhoneAuthUiState.PhoneEntry(
                errorMessage = "Firebase is not configured in this build."
            )
            return
        }

        val credential = try {
            PhoneAuthProvider.getCredential(verificationId, code)
        } catch (e: Exception) {
            _state.value = PhoneAuthUiState.OtpEntry(
                e164Phone = e164Phone,
                verificationId = verificationId,
                resendSecondsLeft = currentCooldownRemaining(),
                errorMessage = mapPhoneAuthError(e)
            )
            return
        }

        signInWithPhoneCredential(auth, credential, e164Phone)
    }

    fun changePhoneNumber() {
        countdownJob?.cancel()
        activeVerificationId = null
        activeResendToken = null
        _state.value = PhoneAuthUiState.PhoneEntry()
    }

    fun dispose() {
        countdownJob?.cancel()
    }

    private fun signInWithPhoneCredential(
        auth: FirebaseAuth,
        credential: PhoneAuthCredential,
        e164Phone: String
    ) {
        _state.value = PhoneAuthUiState.Verifying(e164Phone)
        scope.launch {
            try {
                val result = auth.signInWithCredential(credential).await()
                val user = result.user
                countdownJob?.cancel()
                if (user != null) {
                    activeVerificationId = null
                    activeResendToken = null
                    _state.value = PhoneAuthUiState.Authenticated(user)
                } else {
                    _state.value = PhoneAuthUiState.PhoneEntry(
                        errorMessage = "Authentication returned no user session. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "OTP credential sign-in failed: ${e.javaClass.simpleName}")
                val vid = activeVerificationId
                val message = mapPhoneAuthError(e)
                if (!vid.isNullOrBlank()) {
                    _state.value = PhoneAuthUiState.OtpEntry(
                        e164Phone = e164Phone,
                        verificationId = vid,
                        resendSecondsLeft = currentCooldownRemaining(),
                        errorMessage = message
                    )
                } else {
                    _state.value = PhoneAuthUiState.PhoneEntry(errorMessage = message)
                }
            }
        }
    }

    private fun startResendCountdown(
        e164Phone: String,
        verificationId: String,
        infoMessage: String?
    ) {
        countdownJob?.cancel()
        _state.value = PhoneAuthUiState.OtpEntry(
            e164Phone = e164Phone,
            verificationId = verificationId,
            resendSecondsLeft = OTP_RESEND_COOLDOWN_SECONDS,
            infoMessage = infoMessage
        )
        countdownJob = scope.launch {
            for (remaining in (OTP_RESEND_COOLDOWN_SECONDS - 1) downTo 0) {
                delay(1000L)
                val current = _state.value
                if (current is PhoneAuthUiState.OtpEntry && current.verificationId == verificationId) {
                    _state.value = current.copy(resendSecondsLeft = remaining)
                } else {
                    break
                }
            }
        }
    }

    private fun currentCooldownRemaining(): Int {
        val elapsedMs = System.currentTimeMillis() - lastOtpRequestTimestampMs
        val remaining = ((OTP_RESEND_COOLDOWN_SECONDS * 1000L - elapsedMs) / 1000L).toInt()
        return remaining.coerceAtLeast(0)
    }

    companion object {
        fun mapPhoneAuthError(error: Exception): String {
            return when (error) {
                is FirebaseAuthInvalidCredentialsException -> {
                    when (error.errorCode) {
                        "ERROR_INVALID_VERIFICATION_CODE" ->
                            "Incorrect OTP code. Please double-check the 6-digit SMS code and try again."
                        "ERROR_SESSION_EXPIRED" ->
                            "This OTP code has expired. Tap Resend OTP to receive a new SMS."
                        "ERROR_INVALID_PHONE_NUMBER" ->
                            "Invalid mobile number format. Check your country code and number."
                        else ->
                            error.localizedMessage ?: "Invalid verification code or phone number."
                    }
                }
                is FirebaseTooManyRequestsException ->
                    "Too many SMS requests or daily SMS quota exceeded. Please wait and try again later."
                is FirebaseNetworkException ->
                    "Network connection failed. Check your internet and try again."
                is FirebaseAuthMissingActivityForRecaptchaException ->
                    "Verification challenge requires an active screen. Please try again."
                else -> {
                    val raw = error.localizedMessage.orEmpty()
                    when {
                        raw.contains("quota", ignoreCase = true) ->
                            "SMS quota limit reached for this Firebase project. Try again later."
                        raw.contains("expired", ignoreCase = true) ->
                            "This OTP code has expired. Tap Resend OTP for a new SMS."
                        raw.contains("network", ignoreCase = true) ->
                            "Network error during verification. Check your connection."
                        raw.contains("not authorized", ignoreCase = true) ||
                            raw.contains("app identifier", ignoreCase = true) ||
                            raw.contains("sha", ignoreCase = true) ->
                            "App signing fingerprint (SHA-1/SHA-256) or Play Integrity is not authorized in Firebase Console for Phone Auth."
                        raw.contains("BILLING_NOT_ENABLED", ignoreCase = true) ->
                            "Firebase Phone Auth SMS requires billing enabled or test phone numbers configured in Firebase Console."
                        raw.isNotBlank() -> raw
                        else -> "Verification failed. Please check your connection and try again."
                    }
                }
            }
        }
    }
}
