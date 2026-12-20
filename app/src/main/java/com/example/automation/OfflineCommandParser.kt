package com.example.automation

import com.example.data.ExecutionSource
import com.example.data.MemoryCategory
import java.util.Calendar
import java.util.Locale

/**
 * Ultra-fast, privacy-first local deterministic NLP parser.
 * Handles English + Hinglish commands and multi-step chains completely offline.
 */
object OfflineCommandParser {

    private val RISKY_KEYWORDS = listOf(
        "factory reset", "format storage", "format phone", "delete all files",
        "wipe phone", "restart phone", "reboot phone", "restart device",
        "shutdown", "shut down", "power off", "band kar do phone", "phone restart",
        "send money", "transfer money", "pay ", "upi pay"
    )

    private val CHAIN_SPLIT_REGEX = Regex("\\s+(?:and then|then|aur phir|aur|and)\\s+", RegexOption.IGNORE_CASE)

    fun parse(rawInput: String): ParsedCommandPlan? {
        val text = rawInput.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase(Locale.ROOT)

        // Check risky actions first (matches Master System Prompt safety rules)
        val riskyMatch = RISKY_KEYWORDS.firstOrNull { lower.contains(it) }
        if (riskyMatch != null) {
            val isPower = riskyMatch.contains("restart") || riskyMatch.contains("reboot") ||
                riskyMatch.contains("shut") || riskyMatch.contains("power off")
            val explanation = if (isPower) {
                "Android requires your manual tap for power actions. After confirming, I can open Power/System info."
            } else {
                "This is a high-risk action ($riskyMatch). Please confirm explicitly before proceeding."
            }
            return ParsedCommandPlan(
                reply = "Confirmation required before executing this action.",
                actions = listOf(JarvisAction.RiskyActionWarning(actionLabel = text, explanation = explanation)),
                source = ExecutionSource.OFFLINE,
                requiresConfirmation = true,
                confirmationReason = explanation,
                isHandledOffline = true
            )
        }

        // Preserve single reminder/message/email/remember utterances from naive splitting
        val shouldNotSplit = lower.startsWith("remind ") || lower.startsWith("reminder ") ||
            lower.contains("saying ") || lower.contains("bol do ") ||
            lower.startsWith("remember ") || lower.startsWith("yaad rakh") ||
            lower.startsWith("send email") || lower.startsWith("email ")

        val clauses = if (shouldNotSplit) {
            listOf(text)
        } else {
            text.split(CHAIN_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
        }

        val actions = mutableListOf<JarvisAction>()
        for (clause in clauses) {
            val parsed = parseSingleClause(clause)
            if (parsed != null) {
                actions.addAll(parsed)
            } else {
                // If any clause needs open-ended reasoning, let hybrid AI handle it when online
                return null
            }
        }

        if (actions.isEmpty()) return null

        val reply = summarizeOfflineReply(actions)
        return ParsedCommandPlan(
            reply = reply,
            actions = actions,
            source = ExecutionSource.OFFLINE,
            requiresConfirmation = false,
            isHandledOffline = true
        )
    }

    private fun parseSingleClause(clause: String): List<JarvisAction>? {
        val raw = clause.trim()
        val lower = raw.lowercase(Locale.ROOT).replace(Regex("[.?!]+$"), "").trim()

        // 1. Offline Status, Briefing & Time / Date / Battery
        if (lower in listOf(
                "daily briefing", "morning briefing", "brief me", "my briefing",
                "aaj ka briefing", "aaj ka plan", "status report", "give me a briefing", "briefing"
            )
        ) {
            return listOf(JarvisAction.ReadStatus("briefing"))
        }
        if (lower in listOf("time", "what time is it", "whats the time", "what's the time", "time batao", "samay batao", "kitna baja hai")) {
            return listOf(JarvisAction.ReadStatus("time"))
        }
        if (lower in listOf("date", "what date is it", "what is the date", "aaj ki date", "today date", "aaj kya tarikh hai")) {
            return listOf(JarvisAction.ReadStatus("date"))
        }
        if (lower.contains("battery") || lower.contains("charging")) {
            return listOf(JarvisAction.ReadStatus("battery"))
        }
        if (lower.contains("my schedule") || lower.contains("today's schedule") || lower == "schedule" || lower.contains("aaj ka schedule")) {
            return listOf(JarvisAction.ReadStatus("schedule"))
        }
        if (lower.contains("my reminders") || lower == "reminders" || lower.contains("show reminders")) {
            return listOf(JarvisAction.ReadStatus("reminders"))
        }

        // 2. Flashlight / Torch
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("flash light") ||
            lower in listOf("light on", "light off", "light chalu", "light band")
        ) {
            return when {
                lower.contains("off") || lower.contains("band") || lower.contains("disable") ->
                    listOf(JarvisAction.SetTorch("off"))
                lower.contains("on") || lower.contains("chalu") || lower.contains("enable") || lower.contains("turn on") ->
                    listOf(JarvisAction.SetTorch("on"))
                else -> listOf(JarvisAction.SetTorch("toggle"))
            }
        }

        // 3. Volume Controls
        if (lower.contains("volume") || lower.contains("awaaz") || lower.contains("sound level")) {
            val pct = Regex("(\\d{1,3})\\s*%?").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            return when {
                pct != null -> listOf(JarvisAction.SetVolume(pct.coerceIn(0, 100), null))
                lower.contains("mute") || lower.contains("zero") -> listOf(JarvisAction.SetVolume(0, "mute"))
                lower.contains("full") || lower.contains("max") -> listOf(JarvisAction.SetVolume(100, "max"))
                lower.contains("up") || lower.contains("increase") || lower.contains("badha") || lower.contains("high") ->
                    listOf(JarvisAction.SetVolume(null, "up"))
                lower.contains("down") || lower.contains("decrease") || lower.contains("kam") || lower.contains("low") ->
                    listOf(JarvisAction.SetVolume(null, "down"))
                else -> listOf(JarvisAction.OpenSetting("sound"))
            }
        }

        // 4. Brightness Controls
        if (lower.contains("brightness") || lower.contains("screen light")) {
            val pct = Regex("(\\d{1,3})\\s*%?").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            return when {
                pct != null -> listOf(JarvisAction.SetBrightness(pct.coerceIn(1, 100), null))
                lower.contains("up") || lower.contains("increase") || lower.contains("badha") || lower.contains("max") || lower.contains("full") ->
                    listOf(JarvisAction.SetBrightness(null, "up"))
                lower.contains("down") || lower.contains("decrease") || lower.contains("kam") || lower.contains("low") ->
                    listOf(JarvisAction.SetBrightness(null, "down"))
                else -> listOf(JarvisAction.OpenSetting("display"))
            }
        }

        // 5. Ringer / Silent / Vibrate / Do Not Disturb
        if (lower.contains("do not disturb") || lower.contains("dnd")) {
            val off = lower.contains("off") || lower.contains("disable") || lower.contains("band")
            return listOf(JarvisAction.SetRingerMode(if (off) "dnd_off" else "dnd_on"))
        }
        if (lower.contains("silent mode") || lower in listOf("mute phone", "silent", "mute ringer", "phone silent", "phone silent karo") || lower.contains("silent karo")) {
            return listOf(JarvisAction.SetRingerMode("silent"))
        }
        if (lower.contains("vibrate")) {
            return listOf(JarvisAction.SetRingerMode("vibrate"))
        }
        if (lower.contains("normal mode") || lower.contains("ring mode") || lower.contains("unmute") || lower.contains("sound on")) {
            return listOf(JarvisAction.SetRingerMode("normal"))
        }

        // 6. Media playback controls
        when (lower) {
            "pause", "pause music", "pause video", "stop music" -> return listOf(JarvisAction.MediaControl("pause"))
            "resume", "play music", "resume music" -> return listOf(JarvisAction.MediaControl("play"))
            "next song", "next track", "next video", "skip" -> return listOf(JarvisAction.MediaControl("next"))
            "previous song", "previous track", "previous video" -> return listOf(JarvisAction.MediaControl("previous"))
        }

        // 7. System Settings Panels
        if (lower.contains("wifi") || lower.contains("wi-fi")) return listOf(JarvisAction.OpenSetting("wifi"))
        if (lower.contains("bluetooth")) return listOf(JarvisAction.OpenSetting("bluetooth"))
        if (lower.contains("mobile data") || lower.contains("cellular") || lower.contains("internet setting")) return listOf(JarvisAction.OpenSetting("data"))
        if (lower.contains("hotspot")) return listOf(JarvisAction.OpenSetting("hotspot"))
        if (lower.contains("airplane mode") || lower.contains("flight mode")) return listOf(JarvisAction.OpenSetting("airplane"))
        if (lower.contains("location setting") || lower.contains("gps")) return listOf(JarvisAction.OpenSetting("location"))
        if (lower.contains("battery setting") || lower.contains("power saver")) return listOf(JarvisAction.OpenSetting("battery"))
        if (lower.contains("display setting")) return listOf(JarvisAction.OpenSetting("display"))
        if (lower.contains("lock screen")) return listOf(JarvisAction.OpenSetting("lock_info"))
        if (lower == "open settings" || lower == "settings" || lower == "settings kholo" || lower == "setting kholo") {
            return listOf(JarvisAction.OpenSetting("general"))
        }

        // 8. Alarm & Timer
        parseAlarm(lower)?.let { return listOf(it) }
        parseTimer(lower)?.let { return listOf(it) }

        // 9. Reminders
        parseReminder(raw, lower)?.let { return listOf(it) }

        // 10. Schedule item
        parseSchedule(raw, lower)?.let { return listOf(it) }

        // 11. Smart Memory save / recall
        parseSaveMemory(raw, lower)?.let { return listOf(it) }
        if (lower.startsWith("what do you remember about ") || lower.startsWith("recall ")) {
            val query = raw.substringAfter("about ", raw.substringAfter("recall ", "")).trim()
            if (query.isNotEmpty()) return listOf(JarvisAction.RecallMemory(query))
        }

        // 12. Phone Calls (English + Hinglish)
        parseCall(raw, lower)?.let { return listOf(it) }

        // 13. WhatsApp & SMS & Email
        parseWhatsApp(raw, lower)?.let { return listOf(it) }
        parseSms(raw, lower)?.let { return listOf(it) }
        parseEmail(raw, lower)?.let { return listOf(it) }

        // 14. YouTube search / play
        parseYouTube(raw, lower)?.let { return listOf(it) }

        // 15. Google / Browser / Website / Maps
        parseWebOrMaps(raw, lower)?.let { return listOf(it) }

        // 16. Quick offline calculator (e.g., "calculate 25 * 48" or "25 + 10")
        parseSimpleMath(lower)?.let { return listOf(JarvisAction.SpeakOnly(it)) }

        // 17. Launch any installed app (English + Hinglish)
        parseOpenApp(raw, lower)?.let { return listOf(it) }

        return null
    }

    private fun parseCall(raw: String, lower: String): JarvisAction? {
        if (lower.contains("setting") || lower.contains("history")) return null
        val speaker = lower.contains("speaker")
        // Hinglish inverted: "call karo mom ko" or "phone lagao rahul ko"
        val hinInverted = Regex("^(?:call|phone)\\s+(?:karo|lagao|milao)\\s+(.+?)\\s+ko$", RegexOption.IGNORE_CASE).find(raw)
        if (hinInverted != null) {
            val target = hinInverted.groupValues[1].trim()
            if (target.isNotEmpty()) return JarvisAction.CallContact(target, speaker)
        }
        // Hinglish standard: "mom ko call karo", "rahul ko phone lagao"
        val hinMatch = Regex("^(.+?)\\s+ko\\s+(?:call|phone)\\s*(?:karo|lagao|milao)?$", RegexOption.IGNORE_CASE).find(raw)
        if (hinMatch != null) {
            val target = hinMatch.groupValues[1].trim()
            if (target.isNotEmpty()) return JarvisAction.CallContact(target, speaker)
        }
        // English: "call mom", "voice call rahul", "dial 9876543210"
        val engMatch = Regex("^(?:please\\s+)?(?:call|voice call|phone|dial)\\s+(.+?)(?:\\s+on speaker)?$", RegexOption.IGNORE_CASE).find(raw)
        if (engMatch != null) {
            val target = engMatch.groupValues[1].replace(Regex("\\s+on speaker$", RegexOption.IGNORE_CASE), "").trim()
            if (target.isNotEmpty() && target.lowercase(Locale.ROOT) != "me back") {
                return JarvisAction.CallContact(target, speaker)
            }
        }
        return null
    }

    private fun parseWhatsApp(raw: String, lower: String): JarvisAction? {
        if (!lower.contains("whatsapp")) return null
        if (lower in listOf("open whatsapp", "whatsapp", "whatsapp kholo", "launch whatsapp")) {
            return JarvisAction.OpenApp("WhatsApp")
        }
        // "whatsapp mom saying hello" or "send whatsapp to mom saying hello"
        val m1 = Regex("(?:send\\s+)?whatsapp\\s+(?:message\\s+)?(?:to\\s+)?(.+?)\\s+(?:saying|that|message|:)\\s+(.+)", RegexOption.IGNORE_CASE).find(raw)
        if (m1 != null) {
            return JarvisAction.SendWhatsApp(m1.groupValues[1].trim(), m1.groupValues[2].trim())
        }
        // Hinglish: "rahul ko whatsapp karo hello" or "rahul ko whatsapp bhejo hello"
        val m2 = Regex("^(.+?)\\s+ko\\s+whatsapp\\s+(?:message\\s+)?(?:karo|bhejo|send karo)\\s+(.+)", RegexOption.IGNORE_CASE).find(raw)
        if (m2 != null) {
            return JarvisAction.SendWhatsApp(m2.groupValues[1].trim(), m2.groupValues[2].trim())
        }
        return JarvisAction.OpenApp("WhatsApp")
    }

    private fun parseSms(raw: String, lower: String): JarvisAction? {
        val m1 = Regex("(?:send\\s+)?(?:sms|text|message)\\s+(?:to\\s+)?(.+?)\\s+(?:saying|that|:)\\s+(.+)", RegexOption.IGNORE_CASE).find(raw)
        if (m1 != null) {
            return JarvisAction.SendSms(m1.groupValues[1].trim(), m1.groupValues[2].trim())
        }
        val m2 = Regex("^(.+?)\\s+ko\\s+(?:sms|message)\\s+(?:karo|bhejo)\\s+(.+)", RegexOption.IGNORE_CASE).find(raw)
        if (m2 != null) {
            return JarvisAction.SendSms(m2.groupValues[1].trim(), m2.groupValues[2].trim())
        }
        return null
    }

    private fun parseEmail(raw: String, lower: String): JarvisAction? {
        if (lower in listOf("open email", "open gmail", "gmail", "gmail kholo", "email kholo")) {
            return JarvisAction.OpenApp("Gmail")
        }
        if (!lower.startsWith("send email") && !lower.startsWith("email ")) return null
        val match = Regex("email\\s+(?:to\\s+)?(\\S+@\\S+)(?:\\s+subject\\s+(.+?))?(?:\\s+body\\s+(.+))?$", RegexOption.IGNORE_CASE).find(raw)
            ?: return null // Let Gemini AI draft natural-language emails without an explicit address
        return JarvisAction.SendEmail(
            to = match.groupValues[1].trim(),
            subject = match.groupValues.getOrNull(2)?.trim().orEmpty(),
            body = match.groupValues.getOrNull(3)?.trim().orEmpty()
        )
    }

    private fun parseYouTube(raw: String, lower: String): JarvisAction? {
        if (lower in listOf("open youtube", "youtube", "youtube kholo")) {
            return JarvisAction.OpenApp("YouTube")
        }
        val m1 = Regex("(?:search\\s+youtube\\s+for|youtube\\s+search|youtube\\s+par\\s+search\\s+karo|play\\s+on\\s+youtube)\\s+(.+)", RegexOption.IGNORE_CASE).find(raw)
        if (m1 != null) return JarvisAction.YouTubeSearch(m1.groupValues[1].trim())

        val m2 = Regex("play\\s+(.+?)\\s+on\\s+youtube", RegexOption.IGNORE_CASE).find(raw)
        if (m2 != null) return JarvisAction.YouTubeSearch(m2.groupValues[1].trim())

        val m3 = Regex("^search\\s+(.+?)\\s+on\\s+youtube", RegexOption.IGNORE_CASE).find(raw)
        if (m3 != null) return JarvisAction.YouTubeSearch(m3.groupValues[1].trim())

        if (lower.startsWith("play ") && !lower.contains("music") && !lower.contains("pause")) {
            val song = raw.substringAfter(" ", "").trim()
            if (song.length > 2) return JarvisAction.YouTubeSearch(song)
        }
        return null
    }

    private fun parseWebOrMaps(raw: String, lower: String): JarvisAction? {
        val mapsMatch = Regex("(?:navigate to|directions to|search maps for|route to|maps par)\\s+(.+)", RegexOption.IGNORE_CASE).find(raw)
        if (mapsMatch != null) return JarvisAction.MapsSearch(mapsMatch.groupValues[1].trim())

        val googleMatch = Regex("(?:search google for|google search|google par search|search for|google)\\s+(.+)", RegexOption.IGNORE_CASE).find(raw)
        if (googleMatch != null && !lower.contains("youtube")) {
            val query = googleMatch.groupValues[1].trim()
            if (query.isNotEmpty() && query.lowercase(Locale.ROOT) != "chrome") {
                return JarvisAction.GoogleSearch(query)
            }
        }

        val urlMatch = Regex("open\\s+(?:website\\s+)?((?:https?://)?[a-z0-9-]+\\.[a-z]{2,}(?:/\\S*)?)", RegexOption.IGNORE_CASE).find(raw)
        if (urlMatch != null) {
            val found = urlMatch.groupValues[1].trim()
            val fullUrl = if (found.startsWith("http")) found else "https://$found"
            return JarvisAction.OpenUrl(fullUrl)
        }

        return null
    }

    private fun parseAlarm(lower: String): JarvisAction? {
        if (!lower.contains("alarm")) return null
        val match = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?").find(lower) ?: return null
        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: 0
        val ampm = match.groupValues[3]
        if (ampm.startsWith("p") && hour < 12) hour += 12
        if (ampm.startsWith("a") && hour == 12) hour = 0
        if (hour !in 0..23 || minute !in 0..59) return null
        return JarvisAction.SetAlarm(hour, minute, "Jarvis Alarm")
    }

    private fun parseTimer(lower: String): JarvisAction? {
        if (!lower.contains("timer")) return null
        val match = Regex("(\\d+)\\s*(second|sec|seconds|minute|min|minutes|hour|hr|hours)").find(lower) ?: return null
        val amount = match.groupValues[1].toIntOrNull() ?: return null
        val unit = match.groupValues[2]
        val seconds = when {
            unit.startsWith("h") -> amount * 3600
            unit.startsWith("m") -> amount * 60
            else -> amount
        }
        return JarvisAction.SetTimer(seconds, "Jarvis Timer")
    }

    private fun parseReminder(raw: String, lower: String): JarvisAction? {
        if (!lower.contains("remind") && !lower.contains("reminder") && !lower.contains("yaad dila")) {
            return null
        }
        val cal = Calendar.getInstance()
        var triggerMillis: Long? = null

        // English relative ("in 15 minutes", "in 2 hours") or Hinglish ("15 min baad", "2 ghante baad")
        val rel = Regex("in\\s+(\\d+)\\s*(min|minute|minutes|hour|hr|hours|sec|second|seconds)").find(lower)
        val hinRel = Regex("(\\d+)\\s*(min|minute|minutes|hour|hr|hours|ghante|ghanta|sec|second|seconds)\\s*(?:baad|mein)").find(lower)
        val matchedRel = rel ?: hinRel
        if (matchedRel != null) {
            val value = matchedRel.groupValues[1].toLongOrNull() ?: 10L
            val unit = matchedRel.groupValues[2]
            val deltaMs = when {
                unit.startsWith("h") || unit.startsWith("g") -> value * 3600_000L
                unit.startsWith("s") -> value * 1_000L
                else -> value * 60_000L
            }
            triggerMillis = System.currentTimeMillis() + deltaMs
        } else {
            // Clock time: "at 6:30 pm" or "6 baje"
            val clock = Regex("(?:at\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|baje)?").find(lower)
            if (clock != null) {
                var hour = clock.groupValues[1].toIntOrNull() ?: 9
                val minute = clock.groupValues[2].toIntOrNull() ?: 0
                val ampm = clock.groupValues[3]
                if (ampm == "pm" && hour < 12) hour += 12
                if (ampm == "am" && hour == 12) hour = 0
                if (hour in 0..23 && minute in 0..59) {
                    cal.set(Calendar.HOUR_OF_DAY, hour)
                    cal.set(Calendar.MINUTE, minute)
                    cal.set(Calendar.SECOND, 0)
                    if (cal.timeInMillis <= System.currentTimeMillis() || lower.contains("tomorrow") || lower.contains("kal")) {
                        cal.add(Calendar.DAY_OF_YEAR, 1)
                    }
                    triggerMillis = cal.timeInMillis
                }
            }
        }

        val cleanedTitle = raw
            .replace(Regex("^(?:please\\s+)?(?:remind me to|remind me|set (?:a )?reminder(?: to| for)?|reminder set karo)\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*(?:in\\s+\\d+\\s*(?:min|minute|minutes|hour|hr|hours|sec|second|seconds)|\\d+\\s*(?:min|minute|minutes|hour|hr|hours|ghante|ghanta|sec|second|seconds)\\s*(?:baad|mein))", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s*(?:tomorrow|kal|every day|daily|roz)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s*at\\s+\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s*(?:ka\\s+)?yaad dila.*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifEmpty { "Scheduled Reminder" }

        val finalTrigger = triggerMillis ?: (System.currentTimeMillis() + 30 * 60_000L)
        return JarvisAction.CreateReminder(
            title = cleanedTitle,
            triggerAtMillis = finalTrigger,
            repeatDaily = lower.contains("every day") || lower.contains("daily") || lower.contains("roz")
        )
    }

    private fun parseSchedule(raw: String, lower: String): JarvisAction? {
        if (!lower.startsWith("add schedule") && !lower.startsWith("schedule ") && !lower.startsWith("add to schedule")) {
            return null
        }
        val body = raw.replace(Regex("^(?:add (?:to )?schedule|schedule)\\s+", RegexOption.IGNORE_CASE), "").trim()
        val timeMatch = Regex("(?:at\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)", RegexOption.IGNORE_CASE).find(body)
        var sortMinutes = 9 * 60
        var timeLabel = "09:00 AM"
        if (timeMatch != null) {
            var hour = timeMatch.groupValues[1].toIntOrNull() ?: 9
            val min = timeMatch.groupValues[2].toIntOrNull() ?: 0
            val ampm = timeMatch.groupValues[3].uppercase(Locale.ROOT)
            val displayHour = if (hour == 0) 12 else if (hour > 12) hour - 12 else hour
            timeLabel = String.format(Locale.ROOT, "%02d:%02d %s", displayHour, min, ampm)
            if (ampm == "PM" && hour < 12) hour += 12
            if (ampm == "AM" && hour == 12) hour = 0
            sortMinutes = hour * 60 + min
        }
        val title = if (timeMatch != null) {
            body.replace(timeMatch.value, "").replace(Regex("\\s+at\\s*$", RegexOption.IGNORE_CASE), "").trim()
        } else body
        if (title.isEmpty()) return null
        val day = if (lower.contains("tomorrow") || lower.contains("kal")) "Tomorrow" else "Today"
        return JarvisAction.CreateSchedule(title = title, timeLabel = timeLabel, sortMinutes = sortMinutes, dayLabel = day)
    }

    private fun parseSaveMemory(raw: String, lower: String): JarvisAction? {
        if (!lower.startsWith("remember ") && !lower.startsWith("yaad rakho ") && !lower.startsWith("save note ")) {
            return null
        }
        val content = raw.replace(Regex("^(?:remember(?: that)?|yaad rakho(?: ki)?|save note)\\s+", RegexOption.IGNORE_CASE), "").trim()
        if (content.isEmpty()) return null
        val parts = content.split(Regex("\\s+is\\s+|\\s*=\\s*|:\\s*", RegexOption.IGNORE_CASE), limit = 2)
        val key = if (parts.size == 2) parts[0].trim() else "Personal Note"
        val value = if (parts.size == 2) parts[1].trim() else content
        val category = when {
            lower.contains("number") || lower.contains("phone") || lower.contains("contact") -> MemoryCategory.CONTACT
            lower.contains("favorite") || lower.contains("favourite") || lower.contains("song") -> MemoryCategory.FAVORITE
            lower.contains("routine") || lower.contains("daily") -> MemoryCategory.ROUTINE
            lower.contains("note") -> MemoryCategory.NOTE
            else -> MemoryCategory.PREFERENCE
        }
        return JarvisAction.SaveMemory(keyLabel = key, valueText = value, category = category)
    }

    private fun parseOpenApp(raw: String, lower: String): JarvisAction? {
        // English: "open youtube", "launch spotify", "start camera"
        val eng = Regex("^(?:please\\s+)?(?:open|launch|start)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)
        if (eng != null) {
            val app = eng.groupValues[1].trim()
            if (app.isNotEmpty()) return JarvisAction.OpenApp(app)
        }
        // Hinglish: "youtube kholo", "camera chalu karo", "instagram open karo"
        val hin = Regex("^(.+?)\\s+(?:kholo|open karo|chalu karo|khol do)$", RegexOption.IGNORE_CASE).find(raw)
        if (hin != null) {
            val app = hin.groupValues[1].trim()
            if (app.isNotEmpty()) return JarvisAction.OpenApp(app)
        }
        return null
    }

    private fun parseSimpleMath(lower: String): String? {
        val cleaned = lower
            .removePrefix("calculate")
            .removePrefix("what is")
            .removePrefix("solve")
            .replace("x", "*")
            .replace("plus", "+")
            .replace("minus", "-")
            .replace("times", "*")
            .replace("divided by", "/")
            .trim()
        val match = Regex("^(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)$").find(cleaned)
            ?: return null
        val a = match.groupValues[1].toDoubleOrNull() ?: return null
        val op = match.groupValues[2]
        val b = match.groupValues[3].toDoubleOrNull() ?: return null
        val result = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b == 0.0) return "Cannot divide by zero." else a / b
            else -> return null
        }
        val formatted = if (result % 1.0 == 0.0) result.toLong().toString() else String.format(Locale.ROOT, "%.2f", result)
        return "The answer is $formatted."
    }

    private fun summarizeOfflineReply(actions: List<JarvisAction>): String {
        if (actions.size == 1) {
            return when (val a = actions.first()) {
                is JarvisAction.OpenApp -> "Opening ${a.appName}."
                is JarvisAction.CallContact -> "Calling ${a.target}."
                is JarvisAction.SendWhatsApp -> "Opening WhatsApp message for ${a.target}."
                is JarvisAction.SendSms -> "Preparing SMS to ${a.target}."
                is JarvisAction.SendEmail -> "Preparing email to ${a.to}."
                is JarvisAction.YouTubeSearch -> "Searching YouTube for ${a.query}."
                is JarvisAction.GoogleSearch -> "Searching Google for ${a.query}."
                is JarvisAction.OpenUrl -> "Opening link."
                is JarvisAction.MapsSearch -> "Opening Maps for ${a.query}."
                is JarvisAction.SetTorch -> "Flashlight ${a.mode}."
                is JarvisAction.SetVolume -> if (a.levelPercent != null) "Setting volume to ${a.levelPercent}%." else "Adjusting volume ${a.delta}."
                is JarvisAction.SetBrightness -> if (a.levelPercent != null) "Setting brightness to ${a.levelPercent}%." else "Adjusting brightness ${a.delta}."
                is JarvisAction.SetRingerMode -> "Switching sound mode to ${a.mode.replace("_", " ")}."
                is JarvisAction.OpenSetting -> "Opening ${a.target} settings."
                is JarvisAction.SetAlarm -> String.format(Locale.ROOT, "Setting alarm for %02d:%02d.", a.hour, a.minute)
                is JarvisAction.SetTimer -> "Starting timer for ${a.seconds} seconds."
                is JarvisAction.CreateReminder -> "Reminder saved: ${a.title}."
                is JarvisAction.CreateSchedule -> "Added to schedule: ${a.title} at ${a.timeLabel}."
                is JarvisAction.SaveMemory -> "Saved to Smart Memory."
                is JarvisAction.RecallMemory -> "Checking Smart Memory for ${a.query}."
                is JarvisAction.ReadStatus -> "Checking ${a.topic}."
                is JarvisAction.MediaControl -> "Sending media command: ${a.command}."
                is JarvisAction.SpeakOnly -> a.message
                is JarvisAction.RiskyActionWarning -> a.explanation
            }
        }
        return "Executing ${actions.size} actions offline in sequence."
    }
}
