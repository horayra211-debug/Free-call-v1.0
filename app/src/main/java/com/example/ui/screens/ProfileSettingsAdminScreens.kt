package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.auth.PhoneCountries
import com.example.model.BlockedUserEntry
import com.example.model.CallLogEntry
import com.example.model.SpamReportEntry
import com.example.model.SponsorFunding
import com.example.model.SubsidyConfig
import com.example.model.TelecomProvider
import com.example.model.UserProfile
import com.example.ui.components.GlassAvatar
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPillButton
import com.example.ui.components.GlassStatusBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassPalette

@Composable
fun ProfileScreen(
    profile: UserProfile,
    isAdmin: Boolean,
    onUpdateName: (String) -> Unit,
    onUpdatePresence: (String) -> Unit,
    onRequestVerifiedPhone: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenAdmin: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showNameDialog by remember { mutableStateOf(false) }
    var showPhoneDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Profile", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        item {
            GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    GlassAvatar(name = profile.displayName, size = 76.dp, online = profile.onlineStatus == "ONLINE")
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(profile.displayName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        IconButton(onClick = { showNameDialog = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit Name", tint = palette.accentCyan)
                        }
                    }
                    val accountLabel = when {
                        profile.verifiedPhoneNumber.isNotBlank() ->
                            PhoneCountries.maskPhoneNumber(profile.verifiedPhoneNumber)
                        profile.email.isNotBlank() -> profile.email
                        else -> "Verified Mobile Account"
                    }
                    Text(accountLabel, style = MaterialTheme.typography.bodyMedium, color = palette.mutedText)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GlassStatusBadge(label = profile.feeCallId, color = palette.accentCyan)
                        IconButton(
                            onClick = { clipboard.setText(AnnotatedString(profile.feeCallId)) },
                            modifier = Modifier.testTag("profile_copy_id")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Free Call ID", tint = palette.accentCyan)
                        }
                        IconButton(
                            onClick = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Talk free with me on Free Call! ID: ${profile.feeCallId}")
                                }
                                context.startActivity(Intent.createChooser(share, "Share Free Call ID"))
                            },
                            modifier = Modifier.testTag("profile_share_id")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share Free Call ID", tint = palette.accentEmerald)
                        }
                    }
                    Text(
                        text = "Free Call ID · Real phone number stays private",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.mutedText
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ONLINE", "AWAY", "DND", "OFFLINE").forEach { st ->
                            val selected = profile.onlineStatus == st
                            GlassStatusBadge(
                                label = st,
                                color = if (selected) palette.accentEmerald else palette.mutedText,
                                dot = selected
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ONLINE", "AWAY", "DND", "OFFLINE").forEach { st ->
                            TextButton(onClick = { onUpdatePresence(st) }) {
                                Text(st.take(3), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
        item {
            GlassCard(onClick = { showPhoneDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = palette.accentEmerald)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Verified Telecom Number", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                text = profile.verifiedPhoneNumber.ifBlank { "Optional · Real SIM / E.164 caller ID" },
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.mutedText
                            )
                        }
                    }
                    GlassStatusBadge(label = profile.verifiedPhoneStatus, color = palette.accentEmerald, dot = false)
                }
            }
        }
        item {
            GlassCard(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth().testTag("profile_open_settings")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = palette.accentCyan)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Settings", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text("Theme, HD audio, call waiting & forwarding", style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                    }
                }
            }
        }
        item {
            GlassCard(onClick = onOpenPrivacy, modifier = Modifier.fillMaxWidth().testTag("profile_open_privacy")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = palette.accentAzure)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Privacy & Security", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text("Blocked users, spam protection & permissions", style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                    }
                }
            }
        }
        if (isAdmin) {
            item {
                GlassCard(
                    onClick = onOpenAdmin,
                    borderColor = palette.accentAmber.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth().testTag("profile_open_admin")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = palette.accentAmber)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Call Subsidy & Admin Dashboard", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Budgets, sponsors, SIP providers & fraud monitor", style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                        }
                    }
                }
            }
        }
    }

    if (showNameDialog) {
        var name by remember { mutableStateOf(profile.displayName) }
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text("Update Display Name") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { onUpdateName(name); showNameDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showNameDialog = false }) { Text("Cancel") } }
        )
    }

    if (showPhoneDialog) {
        var phone by remember { mutableStateOf(profile.verifiedPhoneNumber) }
        AlertDialog(
            onDismissRequest = { showPhoneDialog = false },
            title = { Text("Verified Telecom Number") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "App-only FC-XXXXXXXX IDs are virtual identifiers, not SIM numbers. Submit a real E.164 phone number if you need verified caller ID.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("+8801XXXXXXXXX") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = { onRequestVerifiedPhone(phone); showPhoneDialog = false }) { Text("Request Verification") }
            },
            dismissButton = { TextButton(onClick = { showPhoneDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun SettingsScreen(
    themeMode: String,
    profile: UserProfile,
    onSelectTheme: (String) -> Unit,
    onUpdateCallSettings: (Boolean?, Boolean?, Boolean?, String?) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalGlassPalette.current
    var forwardingNum by remember(profile.callForwardingNumber) { mutableStateOf(profile.callForwardingNumber) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
                Text("Settings", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Liquid Glass Appearance", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("DARK", "LIGHT", "SYSTEM").forEach { mode ->
                            GlassPillButton(
                                text = mode,
                                primary = themeMode == mode,
                                onClick = { onSelectTheme(mode) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("HD Opus Audio", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Adaptive noise suppression & echo cancellation", style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                        }
                        Switch(checked = profile.hdAudioEnabled, onCheckedChange = { onUpdateCallSettings(null, it, null, null) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Call Waiting", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Alert during an active App-to-App call", style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                        }
                        Switch(checked = profile.callWaitingEnabled, onCheckedChange = { onUpdateCallSettings(it, null, null, null) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Call Forwarding", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Forward incoming calls where supported", style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                        }
                        Switch(checked = profile.callForwardingEnabled, onCheckedChange = { onUpdateCallSettings(null, null, it, forwardingNum) })
                    }
                    OutlinedTextField(
                        value = forwardingNum,
                        onValueChange = { forwardingNum = it },
                        label = { Text("Forwarding Target (FC ID or E.164)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    GlassPillButton(
                        text = "Save Forwarding Target",
                        primary = false,
                        onClick = { onUpdateCallSettings(null, null, null, forwardingNum) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = palette.accentCyan)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Free Call · v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "Talk Free. Connect Everywhere. Secured with Firebase Phone Auth & private Free Call IDs.",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.mutedText
                        )
                    }
                }
            }
        }
        item {
            GlassPillButton(
                text = "Sign Out",
                icon = Icons.AutoMirrored.Rounded.ExitToApp,
                destructive = true,
                testTag = "settings_sign_out_button",
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun PrivacySecurityScreen(
    blockedUsers: List<BlockedUserEntry>,
    spamReports: List<SpamReportEntry>,
    onUnblock: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalGlassPalette.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
                Text("Privacy & Security", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        item {
            GlassCard(elevated = true, borderColor = palette.accentEmerald.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = palette.accentEmerald)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Security Safeguards Active", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Text("• Encrypted voice signaling & strict participant-only rules", style = MaterialTheme.typography.bodyMedium, color = palette.mutedText)
                    Text("• Zero administrator credentials stored in the mobile app", style = MaterialTheme.typography.bodyMedium, color = palette.mutedText)
                    Text("• Rate limits & daily fair-use caps protect sponsor funding", style = MaterialTheme.typography.bodyMedium, color = palette.mutedText)
                    Text("• Virtual FC-XXXXXXXX IDs keep your SIM number private", style = MaterialTheme.typography.bodyMedium, color = palette.mutedText)
                }
            }
        }
        item {
            Text("Blocked Users (${blockedUsers.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        if (blockedUsers.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No blocked callers.", style = MaterialTheme.typography.bodyMedium, color = palette.mutedText)
                }
            }
        } else {
            items(blockedUsers, key = { it.id }) { blocked ->
                GlassCard(contentPadding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(blocked.displayName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(blocked.blockedTarget, fontFamily = JetBrainsMono, color = palette.mutedText)
                        }
                        IconButton(onClick = { onUnblock(blocked.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Unblock", tint = palette.accentCoral)
                        }
                    }
                }
            }
        }
        item {
            Text("Submitted Spam Reports (${spamReports.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        items(spamReports, key = { it.id }) { rep ->
            GlassCard(contentPadding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(rep.targetIdentifier, fontFamily = JetBrainsMono, color = MaterialTheme.colorScheme.onSurface)
                        Text(rep.reason, style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                    }
                    GlassStatusBadge(label = rep.status, color = palette.accentAmber, dot = false)
                }
            }
        }
    }
}

@Composable
fun AdminSubsidyDashboardScreen(
    isAdmin: Boolean,
    subsidy: SubsidyConfig,
    users: List<UserProfile>,
    callLogs: List<CallLogEntry>,
    sponsors: List<SponsorFunding>,
    providers: List<TelecomProvider>,
    spamReports: List<SpamReportEntry>,
    onSaveSubsidy: (SubsidyConfig) -> Unit,
    onAddSponsor: (String, Double, String) -> Unit,
    onAddProvider: (String, String, String, Double) -> Unit,
    onResolveSpam: (String, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalGlassPalette.current

    if (!isAdmin) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accentCoral)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Administrator Access Only", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("Subsidy budgets, sponsors, and SIP trunk configuration are restricted to verified administrators.", style = MaterialTheme.typography.bodyMedium, color = palette.mutedText)
                    Spacer(modifier = Modifier.height(14.dp))
                    GlassPillButton(text = "Go Back", onClick = onBack)
                }
            }
        }
        return
    }

    var dailyBudgetText by remember(subsidy.dailyBudgetUsd) { mutableStateOf(subsidy.dailyBudgetUsd.toString()) }
    var monthlyBudgetText by remember(subsidy.monthlyBudgetUsd) { mutableStateOf(subsidy.monthlyBudgetUsd.toString()) }
    var minuteCapText by remember(subsidy.perUserDailyMinuteCap) { mutableStateOf(subsidy.perUserDailyMinuteCap.toString()) }
    var pstnToggle by remember(subsidy.pstnEnabled) { mutableStateOf(subsidy.pstnEnabled) }
    var intlToggle by remember(subsidy.internationalEnabled) { mutableStateOf(subsidy.internationalEnabled) }
    var showSponsorDialog by remember { mutableStateOf(false) }
    var showProviderDialog by remember { mutableStateOf(false) }

    val onlineCount = users.count { it.onlineStatus == "ONLINE" }
    val appMinutes = callLogs.filter { it.callMode == "APP_TO_APP" }.sumOf { it.durationSeconds } / 60
    val pstnMinutes = callLogs.filter { it.callMode == "PSTN_LOCAL" }.sumOf { it.durationSeconds } / 60
    val intlMinutes = callLogs.filter { it.callMode == "PSTN_INTERNATIONAL" }.sumOf { it.durationSeconds } / 60

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
                Text("Admin Subsidy & Ops", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        // System KPIs
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                AdminKpiCard("Users", "${users.size}", "$onlineCount online", palette.accentCyan, Modifier.weight(1f))
                AdminKpiCard("App Min", "$appMinutes", "Free HD", palette.accentEmerald, Modifier.weight(1f))
                AdminKpiCard("PSTN", "$pstnMinutes / $intlMinutes", "Loc / Intl", palette.accentAmber, Modifier.weight(1f))
            }
        }
        // Budget Management
        item {
            GlassCard(elevated = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Subsidy Budget Controls", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        GlassStatusBadge(label = subsidy.gatewayStatus, color = palette.accentAmber)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Enable Subsidized Local PSTN")
                        Switch(checked = pstnToggle, onCheckedChange = { pstnToggle = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Enable International PSTN")
                        Switch(checked = intlToggle, onCheckedChange = { intlToggle = it })
                    }
                    OutlinedTextField(value = dailyBudgetText, onValueChange = { dailyBudgetText = it }, label = { Text("Daily Budget (USD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = monthlyBudgetText, onValueChange = { monthlyBudgetText = it }, label = { Text("Monthly Budget (USD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = minuteCapText, onValueChange = { minuteCapText = it }, label = { Text("Per-User Daily Minute Cap") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    GlassPillButton(
                        text = "Save Subsidy Policy",
                        onClick = {
                            onSaveSubsidy(
                                subsidy.copy(
                                    pstnEnabled = pstnToggle,
                                    internationalEnabled = intlToggle,
                                    dailyBudgetUsd = dailyBudgetText.toDoubleOrNull() ?: subsidy.dailyBudgetUsd,
                                    monthlyBudgetUsd = monthlyBudgetText.toDoubleOrNull() ?: subsidy.monthlyBudgetUsd,
                                    perUserDailyMinuteCap = minuteCapText.toLongOrNull() ?: subsidy.perUserDailyMinuteCap
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        // Sponsors
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Sponsor Funding (${sponsors.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                IconButton(onClick = { showSponsorDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Sponsor", tint = palette.accentEmerald)
                }
            }
        }
        items(sponsors, key = { it.id }) { s ->
            GlassCard(contentPadding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(s.sponsorName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(s.regionScope, style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                    }
                    Text("\$${"%.2f".format(s.remainingAmountUsd)} left", fontFamily = JetBrainsMono, color = palette.accentEmerald, fontWeight = FontWeight.Bold)
                }
            }
        }
        // Telecom Providers
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("SIP / Telecom Providers (${providers.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                IconButton(onClick = { showProviderDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Provider", tint = palette.accentCyan)
                }
            }
        }
        items(providers, key = { it.id }) { p ->
            GlassCard(contentPadding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(p.providerName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text("${p.protocol} · ${p.regionCoverage} · \$${p.ratePerMinuteUsd}/min", style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                    }
                    GlassStatusBadge(label = p.healthStatus, color = palette.accentAmber, dot = false)
                }
            }
        }
        // Fraud / Spam Queue
        item {
            Text("Fraud & Spam Queue (${spamReports.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        items(spamReports, key = { it.id }) { r ->
            GlassCard(contentPadding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(r.targetIdentifier, fontFamily = JetBrainsMono, color = MaterialTheme.colorScheme.onSurface)
                        Text(r.reason, style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                    }
                    IconButton(onClick = { onResolveSpam(r.id, "RESOLVED") }) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Mark Resolved", tint = palette.accentEmerald)
                    }
                }
            }
        }
    }

    if (showSponsorDialog) {
        var name by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("100") }
        var scope by remember { mutableStateOf("Bangladesh & Global") }
        AlertDialog(
            onDismissRequest = { showSponsorDialog = false },
            title = { Text("Add Sponsor Funding") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Sponsor Name") })
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Pledged USD") })
                    OutlinedTextField(value = scope, onValueChange = { scope = it }, label = { Text("Region Scope") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddSponsor(name, amount.toDoubleOrNull() ?: 0.0, scope)
                    showSponsorDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showSponsorDialog = false }) { Text("Cancel") } }
        )
    }

    if (showProviderDialog) {
        var name by remember { mutableStateOf("") }
        var region by remember { mutableStateOf("Bangladesh & Global") }
        var rate by remember { mutableStateOf("0.02") }
        AlertDialog(
            onDismissRequest = { showProviderDialog = false },
            title = { Text("Register SIP Provider") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SIP credentials must remain strictly in your server-side gateway.", style = MaterialTheme.typography.labelMedium)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Provider Name") })
                    OutlinedTextField(value = region, onValueChange = { region = it }, label = { Text("Coverage") })
                    OutlinedTextField(value = rate, onValueChange = { rate = it }, label = { Text("USD / min") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddProvider(name, "SIP_TLS", region, rate.toDoubleOrNull() ?: 0.02)
                    showProviderDialog = false
                }) { Text("Register") }
            },
            dismissButton = { TextButton(onClick = { showProviderDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminKpiCard(
    title: String,
    value: String,
    sub: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    GlassCard(contentPadding = 12.dp, borderColor = color.copy(alpha = 0.45f), modifier = modifier) {
        Column {
            Text(title, style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
            Text(value, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold)
            Text(sub, style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
        }
    }
}
