package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiCalling3
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.calling.NetworkQualitySnapshot
import com.example.model.FeeCallDirectoryEntry
import com.example.model.NearbyPeer
import com.example.model.SubsidyConfig
import com.example.ui.components.GlassAvatar
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPillButton
import com.example.ui.components.GlassStatusBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassPalette
import com.example.util.PhoneFormatter

@Composable
fun AppToAppCallingScreen(
    lookupResult: FeeCallDirectoryEntry?,
    lookupStatus: String?,
    networkQuality: NetworkQualitySnapshot,
    onLookup: (String) -> Unit,
    onCallPeer: (String, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalGlassPalette.current
    var targetId by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
                Text("App-to-App Free Calling", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        item {
            GlassCard(elevated = true, borderColor = palette.accentCyan.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WifiCalling3, contentDescription = null, tint = palette.accentCyan)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("WebRTC HD Voice", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                        GlassStatusBadge(label = "UNLIMITED FREE", color = palette.accentEmerald)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Network: ${networkQuality.transportLabel} · ${networkQuality.qualityLabel} · Est. RTT ${networkQuality.estimatedRttMs}ms",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.mutedText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Uses real-time encrypted Firestore SDP/ICE signaling. Zero per-minute charge worldwide.",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.mutedText
                    )
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Find User by Free Call ID", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    OutlinedTextField(
                        value = targetId,
                        onValueChange = { targetId = it.uppercase() },
                        label = { Text("FC-XXXXXXXX") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.accentCyan) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentCyan, unfocusedBorderColor = palette.glassBorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_to_app_search_input")
                    )
                    GlassPillButton(
                        text = "Search Directory",
                        icon = Icons.Rounded.Search,
                        onClick = { onLookup(targetId) },
                        testTag = "app_to_app_lookup_button",
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (lookupStatus != null) {
                        Text(lookupStatus, style = MaterialTheme.typography.bodyMedium, color = palette.mutedText)
                    }
                }
            }
        }
        if (lookupResult != null) {
            item {
                GlassCard(elevated = true, borderColor = palette.accentEmerald.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlassAvatar(name = lookupResult.displayName, size = 48.dp, online = lookupResult.onlineStatus == "ONLINE")
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(lookupResult.displayName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(lookupResult.feeCallId, fontFamily = JetBrainsMono, color = palette.accentCyan)
                                Text("Status: ${lookupResult.onlineStatus}", style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                            }
                        }
                        GlassPillButton(
                            text = "Call",
                            icon = Icons.Rounded.Call,
                            onClick = { onCallPeer(lookupResult.feeCallId, lookupResult.displayName) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AppToPhoneCallingScreen(
    subsidy: SubsidyConfig,
    gatewayConfigured: Boolean,
    verifiedCallerId: String,
    onCallPstn: (String, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalGlassPalette.current
    var phoneInput by remember { mutableStateOf("+8801") }
    val parsed = remember(phoneInput) { PhoneFormatter.parseTarget(phoneInput) }
    val dailyProgress = if (subsidy.dailyBudgetUsd > 0) (subsidy.dailySpentUsd / subsidy.dailyBudgetUsd).toFloat().coerceIn(0f, 1f) else 1f

    val presets = listOf(
        Triple("Bangladesh Mobile", "+8801711", "Mobile · 013–019"),
        Triple("Dhaka Landline", "+8802", "BTCL Landline"),
        Triple("United States", "+1", "Mobile & Landline"),
        Triple("United Kingdom", "+44", "Mobile & Landline"),
        Triple("Saudi Arabia", "+966", "Mobile & Landline"),
        Triple("Malaysia", "+60", "Mobile & Landline")
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
                Text("App-to-Phone (PSTN)", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        // Honest Subsidy Status Banner
        item {
            val active = gatewayConfigured && subsidy.isFundingAvailable
            val accent = if (active) palette.accentEmerald else palette.accentAmber
            GlassCard(elevated = true, borderColor = accent.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (active) Icons.Rounded.PhoneInTalk else Icons.Rounded.Warning, contentDescription = null, tint = accent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (active) "Sponsor Subsidy Active" else "Service Currently Unavailable",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        GlassStatusBadge(label = if (active) "\$0 USER" else "PAUSED", color = accent)
                    }
                    Text(
                        text = when {
                            !gatewayConfigured -> "No authorized SIP trunk / FreeSWITCH gateway is connected yet. External phone calls never pretend to be free — they pause cleanly until owner funding and carrier trunk credentials are deployed server-side."
                            !subsidy.isFundingAvailable -> "Daily or monthly sponsor budget is currently paused or depleted. Try App-to-App free HD calling instead."
                            else -> "Funded via ${subsidy.activeProviderName}. Caller ID: ${verifiedCallerId.ifBlank { "Verified Platform Trunk" }}."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.mutedText
                    )
                    LinearProgressIndicator(
                        progress = { 1f - dailyProgress },
                        color = accent,
                        trackColor = palette.glassBorderSubtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Daily Remaining: \$${"%.2f".format(subsidy.dailyRemainingUsd)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Cap: ${subsidy.perUserDailyMinuteCap} min/day",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.mutedText
                        )
                    }
                }
            }
        }

        // E.164 Dial Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter E.164 Phone Number", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Bangladesh or International E.164") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentEmerald, unfocusedBorderColor = palette.glassBorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pstn_number_input")
                    )
                    if (phoneInput.isNotBlank()) {
                        GlassStatusBadge(
                            label = "${parsed.lineType} · ${parsed.countryName}",
                            color = if (parsed.valid) palette.accentEmerald else palette.accentCoral
                        )
                    }
                    GlassPillButton(
                        text = if (gatewayConfigured && subsidy.isFundingAvailable) "Place Zero-Price Call" else "Verify Route & Status",
                        icon = Icons.Rounded.Public,
                        enabled = parsed.valid,
                        testTag = "pstn_call_button",
                        onClick = { onCallPstn(parsed.normalized, parsed.countryName) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            Text("Supported Destinations", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        items(presets) { (title, prefix, subtitle) ->
            GlassCard(
                onClick = { phoneInput = prefix },
                contentPadding = 13.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(subtitle, style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                    }
                    Text(prefix, fontFamily = JetBrainsMono, color = palette.accentCyan, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun OfflineNearbyCallingScreen(
    localFeeCallId: String,
    isScanning: Boolean,
    isAdvertising: Boolean,
    statusText: String,
    peers: List<NearbyPeer>,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onToggleBeacon: (Boolean) -> Unit,
    onCallPeer: (NearbyPeer) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalGlassPalette.current
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_nearby_mesh) else null
    var pairingPeer by remember { mutableStateOf<NearbyPeer?>(null) }
    var permissionDeniedNote by remember { mutableStateOf(false) }

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants.values.any { it }
        if (ok) {
            permissionDeniedNote = false
            onStartScan()
        } else {
            permissionDeniedNote = true
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
                Text("Offline Nearby Calling", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        item {
            GlassCard(elevated = true, contentPadding = 0.dp, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
                AsyncImage(
                    model = R.drawable.img_nearby_mesh,
                    contentDescription = "Offline Nearby Mesh",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = palette.accentAmber.copy(alpha = 0.45f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = palette.accentAmber, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "No mobile data or internet needed. Uses Bluetooth LE discovery & Wi-Fi Direct local P2P audio strictly within nearby radio range (not unlimited distance).",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.mutedText
                    )
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Local Node: $localFeeCallId", fontFamily = JetBrainsMono, color = palette.accentCyan, fontWeight = FontWeight.Bold)
                            Text(statusText, style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                        }
                        GlassStatusBadge(label = if (isScanning) "SCANNING" else "IDLE", color = if (isScanning) palette.accentEmerald else palette.mutedText)
                    }
                    if (permissionDeniedNote) {
                        Text(
                            "Grant Bluetooth / Nearby Wi-Fi / Microphone permissions to discover nearby devices.",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accentCoral
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        GlassPillButton(
                            text = if (isScanning) "Stop Scan" else "Scan Nearby",
                            icon = Icons.Rounded.BluetoothSearching,
                            testTag = "nearby_scan_button",
                            onClick = {
                                if (isScanning) onStopScan() else permissionLauncher.launch(requiredPermissions)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GlassPillButton(
                            text = if (isAdvertising) "Hide Beacon" else "Broadcast",
                            icon = Icons.Rounded.Sensors,
                            primary = false,
                            testTag = "nearby_broadcast_button",
                            onClick = { onToggleBeacon(!isAdvertising) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        item {
            Text("Discovered Nearby Devices (${peers.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        if (peers.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                    Text(
                        text = "No Free Call devices detected nearby yet. Enable Bluetooth & Wi-Fi Direct on another compatible device within range and tap Scan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.mutedText
                    )
                }
            }
        } else {
            items(peers, key = { it.id }) { peer ->
                GlassCard(onClick = { pairingPeer = peer }, contentPadding = 14.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.accentEmerald.copy(alpha = 0.16f))
                                    .border(1.dp, palette.accentEmerald.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = palette.accentEmerald)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(peer.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text("${peer.transport} · ${peer.rssiDbm} dBm · ${peer.feeCallId}", style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                            }
                        }
                        Icon(Icons.Rounded.SignalCellularAlt, contentDescription = "Signal strength", tint = palette.accentCyan)
                    }
                }
            }
        }
    }

    pairingPeer?.let { peer ->
        AlertDialog(
            onDismissRequest = { pairingPeer = null },
            title = { Text("Secure Nearby Pairing") },
            text = {
                Text("Confirm pairing PIN ${peer.pairingCode} with ${peer.name} (${peer.transport}) before starting local P2P audio.")
            },
            confirmButton = {
                TextButton(onClick = {
                    val selected = peer
                    pairingPeer = null
                    onCallPeer(selected)
                }) { Text("Pair & Call") }
            },
            dismissButton = {
                TextButton(onClick = { pairingPeer = null }) { Text("Cancel") }
            }
        )
    }
}
