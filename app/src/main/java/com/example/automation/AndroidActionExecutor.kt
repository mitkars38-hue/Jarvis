package com.example.automation

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.data.JarvisRepository
import com.example.data.MemoryEntryEntity
import com.example.data.ReminderEntity
import com.example.data.ScheduleItemEntity
import kotlinx.coroutines.flow.first
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AndroidActionExecutor(
    private val context: Context,
    private val repository: JarvisRepository,
) {
    private var torchEnabled: Boolean = false

    suspend fun execute(action: JarvisAction, confirmCalls: Boolean = false): ActionStepResult {
        return try {
            when (action) {
                is JarvisAction.OpenApp -> launchApp(action.appName)
                is JarvisAction.CallContact -> makeCall(action.target, confirmCalls, action.speakerOn)
                is JarvisAction.SendWhatsApp -> openWhatsAppMessage(action.target, action.message)
                is JarvisAction.SendSms -> openSms(action.target, action.message)
                is JarvisAction.SendEmail -> openEmail(action.to, action.subject, action.body)
                is JarvisAction.YouTubeSearch -> searchYouTube(action.query)
                is JarvisAction.GoogleSearch -> searchGoogle(action.query)
                is JarvisAction.OpenUrl -> openUrl(action.url)
                is JarvisAction.MapsSearch -> searchMaps(action.query)
                is JarvisAction.SetTorch -> setTorch(action.mode)
                is JarvisAction.SetVolume -> adjustVolume(action.levelPercent, action.delta)
                is JarvisAction.SetBrightness -> adjustBrightness(action.levelPercent, action.delta)
                is JarvisAction.SetRingerMode -> setRingerMode(action.mode)
                is JarvisAction.OpenSetting -> openSettingPanel(action.target)
                is JarvisAction.SetAlarm -> setAlarm(action.hour, action.minute, action.label)
                is JarvisAction.SetTimer -> setTimer(action.seconds, action.label)
                is JarvisAction.CreateReminder -> createReminder(action)
                is JarvisAction.CreateSchedule -> createSchedule(action)
                is JarvisAction.SaveMemory -> saveMemory(action)
                is JarvisAction.RecallMemory -> recallMemory(action.query)
                is JarvisAction.ReadStatus -> readStatus(action.topic)
                is JarvisAction.MediaControl -> sendMediaKey(action.command)
                is JarvisAction.SpeakOnly -> ActionStepResult("Response", action.message, true)
                is JarvisAction.RiskyActionWarning -> ActionStepResult("Safety Gate", action.explanation, false)
            }
        } catch (e: Exception) {
            ActionStepResult(
                actionTitle = action.javaClass.simpleName,
                detail = e.localizedMessage ?: "Action could not be completed on this device.",
                success = false
            )
        }
    }

    fun isTorchOn(): Boolean = torchEnabled

    private fun launchApp(requestedName: String): ActionStepResult {
        val clean = requestedName.trim().lowercase(Locale.ROOT)

        // Known package aliases for fast, reliable launch
        val knownPackage = KNOWN_APPS.entries.firstOrNull { (alias, _) ->
            clean == alias || clean.contains(alias)
        }?.value

        if (knownPackage != null) {
            val intent = context.packageManager.getLaunchIntentForPackage(knownPackage)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return ActionStepResult("Open App", "Launched $requestedName", true)
            }
        }

        // Dynamic fallback: search all launchable apps visible via <queries>
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = context.packageManager.queryIntentActivities(mainIntent, 0)
        val match = activities.firstOrNull {
            val label = it.loadLabel(context.packageManager).toString().lowercase(Locale.ROOT)
            label == clean || label.contains(clean) || clean.contains(label)
        }
        if (match != null) {
            val pkg = match.activityInfo.packageName
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return ActionStepResult(
                    "Open App",
                    "Launched ${match.loadLabel(context.packageManager)}",
                    true
                )
            }
        }

        // Special intents for built-in utilities
        if (clean.contains("camera")) {
            val camIntent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (camIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(camIntent)
                return ActionStepResult("Open Camera", "Launched system camera", true, usedFallback = true)
            }
        }
        if (clean.contains("setting")) return openSettingPanel("general")
        if (clean.contains("clock") || clean.contains("alarm")) {
            val alarmIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(alarmIntent)
            return ActionStepResult("Open Clock", "Opened Clock app", true, usedFallback = true)
        }
        val categoryFallback = when {
            clean.contains("calculator") || clean.contains("calc") -> Intent.CATEGORY_APP_CALCULATOR
            clean.contains("gallery") || clean.contains("photos") -> Intent.CATEGORY_APP_GALLERY
            clean.contains("files") || clean.contains("file manager") -> Intent.CATEGORY_APP_FILES
            clean.contains("message") || clean.contains("sms") -> Intent.CATEGORY_APP_MESSAGING
            clean.contains("browser") || clean.contains("internet") -> Intent.CATEGORY_APP_BROWSER
            clean.contains("calendar") -> Intent.CATEGORY_APP_CALENDAR
            clean.contains("contact") -> Intent.CATEGORY_APP_CONTACTS
            clean.contains("music") -> Intent.CATEGORY_APP_MUSIC
            else -> null
        }
        if (categoryFallback != null) {
            val catIntent = Intent(Intent.ACTION_MAIN).addCategory(categoryFallback).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (catIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(catIntent)
                return ActionStepResult("Open App", "Launched $requestedName", true, usedFallback = true)
            }
        }

        return ActionStepResult(
            "Open App",
            "\"$requestedName\" was not found installed on this phone.",
            false
        )
    }

    private suspend fun makeCall(target: String, confirmCalls: Boolean, speakerOn: Boolean = false): ActionStepResult {
        val number = resolvePhoneNumber(target) ?: return ActionStepResult(
            "Call $target",
            "Could not find a phone number for \"$target\". Grant Contacts access or save them in Smart Memory.",
            false
        )

        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val useDirectCall = hasCallPermission && !confirmCalls
        val intent = Intent(if (useDirectCall) Intent.ACTION_CALL else Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:${Uri.encode(number)}")
            if (speakerOn) {
                putExtra(android.telecom.TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, true)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        val speakerTag = if (speakerOn) " on speaker" else ""
        return if (useDirectCall) {
            ActionStepResult("Call Placed", "Dialing $target ($number)$speakerTag", true)
        } else {
            ActionStepResult(
                "Dialer Ready",
                "Opened dialer for $target ($number)$speakerTag. Tap Call to connect.",
                true,
                usedFallback = !hasCallPermission
            )
        }
    }

    private suspend fun openWhatsAppMessage(target: String, message: String): ActionStepResult {
        val number = resolvePhoneNumber(target)?.replace(Regex("[^0-9+]"), "")
        val encodedMsg = URLEncoder.encode(message, "UTF-8")
        val uri = if (!number.isNullOrBlank()) {
            val normalized = if (number.startsWith("+")) number.drop(1) else number
            Uri.parse("https://api.whatsapp.com/send?phone=$normalized&text=$encodedMsg")
        } else {
            Uri.parse("https://api.whatsapp.com/send?text=$encodedMsg")
        }

        val waIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.whatsapp")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (waIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(waIntent)
            return ActionStepResult("WhatsApp Ready", "Message drafted for $target", true)
        }

        // Intelligent fallback: try WhatsApp Business, then SMS
        val wabIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.whatsapp.w4b")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (wabIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(wabIntent)
            return ActionStepResult("WhatsApp Business", "Message drafted for $target", true, usedFallback = true)
        }

        return openSms(target, message).copy(
            actionTitle = "SMS Fallback",
            detail = "WhatsApp not found; prepared SMS for $target instead.",
            usedFallback = true
        )
    }

    private suspend fun openSms(target: String, message: String): ActionStepResult {
        val number = resolvePhoneNumber(target).orEmpty()
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ActionStepResult(
            "SMS Ready",
            if (number.isNotEmpty()) "Drafted SMS to $target ($number)" else "Opened SMS app with message draft",
            true
        )
    }

    private fun openEmail(to: String, subject: String, body: String): ActionStepResult {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(to)}")).apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ActionStepResult("Email Draft", "Opened mail composer for $to", true)
    }

    private fun searchYouTube(query: String): ActionStepResult {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (appIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(appIntent)
            ActionStepResult("YouTube", "Searching \"$query\"", true)
        } else {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(webIntent)
            ActionStepResult("YouTube (Web)", "Opened web search for \"$query\"", true, usedFallback = true)
        }
    }

    private fun searchGoogle(query: String): ActionStepResult {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return ActionStepResult("Google Search", "Searching \"$query\"", true)
    }

    private fun openUrl(url: String): ActionStepResult {
        val safeUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return ActionStepResult("Open Website", safeUrl, true)
    }

    private fun searchMaps(query: String): ActionStepResult {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val mapsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (mapsIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(mapsIntent)
            ActionStepResult("Google Maps", "Navigating to \"$query\"", true)
        } else {
            openUrl("https://www.google.com/maps/search/?api=1&query=$encoded")
        }
    }

    fun setTorch(mode: String): ActionStepResult {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return ActionStepResult("Flashlight", "Camera hardware unavailable.", false)
        val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
            val chars = cameraManager.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return ActionStepResult("Flashlight", "No flash unit detected on this device.", false)

        val next = when (mode.lowercase(Locale.ROOT)) {
            "on" -> true
            "off" -> false
            else -> !torchEnabled
        }
        cameraManager.setTorchMode(cameraId, next)
        torchEnabled = next
        return ActionStepResult("Flashlight", if (next) "Turned ON" else "Turned OFF", true)
    }

    private fun adjustVolume(levelPercent: Int?, delta: String?): ActionStepResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActionStepResult("Volume", "AudioManager unavailable.", false)
        val stream = AudioManager.STREAM_MUSIC
        val max = audio.getStreamMaxVolume(stream)
        val current = audio.getStreamVolume(stream)

        val target = when {
            levelPercent != null -> ((levelPercent.coerceIn(0, 100) / 100f) * max).toInt()
            delta == "mute" -> 0
            delta == "max" -> max
            delta == "up" -> (current + (max / 5).coerceAtLeast(1)).coerceAtMost(max)
            delta == "down" -> (current - (max / 5).coerceAtLeast(1)).coerceAtLeast(0)
            else -> current
        }
        audio.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
        val pct = if (max > 0) ((target.toFloat() / max) * 100).toInt() else 0
        return ActionStepResult("Media Volume", "Set to $pct%", true)
    }

    private fun adjustBrightness(levelPercent: Int?, delta: String?): ActionStepResult {
        if (!Settings.System.canWrite(context)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return ActionStepResult(
                "Brightness Access Needed",
                "Allow 'Modify system settings' for Jarvis to adjust screen brightness directly.",
                false,
                usedFallback = true
            )
        }
        val current = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        val next = when {
            levelPercent != null -> ((levelPercent.coerceIn(1, 100) / 100f) * 255).toInt()
            delta == "up" -> (current + 50).coerceAtMost(255)
            delta == "down" -> (current - 50).coerceAtLeast(10)
            else -> current
        }
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, next)
        val pct = ((next / 255f) * 100).toInt()
        return ActionStepResult("Brightness", "Set to $pct%", true)
    }

    private fun setRingerMode(mode: String): ActionStepResult {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        if (mode == "dnd_on" || mode == "dnd_off" || mode == "silent") {
            if (notificationManager?.isNotificationPolicyAccessGranted != true) {
                val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return ActionStepResult(
                    "DND Permission Needed",
                    "Enable Do Not Disturb access for Jarvis to switch Silent/DND automatically.",
                    false,
                    usedFallback = true
                )
            }
        }

        return when (mode) {
            "dnd_on" -> {
                notificationManager?.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                ActionStepResult("Do Not Disturb", "Enabled", true)
            }
            "dnd_off" -> {
                notificationManager?.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                ActionStepResult("Do Not Disturb", "Disabled", true)
            }
            "silent" -> {
                audio?.ringerMode = AudioManager.RINGER_MODE_SILENT
                ActionStepResult("Ringer Mode", "Switched to Silent", true)
            }
            "vibrate" -> {
                audio?.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                ActionStepResult("Ringer Mode", "Switched to Vibrate", true)
            }
            else -> {
                audio?.ringerMode = AudioManager.RINGER_MODE_NORMAL
                ActionStepResult("Ringer Mode", "Switched to Normal", true)
            }
        }
    }

    fun openSettingPanel(target: String): ActionStepResult {
        val action = when (target.lowercase(Locale.ROOT)) {
            "wifi", "wi-fi" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Settings.Panel.ACTION_WIFI
            } else Settings.ACTION_WIFI_SETTINGS
            "data", "internet", "cellular" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Settings.Panel.ACTION_INTERNET_CONNECTIVITY
            } else Settings.ACTION_DATA_ROAMING_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "hotspot" -> Settings.ACTION_WIRELESS_SETTINGS
            "sound", "volume" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Settings.Panel.ACTION_VOLUME
            } else Settings.ACTION_SOUND_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "dnd" -> Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "lock_info" -> {
                return ActionStepResult(
                    "Lock Screen",
                    "Android blocks background apps from directly locking or powering off the device without Accessibility Service or manual hardware button press.",
                    true
                )
            }
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return ActionStepResult("Settings", "Opened ${target.replaceFirstChar { it.uppercase() }} controls", true)
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): ActionStepResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        val formatted = String.format(Locale.ROOT, "%02d:%02d", hour, minute)
        return ActionStepResult("Alarm", "Scheduled alarm for $formatted", true)
    }

    private fun setTimer(seconds: Int, label: String): ActionStepResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ActionStepResult("Timer", "Started ${seconds}s timer", true)
    }

    private suspend fun createReminder(action: JarvisAction.CreateReminder): ActionStepResult {
        val id = repository.addReminder(
            ReminderEntity(
                title = action.title,
                triggerAtMillis = action.triggerAtMillis,
                repeatDaily = action.repeatDaily
            )
        )
        ReminderReceiver.scheduleReminder(
            context,
            id,
            action.title,
            action.triggerAtMillis,
            repeatDaily = action.repeatDaily
        )
        val timeFmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(action.triggerAtMillis))
        val dailyTag = if (action.repeatDaily) " • Daily" else ""
        return ActionStepResult("Reminder Set", "${action.title} ($timeFmt$dailyTag)", true)
    }

    private suspend fun createSchedule(action: JarvisAction.CreateSchedule): ActionStepResult {
        repository.addScheduleItem(
            ScheduleItemEntity(
                title = action.title,
                timeLabel = action.timeLabel,
                sortMinutes = action.sortMinutes,
                dayLabel = action.dayLabel,
                notes = action.notes
            )
        )
        return ActionStepResult("Schedule Added", "${action.timeLabel} — ${action.title}", true)
    }

    private suspend fun saveMemory(action: JarvisAction.SaveMemory): ActionStepResult {
        repository.addMemory(
            MemoryEntryEntity(
                keyLabel = action.keyLabel,
                valueText = action.valueText,
                category = action.category
            )
        )
        return ActionStepResult("Memory Updated", "${action.keyLabel}: ${action.valueText}", true)
    }

    private suspend fun recallMemory(query: String): ActionStepResult {
        val all = repository.getMemorySnapshot()
        val match = all.filter {
            it.keyLabel.lowercase(Locale.ROOT).contains(query.lowercase(Locale.ROOT)) ||
                it.valueText.lowercase(Locale.ROOT).contains(query.lowercase(Locale.ROOT))
        }
        return if (match.isNotEmpty()) {
            ActionStepResult("Smart Memory", match.joinToString("; ") { "${it.keyLabel}: ${it.valueText}" }, true)
        } else {
            ActionStepResult("Smart Memory", "No saved entry matching \"$query\".", false)
        }
    }

    fun getBatteryPercent(): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: -1
    }

    private suspend fun readStatus(topic: String): ActionStepResult {
        return when (topic.lowercase(Locale.ROOT)) {
            "briefing" -> {
                val time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                val date = SimpleDateFormat("EEEE, dd MMM", Locale.getDefault()).format(Date())
                val pct = getBatteryPercent()
                val sched = repository.schedule.first().filter { !it.isCompleted }
                val rems = repository.reminders.first().filter { !it.isCompleted }
                val batteryPart = if (pct >= 0) "Battery at $pct%." else ""
                val schedPart = if (sched.isEmpty()) "Your schedule is clear today."
                else "Next up: ${sched.take(3).joinToString(", ") { "${it.timeLabel} ${it.title}" }}."
                val remPart = if (rems.isEmpty()) "No pending reminders."
                else "${rems.size} active reminder${if (rems.size == 1) "" else "s"}."
                ActionStepResult(
                    "Daily Briefing",
                    "It is $time on $date. $batteryPart $schedPart $remPart".replace(Regex("\\s+"), " ").trim(),
                    true
                )
            }
            "battery" -> {
                val pct = getBatteryPercent()
                val detail = if (pct >= 0) "Battery is at $pct%." else "Battery level unavailable."
                ActionStepResult("Battery Status", detail, pct >= 0)
            }
            "time" -> {
                val time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                ActionStepResult("Current Time", "It is $time.", true)
            }
            "date" -> {
                val date = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(Date())
                ActionStepResult("Today's Date", date, true)
            }
            "schedule" -> {
                val items = repository.schedule.first().filter { !it.isCompleted }
                val detail = if (items.isEmpty()) "Your schedule is clear."
                else items.take(4).joinToString(" • ") { "${it.timeLabel} ${it.title}" }
                ActionStepResult("Schedule", detail, true)
            }
            "reminders" -> {
                val items = repository.reminders.first().filter { !it.isCompleted }
                val detail = if (items.isEmpty()) "No pending reminders."
                else items.take(4).joinToString(" • ") { it.title }
                ActionStepResult("Reminders", detail, true)
            }
            else -> ActionStepResult("Status", "Checked $topic.", true)
        }
    }

    private fun sendMediaKey(command: String): ActionStepResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActionStepResult("Media Control", "Audio service unavailable.", false)
        val keyCode = when (command.lowercase(Locale.ROOT)) {
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "play", "resume" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return ActionStepResult("Media Control", "Sent $command command", true)
    }

    private suspend fun resolvePhoneNumber(target: String): String? {
        val trimmed = target.trim()
        val digitsOnly = trimmed.filter { it.isDigit() || it == '+' }
        if (digitsOnly.length >= 7 && trimmed.all { it.isDigit() || it == '+' || it == ' ' || it == '-' }) {
            return digitsOnly
        }

        // 1. Check Smart Memory contacts first (works 100% offline even without Contacts permission)
        repository.findContactNumberInMemory(trimmed)?.let { return it }

        // 2. Query Android ContactsContract if READ_CONTACTS is granted
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null

        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$trimmed%")

        context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getString(1)
            }
        }
        return null
    }

    companion object {
        private val KNOWN_APPS = mapOf(
            "youtube" to "com.google.android.youtube",
            "whatsapp" to "com.whatsapp",
            "instagram" to "com.instagram.android",
            "spotify" to "com.spotify.music",
            "telegram" to "org.telegram.messenger",
            "discord" to "com.discord",
            "netflix" to "com.netflix.mediaclient",
            "prime video" to "com.amazon.avod.thirdpartyclient",
            "amazon" to "in.amazon.mShop.android.shopping",
            "flipkart" to "com.flipkart.android",
            "chrome" to "com.android.chrome",
            "maps" to "com.google.android.apps.maps",
            "google maps" to "com.google.android.apps.maps",
            "gmail" to "com.google.android.gm",
            "email" to "com.google.android.gm",
            "keep" to "com.google.android.keep",
            "notes" to "com.google.android.keep",
            "drive" to "com.google.android.apps.docs",
            "photos" to "com.google.android.apps.photos",
            "calendar" to "com.google.android.calendar",
            "facebook" to "com.facebook.katana",
            "snapchat" to "com.snapchat.android",
        )
    }
}
