package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPillButton
import com.example.ui.components.GlassStatusBadge
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.PulsingGlassRing
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassPalette

@Composable
fun SplashScreen() {
    val palette = LocalGlassPalette.current
    val transition = rememberInfiniteTransition(label = "splash")
    val scale by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing)),
        label = "logoScale"
    )

    LiquidGlassBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PulsingGlassRing(
                    color = palette.accentCyan,
                    modifier = Modifier.size(136.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .scale(scale)
                            .clip(RoundedCornerShape(28.dp))
                            .border(1.5.dp, Color(0x66FFFFFF), RoundedCornerShape(28.dp))
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_feecall_fg),
                            contentDescription = "Free Call",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(modifier = Modifier.height(28.dp))
                Text(
                    text = "FREE CALL",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    letterSpacing = 2.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Talk Free. Connect Everywhere.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.accentCyan
                )
            }
        }
    }
}

@Composable
fun WelcomeScreen(onContinue: () -> Unit) {
    val palette = LocalGlassPalette.current
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_welcome_hero) else null

    LiquidGlassBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassStatusBadge(label = "ZERO USER CHARGE", color = palette.accentEmerald)
                        Text(
                            text = "HD · E2EE",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.mutedText
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    GlassCard(
                        elevated = true,
                        contentPadding = 0.dp,
                        shape = RoundedCornerShape(30.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AsyncImage(
                            model = R.drawable.img_welcome_hero,
                            contentDescription = "Global Free Voice Network",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                        )
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                    Text(
                        text = "Talk Free.\nConnect Everywhere.",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Unlimited App-to-App HD calls, sponsor-funded PSTN calling when available, unique virtual Free Call IDs, and offline nearby voice mesh.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.mutedText,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))

                    FeatureRowCard(
                        icon = Icons.Rounded.Call,
                        title = "App-to-App Free HD",
                        subtitle = "Unlimited encrypted voice worldwide with WebRTC signaling.",
                        tint = palette.accentCyan
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FeatureRowCard(
                        icon = Icons.Rounded.Public,
                        title = "Subsidized PSTN / SIP",
                        subtitle = "Bangladesh & global mobile/landlines funded by sponsors — never hidden fees.",
                        tint = palette.accentEmerald
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FeatureRowCard(
                        icon = Icons.Rounded.Bluetooth,
                        title = "Offline Nearby Mesh",
                        subtitle = "Local Bluetooth LE & Wi-Fi Direct voice calls without internet.",
                        tint = palette.accentAzure
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    GlassPillButton(
                        text = "Get Started Free",
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        onClick = onContinue,
                        testTag = "welcome_continue_button",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureRowCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    tint: Color
) {
    val palette = LocalGlassPalette.current
    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tint.copy(alpha = 0.16f))
                    .border(1.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.mutedText
                )
            }
        }
    }
}

@Composable
fun FeeCallIdGenerationScreen(
    candidateId: String,
    defaultName: String,
    isClaiming: Boolean,
    feedback: String?,
    onRegenerate: () -> Unit,
    onClaim: (String) -> Unit
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var displayName by remember(defaultName) { mutableStateOf(defaultName) }

    LiquidGlassBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                elevated = true,
                shape = RoundedCornerShape(32.dp),
                contentPadding = 24.dp,
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GlassStatusBadge(label = "STEP 2 · VIRTUAL IDENTITY", color = palette.accentCyan)
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(palette.accentAzure, palette.accentEmerald))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Your Unique Free Call ID",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Guaranteed duplicate-free. Share it with friends so they can call you free without knowing your real SIM number.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.mutedText,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))

                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = palette.accentCyan.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = 16.dp
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = candidateId,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 28.sp,
                                color = palette.accentCyan,
                                letterSpacing = 1.5.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = onRegenerate,
                                    modifier = Modifier.testTag("regenerate_id_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Generate another ID", tint = MaterialTheme.colorScheme.onSurface)
                                }
                                IconButton(
                                    onClick = { clipboard.setText(AnnotatedString(candidateId)) },
                                    modifier = Modifier.testTag("copy_new_id_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy ID", tint = MaterialTheme.colorScheme.onSurface)
                                }
                                IconButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "Call me free on Free Call! My ID: $candidateId")
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share Free Call ID"))
                                    },
                                    modifier = Modifier.testTag("share_new_id_button")
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share ID", tint = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(80) },
                        label = { Text("Display Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accentCyan,
                            unfocusedBorderColor = palette.glassBorderSubtle
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("display_name_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Note: FC-XXXXXXXX IDs are virtual app identifiers, not real SIM phone numbers.",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.mutedText,
                        textAlign = TextAlign.Center
                    )

                    if (feedback != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = feedback,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.accentEmerald,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    GlassPillButton(
                        text = if (isClaiming) "Reserving ID..." else "Claim & Start Calling",
                        enabled = !isClaiming && displayName.isNotBlank(),
                        onClick = { onClaim(displayName) },
                        testTag = "claim_id_button",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
