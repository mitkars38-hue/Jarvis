package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.ui.navigation.JarvisDestination
import com.example.ui.screens.CommandScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.PlannerScreen
import com.example.ui.screens.SetupGuideScreen
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.ArcCyanContainer
import com.example.ui.theme.JarvisSurface
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.JarvisVoid
import com.example.ui.theme.MutedSlate
import com.example.viewmodel.JarvisViewModel
import com.example.viewmodel.ReactorMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // CRITICAL: Configure App Check with launch intent before setContent, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            JarvisTheme {
                JarvisRootApp()
            }
        }
    }
}

@Composable
fun JarvisRootApp(
    viewModel: JarvisViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val scheduleItems by viewModel.scheduleItems.collectAsStateWithLifecycle()
    val memoryEntries by viewModel.memoryEntries.collectAsStateWithLifecycle()
    val commandLogs by viewModel.commandLogs.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceController.partialTranscript.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.voiceController.rmsLevel.collectAsStateWithLifecycle()

    var currentDestination by rememberSaveable { mutableStateOf(JarvisDestination.COMMAND) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceListening()
        } else {
            viewModel.reportVoiceError(
                "Microphone permission denied. Allow it in Setup to use voice commands, or type commands below."
            )
        }
    }

    val handleMicClick: () -> Unit = {
        if (uiState.reactorMode == ReactorMode.LISTENING) {
            viewModel.stopVoiceListening()
        } else {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                viewModel.startVoiceListening()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    // Handle system back cleanly when on secondary tabs
    if (currentDestination != JarvisDestination.COMMAND) {
        BackHandler {
            currentDestination = JarvisDestination.COMMAND
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisVoid)
    ) {
        val useNavigationRail = maxWidth >= 600.dp

        if (useNavigationRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = JarvisSurface,
                    contentColor = ArcCyan
                ) {
                    JarvisDestination.entries.forEach { dest ->
                        val selected = dest == currentDestination
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentDestination = dest },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = ArcCyan,
                                selectedTextColor = ArcCyan,
                                indicatorColor = ArcCyanContainer,
                                unselectedIconColor = MutedSlate,
                                unselectedTextColor = MutedSlate
                            ),
                            modifier = Modifier.testTag("nav_${dest.route}")
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    DestinationHost(
                        destination = currentDestination,
                        viewModel = viewModel,
                        uiState = uiState,
                        settings = settings,
                        isOnline = isOnline,
                        partialTranscript = partialTranscript,
                        rmsLevel = rmsLevel,
                        reminders = reminders,
                        scheduleItems = scheduleItems,
                        memoryEntries = memoryEntries,
                        commandLogs = commandLogs,
                        onMicClick = handleMicClick,
                        onNavigateToCommand = { currentDestination = JarvisDestination.COMMAND }
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = JarvisVoid,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = JarvisSurface,
                        tonalElevation = 4.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        JarvisDestination.entries.forEach { dest ->
                            val selected = dest == currentDestination
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ArcCyan,
                                    selectedTextColor = ArcCyan,
                                    indicatorColor = ArcCyanContainer,
                                    unselectedIconColor = MutedSlate,
                                    unselectedTextColor = MutedSlate
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    DestinationHost(
                        destination = currentDestination,
                        viewModel = viewModel,
                        uiState = uiState,
                        settings = settings,
                        isOnline = isOnline,
                        partialTranscript = partialTranscript,
                        rmsLevel = rmsLevel,
                        reminders = reminders,
                        scheduleItems = scheduleItems,
                        memoryEntries = memoryEntries,
                        commandLogs = commandLogs,
                        onMicClick = handleMicClick,
                        onNavigateToCommand = { currentDestination = JarvisDestination.COMMAND }
                    )
                }
            }
        }
    }
}

@Composable
private fun DestinationHost(
    destination: JarvisDestination,
    viewModel: JarvisViewModel,
    uiState: com.example.viewmodel.JarvisUiState,
    settings: com.example.core.JarvisSettings,
    isOnline: Boolean,
    partialTranscript: String,
    rmsLevel: Float,
    reminders: List<com.example.data.ReminderEntity>,
    scheduleItems: List<com.example.data.ScheduleItemEntity>,
    memoryEntries: List<com.example.data.MemoryEntryEntity>,
    commandLogs: List<com.example.data.CommandLogEntity>,
    onMicClick: () -> Unit,
    onNavigateToCommand: () -> Unit,
) {
    when (destination) {
        JarvisDestination.COMMAND -> CommandScreen(
            uiState = uiState,
            settings = settings,
            isOnline = isOnline,
            partialTranscript = partialTranscript,
            rmsLevel = rmsLevel,
            activeScheduleCount = scheduleItems.count { !it.isCompleted },
            activeReminderCount = reminders.count { !it.isCompleted },
            onDailyBriefing = { viewModel.runDailyBriefing() },
            onMicClick = onMicClick,
            onSubmitCommand = { viewModel.processCommand(it) },
            onToggleOfflinePrivacy = {
                viewModel.updateSettings { it.copy(offlineOnlyMode = !it.offlineOnlyMode) }
            },
            onConfirmAction = { viewModel.confirmPendingAction() },
            onCancelAction = { viewModel.cancelPendingAction() },
            onDismissError = { viewModel.dismissError() },
            onToggleTorch = { viewModel.toggleTorchQuick() },
            onOpenQuickSetting = { viewModel.openQuickSetting(it) }
        )

        JarvisDestination.PLANNER -> PlannerScreen(
            scheduleItems = scheduleItems,
            reminders = reminders,
            onAddSchedule = { title, time, sortMins, day, notes ->
                viewModel.addScheduleItem(title, time, sortMins, day, notes)
            },
            onToggleSchedule = { viewModel.toggleScheduleComplete(it) },
            onDeleteSchedule = { viewModel.deleteScheduleItem(it) },
            onAddReminder = { title, triggerMs, repeat ->
                viewModel.addReminder(title, triggerMs, repeat)
            },
            onToggleReminder = { viewModel.toggleReminderComplete(it) },
            onDeleteReminder = { viewModel.deleteReminder(it) },
            onAskAiForPlan = {
                onNavigateToCommand()
                viewModel.processCommand("Create a balanced daily schedule for me today and add the key blocks")
            }
        )

        JarvisDestination.MEMORY -> MemoryScreen(
            memoryEntries = memoryEntries,
            commandLogs = commandLogs,
            onAddMemory = { k, v, cat -> viewModel.addMemory(k, v, cat) },
            onDeleteMemory = { viewModel.deleteMemory(it) },
            onClearLogs = { viewModel.clearLogs() }
        )

        JarvisDestination.SETUP -> SetupGuideScreen(
            settings = settings,
            onUpdateSettings = { viewModel.updateSettings(it) },
            onClearSession = {
                viewModel.clearSessionContext()
                onNavigateToCommand()
            }
        )
    }
}
