package com.myjarvis.assistant.data

enum class JarvisState(val label: String) {
    IDLE("STANDBY"),
    LISTENING("LISTENING"),
    THINKING("PROCESSING"),
    SPEAKING("SPEAKING"),
    ACTION("EXECUTING"),
    ERROR("ATTENTION")
}

enum class AssistantLanguage(val code: String, val displayName: String, val sttLocale: String) {
    HINGLISH("hinglish", "Hinglish", "hi-IN"),
    HINDI("hindi", "हिन्दी (Hindi)", "hi-IN"),
    ENGLISH("english", "English", "en-IN")
}

enum class VoicePreset(val code: String, val displayName: String, val rate: Float, val pitch: Float) {
    CUTE_HINDI("cute_hindi", "Pyari Hindi", 0.96f, 1.18f),
    SOFT_WARM("soft_warm", "Soft Warm", 0.92f, 1.08f),
    CLASSIC_JARVIS("classic", "Classic", 1.02f, 0.90f),
    CUSTOM("custom", "Custom", 0.98f, 1.14f)
}

enum class GeminiNeuralVoice(val voiceId: String, val displayName: String, val styleHint: String) {
    LEDA("Leda", "Leda • Cute", "very cute, sweet, cheerful, playful and warm young Indian woman"),
    AOEDE("Aoede", "Aoede • Sweet", "sweet, soft, breezy, affectionate and friendly young Indian woman"),
    ZEPHYR("Zephyr", "Zephyr • Bright", "bright, energetic, happy, cute and clear young woman"),
    SULAFAT("Sulafat", "Sulafat • Warm", "warm, gentle, caring, calm and soothing Indian woman"),
    KORE("Kore", "Kore • Clear", "clear, crisp, polite, friendly young woman")
}

enum class SttEngineMode(val code: String, val displayName: String) {
    VOSK_OFFLINE("vosk", "Offline Vosk HI"),
    AUTO_HYBRID("auto", "Hybrid Auto"),
    ANDROID_STT("android", "Android STT")
}

data class VoiceInfo(
    val name: String,
    val label: String,
    val locale: String,
    val isFemaleHint: Boolean,
    val isOffline: Boolean
)

data class ChatMessage(
    val id: String,
    val text: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val actionBadge: String? = null,
    val source: String = "local"
)

data class ReminderItem(
    val id: Int,
    val title: String,
    val triggerAtMillis: Long,
    val isDone: Boolean = false
)

data class NoteItem(
    val id: String,
    val title: String,
    val content: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class JarvisSettings(
    val assistantName: String = "Jarvis",
    val bossName: String = "Boss",
    val wakeWord: String = "jarvis",
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-flash-latest",
    val geminiTtsModel: String = "gemini-3.8-flash-lite-tts",
    val useGeminiNeuralTts: Boolean = true,
    val geminiNeuralVoice: GeminiNeuralVoice = GeminiNeuralVoice.LEDA,
    val language: AssistantLanguage = AssistantLanguage.HINGLISH,
    val voicePreset: VoicePreset = VoicePreset.CUTE_HINDI,
    val selectedVoiceName: String = "",
    val speechRate: Float = VoicePreset.CUTE_HINDI.rate,
    val speechPitch: Float = VoicePreset.CUTE_HINDI.pitch,
    val sttEngine: SttEngineMode = SttEngineMode.AUTO_HYBRID,
    val preferOfflineStt: Boolean = true,
    val soundChimesEnabled: Boolean = true,
    val autoSpeak: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val floatingOrbEnabled: Boolean = false,
    val bossLockEnabled: Boolean = false,
    val bossPin: String = "",
    val voicePassphrase: String = "open sesame"
)

data class DiagnosticItem(
    val title: String,
    val detail: String,
    val ok: Boolean,
    val actionLabel: String? = null,
    val actionKey: String? = null
)

sealed class ParsedCommand {
    data class OpenApp(val appQuery: String) : ParsedCommand()
    data class Call(val target: String) : ParsedCommand()
    data class SendWhatsApp(val phoneOrName: String, val message: String) : ParsedCommand()
    data class SendSms(val target: String, val message: String) : ParsedCommand()
    data class Flashlight(val on: Boolean) : ParsedCommand()
    data class Volume(val action: String, val percent: Int? = null) : ParsedCommand()
    data class OpenSettingsPanel(val panel: String) : ParsedCommand()
    data class SearchWeb(val query: String) : ParsedCommand()
    data class SearchYouTube(val query: String) : ParsedCommand()
    data class SetTimer(val seconds: Int, val label: String = "Jarvis Timer") : ParsedCommand()
    data class SetAlarm(val hour: Int, val minute: Int, val label: String = "Jarvis Alarm") : ParsedCommand()
    data class CreateReminder(val title: String, val delayMinutes: Int) : ParsedCommand()
    data class CreateNote(val text: String) : ParsedCommand()
    data class OpenUrl(val url: String) : ParsedCommand()
    data class AccessibilityAction(val action: String, val argument: String? = null) : ParsedCommand()
    data object BatteryStatus : ParsedCommand()
    data object TimeAndDate : ParsedCommand()
    data object DeviceStatus : ParsedCommand()
    data object StopSpeaking : ParsedCommand()
    data object ShowHelp : ParsedCommand()
    data class LocalReply(val reply: String) : ParsedCommand()
    data class Unknown(val rawText: String) : ParsedCommand()
}
