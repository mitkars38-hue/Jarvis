package com.example.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class JarvisSettings(
    val offlineOnlyMode: Boolean = false,
    val preferOfflineSpeech: Boolean = true,
    val speakReplies: Boolean = true,
    val voiceLocale: String = "en-IN",
    val userName: String = "Boss",
    val confirmCalls: Boolean = false,
)

class JarvisPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<JarvisSettings> = _settings.asStateFlow()

    private fun loadSettings(): JarvisSettings = JarvisSettings(
        offlineOnlyMode = prefs.getBoolean(KEY_OFFLINE_ONLY, false),
        preferOfflineSpeech = prefs.getBoolean(KEY_PREFER_OFFLINE_SPEECH, true),
        speakReplies = prefs.getBoolean(KEY_SPEAK_REPLIES, true),
        voiceLocale = prefs.getString(KEY_VOICE_LOCALE, "en-IN") ?: "en-IN",
        userName = prefs.getString(KEY_USER_NAME, "Boss") ?: "Boss",
        confirmCalls = prefs.getBoolean(KEY_CONFIRM_CALLS, false),
    )

    fun update(transform: (JarvisSettings) -> JarvisSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        prefs.edit()
            .putBoolean(KEY_OFFLINE_ONLY, updated.offlineOnlyMode)
            .putBoolean(KEY_PREFER_OFFLINE_SPEECH, updated.preferOfflineSpeech)
            .putBoolean(KEY_SPEAK_REPLIES, updated.speakReplies)
            .putString(KEY_VOICE_LOCALE, updated.voiceLocale)
            .putString(KEY_USER_NAME, updated.userName)
            .putBoolean(KEY_CONFIRM_CALLS, updated.confirmCalls)
            .apply()
    }

    companion object {
        private const val KEY_OFFLINE_ONLY = "offline_only"
        private const val KEY_PREFER_OFFLINE_SPEECH = "prefer_offline_speech"
        private const val KEY_SPEAK_REPLIES = "speak_replies"
        private const val KEY_VOICE_LOCALE = "voice_locale"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_CONFIRM_CALLS = "confirm_calls"
    }
}
