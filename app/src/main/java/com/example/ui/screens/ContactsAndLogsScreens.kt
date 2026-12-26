package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.CallLogEntry
import com.example.model.FeeContact
import com.example.ui.components.GlassAvatar
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPillButton
import com.example.ui.components.GlassStatusBadge
import com.example.ui.theme.LocalGlassPalette

@Composable
fun ContactsScreen(
    contacts: List<FeeContact>,
    onAddContact: (String, String, String, String, Boolean) -> Unit,
    onToggleFavorite: (FeeContact) -> Unit,
    onDeleteContact: (String) -> Unit,
    onBlockTarget: (String, String) -> Unit,
    onReportSpam: (String, String) -> Unit,
    onCallFeeId: (String, String) -> Unit,
    onCallPhone: (String, String) -> Unit
) {
    val palette = LocalGlassPalette.current
    var query by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(contacts, query) {
        if (query.isBlank()) contacts
        else contacts.filter {
            it.displayName.contains(query, true) ||
                it.feeCallId.contains(query, true) ||
                it.phoneNumber.contains(query, true)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Contacts", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("${contacts.size} saved contacts", style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
                }
                IconButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_contact_button")
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = "Add Contact", tint = palette.accentCyan)
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search name, FC ID, or phone") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.accentCyan) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accentCyan,
                    unfocusedBorderColor = palette.glassBorderSubtle,
                    focusedContainerColor = palette.glassFill,
                    unfocusedContainerColor = palette.glassFill
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (filtered.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 22.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text("No contacts yet", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Add a friend by their unique Free Call ID (FC-XXXXXXXX) or an E.164 phone number.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.mutedText
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        GlassPillButton(
                            text = "Add First Contact",
                            icon = Icons.Rounded.PersonAdd,
                            onClick = { showAddDialog = true }
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { contact ->
                ContactRowItem(
                    contact = contact,
                    onToggleFavorite = { onToggleFavorite(contact) },
                    onDelete = { onDeleteContact(contact.id) },
                    onBlock = {
                        onBlockTarget(contact.feeCallId.ifBlank { contact.phoneNumber }, contact.displayName)
                    },
                    onReport = {
                        onReportSpam(contact.feeCallId.ifBlank { contact.phoneNumber }, "Reported from contacts")
                    },
                    onCall = {
                        if (contact.feeCallId.isNotBlank()) onCallFeeId(contact.feeCallId, contact.displayName)
                        else onCallPhone(contact.phoneNumber, contact.displayName)
                    }
                )
            }
        }
    }

    if (showAddDialog) {
        AddContactDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, fcId, phone, fav ->
                onAddContact(name, fcId, phone, "+880", fav)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun ContactRowItem(
    contact: FeeContact,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onBlock: () -> Unit,
    onReport: () -> Unit,
    onCall: () -> Unit
) {
    val palette = LocalGlassPalette.current
    var menuOpen by remember { mutableStateOf(false) }

    GlassCard(onClick = onCall, contentPadding = 12.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                GlassAvatar(name = contact.displayName, size = 44.dp, online = contact.feeCallId.isNotBlank())
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(contact.displayName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = listOf(contact.feeCallId, contact.phoneNumber).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.mutedText
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (contact.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "Favorite",
                        tint = if (contact.favorite) palette.accentAmber else palette.mutedText
                    )
                }
                IconButton(onClick = onCall) {
                    Icon(Icons.Rounded.Call, contentDescription = "Call Contact", tint = palette.accentEmerald)
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = palette.mutedText)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Block User") },
                            leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null) },
                            onClick = { menuOpen = false; onBlock() }
                        )
                        DropdownMenuItem(
                            text = { Text("Report Spam") },
                            leadingIcon = { Icon(Icons.Rounded.Report, contentDescription = null) },
                            onClick = { menuOpen = false; onReport() }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddContactDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var fcId by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var fav by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Contact") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = fcId, onValueChange = { fcId = it.uppercase() }, label = { Text("Free Call ID (FC-XXXXXXXX)") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone (+880... or E.164)") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = fav, onCheckedChange = { fav = it })
                    Text("Pin to Favorites")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, fcId, phone, fav) },
                enabled = name.isNotBlank() && (fcId.isNotBlank() || phone.isNotBlank())
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RecentCallsScreen(
    logs: List<CallLogEntry>,
    onRedial: (CallLogEntry) -> Unit,
    onDeleteLog: (String) -> Unit
) {
    val palette = LocalGlassPalette.current
    val filters = listOf("ALL", "MISSED", "APP_TO_APP", "PSTN", "OFFLINE_NEARBY")
    var selectedFilter by remember { mutableStateOf("ALL") }

    val filtered = remember(logs, selectedFilter) {
        when (selectedFilter) {
            "ALL" -> logs
            "MISSED" -> logs.filter { it.outcome == "MISSED" || it.direction == "MISSED" }
            "PSTN" -> logs.filter { it.callMode.startsWith("PSTN") }
            else -> logs.filter { it.callMode == selectedFilter }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Recent Calls", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { filter ->
                    val active = selectedFilter == filter
                    GlassStatusBadge(
                        label = filter.replace("_", " "),
                        color = if (active) palette.accentCyan else palette.mutedText,
                        dot = active,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { selectedFilter = filter }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 22.dp) {
                    Text(
                        text = "No calls match this filter yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.mutedText
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { log ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    CallLogRowCard(log = log, onRedial = { onRedial(log) })
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 2.dp)
                    ) {
                        IconButton(onClick = { onDeleteLog(log.id) }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "Remove call log",
                                tint = palette.mutedText.copy(alpha = 0.6f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
