package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WifiCalling3
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.calling.NetworkQualitySnapshot
import com.example.model.CallLogEntry
import com.example.model.FeeContact
import com.example.model.SubsidyConfig
import com.example.model.UserProfile
import com.example.ui.components.GlassAvatar
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPillButton
import com.example.ui.components.GlassSectionHeader
import com.example.ui.components.GlassStatusBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassPalette
import com.example.util.CountryDialCode
import com.example.util.DialTargetKind
import com.example.util.PhoneFormatter

@Composable
fun HomeDashboardScreen(
    profile: UserProfile,
    contacts: List<FeeContact>,
    recentLogs: List<CallLogEntry>,
    subsidy: SubsidyConfig,
    networkQuality: NetworkQualitySnapshot,
    gatewayConfigured: Boolean,
    onTogglePresence: () -> Unit,
    onOpenDialer: () -> Unit,
    onOpenAppToApp: () -> Unit,
    onOpenAppToPhone: () -> Unit,
    onOpenNearby: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenRecents: () -> Unit,
    onOpenProfile: () -> Unit,
    onCallFeeId: (String, String) -> Unit,
    onCallPhone: (String, String) -> Unit,
    onCopiedNotice: (String) -> Unit
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var searchQuery by remember { mutableStateOf("") }
    val favorites = remember(contacts) { contacts.filter { it.favorite } }
    val filteredRecent = remember(recentLogs, searchQuery) {
        if (searchQuery.isBlank()) recentLogs.take(4)
        else recentLogs.filter {
            it.peerName.contains(searchQuery, true) || it.peerTarget.contains(searchQuery, true)
        }.take(6)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Profile Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onOpenProfile)
                        .padding(end = 8.dp, top = 4.dp, bottom = 4.dp)
                ) {
                    GlassAvatar(
                        name = profile.displayName,
                        size = 48.dp,
                        online = profile.onlineStatus == "ONLINE"
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${networkQuality.transportLabel} · ${networkQuality.qualityLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.mutedText
                        )
                    }
                }
                GlassStatusBadge(
                    label = profile.onlineStatus,
                    color = when (profile.onlineStatus) {
                        "ONLINE" -> palette.accentEmerald
                        "DND" -> palette.accentCoral
                        "AWAY" -> palette.accentAmber
                        else -> palette.mutedText
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("presence_toggle_badge")
                        .clickable(onClick = onTogglePresence)
                )
            }
        }

        // Virtual Fee Call ID Card
        item {
            GlassCard(
                elevated = true,
                borderColor = palette.accentCyan.copy(alpha = 0.48f),
                shape = RoundedCornerShape(28.dp),
                contentPadding = 18.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MY FREE CALL ID · VIRTUAL",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accentCyan,
                            fontWeight = FontWeight.Bold
                        )
                        GlassStatusBadge(
                            label = "ZERO CHARGE",
                            color = palette.accentEmerald,
                            dot = false
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = profile.feeCallId,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 25.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row {
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(profile.feeCallId))
                                    onCopiedNotice("Copied ${profile.feeCallId}")
                                },
                                modifier = Modifier.testTag("home_copy_id")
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
                                modifier = Modifier.testTag("home_share_id")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share Free Call ID", tint = palette.accentEmerald)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (gatewayConfigured && subsidy.isFundingAvailable) {
                            "PSTN Subsidy Active · \$${"%.2f".format(subsidy.dailyRemainingUsd)} remaining today"
                        } else {
                            "App-to-App HD Free · PSTN trunk awaits owner funding/gateway"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.mutedText
                    )
                }
            }
        }

        // Quick Search Bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search contact, phone, or FC-XXXXXXXX") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.accentCyan) },
                trailingIcon = {
                    if (PhoneFormatter.isValidFeeCallId(searchQuery)) {
                        IconButton(onClick = { onCallFeeId(searchQuery.trim().uppercase(), "") }) {
                            Icon(Icons.Rounded.Call, contentDescription = "Call Free Call ID", tint = palette.accentEmerald)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accentCyan,
                    unfocusedBorderColor = palette.glassBorderSubtle,
                    focusedContainerColor = palette.glassFill,
                    unfocusedContainerColor = palette.glassFill
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_search_input")
            )
        }

        // 4 Calling Mode Tiles (2x2 Grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    CallingModeTile(
                        title = "Online Calling",
                        subtitle = "App-to-App HD Free",
                        icon = Icons.Rounded.WifiCalling3,
                        accent = palette.accentCyan,
                        onClick = onOpenAppToApp,
                        testTag = "tile_online_calling",
                        modifier = Modifier.weight(1f)
                    )
                    CallingModeTile(
                        title = "Local BD / Mobile",
                        subtitle = if (gatewayConfigured && subsidy.isFundingAvailable) "Subsidized \$0" else "Needs Funding",
                        icon = Icons.Rounded.PhoneInTalk,
                        accent = palette.accentEmerald,
                        onClick = onOpenAppToPhone,
                        testTag = "tile_local_calling",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    CallingModeTile(
                        title = "International",
                        subtitle = "Global E.164 PSTN",
                        icon = Icons.Rounded.Public,
                        accent = palette.accentAzure,
                        onClick = onOpenAppToPhone,
                        testTag = "tile_intl_calling",
                        modifier = Modifier.weight(1f)
                    )
                    CallingModeTile(
                        title = "Offline Nearby",
                        subtitle = "BLE & Wi-Fi Direct",
                        icon = Icons.Rounded.Bluetooth,
                        accent = palette.accentAmber,
                        onClick = onOpenNearby,
                        testTag = "tile_nearby_calling",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Smart Dialer CTA strip
        item {
            GlassCard(
                onClick = onOpenDialer,
                contentPadding = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_dialer_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.accentCyan.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Dialpad, contentDescription = null, tint = palette.accentCyan)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Smart Dialer", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Dial Free Call ID or E.164 phone number", style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                        }
                    }
                    GlassStatusBadge(label = "DIAL", color = palette.accentCyan, dot = false)
                }
            }
        }

        // Favorites Row
        item {
            GlassSectionHeader(title = "Favorite Contacts", actionLabel = "See All", onAction = onOpenContacts)
            Spacer(modifier = Modifier.height(8.dp))
            if (favorites.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                    Text(
                        text = "Star contacts to pin them here for one-tap free calling.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.mutedText
                    )
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(favorites, key = { it.id }) { contact ->
                        GlassCard(
                            onClick = {
                                if (contact.feeCallId.isNotBlank()) onCallFeeId(contact.feeCallId, contact.displayName)
                                else onCallPhone(contact.phoneNumber, contact.displayName)
                            },
                            contentPadding = 12.dp,
                            modifier = Modifier.width(110.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                GlassAvatar(name = contact.displayName, size = 44.dp, online = contact.feeCallId.isNotBlank())
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = contact.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (contact.feeCallId.isNotBlank()) "Free HD" else "PSTN",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.accentEmerald
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Calls Preview
        item {
            GlassSectionHeader(title = "Recent Calls", actionLabel = "History", onAction = onOpenRecents)
        }
        if (filteredRecent.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    Text(
                        text = "No calls yet. Start a free App-to-App call or scan nearby devices offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.mutedText
                    )
                }
            }
        } else {
            items(filteredRecent, key = { it.id }) { log ->
                CallLogRowCard(
                    log = log,
                    onRedial = {
                        if (log.callMode == "APP_TO_APP") onCallFeeId(log.peerTarget, log.peerName)
                        else onCallPhone(log.peerTarget, log.peerName)
                    }
                )
            }
        }
    }
}

@Composable
private fun CallingModeTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    GlassCard(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        contentPadding = 14.dp,
        modifier = modifier.testTag(testTag)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = palette.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CallLogRowCard(
    log: CallLogEntry,
    onRedial: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val dirIcon = when {
        log.outcome == "MISSED" || log.direction == "MISSED" -> Icons.Rounded.CallMissed
        log.direction == "INCOMING" -> Icons.Rounded.CallReceived
        else -> Icons.Rounded.CallMade
    }
    val dirTint = when {
        log.outcome == "MISSED" || log.outcome == "SUBSIDY_UNAVAILABLE" -> palette.accentCoral
        log.callMode == "APP_TO_APP" -> palette.accentCyan
        log.callMode == "OFFLINE_NEARBY" -> palette.accentAmber
        else -> palette.accentEmerald
    }
    GlassCard(
        onClick = onRedial,
        contentPadding = 13.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(dirTint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(dirIcon, contentDescription = null, tint = dirTint, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = log.peerName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${log.peerTarget} · ${log.outcome.replace("_", " ")}",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (log.durationSeconds > 0) PhoneFormatter.formatDuration(log.durationSeconds) else "—",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = log.callMode.replace("_", " "),
                    style = MaterialTheme.typography.labelMedium,
                    color = dirTint
                )
            }
        }
    }
}

@Composable
fun SmartDialerScreen(
    subsidy: SubsidyConfig,
    gatewayConfigured: Boolean,
    onCallFeeId: (String) -> Unit,
    onCallPhone: (String) -> Unit
) {
    val palette = LocalGlassPalette.current
    var dialText by remember { mutableStateOf("") }
    var selectedCountry by remember { mutableStateOf(PhoneFormatter.supportedCountries.first()) }
    var showCountryMenu by remember { mutableStateOf(false) }

    val parsed = remember(dialText, selectedCountry) {
        PhoneFormatter.parseTarget(dialText, selectedCountry)
    }

    val dialKeys = listOf(
        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
        listOf("+" to "E.164", "0" to "FC-", "#" to "")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Smart Dialer", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                Box {
                    GlassStatusBadge(
                        label = "${selectedCountry.flag} ${selectedCountry.dialCode}",
                        color = palette.accentCyan,
                        dot = false,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("country_selector_chip")
                            .clickable { showCountryMenu = true }
                    )
                    DropdownMenu(expanded = showCountryMenu, onDismissRequest = { showCountryMenu = false }) {
                        PhoneFormatter.supportedCountries.forEach { country ->
                            DropdownMenuItem(
                                text = { Text("${country.flag} ${country.name} (${country.dialCode})") },
                                onClick = {
                                    selectedCountry = country
                                    showCountryMenu = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            GlassCard(elevated = true, modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = dialText.ifEmpty { "Enter number or FC ID" },
                            fontFamily = JetBrainsMono,
                            fontSize = if (dialText.length > 13) 22.sp else 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (dialText.isEmpty()) palette.mutedText else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (dialText.isNotEmpty()) {
                            IconButton(
                                onClick = { dialText = dialText.dropLast(1) },
                                modifier = Modifier.testTag("dialer_backspace")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Backspace", tint = palette.mutedText)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (dialText.isNotEmpty()) {
                        val badgeColor = when {
                            !parsed.valid -> palette.accentCoral
                            parsed.targetKind == DialTargetKind.FEE_CALL_ID -> palette.accentCyan
                            gatewayConfigured && subsidy.isFundingAvailable -> palette.accentEmerald
                            else -> palette.accentAmber
                        }
                        GlassStatusBadge(label = parsed.lineType.ifEmpty { parsed.countryName }, color = badgeColor)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = parsed.message,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.mutedText
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassStatusBadge(
                                label = "FC- ID",
                                color = palette.accentCyan,
                                dot = false,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { dialText = "FC-" }
                            )
                            GlassStatusBadge(
                                label = "+880 BD",
                                color = palette.accentEmerald,
                                dot = false,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        selectedCountry = PhoneFormatter.supportedCountries.first()
                                        dialText = "+8801"
                                    }
                            )
                        }
                    }
                }
            }
        }

        // Frosted Liquid Glass Keypad
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            dialKeys.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    row.forEach { (digit, letters) ->
                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .testTag("key_$digit")
                                .clip(CircleShape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(palette.highlightTop.copy(alpha = if (palette.isDark) 0.16f else 0.9f), palette.glassFill)
                                    )
                                )
                                .border(1.dp, palette.glassBorderSubtle, CircleShape)
                                .clickable {
                                    dialText += if (digit == "0" && dialText.isEmpty()) "0" else digit
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = digit,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (letters.isNotEmpty()) {
                                    Text(
                                        text = letters,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.mutedText,
                                        modifier = Modifier.clickable {
                                            if (letters == "FC-") dialText = "FC-"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            GlassPillButton(
                text = when {
                    parsed.targetKind == DialTargetKind.FEE_CALL_ID -> "Call Free (HD)"
                    parsed.valid && gatewayConfigured && subsidy.isFundingAvailable -> "Call Zero-Price PSTN"
                    parsed.valid -> "Check PSTN Availability"
                    else -> "Enter Number or ID"
                },
                icon = Icons.Rounded.Call,
                enabled = parsed.valid,
                testTag = "dialer_call_button",
                onClick = {
                    if (parsed.targetKind == DialTargetKind.FEE_CALL_ID) onCallFeeId(parsed.normalized)
                    else onCallPhone(parsed.normalized)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
