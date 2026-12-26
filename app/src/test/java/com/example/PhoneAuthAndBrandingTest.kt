package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.auth.PhoneAuthManager
import com.example.auth.PhoneAuthUiState
import com.example.auth.PhoneCountries
import com.example.auth.PhoneValidationResult
import com.example.util.PhoneFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhoneAuthAndBrandingTest {

    @Test
    fun `default country is Bangladesh plus 880`() {
        assertEquals("BD", PhoneCountries.BANGLADESH.isoCode)
        assertEquals("+880", PhoneCountries.BANGLADESH.dialCode)
        assertEquals(PhoneCountries.BANGLADESH, PhoneCountries.all.first())
    }

    @Test
    fun `validates Bangladesh mobile numbers with or without trunk zero`() {
        val withZero = PhoneCountries.normalizeAndValidate(PhoneCountries.BANGLADESH, "01712-345678")
        assertTrue(withZero is PhoneValidationResult.Valid)
        assertEquals("+8801712345678", (withZero as PhoneValidationResult.Valid).e164)

        val withoutZero = PhoneCountries.normalizeAndValidate(PhoneCountries.BANGLADESH, "1812345678")
        assertTrue(withoutZero is PhoneValidationResult.Valid)
        assertEquals("+8801812345678", (withoutZero as PhoneValidationResult.Valid).e164)

        val pastedE164 = PhoneCountries.normalizeAndValidate(PhoneCountries.BANGLADESH, "+8801912345678")
        assertTrue(pastedE164 is PhoneValidationResult.Valid)
        assertEquals("+8801912345678", (pastedE164 as PhoneValidationResult.Valid).e164)

        val invalidPrefix = PhoneCountries.normalizeAndValidate(PhoneCountries.BANGLADESH, "0271234567")
        assertTrue(invalidPrefix is PhoneValidationResult.Invalid)

        val tooShort = PhoneCountries.normalizeAndValidate(PhoneCountries.BANGLADESH, "017123")
        assertTrue(tooShort is PhoneValidationResult.Invalid)
    }

    @Test
    fun `validates international mobile numbers`() {
        val india = PhoneCountries.all.first { it.isoCode == "IN" }
        val inRes = PhoneCountries.normalizeAndValidate(india, "9876543210")
        assertEquals("+919876543210", (inRes as PhoneValidationResult.Valid).e164)

        val us = PhoneCountries.all.first { it.isoCode == "US" }
        val usRes = PhoneCountries.normalizeAndValidate(us, "415 555 0199")
        assertEquals("+14155550199", (usRes as PhoneValidationResult.Valid).e164)

        val uae = PhoneCountries.all.first { it.isoCode == "AE" }
        val aeRes = PhoneCountries.normalizeAndValidate(uae, "050 123 4567")
        assertEquals("+971501234567", (aeRes as PhoneValidationResult.Valid).e164)
    }

    @Test
    fun `validates 6-digit OTP code strictly and rejects malformed codes`() {
        assertTrue(PhoneCountries.isValidOtpCode("482913"))
        assertFalse(PhoneCountries.isValidOtpCode("12345"))
        assertFalse(PhoneCountries.isValidOtpCode("1234567"))
        assertFalse(PhoneCountries.isValidOtpCode("12a456"))
        assertFalse(PhoneCountries.isValidOtpCode(""))
    }

    @Test
    fun `masks real phone numbers to protect user privacy`() {
        val masked = PhoneCountries.maskPhoneNumber("+8801712345678")
        assertTrue(masked.startsWith("+880"))
        assertTrue(masked.endsWith("5678"))
        assertFalse(masked.contains("171234"))
    }

    @Test
    fun `verifyOtp rejects invalid format or expired session without faking login`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val manager = PhoneAuthManager(context, scope)

        manager.verifyOtp("12345")
        assertTrue(manager.state.value is PhoneAuthUiState.PhoneEntry)

        manager.verifyOtp("654321")
        val state = manager.state.value
        assertTrue(
            "Expired or missing verification session must stay unauthenticated with error",
            state is PhoneAuthUiState.PhoneEntry && !state.errorMessage.isNullOrBlank()
        )
        manager.dispose()
    }

    @Test
    fun `branding strings are updated to Free Call and virtual ID format is preserved`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Free Call", context.getString(R.string.app_name))
        assertTrue(context.getString(R.string.notification_channel_calls_desc).contains("Free Call"))
        assertTrue(context.getString(R.string.label_virtual_id_disclaimer).contains("Free Call ID"))
        assertFalse(context.getString(R.string.label_virtual_id_disclaimer).contains("Fee Call"))

        val generatedIds = (1..25).map { PhoneFormatter.generateRandomFeeCallId() }.toSet()
        assertTrue("Generated Free Call IDs should be unique and match FC-XXXXXXXX", generatedIds.all { PhoneFormatter.isValidFeeCallId(it) })
        assertTrue("Expected high entropy unique IDs", generatedIds.size >= 24)
    }
}
