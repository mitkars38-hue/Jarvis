package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.JarvisAiEngine
import com.example.automation.ActionStepResult
import com.example.automation.AndroidActionExecutor
import com.example.automation.JarvisAction
import com.example.automation.OfflineCommandParser
import com.example.automation.ParsedCommandPlan
import com.example.automation.ReminderReceiver
import com.example.automation.VoiceController
import com.example.core.JarvisPreferences
import com.example.core.JarvisSettings
import com.example.core.NetworkMonitor
import com.example.data.CommandLogEntity
import com.example.data.CommandStatus
import com.example.data.ExecutionSource
import com.example.data.JarvisDatabase
import com.example.data.JarvisRepository
import com.example.data.MemoryEntryEntity
import com.example.data.ReminderEntity
import com.example.data.ScheduleItemEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "JarvisViewModel"

enum class ReactorMode {
    IDLE,
    LISTENING,
    THINKING,
    EXECUTING,
    SPEAKING,
    CONFIRMING,
    ERROR,
}

data class PendingConfirmation(
    val utterance: String,
    val plan: ParsedCommandPlan,
)

data class JarvisUiState(
    val reactorMode: ReactorMode = ReactorMode.IDLE,
    val lastUtterance: String = "",
    val lastReply: String = "Systems nominal. Speak or type any command to control your phone.",
    val lastSource: String = ExecutionSource.OFFLINE,
    val lastLatencyMs: Long = 0L,
    val lastSteps: List<ActionStepResult> = emptyList(),
    val errorMessage: String? = null,
    val pendingConfirmation: PendingConfirmation? = null,
    val isTorchOn: Boolean = false,
    val batteryPercent: Int = -1,
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val database = JarvisDatabase.getInstance(application)
    private val repository = JarvisRepository(database.jarvisDao())
    private val executor = AndroidActionExecutor(application, repository)
    private val aiEngine = JarvisAiEngine()
    private val preferences = JarvisPreferences(application)
    private val networkMonitor = NetworkMonitor(application)

    val settings: StateFlow<JarvisSettings> = preferences.settings
    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    val reminders: StateFlow<List<ReminderEntity>> = repository.reminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scheduleItems: StateFlow<List<ScheduleItemEntity>> = repository.schedule
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memoryEntries: StateFlow<List<MemoryEntryEntity>> = repository.memory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val commandLogs: StateFlow<List<CommandLogEntity>> = repository.commandLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(JarvisUiState())
    val uiState: StateFlow<JarvisUiState> = _uiState.asStateFlow()

    val voiceController = VoiceController(
        context = application,
        onFinalTranscript = { transcript ->
            processCommand(transcript)
        },
        onVoiceError = { err ->
            _uiState.value = _uiState.value.copy(
                reactorMode = ReactorMode.ERROR,
                errorMessage = err,
                lastReply = err
            )
        }
    )

    init {
        ReminderReceiver.ensureChannel(application)
        refreshTelemetry()
        viewModelScope.launch {
            voiceController.isListening.collect { listening ->
                if (listening) {
                    _uiState.value = _uiState.value.copy(reactorMode = ReactorMode.LISTENING, errorMessage = null)
                } else if (_uiState.value.reactorMode == ReactorMode.LISTENING) {
                    _uiState.value = _uiState.value.copy(reactorMode = ReactorMode.IDLE)
                }
            }
        }
        viewModelScope.launch {
            voiceController.isSpeaking.collect { speaking ->
                if (speaking && _uiState.value.reactorMode != ReactorMode.LISTENING) {
                    _uiState.value = _uiState.value.copy(reactorMode = ReactorMode.SPEAKING)
                } else if (!speaking && _uiState.value.reactorMode == ReactorMode.SPEAKING) {
                    _uiState.value = _uiState.value.copy(reactorMode = ReactorMode.IDLE)
                }
            }
        }
    }

    fun startVoiceListening() {
        val current = settings.value
        voiceController.startListening(
            localeTag = current.voiceLocale,
            preferOffline = current.preferOfflineSpeech || current.offlineOnlyMode || !isOnline.value
        )
    }

    fun stopVoiceListening() {
        voiceController.stopListening()
    }

    fun reportVoiceError(message: String) {
        _uiState.value = _uiState.value.copy(
            reactorMode = ReactorMode.ERROR,
            errorMessage = message,
            lastReply = message
        )
    }

    fun processCommand(rawInput: String) {
        val utterance = rawInput.trim()
        if (utterance.isEmpty()) return

        viewModelScope.launch {
            val startTime = System.currentTimeMillis()
            _uiState.value = _uiState.value.copy(
                reactorMode = ReactorMode.THINKING,
                lastUtterance = utterance,
                errorMessage = null,
                pendingConfirmation = null,
                lastSteps = emptyList(),
            )

            // Phase 1: Always attempt instant, private OFFLINE parsing first
            val offlinePlan = OfflineCommandParser.parse(utterance)
            if (offlinePlan != null) {
                handlePlan(utterance, offlinePlan, startTime)
                return@launch
            }

            // Phase 2: Complex/open-ended command -> route to Firebase AI Logic if allowed & online
            val currentSettings = settings.value
            if (currentSettings.offlineOnlyMode || !isOnline.value) {
                val reason = if (currentSettings.offlineOnlyMode) {
                    "Offline Privacy Mode is enabled. I can run phone controls, apps, calls, messages, flashlight, volume, alarms, reminders, and math offline. Turn off Offline Mode in Setup for open-ended Gemini AI answers."
                } else {
                    "You're offline right now. Try a local command like \"Open YouTube\", \"Torch on\", \"Volume 70%\", \"Call Mom\", or \"Remind me in 15 min\"."
                }
                val elapsed = System.currentTimeMillis() - startTime
                _uiState.value = _uiState.value.copy(
                    reactorMode = ReactorMode.IDLE,
                    lastReply = reason,
                    lastSource = ExecutionSource.OFFLINE,
                    lastLatencyMs = elapsed,
                    lastSteps = listOf(ActionStepResult("Offline Guard", "No data left your phone", true))
                )
                speakIfEnabled(reason)
                repository.logCommand(
                    CommandLogEntity(
                        userUtterance = utterance,
                        assistantReply = reason,
                        executionSource = ExecutionSource.OFFLINE,
                        actionsSummary = "Offline fallback notice",
                        status = CommandStatus.PARTIAL,
                        latencyMs = elapsed
                    )
                )
                return@launch
            }

            // Phase 3: Firebase AI Logic Gemini structured planner
            try {
                val memoryContext = repository.buildMemoryContextForAi()
                val plannerContext = repository.buildPlannerContextForAi()
                val aiPlan = aiEngine.planCommand(
                    utterance = utterance,
                    memoryContext = memoryContext,
                    plannerContext = plannerContext,
                    userName = currentSettings.userName
                )
                handlePlan(utterance, aiPlan, startTime)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI planning timed out", e)
                surfaceError(utterance, "Request timed out. Please try again or use a direct offline command.", startTime)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Firebase AI call failed", e)
                surfaceError(
                    utterance,
                    e.localizedMessage ?: "AI reasoning encountered an error. Check connection or try again.",
                    startTime
                )
            }
        }
    }

    private suspend fun handlePlan(utterance: String, plan: ParsedCommandPlan, startTime: Long) {
        if (plan.requiresConfirmation) {
            val elapsed = System.currentTimeMillis() - startTime
            val reason = plan.confirmationReason ?: plan.reply
            _uiState.value = _uiState.value.copy(
                reactorMode = ReactorMode.CONFIRMING,
                lastReply = reason,
                lastSource = plan.source,
                lastLatencyMs = elapsed,
                pendingConfirmation = PendingConfirmation(utterance, plan)
            )
            speakIfEnabled("Confirmation required before proceeding.")
            repository.logCommand(
                CommandLogEntity(
                    userUtterance = utterance,
                    assistantReply = reason,
                    executionSource = plan.source,
                    actionsSummary = "Awaiting confirmation",
                    status = CommandStatus.NEEDS_CONFIRMATION,
                    latencyMs = elapsed
                )
            )
            return
        }

        executePlanNow(utterance, plan, startTime)
    }

    fun confirmPendingAction() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.value = _uiState.value.copy(pendingConfirmation = null)
        viewModelScope.launch {
            executePlanNow(pending.utterance, pending.plan.copy(requiresConfirmation = false), System.currentTimeMillis())
        }
    }

    fun cancelPendingAction() {
        _uiState.value = _uiState.value.copy(
            pendingConfirmation = null,
            reactorMode = ReactorMode.IDLE,
            lastReply = "Action cancelled.",
        )
        speakIfEnabled("Action cancelled.")
    }

    private suspend fun executePlanNow(utterance: String, plan: ParsedCommandPlan, startTime: Long) {
        _uiState.value = _uiState.value.copy(reactorMode = ReactorMode.EXECUTING)
        val stepResults = mutableListOf<ActionStepResult>()
        val confirmCalls = settings.value.confirmCalls

        for (action in plan.actions) {
            val res = executor.execute(action, confirmCalls = confirmCalls)
            stepResults.add(res)
        }

        // Enrich reply if a single status/recall/speak action produced richer factual detail
        val finalReply = if (plan.actions.size == 1 && (
                plan.actions.first() is JarvisAction.ReadStatus ||
                    plan.actions.first() is JarvisAction.RecallMemory ||
                    plan.actions.first() is JarvisAction.SpeakOnly
                )
        ) {
            stepResults.firstOrNull()?.detail ?: plan.reply
        } else if (stepResults.any { !it.success }) {
            val failedDetail = stepResults.firstOrNull { !it.success }?.detail.orEmpty()
            if (failedDetail.isNotBlank()) "${plan.reply} ($failedDetail)" else plan.reply
        } else {
            plan.reply
        }

        val elapsed = System.currentTimeMillis() - startTime
        val overallStatus = when {
            stepResults.isEmpty() -> CommandStatus.SUCCESS
            stepResults.all { it.success } -> CommandStatus.SUCCESS
            stepResults.any { it.success } -> CommandStatus.PARTIAL
            else -> CommandStatus.ERROR
        }

        _uiState.value = _uiState.value.copy(
            reactorMode = ReactorMode.IDLE,
            lastReply = finalReply,
            lastSource = plan.source,
            lastLatencyMs = elapsed,
            lastSteps = stepResults,
            isTorchOn = executor.isTorchOn(),
            batteryPercent = executor.getBatteryPercent()
        )
        speakIfEnabled(finalReply)

        repository.logCommand(
            CommandLogEntity(
                userUtterance = utterance,
                assistantReply = finalReply,
                executionSource = plan.source,
                actionsSummary = if (stepResults.isEmpty()) "AI Reply" else stepResults.joinToString(" → ") { it.actionTitle },
                status = overallStatus,
                latencyMs = elapsed
            )
        )
    }

    private suspend fun surfaceError(utterance: String, message: String, startTime: Long) {
        val elapsed = System.currentTimeMillis() - startTime
        _uiState.value = _uiState.value.copy(
            reactorMode = ReactorMode.ERROR,
            lastReply = message,
            errorMessage = message,
            lastLatencyMs = elapsed,
            lastSource = ExecutionSource.AI_CLOUD
        )
        repository.logCommand(
            CommandLogEntity(
                userUtterance = utterance,
                assistantReply = message,
                executionSource = ExecutionSource.AI_CLOUD,
                actionsSummary = "Error",
                status = CommandStatus.ERROR,
                latencyMs = elapsed
            )
        )
    }

    private fun speakIfEnabled(text: String) {
        if (settings.value.speakReplies) {
            voiceController.speak(text, settings.value.voiceLocale)
        }
    }

    // Quick Hardware Toggles
    fun toggleTorchQuick() {
        val result = executor.setTorch("toggle")
        _uiState.value = _uiState.value.copy(
            isTorchOn = executor.isTorchOn(),
            lastReply = if (result.success) "Flashlight ${result.detail}." else result.detail,
            lastSource = ExecutionSource.OFFLINE,
            lastSteps = listOf(result),
            errorMessage = if (result.success) null else result.detail
        )
    }

    fun openQuickSetting(target: String) {
        val result = executor.openSettingPanel(target)
        _uiState.value = _uiState.value.copy(
            lastReply = result.detail,
            lastSource = ExecutionSource.OFFLINE,
            lastSteps = listOf(result)
        )
    }

    fun refreshTelemetry() {
        _uiState.value = _uiState.value.copy(batteryPercent = executor.getBatteryPercent())
    }

    fun runDailyBriefing() {
        processCommand("daily briefing")
    }

    // Planner CRUD
    fun addReminder(title: String, triggerAtMillis: Long, repeatDaily: Boolean, category: String = "General") {
        viewModelScope.launch {
            val id = repository.addReminder(
                ReminderEntity(
                    title = title.trim(),
                    triggerAtMillis = triggerAtMillis,
                    repeatDaily = repeatDaily,
                    category = category
                )
            )
            ReminderReceiver.scheduleReminder(
                getApplication(),
                id,
                title.trim(),
                triggerAtMillis,
                repeatDaily = repeatDaily
            )
        }
    }

    fun toggleReminderComplete(item: ReminderEntity) {
        viewModelScope.launch {
            val next = !item.isCompleted
            repository.updateReminder(item.copy(isCompleted = next))
            if (next) {
                ReminderReceiver.cancelReminder(getApplication(), item.id)
            } else if (item.triggerAtMillis > System.currentTimeMillis() || item.repeatDaily) {
                val trigger = if (item.triggerAtMillis > System.currentTimeMillis()) {
                    item.triggerAtMillis
                } else {
                    System.currentTimeMillis() + 24 * 60 * 60 * 1000L
                }
                ReminderReceiver.scheduleReminder(
                    getApplication(),
                    item.id,
                    item.title,
                    trigger,
                    repeatDaily = item.repeatDaily
                )
            }
        }
    }

    fun deleteReminder(item: ReminderEntity) {
        viewModelScope.launch {
            ReminderReceiver.cancelReminder(getApplication(), item.id)
            repository.deleteReminder(item.id)
        }
    }

    fun addScheduleItem(title: String, timeLabel: String, sortMinutes: Int, dayLabel: String, notes: String) {
        viewModelScope.launch {
            repository.addScheduleItem(
                ScheduleItemEntity(
                    title = title.trim(),
                    timeLabel = timeLabel,
                    sortMinutes = sortMinutes,
                    dayLabel = dayLabel,
                    notes = notes.trim()
                )
            )
        }
    }

    fun toggleScheduleComplete(item: ScheduleItemEntity) {
        viewModelScope.launch {
            repository.updateScheduleItem(item.copy(isCompleted = !item.isCompleted))
        }
    }

    fun deleteScheduleItem(item: ScheduleItemEntity) {
        viewModelScope.launch {
            repository.deleteScheduleItem(item.id)
        }
    }

    // Smart Memory CRUD
    fun addMemory(keyLabel: String, valueText: String, category: String) {
        viewModelScope.launch {
            repository.addMemory(
                MemoryEntryEntity(
                    keyLabel = keyLabel.trim(),
                    valueText = valueText.trim(),
                    category = category
                )
            )
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            repository.deleteMemory(id)
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            repository.clearLogs()
        }
    }

    // Settings
    fun updateSettings(transform: (JarvisSettings) -> JarvisSettings) {
        preferences.update(transform)
    }

    fun clearSessionContext() {
        aiEngine.clearSessionContext()
        _uiState.value = _uiState.value.copy(
            lastReply = "Session context reset. Smart Memory remains intact."
        )
    }

    fun dismissError() {
        _uiState.value = _uiState.value.copy(errorMessage = null, reactorMode = ReactorMode.IDLE)
    }

    override fun onCleared() {
        super.onCleared()
        voiceController.release()
        networkMonitor.unregister()
    }
}
