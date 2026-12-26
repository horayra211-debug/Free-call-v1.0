package com.example.auth

/**
 * Country definition for international mobile number login (default: Bangladesh +880).
 */
data class CountryDialOption(
    val isoCode: String,
    val name: String,
    val dialCode: String,
    val flagEmoji: String,
    val minLocalDigits: Int,
    val maxLocalDigits: Int,
    val sampleHint: String,
    val stripLeadingZero: Boolean = true
)

sealed interface PhoneValidationResult {
    data class Valid(val e164: String, val localDigits: String) : PhoneValidationResult
    data class Invalid(val message: String) : PhoneValidationResult
}

object PhoneCountries {
    val BANGLADESH = CountryDialOption(
        isoCode = "BD",
        name = "Bangladesh",
        dialCode = "+880",
        flagEmoji = "🇧🇩",
        minLocalDigits = 10,
        maxLocalDigits = 10,
        sampleHint = "01712-345678"
    )

    val all: List<CountryDialOption> = listOf(
        BANGLADESH,
        CountryDialOption("IN", "India", "+91", "🇮🇳", 10, 10, "98765-43210"),
        CountryDialOption("PK", "Pakistan", "+92", "🇵🇰", 10, 10, "300-1234567"),
        CountryDialOption("SA", "Saudi Arabia", "+966", "🇸🇦", 9, 9, "50-123-4567"),
        CountryDialOption("AE", "United Arab Emirates", "+971", "🇦🇪", 9, 9, "50-123-4567"),
        CountryDialOption("QA", "Qatar", "+974", "🇶🇦", 8, 8, "3312-3456", stripLeadingZero = false),
        CountryDialOption("KW", "Kuwait", "+965", "🇰🇼", 8, 8, "5001-2345", stripLeadingZero = false),
        CountryDialOption("OM", "Oman", "+968", "🇴🇲", 8, 8, "9212-3456", stripLeadingZero = false),
        CountryDialOption("MY", "Malaysia", "+60", "🇲🇾", 9, 10, "12-345-6789"),
        CountryDialOption("SG", "Singapore", "+65", "🇸🇬", 8, 8, "8123-4567", stripLeadingZero = false),
        CountryDialOption("GB", "United Kingdom", "+44", "🇬🇧", 10, 10, "7700-900123"),
        CountryDialOption("US", "United States", "+1", "🇺🇸", 10, 10, "415-555-0199", stripLeadingZero = false),
        CountryDialOption("CA", "Canada", "+1", "🇨🇦", 10, 10, "416-555-0199", stripLeadingZero = false),
        CountryDialOption("AU", "Australia", "+61", "🇦🇺", 9, 9, "412-345-678"),
        CountryDialOption("DE", "Germany", "+49", "🇩🇪", 10, 11, "151-23456789"),
        CountryDialOption("IT", "Italy", "+39", "🇮🇹", 9, 10, "312-345-6789", stripLeadingZero = false),
        CountryDialOption("JP", "Japan", "+81", "🇯🇵", 10, 10, "90-1234-5678"),
        CountryDialOption("KR", "South Korea", "+82", "🇰🇷", 9, 10, "10-1234-5678"),
        CountryDialOption("TR", "Turkey", "+90", "🇹🇷", 10, 10, "532-123-4567"),
        CountryDialOption("EG", "Egypt", "+20", "🇪🇬", 10, 10, "10-1234-5678")
    )

    private val e164Regex = Regex("^\\+[1-9][0-9]{6,14}$")
    private val otpRegex = Regex("^[0-9]{6}$")

    fun normalizeAndValidate(country: CountryDialOption, rawInput: String): PhoneValidationResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return PhoneValidationResult.Invalid("Enter your mobile number to continue.")
        }

        val digitsOnly = trimmed.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) {
            return PhoneValidationResult.Invalid("Enter digits only for your mobile number.")
        }

        // If user pasted full E.164 starting with this country's dial code, strip the prefix.
        val dialDigits = country.dialCode.removePrefix("+")
        var local = if (trimmed.startsWith("+") && digitsOnly.startsWith(dialDigits)) {
            digitsOnly.removePrefix(dialDigits)
        } else {
            digitsOnly
        }

        if (country.stripLeadingZero && local.startsWith("0")) {
            local = local.trimStart('0')
        }

        if (country.isoCode == "BD" && local.length == 10 && !local.startsWith("1")) {
            return PhoneValidationResult.Invalid("Bangladesh mobile numbers must start with 01 (e.g. 01712345678).")
        }

        if (local.length < country.minLocalDigits || local.length > country.maxLocalDigits) {
            val expected = if (country.minLocalDigits == country.maxLocalDigits) {
                "${country.minLocalDigits} digits"
            } else {
                "${country.minLocalDigits}–${country.maxLocalDigits} digits"
            }
            return PhoneValidationResult.Invalid(
                "Enter a valid ${country.name} mobile number ($expected, e.g. ${country.sampleHint})."
            )
        }

        val e164 = "${country.dialCode}$local"
        if (!e164Regex.matches(e164)) {
            return PhoneValidationResult.Invalid("Invalid international phone number format.")
        }
        return PhoneValidationResult.Valid(e164 = e164, localDigits = local)
    }

    fun isValidOtpCode(code: String): Boolean = otpRegex.matches(code.trim())

    /**
     * Masks middle digits so raw phone numbers are protected in UI hints and diagnostic messages.
     */
    fun maskPhoneNumber(e164: String): String {
        val clean = e164.trim()
        if (clean.length <= 6) return clean
        val visibleSuffix = clean.takeLast(4)
        val prefix = clean.take(if (clean.startsWith("+880")) 4 else 3)
        val maskedCount = (clean.length - prefix.length - visibleSuffix.length).coerceAtLeast(3)
        return "$prefix ${"•".repeat(maskedCount)} $visibleSuffix"
    }
}
