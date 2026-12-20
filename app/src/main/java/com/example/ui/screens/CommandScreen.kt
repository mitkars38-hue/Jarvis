package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.JarvisSettings
import com.example.data.ExecutionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.ui.components.ArcReactorCore
import com.example.ui.components.HudCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.JarvisOutline
import com.example.ui.theme.JarvisSurface
import com.example.ui.theme.JarvisSurfaceElevated
import com.example.ui.theme.JarvisVoid
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.OfflineEmerald
import com.example.ui.theme.TungstenAmber
import com.example.viewmodel.JarvisUiState
import com.example.viewmodel.ReactorMode

@Composable
fun CommandScreen(
    uiState: JarvisUiState,
    settings: JarvisSettings,
    isOnline: Boolean,
    partialTranscript: String,
    rmsLevel: Float,
    activeScheduleCount: Int,
    activeReminderCount: Int,
    onDailyBriefing: () -> Unit,
    onMicClick: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onToggleOfflinePrivacy: () -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onDismissError: () -> Unit,
    onToggleTorch: () -> Unit,
    onOpenQuickSetting: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var inputText by rememberSaveable { mutableStateOf("") }

    val sendInput = {
        if (inputText.isNotBlank()) {
            onSubmitCommand(inputText)
            inputText = ""
        }
    }

    val statusText = when (uiState.reactorMode) {
        ReactorMode.LISTENING -> stringResource(R.string.status_listening)
        ReactorMode.THINKING -> stringResource(R.string.status_thinking)
        ReactorMode.EXECUTING -> "EXECUTING…"
        ReactorMode.SPEAKING -> stringResource(R.string.status_speaking)
        ReactorMode.CONFIRMING -> "CONFIRMATION REQUIRED"
        ReactorMode.ERROR -> "ATTENTION"
        ReactorMode.IDLE -> if (settings.offlineOnlyMode || !isOnline) {
            stringResource(R.string.status_offline_ready)
        } else {
            stringResource(R.string.status_hybrid_ready)
        }
    }

    val statusColor = when {
        uiState.reactorMode == ReactorMode.ERROR -> AlertCoral
        uiState.reactorMode == ReactorMode.CONFIRMING -> TungstenAmber
        uiState.reactorMode == ReactorMode.THINKING || uiState.reactorMode == ReactorMode.EXECUTING -> TungstenAmber
        settings.offlineOnlyMode || !isOnline -> OfflineEmerald
        else -> ArcCyan
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A1626),
                        JarvisVoid,
                        Color(0xFF060A11)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.Center)
        ) {
            // Top HUD Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "J.A.R.V.I.S.",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "ANDROID COMMAND CORE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSlate
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        label = when {
                            settings.offlineOnlyMode -> "PRIVATE"
                            !isOnline -> "OFFLINE"
                            else -> "HYBRID"
                        },
                        color = if (settings.offlineOnlyMode || !isOnline) OfflineEmerald else ArcCyan,
                        icon = if (settings.offlineOnlyMode) Icons.Rounded.Shield else if (!isOnline) Icons.Rounded.WifiOff else Icons.Rounded.Wifi
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = onToggleOfflinePrivacy,
                        modifier = Modifier.testTag("toggle_privacy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = stringResource(R.string.cd_toggle_privacy),
                            tint = if (settings.offlineOnlyMode) OfflineEmerald else MutedSlate,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Scrollable HUD Body
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero Arc Reactor Section
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ArcReactorCore(
                            mode = uiState.reactorMode,
                            rmsLevel = rmsLevel,
                            isOfflineOnly = settings.offlineOnlyMode || !isOnline,
                            onClick = onMicClick,
                            modifier = Modifier.testTag("arc_reactor_mic_button")
                        )
                        Spacer(Modifier.height(8.dp))
                        StatusPill(label = statusText, color = statusColor)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (uiState.reactorMode == ReactorMode.LISTENING) {
                                partialTranscript.ifBlank { "Speak naturally in English or Hinglish…" }
                            } else {
                                "Tap the core to speak • Offline commands run instantaneously"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlate,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(12.dp))
                        // Live HUD Telemetry & 1-Tap Offline Briefing
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (uiState.batteryPercent >= 0) {
                                StatusPill(
                                    label = "${uiState.batteryPercent}%",
                                    color = if (uiState.batteryPercent <= 20) AlertCoral else OfflineEmerald,
                                    icon = Icons.Rounded.BatteryChargingFull
                                )
                            }
                            StatusPill(
                                label = "$activeScheduleCount Tasks",
                                color = ArcCyan,
                                icon = Icons.Rounded.EventNote
                            )
                            StatusPill(
                                label = "$activeReminderCount Alerts",
                                color = TungstenAmber,
                                icon = Icons.Rounded.NotificationsActive
                            )
                            Surface(
                                onClick = onDailyBriefing,
                                shape = RoundedCornerShape(50),
                                color = ArcCyan.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("daily_briefing_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RecordVoiceOver,
                                        contentDescription = "Play daily briefing",
                                        tint = ArcCyan,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Briefing",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ArcCyan
                                    )
                                }
                            }
                        }
                    }
                }

                // Active Confirmation Gate (Risky Actions)
                item {
                    AnimatedVisibility(
                        visible = uiState.pendingConfirmation != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        uiState.pendingConfirmation?.let { pending ->
                            HudCard(
                                borderColor = TungstenAmber,
                                backgroundColor = Color(0xFF1F1607)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = TungstenAmber,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Safety Confirmation Required",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TungstenAmber
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = pending.plan.confirmationReason ?: pending.plan.reply,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = onCancelAction,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("cancel_risky_action_button")
                                    ) {
                                        Text(stringResource(R.string.action_cancel))
                                    }
                                    Button(
                                        onClick = onConfirmAction,
                                        colors = ButtonDefaults.buttonColors(containerColor = TungstenAmber),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("confirm_risky_action_button")
                                    ) {
                                        Text(stringResource(R.string.action_confirm), color = JarvisVoid)
                                    }
                                }
                            }
                        }
                    }
                }

                // Response & Telemetry Console Card
                item {
                    HudCard(
                        borderColor = if (uiState.errorMessage != null) AlertCoral.copy(alpha = 0.7f) else JarvisOutline
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "RESPONSE LOG",
                                style = MaterialTheme.typography.labelSmall,
                                color = ArcCyan
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (uiState.lastLatencyMs > 0L) {
                                    Text(
                                        text = "${uiState.lastLatencyMs}ms • ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedSlate
                                    )
                                }
                                Text(
                                    text = uiState.lastSource,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.lastSource == ExecutionSource.OFFLINE) OfflineEmerald else ArcCyan
                                )
                                if (uiState.errorMessage != null) {
                                    IconButton(
                                        onClick = onDismissError,
                                        modifier = Modifier.testTag("dismiss_error_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Dismiss error",
                                            tint = AlertCoral,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (uiState.lastUtterance.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "> \"${uiState.lastUtterance}\"",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = uiState.lastReply,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (uiState.errorMessage != null) AlertCoral else MaterialTheme.colorScheme.onBackground
                        )

                        // Sequential Action Trace
                        if (uiState.lastSteps.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                uiState.lastSteps.forEach { step ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(JarvisSurfaceElevated)
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (step.success) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = if (step.success) OfflineEmerald else TungstenAmber,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = step.actionTitle + if (step.usedFallback) " (Smart Fallback)" else "",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = step.detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Voice Command Suggestions
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "TRY SAYING",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlate
                        )
                        val suggestions = listOf(
                            "Daily briefing",
                            "Open YouTube and volume 70%",
                            "Flashlight on",
                            "Battery kitni hai",
                            "Remind me to drink water in 20 min",
                            "Set alarm for 7:00 AM",
                            "Open YouTube, search Arijit Singh songs and volume 70%",
                            "Draft a leave email to my manager"
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            suggestions.forEachIndexed { idx, cmd ->
                                Surface(
                                    onClick = { onSubmitCommand(cmd) },
                                    shape = RoundedCornerShape(50),
                                    color = JarvisSurface,
                                    border = BorderStroke(1.dp, JarvisOutline),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 48.dp)
                                        .testTag("suggestion_chip_$idx")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = cmd,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Instant Hardware & App Quick Controls
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "QUICK CONTROLS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlate
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickTile(
                                icon = if (uiState.isTorchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                                label = if (uiState.isTorchOn) "Torch ON" else "Torch",
                                accent = if (uiState.isTorchOn) TungstenAmber else ArcCyan,
                                onClick = onToggleTorch,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_torch")
                            )
                            QuickTile(
                                icon = Icons.Rounded.Wifi,
                                label = "Wi-Fi",
                                accent = ArcCyan,
                                onClick = { onOpenQuickSetting("wifi") },
                                modifier = Modifier.weight(1f)
                            )
                            QuickTile(
                                icon = Icons.Rounded.Bluetooth,
                                label = "Bluetooth",
                                accent = ArcCyan,
                                onClick = { onOpenQuickSetting("bluetooth") },
                                modifier = Modifier.weight(1f)
                            )
                            QuickTile(
                                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                label = "Volume",
                                accent = ArcCyan,
                                onClick = { onOpenQuickSetting("sound") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickTile(
                                icon = Icons.Rounded.DoNotDisturbOn,
                                label = "DND",
                                accent = TungstenAmber,
                                onClick = { onSubmitCommand("Enable Do Not Disturb") },
                                modifier = Modifier.weight(1f)
                            )
                            QuickTile(
                                icon = Icons.Rounded.Alarm,
                                label = "Alarm",
                                accent = TungstenAmber,
                                onClick = { onSubmitCommand("Open Clock") },
                                modifier = Modifier.weight(1f)
                            )
                            QuickTile(
                                icon = Icons.Rounded.PlayArrow,
                                label = "YouTube",
                                accent = OfflineEmerald,
                                onClick = { onSubmitCommand("Open YouTube") },
                                modifier = Modifier.weight(1f)
                            )
                            QuickTile(
                                icon = Icons.Rounded.Sms,
                                label = "WhatsApp",
                                accent = OfflineEmerald,
                                onClick = { onSubmitCommand("Open WhatsApp") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item { Spacer(Modifier.height(6.dp)) }
            }

            // Bottom Command Text Input Bar
            Surface(
                color = JarvisSurface,
                border = BorderStroke(1.dp, JarvisOutline),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.hint_command_input),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = MaterialTheme.colorScheme.onBackground,
                            unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                            cursorColor = ArcCyan,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendInput() }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("command_input_field")
                    )
                    IconButton(
                        onClick = { sendInput() },
                        enabled = inputText.isNotBlank(),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (inputText.isNotBlank()) ArcCyan else JarvisSurfaceElevated)
                            .testTag("send_command_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send_command),
                            tint = if (inputText.isNotBlank()) JarvisVoid else MutedSlate,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = JarvisSurface,
        border = BorderStroke(1.dp, JarvisOutline),
        modifier = modifier
            .height(74.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
