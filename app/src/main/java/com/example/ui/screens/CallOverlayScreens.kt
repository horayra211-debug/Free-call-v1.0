package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ActiveCallUiState
import com.example.ui.components.GlassAvatar
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPillButton
import com.example.ui.components.GlassStatusBadge
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.PulsingGlassRing
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassPalette
import com.example.util.PhoneFormatter

@Composable
fun CallOverlayScreen(
    call: ActiveCallUiState,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleBluetooth: () -> Unit,
    onToggleHold: () -> Unit,
    onReportSpam: (String) -> Unit
) {
    val palette = LocalGlassPalette.current
    var showDtmf by remember { mutableStateOf(false) }
    var dtmfBuffer by remember { mutableStateOf("") }

    BackHandler(enabled = call.status == "UNAVAILABLE" || call.status == "ENDED") {
        onEnd()
    }

    LiquidGlassBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Call Mode & Quality Header
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GlassStatusBadge(
                        label = call.mode.label.uppercase(),
                        color = when (call.status) {
                            "UNAVAILABLE" -> palette.accentAmber
                            "CONNECTED" -> palette.accentEmerald
                            else -> palette.accentCyan
                        }
                    )
                    if (call.spamWarning) {
                        Spacer(modifier = Modifier.height(8.dp))
                        GlassStatusBadge(label = "SPAM RISK DETECTED", color = palette.accentCoral)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (call.status == "CONNECTED") "${call.qualityLabel} · ${call.rttMs}ms" else call.status,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.mutedText
                    )
                }

                // Center Avatar + Caller Identity + Timer
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PulsingGlassRing(
                        color = when (call.status) {
                            "UNAVAILABLE" -> palette.accentAmber
                            "INCOMING", "RINGING", "DIALING" -> palette.accentCyan
                            else -> palette.accentEmerald
                        },
                        modifier = Modifier.size(164.dp)
                    ) {
                        GlassAvatar(
                            name = call.peerName.ifBlank { "FC" },
                            size = 112.dp,
                            accentColor = if (call.status == "UNAVAILABLE") palette.accentAmber else palette.accentCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                    Text(
                        text = call.peerName.ifBlank { "Unknown" },
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = call.peerTarget,
                        fontFamily = JetBrainsMono,
                        color = palette.accentCyan,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (call.status == "CONNECTED" || call.status == "HOLD") {
                        Text(
                            text = PhoneFormatter.formatDuration(call.durationSeconds),
                            fontFamily = JetBrainsMono,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    GlassCard(contentPadding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = call.statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (call.status == "UNAVAILABLE") palette.accentAmber else palette.mutedText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (call.waitingCall != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        GlassCard(
                            borderColor = palette.accentCyan,
                            contentPadding = 12.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = palette.accentCyan)
                                Text(
                                    "Call Waiting: ${call.waitingCall.callerName} (${call.waitingCall.callerFeeCallId})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Bottom Controls
                when (call.status) {
                    "INCOMING" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                RoundCallButton(
                                    icon = Icons.Rounded.CallEnd,
                                    label = "Decline",
                                    color = palette.accentCoral,
                                    onClick = onDecline,
                                    testTag = "incoming_decline_button"
                                )
                                RoundCallButton(
                                    icon = Icons.Rounded.Call,
                                    label = "Accept Free",
                                    color = palette.accentEmerald,
                                    onClick = onAccept,
                                    testTag = "incoming_accept_button"
                                )
                            }
                            GlassPillButton(
                                text = "Report Spam",
                                icon = Icons.Rounded.Report,
                                primary = false,
                                onClick = { onReportSpam(call.peerTarget) }
                            )
                        }
                    }
                    "UNAVAILABLE", "ENDED" -> {
                        GlassPillButton(
                            text = "Close",
                            onClick = onEnd,
                            testTag = "call_close_button",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (showDtmf) {
                                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(dtmfBuffer.ifEmpty { "DTMF Keypad" }, fontFamily = JetBrainsMono, color = palette.accentCyan)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                                            listOf("1", "2", "3", "4", "5", "6").forEach { d ->
                                                Text(
                                                    text = d,
                                                    fontFamily = JetBrainsMono,
                                                    fontSize = 18.sp,
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .clip(CircleShape)
                                                        .clickable { dtmfBuffer += d }
                                                        .padding(10.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                CallControlToggle(
                                    icon = if (call.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                    label = if (call.muted) "Muted" else "Mute",
                                    active = call.muted,
                                    onClick = onToggleMute
                                )
                                CallControlToggle(
                                    icon = Icons.Rounded.VolumeUp,
                                    label = "Speaker",
                                    active = call.speakerOn,
                                    onClick = onToggleSpeaker
                                )
                                CallControlToggle(
                                    icon = Icons.Rounded.BluetoothAudio,
                                    label = "Bluetooth",
                                    active = call.bluetoothOn,
                                    onClick = onToggleBluetooth
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                CallControlToggle(
                                    icon = if (call.status == "HOLD") Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    label = if (call.status == "HOLD") "Resume" else "Hold",
                                    active = call.status == "HOLD",
                                    onClick = onToggleHold
                                )
                                CallControlToggle(
                                    icon = Icons.Rounded.Dialpad,
                                    label = "Keypad",
                                    active = showDtmf,
                                    onClick = { showDtmf = !showDtmf }
                                )
                                CallControlToggle(
                                    icon = Icons.Rounded.Report,
                                    label = "Report",
                                    active = false,
                                    onClick = { onReportSpam(call.peerTarget) }
                                )
                            }
                            RoundCallButton(
                                icon = Icons.Rounded.CallEnd,
                                label = "End Call",
                                color = palette.accentCoral,
                                onClick = onEnd,
                                testTag = "active_end_call_button"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlToggle(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalGlassPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(if (active) palette.accentCyan else palette.glassFillElevated)
                .border(1.dp, if (active) Color.White else palette.glassBorderSubtle, CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color(0xFF001C2A) else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(25.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
    }
}

@Composable
private fun RoundCallButton(
    icon: ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .testTag(testTag)
                .clip(CircleShape)
                .background(color)
                .border(1.5.dp, Color(0x66FFFFFF), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(32.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
