package com.example.ui.screens

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.JarvisSettings
import com.example.ui.components.HudCard
import com.example.ui.components.HudSectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.JarvisVoid
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.OfflineEmerald
import com.example.ui.theme.TungstenAmber

@Composable
fun SetupGuideScreen(
    settings: JarvisSettings,
    onUpdateSettings: ((JarvisSettings) -> JarvisSettings) -> Unit,
    onClearSession: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    // Automatically refresh permission badges when returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
    }

    val micGranted = remember(refreshTick) {
        isPermissionGranted(context, Manifest.permission.RECORD_AUDIO)
    }
    val callGranted = remember(refreshTick) {
        isPermissionGranted(context, Manifest.permission.CALL_PHONE)
    }
    val contactsGranted = remember(refreshTick) {
        isPermissionGranted(context, Manifest.permission.READ_CONTACTS)
    }
    val notifGranted = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isPermissionGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else true
    }
    val dndGranted = remember(refreshTick) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.isNotificationPolicyAccessGranted == true
    }
    val writeSettingsGranted = remember(refreshTick) {
        Settings.System.canWrite(context)
    }

    var nameDraft by remember(settings.userName) { mutableStateOf(settings.userName) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(JarvisVoid)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HudSectionHeader(
                    title = "Setup & A-to-Z Guide",
                    subtitle = "No laptop needed — configure everything right on your phone"
                )
            }

            // 1. Offline Privacy & Voice Settings
            item {
                HudCard(borderColor = OfflineEmerald.copy(alpha = 0.45f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = OfflineEmerald)
                        Spacer(Modifier.width(8.dp))
                        Text("Privacy & Voice Engine", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))

                    SettingToggleRow(
                        title = "Offline-Only Privacy Mode",
                        subtitle = "Keep 100% of commands on-device; blocks cloud Gemini calls",
                        checked = settings.offlineOnlyMode,
                        onCheckedChange = { onUpdateSettings { s -> s.copy(offlineOnlyMode = it) } }
                    )
                    SettingToggleRow(
                        title = "Prefer Offline Speech Recognition",
                        subtitle = "Uses local voice pack for faster, private voice commands",
                        checked = settings.preferOfflineSpeech,
                        onCheckedChange = { onUpdateSettings { s -> s.copy(preferOfflineSpeech = it) } }
                    )
                    SettingToggleRow(
                        title = "Speak Responses Aloud",
                        subtitle = "Jarvis replies using Android offline Text-to-Speech",
                        checked = settings.speakReplies,
                        onCheckedChange = { onUpdateSettings { s -> s.copy(speakReplies = it) } }
                    )
                    SettingToggleRow(
                        title = "Open Dialer Instead of Direct Call",
                        subtitle = "Safer mode: lets you tap Call manually before connecting",
                        checked = settings.confirmCalls,
                        onCheckedChange = { onUpdateSettings { s -> s.copy(confirmCalls = it) } }
                    )

                    Spacer(Modifier.height(8.dp))
                    Text("Voice Language", style = MaterialTheme.typography.labelMedium, color = MutedSlate)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "en-IN" to "Hinglish / IN",
                            "hi-IN" to "Hindi",
                            "en-US" to "English US"
                        ).forEach { (code, label) ->
                            FilterChip(
                                selected = settings.voiceLocale == code,
                                onClick = { onUpdateSettings { s -> s.copy(voiceLocale = code) } },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            label = { Text("How should Jarvis address you?") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onUpdateSettings { s -> s.copy(userName = nameDraft.ifBlank { "Boss" }) } },
                            colors = ButtonDefaults.buttonColors(containerColor = ArcCyan)
                        ) {
                            Text("Save", color = JarvisVoid)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            try {
                                val intent = Intent("com.android.settings.TTS_SETTINGS")
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open Offline Voice Pack Settings")
                    }
                }
            }

            // 2. Permissions Checklist
            item {
                HudCard(borderColor = ArcCyan.copy(alpha = 0.4f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, tint = ArcCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("Phone Control Permissions", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(onClick = { refreshTick++ }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh status", modifier = Modifier.size(16.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    PermissionRow("Microphone", "Voice commands & waveform", micGranted)
                    PermissionRow("Phone Calls", "Direct voice calling (falls back to Dialer)", callGranted)
                    PermissionRow("Contacts", "Resolve names like \"Call Mom\" / WhatsApp", contactsGranted)
                    PermissionRow("Notifications", "Show scheduled reminder alerts", notifGranted)

                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val list = mutableListOf(
                                Manifest.permission.RECORD_AUDIO,
                                Manifest.permission.CALL_PHONE,
                                Manifest.permission.READ_CONTACTS,
                            )
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                list.add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            multiPermissionLauncher.launch(list.toTypedArray())
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ArcCyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("grant_permissions_button")
                    ) {
                        Text("Grant Core Permissions", color = JarvisVoid)
                    }

                    Spacer(Modifier.height(12.dp))
                    SpecialAccessRow(
                        title = "Do Not Disturb Access",
                        granted = dndGranted,
                        onOpen = {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    )
                    SpecialAccessRow(
                        title = "Modify System Settings (Brightness)",
                        granted = writeSettingsGranted,
                        onOpen = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    )
                }
            }

            // 3. Step-by-Step A-to-Z Phone Guide (Hinglish)
            item {
                HudCard(borderColor = TungstenAmber.copy(alpha = 0.4f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = TungstenAmber)
                        Spacer(Modifier.width(8.dp))
                        Text("A-to-Z Setup Guide (Phone Only)", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))

                    GuideStep(
                        number = "1",
                        title = "Install APK on Your Phone",
                        body = "AI Studio Settings menu se APK export karke apne Android phone par install karein. Laptop ya computer ki bilkul zaroorat nahi."
                    )
                    GuideStep(
                        number = "2",
                        title = "Allow Permissions Above",
                        body = "Upar \"Grant Core Permissions\" button dabakar Mic, Contacts, Call aur Notifications allow karein. DND aur Brightness ke liye toggle ON karein."
                    )
                    GuideStep(
                        number = "3",
                        title = "Offline Voice Pack Download Karein",
                        body = "Phone Settings → System → Languages → Speech → Offline Speech Recognition mein jaakar English (India) aur Hindi download karein. Ab bina internet bhi voice fast chalega!"
                    )
                    GuideStep(
                        number = "4",
                        title = "Apne Important Contacts Save Karein",
                        body = "Memory tab mein jakar \"Mom\", \"Dad\" ya \"Office\" jaise nicknames aur phone numbers save karein — Jarvis bina internet ke bhi unhe turant call ya WhatsApp draft karega."
                    )
                    GuideStep(
                        number = "5",
                        title = "Hybrid Brain Samjhein",
                        body = "Common commands (Apps, Calls, Torch, Volume, WiFi, Alarm, Reminders, Math) hamesha OFFLINE milliseconds mein chalte hain. Complex sawaal, email drafting, plans aur multi-step natural commands Gemini AI handle karta hai."
                    )
                    GuideStep(
                        number = "6",
                        title = "Android Safety Limits",
                        body = "Android security ke kaaran koi bhi normal app bina root ke phone ko silently shutdown/restart ya lock nahi kar sakta, aur WhatsApp/UPI send ke liye aapka final tap chahiye — Jarvis safe draft aur confirmation gate ke saath maximum automation karta hai."
                    )

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onClearSession,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Reset Current AI Chat Context")
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MutedSlate)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionRow(title: String, desc: String, granted: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MutedSlate)
        }
        Spacer(Modifier.width(8.dp))
        StatusPill(
            label = if (granted) "GRANTED" else "PENDING",
            color = if (granted) OfflineEmerald else TungstenAmber,
            icon = if (granted) Icons.Rounded.CheckCircle else null
        )
    }
}

@Composable
private fun SpecialAccessRow(title: String, granted: Boolean, onOpen: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = onOpen) {
            Text(if (granted) "Enabled" else "Open Settings", color = if (granted) OfflineEmerald else ArcCyan)
        }
    }
}

@Composable
private fun GuideStep(number: String, title: String, body: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = TungstenAmber.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, TungstenAmber.copy(alpha = 0.5f)),
            modifier = Modifier.size(26.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelMedium,
                    color = TungstenAmber
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun isPermissionGranted(context: Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
