package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.ActionLogEntity
import com.example.data.db.WakePhraseEntity
import com.example.data.prefs.EminiSettings
import com.example.engine.WakeEngineStatus
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkOnAccent
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LiquidAmber
import com.example.ui.theme.LiquidCyan
import com.example.ui.theme.LiquidMint
import com.example.ui.theme.LiquidViolet

data class PermissionStatuses(
    val micGranted: Boolean,
    val notificationsGranted: Boolean,
    val overlayGranted: Boolean,
    val accessibilityConnected: Boolean,
    val notificationListenerConnected: Boolean,
    val isDefaultAssistant: Boolean,
    val linkedAppsCount: Int
)

@Composable
fun PermissionsScreen(
    statuses: PermissionStatuses,
    settings: EminiSettings,
    wakeEngineStatus: WakeEngineStatus,
    wakePhrases: List<WakePhraseEntity>,
    actionLogs: List<ActionLogEntity>,
    onRequestMic: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestAssistantRole: () -> Unit,
    onRequestOverlay: () -> Unit,
    onToggleOverlayService: (Boolean) -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestNotificationListener: () -> Unit,
    onAddQuickTile: () -> Unit,
    onToggleOnDeviceWake: (Boolean) -> Unit,
    onTogglePauseScreenOff: (Boolean) -> Unit,
    onTogglePauseBatterySaver: (Boolean) -> Unit,
    onToggleSpeakReplies: (Boolean) -> Unit,
    onToggleAllowWithoutEmini: (Boolean) -> Unit,
    onToggleWebSearchAuto: (Boolean) -> Unit,
    onAddWakePhrase: (String) -> Unit,
    onToggleWakePhrase: (WakePhraseEntity) -> Unit,
    onDeleteWakePhrase: (WakePhraseEntity) -> Unit,
    onClearLogs: () -> Unit
) {
    var newPhrase by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "control_header") {
            Column {
                Text("Control & Wake", style = MaterialTheme.typography.headlineMedium, color = InkPrimary)
                Text(
                    "Permissions, zero-mic assistant role, custom wake words & ${statuses.linkedAppsCount} discoverable apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
        }

        // Default Assistant Role highlight (no continuous mic indicator!)
        item(key = "role_assistant_card") {
            GlassCard(modifier = Modifier.fillMaxWidth(), highlighted = statuses.isDefaultAssistant) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Assistant, contentDescription = null, tint = LiquidCyan)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Default Digital Assistant", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                Text(
                                    "Wake via power button or corner swipe with zero continuous background microphone indicator.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                        }
                        if (statuses.isDefaultAssistant) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Enabled", tint = LiquidMint)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRequestAssistantRole,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("set_default_assistant_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = LiquidCyan, contentColor = InkOnAccent)
                        ) {
                            Text(if (statuses.isDefaultAssistant) "Manage Role" else "Set as Default")
                        }
                        OutlinedButton(onClick = onAddQuickTile, modifier = Modifier.weight(1f)) {
                            Text("Add QS Tile")
                        }
                    }
                }
            }
        }

        // Special & Runtime Permissions
        item(key = "permissions_list") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("SYSTEM PERMISSIONS", style = MaterialTheme.typography.labelSmall, color = InkMuted, modifier = Modifier.padding(start = 4.dp))

                PermissionRow(
                    icon = Icons.Rounded.Mic,
                    title = "Microphone",
                    subtitle = "Needed only while actively listening to your voice command.",
                    granted = statuses.micGranted,
                    actionLabel = "Grant",
                    onAction = onRequestMic
                )
                PermissionRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Post Notifications",
                    subtitle = "Displays active floating assistant controls when enabled.",
                    granted = statuses.notificationsGranted,
                    actionLabel = "Grant",
                    onAction = onRequestNotifications
                )
                PermissionRow(
                    icon = Icons.Rounded.Layers,
                    title = "Floating Overlay Pill",
                    subtitle = "Liquid glass Siri trigger bubble floating over other apps.",
                    granted = statuses.overlayGranted,
                    actionLabel = "Allow",
                    onAction = onRequestOverlay,
                    trailingSwitch = {
                        if (statuses.overlayGranted) {
                            Switch(
                                checked = settings.overlayWakeEnabled,
                                onCheckedChange = onToggleOverlayService,
                                colors = SwitchDefaults.colors(checkedThumbColor = LiquidCyan)
                            )
                        }
                    }
                )
                PermissionRow(
                    icon = Icons.Rounded.AccessibilityNew,
                    title = "Accessibility Gestures",
                    subtitle = "Powers hands-free scrolling, node taps & navigation actions.",
                    granted = statuses.accessibilityConnected,
                    actionLabel = "Enable",
                    onAction = onRequestAccessibility
                )
                PermissionRow(
                    icon = Icons.Rounded.TouchApp,
                    title = "Notification Listener",
                    subtitle = "Lets Emini read aloud or dismiss unread notifications.",
                    granted = statuses.notificationListenerConnected,
                    actionLabel = "Enable",
                    onAction = onRequestNotificationListener
                )
            }
        }

        // Battery-Efficient On-Device Wake Engine Card
        item(key = "on_device_wake_card") {
            GlassCard(modifier = Modifier.fillMaxWidth(), highlighted = wakeEngineStatus.active) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.BatterySaver, contentDescription = null, tint = LiquidMint)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("On-Device Wake Engine", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                Text(
                                    "Duty-cycled offline recognizer with smart backoff — zero cloud audio streaming.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                        }
                        Switch(
                            checked = settings.continuousWakeEnabled,
                            onCheckedChange = onToggleOnDeviceWake,
                            modifier = Modifier.testTag("on_device_wake_toggle"),
                            colors = SwitchDefaults.colors(checkedThumbColor = LiquidMint, checkedTrackColor = LiquidMint.copy(alpha = 0.35f))
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassPill(accent = if (wakeEngineStatus.active) LiquidMint else LiquidCyan, active = true) {
                            Text(wakeEngineStatus.state.label, style = MaterialTheme.typography.labelSmall, color = InkPrimary)
                        }
                        GlassPill {
                            Text("Backoff ${wakeEngineStatus.backoffMs}ms", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                        }
                        if (wakeEngineStatus.hitsCount > 0) {
                            GlassPill(accent = LiquidViolet, active = true) {
                                Text("Hits ${wakeEngineStatus.hitsCount}", style = MaterialTheme.typography.labelSmall, color = LiquidViolet)
                            }
                        }
                    }
                    ToggleRow("Auto-pause when screen turns off", settings.pauseWakeOnScreenOff, onTogglePauseScreenOff)
                    ToggleRow("Auto-pause during Battery Saver", settings.pauseWakeOnBatterySaver, onTogglePauseBatterySaver)
                }
            }
        }

        // Assistant Behavior Toggles
        item(key = "behavior_toggles") {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = LiquidViolet)
                        Text("Assistant Preferences", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    }
                    ToggleRow("Speak responses aloud (TTS)", settings.speakRepliesEnabled, onToggleSpeakReplies)
                    ToggleRow("Wake on Hey / Hello / Hi / Ok without \"Emini\"", settings.allowWithoutEminiWord, onToggleAllowWithoutEmini)
                    ToggleRow("Auto web search via APinex", settings.webSearchAutoEnabled, onToggleWebSearchAuto)
                }
            }
        }

        // Custom Wake Phrases Manager
        item(key = "wake_phrases_header") {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Custom Wake Phrases", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    Text(
                        "Matched during active speech recognition or assistant invocation. True always-on zero-indicator hotword DSP is restricted to OEM system apps on Android.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newPhrase,
                            onValueChange = { newPhrase = it },
                            placeholder = { Text("Add phrase (e.g. wake up nova)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_wake_input")
                        )
                        Button(
                            onClick = {
                                if (newPhrase.isNotBlank()) {
                                    onAddWakePhrase(newPhrase)
                                    newPhrase = ""
                                }
                            },
                            enabled = newPhrase.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = LiquidCyan, contentColor = InkOnAccent)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add phrase")
                        }
                    }

                    wakePhrases.forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Text("\"${entry.phrase}\"", style = MaterialTheme.typography.bodyLarge, color = InkPrimary)
                                if (entry.isBuiltIn) {
                                    Spacer(Modifier.width(8.dp))
                                    GlassPill {
                                        Text("Built-in", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!entry.isBuiltIn) {
                                    IconButton(onClick = { onDeleteWakePhrase(entry) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete phrase", tint = InkMuted)
                                    }
                                }
                                Switch(
                                    checked = entry.enabled,
                                    onCheckedChange = { onToggleWakePhrase(entry) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = LiquidCyan)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Action Queue History Log
        item(key = "logs_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = InkMuted, modifier = Modifier.size(16.dp))
                    Text("RECENT ACTION LOG", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                }
                if (actionLogs.isNotEmpty()) {
                    IconButton(onClick = onClearLogs) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear logs", tint = InkMuted)
                    }
                }
            }
        }

        if (actionLogs.isEmpty()) {
            item(key = "empty_logs") {
                Text("No executed actions yet.", style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(start = 4.dp))
            }
        } else {
            items(actionLogs.take(20), key = { it.id }) { log ->
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(log.actionType, style = MaterialTheme.typography.labelMedium, color = LiquidCyan)
                            Text(log.status, style = MaterialTheme.typography.labelSmall, color = if (log.status == "COMPLETED") LiquidMint else LiquidAmber)
                        }
                        Text(log.summary, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    trailingSwitch: (@Composable () -> Unit)? = null
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        highlighted = granted,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = if (granted) LiquidMint else LiquidCyan)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
            }
            if (granted && trailingSwitch != null) {
                trailingSwitch()
            } else if (granted) {
                GlassPill(accent = LiquidMint, active = true) {
                    Text("Ready", style = MaterialTheme.typography.labelSmall, color = LiquidMint)
                }
            } else {
                OutlinedButton(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = InkPrimary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = LiquidCyan, checkedTrackColor = LiquidCyan.copy(alpha = 0.35f))
        )
    }
}
