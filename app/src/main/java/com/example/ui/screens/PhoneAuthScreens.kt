package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.CountryDialOption
import com.example.auth.PhoneAuthManager
import com.example.auth.PhoneAuthUiState
import com.example.auth.PhoneCountries
import com.example.auth.PhoneValidationResult
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPillButton
import com.example.ui.components.GlassStatusBadge
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.PulsingGlassRing
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassPalette

@Composable
fun PhoneAuthFlowScreen(
    firebaseConfigured: Boolean,
    onAuthenticated: () -> Unit,
    onOpenOfflineNearby: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { PhoneAuthManager(context, scope) }
    val authState by manager.state.collectAsStateWithLifecycle()

    var selectedCountry by remember { mutableStateOf(PhoneCountries.BANGLADESH) }
    var rawPhoneInput by remember { mutableStateOf("") }

    DisposableEffect(manager) {
        onDispose { manager.dispose() }
    }

    LaunchedEffect(authState) {
        if (authState is PhoneAuthUiState.Authenticated) {
            onAuthenticated()
        }
    }

    val isOtpStep = authState is PhoneAuthUiState.OtpEntry || authState is PhoneAuthUiState.Verifying

    LiquidGlassBackdrop {
        AnimatedContent(
            targetState = isOtpStep,
            transitionSpec = {
                if (targetState) {
                    (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 3 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { it / 3 } + fadeOut())
                }
            },
            label = "phoneAuthFlow"
        ) { showOtp ->
            if (showOtp) {
                OtpVerificationScreen(
                    state = authState,
                    onVerify = { code -> manager.verifyOtp(code) },
                    onResend = {
                        val phone = when (val st = authState) {
                            is PhoneAuthUiState.OtpEntry -> st.e164Phone
                            is PhoneAuthUiState.Verifying -> st.e164Phone
                            else -> ""
                        }
                        if (phone.isNotBlank()) {
                            manager.sendOtp(phone, isResend = true)
                        }
                    },
                    onChangePhone = { manager.changePhoneNumber() }
                )
            } else {
                PhoneLoginScreen(
                    selectedCountry = selectedCountry,
                    rawPhoneInput = rawPhoneInput,
                    isSending = authState is PhoneAuthUiState.SendingOtp,
                    authError = (authState as? PhoneAuthUiState.PhoneEntry)?.errorMessage,
                    firebaseConfigured = firebaseConfigured,
                    onSelectCountry = { selectedCountry = it },
                    onPhoneChange = { rawPhoneInput = it },
                    onSubmitPhone = { e164 -> manager.sendOtp(e164, isResend = false) },
                    onOpenOfflineNearby = onOpenOfflineNearby
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneLoginScreen(
    selectedCountry: CountryDialOption,
    rawPhoneInput: String,
    isSending: Boolean,
    authError: String?,
    firebaseConfigured: Boolean,
    onSelectCountry: (CountryDialOption) -> Unit,
    onPhoneChange: (String) -> Unit,
    onSubmitPhone: (String) -> Unit,
    onOpenOfflineNearby: () -> Unit
) {
    val palette = LocalGlassPalette.current
    var showCountrySheet by remember { mutableStateOf(false) }
    var localValidationError by remember { mutableStateOf<String?>(null) }
    var legalDialogTitle by remember { mutableStateOf<String?>(null) }

    val validation = remember(selectedCountry, rawPhoneInput) {
        if (rawPhoneInput.isBlank()) null
        else PhoneCountries.normalizeAndValidate(selectedCountry, rawPhoneInput)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            elevated = true,
            shape = RoundedCornerShape(32.dp),
            contentPadding = 24.dp,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PulsingGlassRing(
                    color = palette.accentCyan,
                    modifier = Modifier.size(96.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.5.dp, Color(0x70FFFFFF), RoundedCornerShape(22.dp))
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_feecall_fg),
                            contentDescription = "Free Call Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                GlassStatusBadge(label = "FREE CALL · SMS OTP", color = palette.accentEmerald)
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Welcome to Free Call",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Connect with anyone, anywhere.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.mutedText,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Country Picker Pill
                GlassCard(
                    onClick = { showCountrySheet = true },
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = 14.dp,
                    borderColor = palette.accentCyan.copy(alpha = 0.35f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("country_picker_button")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = selectedCountry.flagEmoji,
                                fontSize = 24.sp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = selectedCountry.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Country Code ${selectedCountry.dialCode}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.accentCyan
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Choose Country",
                            tint = palette.mutedText
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Mobile Number Field
                OutlinedTextField(
                    value = rawPhoneInput,
                    onValueChange = { updated ->
                        val filtered = updated.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' }
                        onPhoneChange(filtered.take(18))
                        localValidationError = null
                    },
                    label = { Text("Mobile Number") },
                    placeholder = { Text(selectedCountry.sampleHint) },
                    leadingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                tint = palette.accentCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = selectedCountry.dialCode,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Done
                    ),
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accentCyan,
                        unfocusedBorderColor = palette.glassBorderSubtle,
                        focusedLabelColor = palette.accentCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("phone_number_input")
                )

                if (validation is PhoneValidationResult.Valid) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = palette.accentEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Ready to verify: ${validation.e164}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accentEmerald
                        )
                    }
                }

                val displayError = localValidationError ?: authError
                if (!displayError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phone_auth_error_banner"),
                        borderColor = palette.accentCoral.copy(alpha = 0.55f),
                        contentPadding = 12.dp,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = displayError,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.accentCoral,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (!firebaseConfigured) {
                    Spacer(modifier = Modifier.height(12.dp))
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("firebase_missing_notice"),
                        borderColor = palette.accentAmber.copy(alpha = 0.6f),
                        contentPadding = 14.dp,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Firebase Phone Auth Setup Required",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.accentAmber
                            )
                            Text(
                                text = "This build does not include google-services.json. Add GOOGLE_SERVICES_JSON_BASE64 in GitHub Secrets, enable Phone Auth in Firebase Console, and rebuild to receive real SMS OTP codes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedText
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                if (isSending) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CircularProgressIndicator(
                            color = palette.accentCyan,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Sending verification SMS...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.accentCyan
                        )
                    }
                } else {
                    GlassPillButton(
                        text = "Continue",
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        enabled = !isSending,
                        testTag = "phone_continue_button",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            when (val res = PhoneCountries.normalizeAndValidate(selectedCountry, rawPhoneInput)) {
                                is PhoneValidationResult.Valid -> {
                                    localValidationError = null
                                    onSubmitPhone(res.e164)
                                }
                                is PhoneValidationResult.Invalid -> {
                                    localValidationError = res.message
                                }
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                GlassPillButton(
                    text = "Offline Nearby Calling (No Internet)",
                    icon = Icons.Rounded.Bluetooth,
                    primary = false,
                    testTag = "open_offline_nearby_button",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenOfflineNearby
                )

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = palette.accentEmerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Your real number stays private from other users.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.mutedText
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(
                        onClick = { legalDialogTitle = "Terms of Service" },
                        modifier = Modifier.testTag("terms_of_service_link")
                    ) {
                        Text(
                            text = "Terms of Service",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accentCyan,
                            textDecoration = TextDecoration.Underline
                        )
                    }
                    Text("·", color = palette.mutedText)
                    TextButton(
                        onClick = { legalDialogTitle = "Privacy Policy" },
                        modifier = Modifier.testTag("privacy_policy_link")
                    ) {
                        Text(
                            text = "Privacy Policy",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accentCyan,
                            textDecoration = TextDecoration.Underline
                        )
                    }
                }
            }
        }
    }

    if (showCountrySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var searchQuery by remember { mutableStateOf("") }
        val filtered = remember(searchQuery) {
            val q = searchQuery.trim()
            if (q.isEmpty()) PhoneCountries.all
            else PhoneCountries.all.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.dialCode.contains(q) ||
                    it.isoCode.contains(q, ignoreCase = true)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showCountrySheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Select Country",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search country or code...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(filtered, key = { it.isoCode }) { country ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectCountry(country)
                                    showCountrySheet = false
                                }
                                .padding(vertical = 12.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(country.flagEmoji, fontSize = 22.sp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = country.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = country.dialCode,
                                fontFamily = JetBrainsMono,
                                color = if (country.isoCode == selectedCountry.isoCode) {
                                    palette.accentCyan
                                } else {
                                    palette.mutedText
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        HorizontalDivider(color = palette.glassBorderSubtle.copy(alpha = 0.35f))
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    if (legalDialogTitle != null) {
        val isTerms = legalDialogTitle == "Terms of Service"
        AlertDialog(
            onDismissRequest = { legalDialogTitle = null },
            title = { Text(legalDialogTitle ?: "") },
            text = {
                Text(
                    if (isTerms) {
                        "By using Free Call, you agree to use your verified mobile number lawfully and not to spam, harass, or abuse Free Call IDs or subsidized PSTN calling channels."
                    } else {
                        "Free Call verifies your phone number securely with Firebase Phone Authentication. We never store plaintext OTP codes, never expose your real SIM number in the public Free Call ID directory, and protect all account records with strict zero-trust Firestore rules."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { legalDialogTitle = null }) { Text("Close") }
            }
        )
    }
}

@Composable
fun OtpVerificationScreen(
    state: PhoneAuthUiState,
    onVerify: (String) -> Unit,
    onResend: () -> Unit,
    onChangePhone: () -> Unit
) {
    BackHandler(onBack = onChangePhone)

    val palette = LocalGlassPalette.current
    var otpCode by remember { mutableStateOf("") }
    var lastAutoSubmitted by remember { mutableStateOf("") }

    val isVerifying = state is PhoneAuthUiState.Verifying
    val e164Phone = when (state) {
        is PhoneAuthUiState.OtpEntry -> state.e164Phone
        is PhoneAuthUiState.Verifying -> state.e164Phone
        else -> ""
    }
    val resendSecondsLeft = (state as? PhoneAuthUiState.OtpEntry)?.resendSecondsLeft ?: 0
    val errorMessage = (state as? PhoneAuthUiState.OtpEntry)?.errorMessage
    val infoMessage = (state as? PhoneAuthUiState.OtpEntry)?.infoMessage

    // Auto-submit once 6 valid digits are entered or pasted
    LaunchedEffect(otpCode, isVerifying) {
        if (!isVerifying && otpCode.length == 6 && otpCode != lastAutoSubmitted) {
            lastAutoSubmitted = otpCode
            onVerify(otpCode)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            elevated = true,
            shape = RoundedCornerShape(32.dp),
            contentPadding = 24.dp,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start
                ) {
                    IconButton(
                        onClick = onChangePhone,
                        modifier = Modifier.testTag("otp_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Change phone number",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(palette.accentAzure, palette.accentCyan))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sms,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Verify Phone Number",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Enter the 6-digit SMS code sent to\n${PhoneCountries.maskPhoneNumber(e164Phone)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.mutedText,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                // 6-digit segmented Liquid Glass OTP input
                BasicTextField(
                    value = otpCode,
                    onValueChange = { updated ->
                        val digits = updated.filter { it.isDigit() }.take(6)
                        otpCode = digits
                        if (digits.length < 6) {
                            lastAutoSubmitted = ""
                        }
                    },
                    enabled = !isVerifying,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    cursorBrush = SolidColor(palette.accentCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("otp_code_input"),
                    decorationBox = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                        ) {
                            for (idx in 0 until 6) {
                                val char = otpCode.getOrNull(idx)?.toString() ?: ""
                                val isActive = idx == otpCode.length || (idx == 5 && otpCode.length == 6)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(58.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(palette.glassFill)
                                        .border(
                                            width = if (isActive) 2.dp else 1.dp,
                                            color = when {
                                                errorMessage != null -> palette.accentCoral.copy(alpha = 0.7f)
                                                isActive -> palette.accentCyan
                                                char.isNotEmpty() -> palette.accentEmerald.copy(alpha = 0.65f)
                                                else -> palette.glassBorderSubtle
                                            },
                                            shape = RoundedCornerShape(16.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = char,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 22.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                )

                if (!infoMessage.isNullOrBlank() && errorMessage == null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = infoMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.accentCyan,
                        textAlign = TextAlign.Center
                    )
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("otp_error_banner"),
                        borderColor = palette.accentCoral.copy(alpha = 0.55f),
                        contentPadding = 12.dp,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.accentCoral,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                if (isVerifying) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CircularProgressIndicator(
                            color = palette.accentCyan,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Verifying OTP securely...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.accentCyan
                        )
                    }
                } else {
                    GlassPillButton(
                        text = "Verify OTP",
                        icon = Icons.Rounded.CheckCircle,
                        enabled = PhoneCountries.isValidOtpCode(otpCode),
                        testTag = "verify_otp_button",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onVerify(otpCode) }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (resendSecondsLeft > 0) {
                    Text(
                        text = "Resend OTP in ${resendSecondsLeft}s",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.mutedText,
                        modifier = Modifier.testTag("otp_resend_countdown")
                    )
                } else {
                    TextButton(
                        enabled = !isVerifying,
                        onClick = {
                            otpCode = ""
                            lastAutoSubmitted = ""
                            onResend()
                        },
                        modifier = Modifier.testTag("resend_otp_button")
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = palette.accentCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Resend OTP",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accentCyan
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    enabled = !isVerifying,
                    onClick = onChangePhone,
                    modifier = Modifier.testTag("change_phone_button")
                ) {
                    Text(
                        text = "Change Phone Number",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.mutedText
                    )
                }
            }
        }
    }
}
