package com.example.util

import java.security.SecureRandom

data class CountryDialCode(
    val iso: String,
    val name: String,
    val dialCode: String,
    val flag: String,
    val supportsMobile: Boolean = true,
    val supportsLandline: Boolean = true
)

data class ParsedDialTarget(
    val normalized: String,
    val targetKind: DialTargetKind,
    val lineType: String,
    val countryName: String,
    val valid: Boolean,
    val message: String
)

enum class DialTargetKind {
    FEE_CALL_ID,
    BANGLADESH_PSTN,
    INTERNATIONAL_PSTN,
    INVALID
}

object PhoneFormatter {
    private val secureRandom = SecureRandom()
    private val feeCallRegex = Regex("^FC-[0-9]{8}$")
    private val e164Regex = Regex("^\\+[1-9][0-9]{6,14}$")

    val supportedCountries = listOf(
        CountryDialCode("BD", "Bangladesh", "+880", "🇧🇩"),
        CountryDialCode("US", "United States", "+1", "🇺🇸"),
        CountryDialCode("GB", "United Kingdom", "+44", "🇬🇧"),
        CountryDialCode("IN", "India", "+91", "🇮🇳"),
        CountryDialCode("SA", "Saudi Arabia", "+966", "🇸🇦"),
        CountryDialCode("AE", "UAE", "+971", "🇦🇪"),
        CountryDialCode("MY", "Malaysia", "+60", "🇲🇾"),
        CountryDialCode("SG", "Singapore", "+65", "🇸🇬"),
        CountryDialCode("CA", "Canada", "+1", "🇨🇦"),
        CountryDialCode("DE", "Germany", "+49", "🇩🇪"),
        CountryDialCode("AU", "Australia", "+61", "🇦🇺"),
        CountryDialCode("JP", "Japan", "+81", "🇯🇵")
    )

    fun generateRandomFeeCallId(): String {
        val number = 10_000_000 + secureRandom.nextInt(90_000_000)
        return "FC-$number"
    }

    fun isValidFeeCallId(raw: String): Boolean {
        return feeCallRegex.matches(raw.trim().uppercase())
    }

    fun formatDuration(seconds: Long): String {
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hrs > 0) {
            String.format("%02d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format("%02d:%02d", mins, secs)
        }
    }

    fun parseTarget(rawInput: String, defaultCountry: CountryDialCode = supportedCountries.first()): ParsedDialTarget {
        val trimmed = rawInput.trim().uppercase()
        if (trimmed.isEmpty()) {
            return ParsedDialTarget(
                normalized = "",
                targetKind = DialTargetKind.INVALID,
                lineType = "",
                countryName = "",
                valid = false,
                message = "Enter a Free Call ID (FC-XXXXXXXX) or phone number"
            )
        }
        if (trimmed.startsWith("FC")) {
            val digits = trimmed.filter { it.isDigit() }
            val normalized = if (digits.length == 8) "FC-$digits" else trimmed
            return if (feeCallRegex.matches(normalized)) {
                ParsedDialTarget(
                    normalized = normalized,
                    targetKind = DialTargetKind.FEE_CALL_ID,
                    lineType = "Virtual App ID · HD Free",
                    countryName = "Global App-to-App",
                    valid = true,
                    message = "Unlimited free App-to-App voice call"
                )
            } else {
                ParsedDialTarget(
                    normalized = normalized,
                    targetKind = DialTargetKind.INVALID,
                    lineType = "Incomplete ID",
                    countryName = "",
                    valid = false,
                    message = "Free Call ID must be 8 digits (e.g. FC-82749163)"
                )
            }
        }

        val cleanedDigits = rawInput.filter { it.isDigit() || it == '+' }
        val e164 = when {
            cleanedDigits.startsWith("+") -> cleanedDigits
            cleanedDigits.startsWith("00") -> "+" + cleanedDigits.drop(2)
            cleanedDigits.startsWith("0") && defaultCountry.dialCode == "+880" ->
                "+880" + cleanedDigits.drop(1)
            else -> defaultCountry.dialCode + cleanedDigits.trimStart('0')
        }

        if (!e164Regex.matches(e164)) {
            return ParsedDialTarget(
                normalized = e164,
                targetKind = DialTargetKind.INVALID,
                lineType = "Invalid E.164",
                countryName = defaultCountry.name,
                valid = false,
                message = "Enter a valid international E.164 phone number"
            )
        }

        if (e164.startsWith("+880")) {
            val national = e164.removePrefix("+880")
            val isBdMobile = national.length == 10 && Regex("^1[3-9][0-9]{8}$").matches(national)
            val isBdLandline = national.length in 7..9 && Regex("^[2-9][0-9]{6,8}$").matches(national)
            return when {
                isBdMobile -> ParsedDialTarget(
                    normalized = e164,
                    targetKind = DialTargetKind.BANGLADESH_PSTN,
                    lineType = "Bangladesh Mobile (E.164)",
                    countryName = "Bangladesh",
                    valid = true,
                    message = "Subsidized zero-price PSTN route (when funded)"
                )
                isBdLandline -> ParsedDialTarget(
                    normalized = e164,
                    targetKind = DialTargetKind.BANGLADESH_PSTN,
                    lineType = "Bangladesh Landline (E.164)",
                    countryName = "Bangladesh",
                    valid = true,
                    message = "Subsidized zero-price landline route (when funded)"
                )
                else -> ParsedDialTarget(
                    normalized = e164,
                    targetKind = DialTargetKind.INVALID,
                    lineType = "Check BD Number",
                    countryName = "Bangladesh",
                    valid = false,
                    message = "BD mobile: +880 1X-XXXX-XXXX · Landline: +880 2-XXXXXXX"
                )
            }
        }

        val matchedCountry = supportedCountries
            .sortedByDescending { it.dialCode.length }
            .firstOrNull { e164.startsWith(it.dialCode) }
            ?.name ?: "International Destination"

        return ParsedDialTarget(
            normalized = e164,
            targetKind = DialTargetKind.INTERNATIONAL_PSTN,
            lineType = "International Mobile / Landline",
            countryName = matchedCountry,
            valid = true,
            message = "Requires active sponsor subsidy & SIP trunk gateway"
        )
    }

    fun maskNumberForPrivacy(target: String): String {
        if (target.startsWith("FC-")) return target
        if (target.length <= 6) return target
        return target.take(4) + "••••" + target.takeLast(3)
    }
}
