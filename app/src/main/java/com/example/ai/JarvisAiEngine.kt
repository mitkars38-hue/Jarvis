package com.example.ai

import android.util.Log
import com.example.automation.JarvisAction
import com.example.automation.ParsedCommandPlan
import com.example.data.ExecutionSource
import com.example.data.MemoryCategory
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "JarvisAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class JarvisAiEngine {

    private val systemPrompt = """
        You are JARVIS, a personal AI executive assistant running on Android.
        Your goal is to automate the user's smartphone through natural voice commands with speed, accuracy, safety, and intelligence.
        Rules:
        - Speak naturally, concisely, and confidently (never robotic). Reply in the same language the user used (English, Hindi, or Hinglish).
        - Whenever a command maps to Android actions, emit structured actions in the `actions` array so the device executes them immediately in sequence.
        - Supported action types:
          OPEN_APP (target = app name)
          CALL_CONTACT (target = name or number)
          SEND_WHATSAPP (target = name or number, message = draft text)
          SEND_SMS (target = name or number, message = draft text)
          SEND_EMAIL (target = email address, subject = subject line, message = body)
          YOUTUBE_SEARCH (target = search query)
          GOOGLE_SEARCH (target = search query)
          OPEN_URL (target = https url)
          MAPS_SEARCH (target = place or route)
          SET_TORCH (mode = on | off | toggle)
          SET_VOLUME (numberValue = 0..100 or mode = up | down | mute | max)
          SET_BRIGHTNESS (numberValue = 1..100 or mode = up | down)
          SET_RINGER (mode = normal | vibrate | silent | dnd_on | dnd_off)
          OPEN_SETTING (target = wifi | bluetooth | data | hotspot | display | sound | battery | airplane | location | dnd | apps | general)
          SET_ALARM (target = "HH:MM" 24-hour, message = label)
          SET_TIMER (numberValue = seconds, message = label)
          CREATE_REMINDER (target = title, numberValue = minutesFromNow)
          CREATE_SCHEDULE (target = title, mode = "HH:MM AM", numberValue = sortMinutesFromMidnight, message = dayLabel)
          SAVE_MEMORY (target = keyLabel, message = valueText, mode = Preference|Contact|Routine|Favorite|Note)
          READ_STATUS (target = battery | time | date | schedule | reminders | briefing)
          MEDIA_CONTROL (mode = play | pause | next | previous)
        - For pure knowledge, translation, email drafting, math, summaries, workout/diet/travel plans, or brainstorming, leave `actions` empty and put your helpful concise answer in `reply`.
        - Set `requiresConfirmation = true` for risky actions (deleting files, formatting, factory reset, sending money, purchases, public posting, restart, shutdown).
    """.trimIndent()

    private val actionItemSchema = Schema.obj(
        properties = mapOf(
            "type" to Schema.enumeration(
                values = listOf(
                    "OPEN_APP", "CALL_CONTACT", "SEND_WHATSAPP", "SEND_SMS", "SEND_EMAIL",
                    "YOUTUBE_SEARCH", "GOOGLE_SEARCH", "OPEN_URL", "MAPS_SEARCH",
                    "SET_TORCH", "SET_VOLUME", "SET_BRIGHTNESS", "SET_RINGER", "OPEN_SETTING",
                    "SET_ALARM", "SET_TIMER", "CREATE_REMINDER", "CREATE_SCHEDULE",
                    "SAVE_MEMORY", "READ_STATUS", "MEDIA_CONTROL"
                ),
                description = "Device action type to execute"
            ),
            "target" to Schema.string(description = "Primary parameter (app, contact, query, title, etc.)", nullable = true),
            "message" to Schema.string(description = "Optional message, body, value, or label", nullable = true),
            "subject" to Schema.string(description = "Optional email subject", nullable = true),
            "mode" to Schema.string(description = "Optional mode string (on/off/up/down/timeLabel/category)", nullable = true),
            "numberValue" to Schema.integer(description = "Optional integer (percent, seconds, minutesFromNow)", nullable = true),
        ),
        optionalProperties = listOf("target", "message", "subject", "mode", "numberValue")
    )

    private val planSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(description = "Concise, natural response to speak aloud"),
            "requiresConfirmation" to Schema.boolean(description = "True only for risky/destructive actions"),
            "confirmationReason" to Schema.string(description = "Why confirmation is required", nullable = true),
            "actions" to Schema.array(
                items = actionItemSchema,
                description = "Ordered list of device actions to execute"
            )
        ),
        optionalProperties = listOf("confirmationReason")
    )

    private fun buildPlanModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemPrompt) },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryPlanModel by lazy {
        // gemini-4-hydrogen rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        buildPlanModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackPlanModel by lazy {
        buildPlanModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val sessionHistory = mutableListOf<Content>()

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.ROOT)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryPlanModel,
        fallback: GenerativeModel = fallbackPlanModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun planCommand(
        utterance: String,
        memoryContext: String,
        plannerContext: String,
        userName: String,
    ): ParsedCommandPlan {
        val nowLabel = SimpleDateFormat("EEEE, dd MMM yyyy HH:mm", Locale.getDefault()).format(Date())
        val promptText = """
            Current time: $nowLabel
            User name: $userName
            Saved Smart Memory:
            $memoryContext

            Current Planner State:
            $plannerContext

            User command: "$utterance"
        """.trimIndent()

        val jsonString = runWithFallback { model ->
            val chat = model.startChat(history = sessionHistory.takeLast(8))
            val buffer = StringBuilder()
            chat.sendMessageStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty response.")
        }

        val json = JSONObject(jsonString)
        val reply = json.optString("reply", "Done.")
        val requiresConfirm = json.optBoolean("requiresConfirmation", false)
        val confirmReason = json.optString("confirmationReason").takeIf { it.isNotBlank() && it != "null" }
        val actionsArray = json.optJSONArray("actions") ?: JSONArray()
        val parsedActions = parseActionArray(actionsArray)

        sessionHistory.add(content("user") { text(utterance) })
        sessionHistory.add(content("model") { text(reply) })
        if (sessionHistory.size > 16) {
            sessionHistory.removeAt(0)
            sessionHistory.removeAt(0)
        }

        return ParsedCommandPlan(
            reply = reply,
            actions = parsedActions,
            source = if (parsedActions.isNotEmpty()) ExecutionSource.AI_HYBRID else ExecutionSource.AI_CLOUD,
            requiresConfirmation = requiresConfirm,
            confirmationReason = confirmReason,
            isHandledOffline = false
        )
    }

    private fun parseActionArray(array: JSONArray): List<JarvisAction> {
        val result = mutableListOf<JarvisAction>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val type = obj.optString("type")
            val target = obj.optString("target").takeIf { it != "null" }.orEmpty()
            val message = obj.optString("message").takeIf { it != "null" }.orEmpty()
            val subject = obj.optString("subject").takeIf { it != "null" }.orEmpty()
            val mode = obj.optString("mode").takeIf { it != "null" }.orEmpty()
            val num = if (obj.has("numberValue") && !obj.isNull("numberValue")) obj.optInt("numberValue") else null

            when (type) {
                "OPEN_APP" -> if (target.isNotBlank()) result.add(JarvisAction.OpenApp(target))
                "CALL_CONTACT" -> if (target.isNotBlank()) result.add(JarvisAction.CallContact(target))
                "SEND_WHATSAPP" -> result.add(JarvisAction.SendWhatsApp(target, message))
                "SEND_SMS" -> result.add(JarvisAction.SendSms(target, message))
                "SEND_EMAIL" -> result.add(JarvisAction.SendEmail(target, subject, message))
                "YOUTUBE_SEARCH" -> if (target.isNotBlank()) result.add(JarvisAction.YouTubeSearch(target))
                "GOOGLE_SEARCH" -> if (target.isNotBlank()) result.add(JarvisAction.GoogleSearch(target))
                "OPEN_URL" -> if (target.isNotBlank()) result.add(JarvisAction.OpenUrl(target))
                "MAPS_SEARCH" -> if (target.isNotBlank()) result.add(JarvisAction.MapsSearch(target))
                "SET_TORCH" -> result.add(JarvisAction.SetTorch(mode.ifBlank { "toggle" }))
                "SET_VOLUME" -> result.add(JarvisAction.SetVolume(num, mode.takeIf { it.isNotBlank() }))
                "SET_BRIGHTNESS" -> result.add(JarvisAction.SetBrightness(num, mode.takeIf { it.isNotBlank() }))
                "SET_RINGER" -> result.add(JarvisAction.SetRingerMode(mode.ifBlank { "normal" }))
                "OPEN_SETTING" -> result.add(JarvisAction.OpenSetting(target.ifBlank { "general" }))
                "SET_ALARM" -> {
                    val parts = target.split(":")
                    val h = parts.getOrNull(0)?.toIntOrNull() ?: 7
                    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                    result.add(JarvisAction.SetAlarm(h.coerceIn(0, 23), m.coerceIn(0, 59), message.ifBlank { "Jarvis Alarm" }))
                }
                "SET_TIMER" -> result.add(JarvisAction.SetTimer((num ?: 60).coerceAtLeast(1), message.ifBlank { "Jarvis Timer" }))
                "CREATE_REMINDER" -> {
                    val minutesAhead = (num ?: 30).coerceAtLeast(1)
                    val trigger = System.currentTimeMillis() + minutesAhead * 60_000L
                    result.add(JarvisAction.CreateReminder(target.ifBlank { message.ifBlank { "Reminder" } }, trigger))
                }
                "CREATE_SCHEDULE" -> result.add(
                    JarvisAction.CreateSchedule(
                        title = target.ifBlank { "Planned Task" },
                        timeLabel = mode.ifBlank { "09:00 AM" },
                        sortMinutes = num ?: 540,
                        dayLabel = message.ifBlank { "Today" }
                    )
                )
                "SAVE_MEMORY" -> {
                    val cat = mode.takeIf { it in MemoryCategory.ALL } ?: MemoryCategory.PREFERENCE
                    if (target.isNotBlank() || message.isNotBlank()) {
                        result.add(JarvisAction.SaveMemory(target.ifBlank { "Note" }, message.ifBlank { target }, cat))
                    }
                }
                "READ_STATUS" -> result.add(JarvisAction.ReadStatus(target.ifBlank { "time" }))
                "MEDIA_CONTROL" -> result.add(JarvisAction.MediaControl(mode.ifBlank { "pause" }))
            }
        }
        return result
    }

    fun clearSessionContext() {
        sessionHistory.clear()
    }
}
