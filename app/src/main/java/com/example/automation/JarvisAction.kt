package com.example.automation

sealed interface JarvisAction {
    data class OpenApp(val appName: String) : JarvisAction
    data class CallContact(val target: String, val speakerOn: Boolean = false) : JarvisAction
    data class SendWhatsApp(val target: String, val message: String) : JarvisAction
    data class SendSms(val target: String, val message: String) : JarvisAction
    data class SendEmail(val to: String, val subject: String, val body: String) : JarvisAction
    data class YouTubeSearch(val query: String) : JarvisAction
    data class GoogleSearch(val query: String) : JarvisAction
    data class OpenUrl(val url: String) : JarvisAction
    data class MapsSearch(val query: String) : JarvisAction
    data class SetTorch(val mode: String) : JarvisAction // "on", "off", "toggle"
    data class SetVolume(val levelPercent: Int?, val delta: String?) : JarvisAction // delta: "up", "down", "mute", "max"
    data class SetBrightness(val levelPercent: Int?, val delta: String?) : JarvisAction // delta: "up", "down"
    data class SetRingerMode(val mode: String) : JarvisAction // "normal", "vibrate", "silent", "dnd_on", "dnd_off"
    data class OpenSetting(val target: String) : JarvisAction // wifi, bluetooth, data, hotspot, display, sound, battery, airplane, location, dnd, apps, general, power
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : JarvisAction
    data class SetTimer(val seconds: Int, val label: String) : JarvisAction
    data class CreateReminder(val title: String, val triggerAtMillis: Long, val repeatDaily: Boolean = false) : JarvisAction
    data class CreateSchedule(val title: String, val timeLabel: String, val sortMinutes: Int, val dayLabel: String = "Today", val notes: String = "") : JarvisAction
    data class SaveMemory(val keyLabel: String, val valueText: String, val category: String) : JarvisAction
    data class RecallMemory(val query: String) : JarvisAction
    data class ReadStatus(val topic: String) : JarvisAction // battery, time, date, schedule, reminders
    data class MediaControl(val command: String) : JarvisAction // play, pause, next, previous
    data class SpeakOnly(val message: String) : JarvisAction
    data class RiskyActionWarning(val actionLabel: String, val explanation: String) : JarvisAction
}

data class ActionStepResult(
    val actionTitle: String,
    val detail: String,
    val success: Boolean,
    val usedFallback: Boolean = false,
)

data class ParsedCommandPlan(
    val reply: String,
    val actions: List<JarvisAction>,
    val source: String,
    val requiresConfirmation: Boolean = false,
    val confirmationReason: String? = null,
    val isHandledOffline: Boolean = true,
)
