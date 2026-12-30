package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.apinex.AttachmentPayload
import com.example.data.db.ChatMessageEntity
import com.example.data.prefs.EminiSettings
import com.example.engine.ActionStepStatus
import com.example.engine.AssistantAction
import com.example.ui.OrbState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.SiriLiquidOrb
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkOnAccent
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LiquidAmber
import com.example.ui.theme.LiquidAzure
import com.example.ui.theme.LiquidCoral
import com.example.ui.theme.LiquidCyan
import com.example.ui.theme.LiquidMint
import com.example.ui.theme.LiquidViolet

@Composable
fun AssistantScreen(
    orbState: OrbState,
    audioLevel: Float,
    partialTranscript: String,
    statusMessage: String?,
    switchBanner: String?,
    settings: EminiSettings,
    apiKeyConfigured: Boolean,
    messages: List<ChatMessageEntity>,
    actionQueue: List<AssistantAction>,
    pendingAttachment: AttachmentPayload?,
    onOrbClick: () -> Unit,
    onSubmitText: (String) -> Unit,
    onAttachAnyFile: () -> Unit,
    onOpenPhotoCrop: () -> Unit,
    onOpenApkHub: () -> Unit,
    onClearAttachment: () -> Unit,
    onClearQueue: () -> Unit,
    onClearChat: () -> Unit,
    onDismissBanner: () -> Unit
) {
    var draftText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Top Bar: Brand + Auto-Switch Pill + Quick APK Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    "Emini",
                    style = MaterialTheme.typography.headlineMedium,
                    color = InkPrimary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (apiKeyConfigured) LiquidMint else LiquidAmber)
                    )
                    Text(
                        text = if (settings.autoSwitchEnabled) {
                            "Auto-Switch • ${settings.failoverTimeoutMs / 1000.0}s failover"
                        } else {
                            settings.selectedModelId.removePrefix("free/")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Dedicated APK quick-access button requested by user
                Surface(
                    onClick = onOpenApkHub,
                    shape = RoundedCornerShape(999.dp),
                    color = LiquidCyan.copy(alpha = 0.2f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LiquidCyan.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("top_apk_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Rounded.InstallMobile,
                            contentDescription = stringResource(R.string.cd_apk_hub),
                            tint = LiquidCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text("APK", style = MaterialTheme.typography.labelLarge, color = LiquidCyan)
                    }
                }

                if (messages.isNotEmpty()) {
                    IconButton(onClick = onClearChat) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear conversation", tint = InkSecondary)
                    }
                }
            }
        }

        // Failover Switch Banner
        AnimatedVisibility(visible = switchBanner != null) {
            switchBanner?.let { banner ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    highlighted = true,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    onClick = onDismissBanner
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = LiquidCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(banner, style = MaterialTheme.typography.labelMedium, color = InkPrimary, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = InkSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Scrollable Body: Orb Hero + ActionQueue + Conversation
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "hero_orb") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SiriLiquidOrb(
                        orbState = orbState,
                        audioLevel = audioLevel,
                        onClick = onOrbClick,
                        size = if (messages.isEmpty()) 196.dp else 132.dp
                    )
                    GlassPill(
                        active = orbState != OrbState.IDLE,
                        accent = when (orbState) {
                            OrbState.ERROR -> LiquidCoral
                            OrbState.EXECUTING -> LiquidMint
                            OrbState.THINKING -> LiquidViolet
                            else -> LiquidCyan
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (orbState == OrbState.LISTENING) Icons.Rounded.Mic else Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = InkPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = when {
                                    orbState == OrbState.LISTENING && partialTranscript.isNotBlank() -> partialTranscript
                                    orbState == OrbState.LISTENING -> "Say \"Hey Emini\" or speak a command…"
                                    else -> "${orbState.label} • Tap orb to speak"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = InkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    statusMessage?.let { msg ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (orbState == OrbState.ERROR) LiquidCoral else InkSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }

                    if (!apiKeyConfigured) {
                        Spacer(Modifier.height(8.dp))
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = LiquidAmber)
                                Text(
                                    "Add APINEX_API_KEY in AI Studio Secrets for cloud reasoning. Local voice intents (alarm, scroll, settings, crop, APK QR) work now.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Quick Action Chips on Fresh State
            if (messages.isEmpty()) {
                item(key = "quick_prompts") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "TRY ASKING",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                        val prompts = listOf(
                            "Set alarm for 7:30 am",
                            "Open Airplane Mode settings",
                            "Scroll down 2 reels",
                            "Edit my photo and crop this",
                            "Search latest Android news",
                            "Open APK hub"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            prompts.forEach { prompt ->
                                GlassCard(
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    onClick = { onSubmitText(prompt) }
                                ) {
                                    Text(prompt, style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                                }
                            }
                        }
                    }
                }
            }

            // Live Multi-Task ActionQueue Stream
            if (actionQueue.isNotEmpty()) {
                item(key = "action_queue") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        highlighted = true
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("ACTION QUEUE", style = MaterialTheme.typography.labelMedium, color = LiquidCyan)
                                IconButton(onClick = onClearQueue) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear queue", tint = InkSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            actionQueue.forEach { step ->
                                ActionStepRow(step)
                            }
                        }
                    }
                }
            }

            // Conversation History
            items(messages, key = { it.id }) { msg ->
                ChatBubble(msg)
            }
        }

        // Pending Attachment Strip
        AnimatedVisibility(visible = pendingAttachment != null) {
            pendingAttachment?.let { att ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    highlighted = true
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = LiquidCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(att.displayName, style = MaterialTheme.typography.labelLarge, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(att.mimeType, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                        }
                        IconButton(onClick = onClearAttachment) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove attachment", tint = InkSecondary)
                        }
                    }
                }
            }
        }

        // Liquid Glass Input Dock
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            shape = RoundedCornerShape(28.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onAttachAnyFile,
                    modifier = Modifier.testTag("attach_file_button")
                ) {
                    Icon(
                        Icons.Rounded.AttachFile,
                        contentDescription = stringResource(R.string.cd_attach_file),
                        tint = InkSecondary
                    )
                }
                IconButton(
                    onClick = onOpenPhotoCrop,
                    modifier = Modifier.testTag("crop_photo_button")
                ) {
                    Icon(
                        Icons.Rounded.Crop,
                        contentDescription = stringResource(R.string.cd_pick_photo),
                        tint = InkSecondary
                    )
                }
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    placeholder = {
                        Text(
                            "Ask Emini or command…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = InkPrimary,
                        unfocusedTextColor = InkPrimary,
                        cursorColor = LiquidCyan
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (draftText.isNotBlank() || pendingAttachment != null) {
                                onSubmitText(draftText)
                                draftText = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("command_input_field")
                )
                IconButton(
                    onClick = {
                        if (draftText.isNotBlank() || pendingAttachment != null) {
                            onSubmitText(draftText)
                            draftText = ""
                        } else {
                            onOrbClick()
                        }
                    },
                    modifier = Modifier
                        .testTag("send_command_button")
                        .background(
                            brush = Brush.linearGradient(listOf(LiquidCyan, LiquidAzure)),
                            shape = CircleShape
                        )
                ) {
                    Icon(
                        imageVector = if (draftText.isNotBlank() || pendingAttachment != null) {
                            Icons.AutoMirrored.Rounded.Send
                        } else {
                            Icons.Rounded.Mic
                        },
                        contentDescription = stringResource(R.string.cd_send_command),
                        tint = InkOnAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionStepRow(step: AssistantAction) {
    val (icon, tint) = when (step.status) {
        ActionStepStatus.QUEUED -> Icons.Rounded.HourglassTop to InkMuted
        ActionStepStatus.RUNNING -> Icons.Rounded.PlayArrow to LiquidCyan
        ActionStepStatus.COMPLETED -> Icons.Rounded.CheckCircle to LiquidMint
        ActionStepStatus.FALLBACK -> Icons.Rounded.WarningAmber to LiquidAmber
        ActionStepStatus.NEEDS_PERMISSION -> Icons.Rounded.WarningAmber to LiquidAmber
        ActionStepStatus.FAILED -> Icons.Rounded.ErrorOutline to LiquidCoral
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(step.label, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
            if (step.statusDetail.isNotBlank()) {
                Text(step.statusDetail, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessageEntity) {
    val isUser = message.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(0.88f),
            shape = RoundedCornerShape(
                topStart = 22.dp,
                topEnd = 22.dp,
                bottomStart = if (isUser) 22.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 22.dp
            ),
            highlighted = isUser,
            contentPadding = PaddingValues(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                message.attachmentName?.let { name ->
                    GlassPill(accent = LiquidViolet, active = true) {
                        Text(name, style = MaterialTheme.typography.labelSmall, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = InkPrimary
                )
                if (!isUser && !message.modelUsed.isNullOrBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = message.modelUsed.removePrefix("free/"),
                            style = MaterialTheme.typography.labelSmall,
                            color = LiquidCyan
                        )
                        message.latencyMs?.let { ms ->
                            Text("${ms}ms", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                        }
                        message.switchedFromModel?.let { prev ->
                            Text(
                                "failover from ${prev.removePrefix("free/")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LiquidAmber
                            )
                        }
                    }
                }
            }
        }
    }
}
