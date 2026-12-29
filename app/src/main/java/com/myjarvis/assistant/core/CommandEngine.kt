package com.myjarvis.assistant.core

import com.myjarvis.assistant.data.AssistantLanguage
import com.myjarvis.assistant.data.ParsedCommand

/**
 * Fast offline command parser supporting English, Hinglish, and Devanagari Hindi (from Vosk offline STT).
 * Pure Kotlin so it runs reliably offline and is easy to unit test.
 */
object CommandEngine {

    const val SUPPORTED_COMMAND_COUNT = 26

    fun parse(
        input: String,
        assistantName: String = "Jarvis",
        bossName: String = "Boss",
        language: AssistantLanguage = AssistantLanguage.HINGLISH
    ): ParsedCommand {
        val original = input.trim()
        if (original.isEmpty()) return ParsedCommand.Unknown(original)

        var q = original.lowercase()
            .replace(Regex("[,!?।]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        // Strip wake prefix (English + Devanagari)
        val wakePrefixes = listOf(
            "hey ${assistantName.lowercase()}",
            "ok ${assistantName.lowercase()}",
            "hi ${assistantName.lowercase()}",
            assistantName.lowercase(),
            "hey jarvis",
            "ok jarvis",
            "jarvis",
            "हे जार्विस",
            "ओके जार्विस",
            "जार्विस"
        )
        for (prefix in wakePrefixes) {
            if (q.startsWith("$prefix ")) {
                q = q.removePrefix(prefix).trim()
                break
            }
        }

        // 1. Stop / quiet commands
        if (q in setOf(
                "stop", "chup", "chup ho ja", "quiet", "silence", "bas kar", "stop speaking",
                "shant ho ja", "band karo bolna", "चुप", "चुप हो जाओ", "बस करो", "रुक जाओ"
            )
        ) {
            return ParsedCommand.StopSpeaking
        }

        // 2. Flashlight / Torch
        if (q.containsAny("flashlight", "torch", "flash light", "टॉर्च", "फ्लैशलाइट", "फ्लैश", "लाइट", "light")) {
            if (q.containsAny("off", "band", "bujha", "disable", "बंद", "बुझा")) {
                return ParsedCommand.Flashlight(false)
            }
            if (q.containsAny("on", "chalu", "jala", "start", "enable", "खोल", "चालू", "जला", "ऑन")) {
                return ParsedCommand.Flashlight(true)
            }
        }

        // 3. Volume control
        if (q.containsAny("volume", "awaz", "awaaz", "sound", "आवाज", "आवाज़", "वॉल्यूम")) {
            val pctMatch = Regex("(\\d{1,3})\\s*%?").find(q)
            if (pctMatch != null && !q.containsAny("up", "down", "badha", "kam", "बढ़ा", "कम")) {
                val pct = pctMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 100)
                if (pct != null) return ParsedCommand.Volume("set", pct)
            }
            return when {
                q.containsAny("mute", "silent", "zero", "band", "म्यूट", "बंद", "साइलेंट") -> ParsedCommand.Volume("mute")
                q.containsAny("unmute", "normal", "अनम्यूट") -> ParsedCommand.Volume("unmute")
                q.containsAny("max", "full", "100", "sabse zyada", "फुल", "तेज", "मैक्स") -> ParsedCommand.Volume("max")
                q.containsAny("up", "increase", "badha", "zyada", "louder", "बढ़ा", "ऊपर", "ज़्यादा") -> ParsedCommand.Volume("up")
                q.containsAny("down", "decrease", "kam", "low", "lower", "quieter", "कम", "नीचे", "धीमे") -> ParsedCommand.Volume("down")
                else -> ParsedCommand.Volume("up")
            }
        }
        if (q in setOf("mute phone", "silent mode", "phone silent karo", "फोन साइलेंट करो")) {
            return ParsedCommand.Volume("mute")
        }

        // 4. Accessibility global actions
        when {
            q.containsAny("take screenshot", "take a screenshot", "screenshot lo", "screenshot", "स्क्रीनशॉट") ->
                return ParsedCommand.AccessibilityAction("screenshot")
            q.containsAny("lock screen", "lock phone", "phone lock karo", "screen lock", "लॉक स्क्रीन", "फोन लॉक", "स्क्रीन लॉक") ->
                return ParsedCommand.AccessibilityAction("lock_screen")
            q.containsAny("go home", "home screen", "home jao", "ghar jao", "होम स्क्रीन", "होम जाओ", "होम") || q == "home" ->
                return ParsedCommand.AccessibilityAction("home")
            q.containsAny("go back", "piche jao", "peeche jao", "back jao", "पीछे जाओ", "वापस जाओ", "बैक") || q == "back" ->
                return ParsedCommand.AccessibilityAction("back")
            q.containsAny("recent apps", "recents", "recent", "रीसेंट") ->
                return ParsedCommand.AccessibilityAction("recents")
            q.containsAny("open notification", "show notification", "notifications", "notification bar", "नोटिफिकेशन") ->
                return ParsedCommand.AccessibilityAction("notifications")
            q.containsAny("quick settings", "control center") ->
                return ParsedCommand.AccessibilityAction("quick_settings")
            q.containsAny("scroll down", "neeche scroll", "niche scroll", "scroll niche", "नीचे स्क्रॉल", "स्क्रॉल नीचे") ->
                return ParsedCommand.AccessibilityAction("scroll_down")
            q.containsAny("scroll up", "upar scroll", "scroll upar", "ऊपर स्क्रॉल", "स्क्रॉल ऊपर") ->
                return ParsedCommand.AccessibilityAction("scroll_up")
            q.containsAny("read screen", "screen padho", "screen read karo", "what is on screen", "स्क्रीन पढ़ो") ->
                return ParsedCommand.AccessibilityAction("read_screen")
        }
        Regex("^(?:tap|click|press)\\s+(?:on\\s+)?(.+)$").find(q)?.let { m ->
            val target = m.groupValues[1].trim()
            if (target.isNotEmpty() && !target.contains("setting")) {
                return ParsedCommand.AccessibilityAction("tap_text", target)
            }
        }

        // 5. Device status: Battery / Time / Date / Storage
        if (q.containsAny("battery", "charge", "charging", "बैटरी", "चार्जिंग", "चार्ज")) {
            return ParsedCommand.BatteryStatus
        }
        if (q.containsAny("what time", "current time", "time kya", "kitne baje", "samay", "date", "aaj ki tarikh", "tarikh", "today", "समय", "कितने बजे", "तारीख", "टाइम")) {
            return ParsedCommand.TimeAndDate
        }
        if (q.containsAny("device status", "phone status", "system status", "ram status", "storage status", "diagnostics", "फोन स्टेटस")) {
            return ParsedCommand.DeviceStatus
        }

        // 6. Settings panels
        if (q.containsAny("wifi", "wi-fi", "वाईफाई", "वाई फाई")) {
            return ParsedCommand.OpenSettingsPanel("wifi")
        }
        if (q.containsAny("bluetooth", "ब्लूटूथ")) {
            return ParsedCommand.OpenSettingsPanel("bluetooth")
        }
        if (q.containsAny("mobile data", "internet setting", "hotspot", "airplane", "हॉटस्पॉट", "इंटरनेट")) {
            return ParsedCommand.OpenSettingsPanel("data")
        }
        if (q.containsAny("brightness", "display setting", "screen brightness", "ब्राइटनेस")) {
            return ParsedCommand.OpenSettingsPanel("display")
        }

        // 7. Timer
        if (q.containsAny("timer", "टाइमर")) {
            val seconds = extractDurationSeconds(q)
            if (seconds > 0) {
                return ParsedCommand.SetTimer(seconds, "Jarvis Timer")
            }
        }

        // 8. Alarm
        if (q.containsAny("alarm", "अलार्म")) {
            val time = extractClockTime(q)
            if (time != null) {
                return ParsedCommand.SetAlarm(time.first, time.second, "Jarvis Alarm")
            }
        }

        // 9. Reminder
        Regex("(?:remind me|reminder|yaad dilana|yaad dila do)\\s+(?:in\\s+(\\d+)\\s*(min|minute|minutes|sec|hour|hours|ghanta|ghante)\\s+)?(?:to\\s+|about\\s+|ki\\s+)?(.+)", RegexOption.IGNORE_CASE)
            .find(original)?.let { m ->
                val amount = m.groupValues[1].toIntOrNull()
                val unit = m.groupValues[2].lowercase()
                val title = m.groupValues[3].trim()
                val delayMinutes = when {
                    amount == null -> 10
                    unit.startsWith("hour") || unit.startsWith("ghant") -> amount * 60
                    unit.startsWith("sec") -> 1
                    else -> amount.coerceAtLeast(1)
                }
                if (title.isNotEmpty()) {
                    return ParsedCommand.CreateReminder(title, delayMinutes)
                }
            }

        // 10. Quick Note
        Regex("^(?:take a note|note down|save note|note karo|note|likh lo)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(original)?.let { m ->
                val content = m.groupValues[1].trim()
                if (content.isNotEmpty()) {
                    return ParsedCommand.CreateNote(content)
                }
            }

        // 11. WhatsApp message
        Regex("(?:whatsapp|send whatsapp|message on whatsapp)\\s+(?:to\\s+)?([+\\d\\s]{6,16}|[a-zA-Z]+)\\s+(?:saying|message|ki|that|:)?\\s*(.+)", RegexOption.IGNORE_CASE)
            .find(original)?.let { m ->
                val target = m.groupValues[1].trim()
                val msg = m.groupValues[2].trim()
                if (target.isNotEmpty() && msg.isNotEmpty()) {
                    return ParsedCommand.SendWhatsApp(target, msg)
                }
            }

        // 12. Phone call
        Regex("^(?:call|dial|phone lagao|call karo)\\s+(.+)$").find(q)?.let { m ->
            val target = m.groupValues[1].replace("ko", "").trim()
            if (target.isNotEmpty()) {
                return ParsedCommand.Call(target)
            }
        }
        Regex("^(.+?)\\s+(?:ko\\s+call\\s+karo|को\\s+कॉल\\s+करो|को\\s+फोन\\s+लगाओ)$").find(q)?.let { m ->
            val target = m.groupValues[1].trim()
            if (target.isNotEmpty()) {
                return ParsedCommand.Call(target)
            }
        }

        // 13. SMS
        Regex("^(?:send sms|sms|text)\\s+(?:to\\s+)?([+\\d\\s]{5,16}|[a-zA-Z]+)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(original)?.let { m ->
                return ParsedCommand.SendSms(m.groupValues[1].trim(), m.groupValues[2].trim())
            }

        // 14. Devanagari common app shortcuts (from offline Vosk Hindi model)
        val hindiApps = mapOf(
            "यूट्यूब" to "youtube",
            "व्हाट्सएप" to "whatsapp",
            "इंस्टाग्राम" to "instagram",
            "फेसबुक" to "facebook",
            "कैमरा" to "camera",
            "क्रोम" to "chrome",
            "सेटिंग्स" to "settings",
            "सेटिंग" to "settings",
            "मैप्स" to "maps",
            "टेलीग्राम" to "telegram",
            "कैलकुलेटर" to "calculator",
            "गैलरी" to "gallery",
            "स्पॉटिफाई" to "spotify"
        )
        if (q.containsAny("खोलो", "खोल", "ओपन", "चालू करो")) {
            hindiApps.entries.firstOrNull { q.contains(it.key) }?.let {
                return ParsedCommand.OpenApp(it.value)
            }
        }

        // 15. YouTube search / play
        if (q.containsAny("youtube", "यूट्यूब", "play song", "play music", "gaana bajao", "gana bajao", "गाना बजाओ", "chalao")) {
            if (q in setOf(
                    "open youtube", "launch youtube", "start youtube", "youtube",
                    "youtube kholo", "youtube open karo", "youtube chalao", "यूट्यूब खोलो", "यूट्यूब"
                )
            ) {
                return ParsedCommand.OpenApp("youtube")
            }
            val cleaned = q
                .replace(Regex("^(?:search on youtube|search youtube for|youtube par|youtube pe|play on youtube|play song|play music|play|gaana bajao|gana bajao|गाना बजाओ|search)\\s*"), "")
                .replace(Regex("\\s*(?:on youtube|youtube par|youtube pe|chalao|search karo|play karo)$"), "")
                .trim()
            if (cleaned.isNotEmpty() && cleaned != "youtube" && cleaned != "यूट्यूब") {
                return ParsedCommand.SearchYouTube(cleaned)
            }
            return ParsedCommand.OpenApp("youtube")
        }

        // 16. Web search
        Regex("^(?:search google for|search google|google search|google par|search for|search)\\s+(.+)$").find(q)?.let { m ->
            val term = m.groupValues[1].replace(Regex("\\s*(?:on google|google par|search karo)$"), "").trim()
            if (term.isNotEmpty()) {
                return ParsedCommand.SearchWeb(term)
            }
        }

        // 17. Open website URL
        Regex("^open\\s+(https?://\\S+|www\\.\\S+|\\S+\\.(?:com|in|org|net|io))$").find(q)?.let { m ->
            val rawUrl = m.groupValues[1].trim()
            val fullUrl = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
            return ParsedCommand.OpenUrl(fullUrl)
        }

        // 18. Open App (English + Hinglish)
        Regex("^(?:open|launch|start|kholo)\\s+(.+)$").find(q)?.let { m ->
            val app = m.groupValues[1].replace(Regex("\\s+(?:app|ko|karo)$"), "").trim()
            if (app.isNotEmpty()) {
                return ParsedCommand.OpenApp(app)
            }
        }
        Regex("^(.+?)\\s+(?:kholo|khol do|open karo|launch karo|chalao|खोलो)$").find(q)?.let { m ->
            val app = m.groupValues[1].replace(Regex("\\s+app$"), "").trim()
            if (app.isNotEmpty()) {
                return ParsedCommand.OpenApp(app)
            }
        }

        // 19. Help
        if (q.containsAny("help", "commands", "what can you do", "kya kar sakte ho", "madad", "मदद", "क्या कर सकती हो")) {
            return ParsedCommand.ShowHelp
        }

        // 20. Cute warm Hindi/Hinglish/English greetings & identity
        if (q in setOf(
                "hi", "hello", "hey", "namaste", "hello jarvis", "hi jarvis", "kaise ho", "kaisi ho",
                "kya haal hai", "good morning", "good evening", "good night", "नमस्ते", "हैलो", "कैसी हो", "कैसे हो"
            )
        ) {
            val reply = when {
                q.contains("morning") -> if (language == AssistantLanguage.ENGLISH) {
                    "Good morning, $bossName! All systems are glowing and ready for you."
                } else {
                    "गुड मॉर्निंग $bossName! आज का दिन बहुत प्यारा होने वाला है, बताइए क्या मदद करूँ?"
                }
                q.contains("evening") -> if (language == AssistantLanguage.ENGLISH) {
                    "Good evening, $bossName! How can I brighten your day?"
                } else {
                    "गुड इवनिंग $bossName! बताइए, अभी क्या काम करूँ?"
                }
                q.contains("night") -> if (language == AssistantLanguage.ENGLISH) {
                    "Good night, $bossName. Sleep well, I am right here whenever you need me."
                } else {
                    "गुड नाइट $bossName! मीठे सपने, मैं यहीं हूँ जब भी बुलाएँगे।"
                }
                q.containsAny("kaise", "kaisi", "haal", "कैसी", "कैसे") ->
                    if (language == AssistantLanguage.ENGLISH) {
                        "I am doing wonderfully, $bossName! Ready whenever you are."
                    } else {
                        "मैं बिल्कुल मस्त और खुश हूँ $bossName! आप बताइए, आज क्या करना है?"
                    }
                else -> if (language == AssistantLanguage.ENGLISH) {
                    "Hey $bossName! $assistantName is here and ready to help."
                } else {
                    "नमस्ते $bossName! मैं $assistantName हूँ, आपकी प्यारी असिस्टेंट। बताइए क्या हुक्म है?"
                }
            }
            return ParsedCommand.LocalReply(reply)
        }

        if (q.containsAny("who are you", "tum kaun ho", "your name", "tumhara naam", "who made you", "तुम कौन हो", "तुम्हारा नाम")) {
            val reply = when (language) {
                AssistantLanguage.ENGLISH -> "I am $assistantName, your personal offline-capable AI assistant. I can control your phone, set reminders, speak Hindi, and chat via Gemini AI."
                else -> "मैं $assistantName हूँ, $bossName की अपनी प्यारी AI असिस्टेंट! ऑफलाइन हिंदी सुनना, फोन कंट्रोल करना, रिमाइंडर लगाना और Gemini से बात करना — सब मेरे ज़िम्मे।"
            }
            return ParsedCommand.LocalReply(reply)
        }

        return ParsedCommand.Unknown(original)
    }

    private fun extractDurationSeconds(text: String): Int {
        var total = 0
        Regex("(\\d+)\\s*(hour|hours|hr|hrs|ghanta|ghante|घंटे|घंटा)").find(text)?.let {
            total += (it.groupValues[1].toIntOrNull() ?: 0) * 3600
        }
        Regex("(\\d+)\\s*(minute|minutes|min|mins|मिनट)").find(text)?.let {
            total += (it.groupValues[1].toIntOrNull() ?: 0) * 60
        }
        Regex("(\\d+)\\s*(second|seconds|sec|secs|सेकंड)").find(text)?.let {
            total += (it.groupValues[1].toIntOrNull() ?: 0)
        }
        if (total == 0) {
            Regex("(\\d+)").find(text)?.let {
                total = (it.groupValues[1].toIntOrNull() ?: 0) * 60
            }
        }
        return total
    }

    private fun extractClockTime(text: String): Pair<Int, Int>? {
        val m = Regex("(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.|baje|बजे)?").find(text) ?: return null
        var hour = m.groupValues[1].toIntOrNull() ?: return null
        val minute = m.groupValues[2].toIntOrNull() ?: 0
        val mer = m.groupValues[3].lowercase()
        if (hour > 23 || minute > 59) return null
        if (mer.startsWith("p") && hour < 12) hour += 12
        if (mer.startsWith("a") && hour == 12) hour = 0
        return hour to minute
    }

    private fun String.containsAny(vararg keywords: String): Boolean {
        return keywords.any { this.contains(it) }
    }
}
