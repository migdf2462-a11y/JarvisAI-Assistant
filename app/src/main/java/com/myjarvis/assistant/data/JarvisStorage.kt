package com.myjarvis.assistant.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class JarvisStorage(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): JarvisSettings {
        val rawKey = decrypt(prefs.getString(KEY_API_ENCRYPTED, "").orEmpty())
        val langCode = prefs.getString(KEY_LANGUAGE, AssistantLanguage.HINGLISH.code)
        val language = AssistantLanguage.entries.firstOrNull { it.code == langCode }
            ?: AssistantLanguage.HINGLISH

        val presetCode = prefs.getString(KEY_VOICE_PRESET, VoicePreset.CUTE_HINDI.code)
        val voicePreset = VoicePreset.entries.firstOrNull { it.code == presetCode }
            ?: VoicePreset.CUTE_HINDI

        val neuralVoiceId = prefs.getString(KEY_GEMINI_NEURAL_VOICE, GeminiNeuralVoice.LEDA.voiceId)
        val neuralVoice = GeminiNeuralVoice.entries.firstOrNull { it.voiceId.equals(neuralVoiceId, true) }
            ?: GeminiNeuralVoice.LEDA

        val sttCode = prefs.getString(KEY_STT_ENGINE, SttEngineMode.AUTO_HYBRID.code)
        val sttEngine = SttEngineMode.entries.firstOrNull { it.code == sttCode }
            ?: SttEngineMode.AUTO_HYBRID

        // Auto-migrate deprecated Gemini 1.5 / 2.5 defaults to live alias
        val savedModel = prefs.getString(KEY_GEMINI_MODEL, "gemini-flash-latest").orEmpty()
        val effectiveModel = if (savedModel.isBlank() || savedModel == "gemini-2.5-flash" || savedModel == "gemini-1.5-flash" || savedModel == "gemini-2.0-flash") {
            "gemini-flash-latest"
        } else savedModel

        return JarvisSettings(
            assistantName = prefs.getString(KEY_ASSISTANT_NAME, "Jarvis") ?: "Jarvis",
            bossName = prefs.getString(KEY_BOSS_NAME, "Boss") ?: "Boss",
            wakeWord = prefs.getString(KEY_WAKE_WORD, "jarvis") ?: "jarvis",
            geminiApiKey = rawKey,
            geminiModel = effectiveModel,
            geminiTtsModel = prefs.getString(KEY_GEMINI_TTS_MODEL, "gemini-3.8-flash-lite-tts") ?: "gemini-3.8-flash-lite-tts",
            useGeminiNeuralTts = prefs.getBoolean(KEY_USE_GEMINI_TTS, true),
            geminiNeuralVoice = neuralVoice,
            language = language,
            voicePreset = voicePreset,
            selectedVoiceName = prefs.getString(KEY_SELECTED_VOICE, "") ?: "",
            speechRate = prefs.getFloat(KEY_SPEECH_RATE, VoicePreset.CUTE_HINDI.rate),
            speechPitch = prefs.getFloat(KEY_SPEECH_PITCH, VoicePreset.CUTE_HINDI.pitch),
            sttEngine = sttEngine,
            preferOfflineStt = prefs.getBoolean(KEY_OFFLINE_STT, true),
            soundChimesEnabled = prefs.getBoolean(KEY_CHIMES_ENABLED, true),
            autoSpeak = prefs.getBoolean(KEY_AUTO_SPEAK, true),
            wakeWordEnabled = prefs.getBoolean(KEY_WAKE_ENABLED, false),
            floatingOrbEnabled = prefs.getBoolean(KEY_ORB_ENABLED, false),
            bossLockEnabled = prefs.getBoolean(KEY_LOCK_ENABLED, false),
            bossPin = prefs.getString(KEY_LOCK_PIN_HASH, "") ?: "",
            voicePassphrase = prefs.getString(KEY_VOICE_PASS, "open sesame") ?: "open sesame"
        )
    }

    fun saveSettings(settings: JarvisSettings) {
        val encryptedKey = if (settings.geminiApiKey.isNotBlank()) encrypt(settings.geminiApiKey.trim()) else ""
        prefs.edit()
            .putString(KEY_ASSISTANT_NAME, settings.assistantName.trim().ifBlank { "Jarvis" })
            .putString(KEY_BOSS_NAME, settings.bossName.trim().ifBlank { "Boss" })
            .putString(KEY_WAKE_WORD, settings.wakeWord.trim().lowercase().ifBlank { "jarvis" })
            .putString(KEY_API_ENCRYPTED, encryptedKey)
            .putString(KEY_GEMINI_MODEL, settings.geminiModel.trim().ifBlank { "gemini-flash-latest" })
            .putString(KEY_GEMINI_TTS_MODEL, settings.geminiTtsModel.trim().ifBlank { "gemini-3.8-flash-lite-tts" })
            .putBoolean(KEY_USE_GEMINI_TTS, settings.useGeminiNeuralTts)
            .putString(KEY_GEMINI_NEURAL_VOICE, settings.geminiNeuralVoice.voiceId)
            .putString(KEY_LANGUAGE, settings.language.code)
            .putString(KEY_VOICE_PRESET, settings.voicePreset.code)
            .putString(KEY_SELECTED_VOICE, settings.selectedVoiceName)
            .putFloat(KEY_SPEECH_RATE, settings.speechRate.coerceIn(0.6f, 1.6f))
            .putFloat(KEY_SPEECH_PITCH, settings.speechPitch.coerceIn(0.6f, 1.5f))
            .putString(KEY_STT_ENGINE, settings.sttEngine.code)
            .putBoolean(KEY_OFFLINE_STT, settings.preferOfflineStt)
            .putBoolean(KEY_CHIMES_ENABLED, settings.soundChimesEnabled)
            .putBoolean(KEY_AUTO_SPEAK, settings.autoSpeak)
            .putBoolean(KEY_WAKE_ENABLED, settings.wakeWordEnabled)
            .putBoolean(KEY_ORB_ENABLED, settings.floatingOrbEnabled)
            .putBoolean(KEY_LOCK_ENABLED, settings.bossLockEnabled)
            .putString(KEY_LOCK_PIN_HASH, settings.bossPin)
            .putString(KEY_VOICE_PASS, settings.voicePassphrase.trim().lowercase())
            .apply()
    }

    fun setBossPin(rawPin: String) {
        val hash = if (rawPin.isBlank()) "" else sha256(rawPin.trim())
        prefs.edit().putString(KEY_LOCK_PIN_HASH, hash).apply()
    }

    fun verifyBossPin(inputPin: String): Boolean {
        val savedHash = prefs.getString(KEY_LOCK_PIN_HASH, "").orEmpty()
        if (savedHash.isBlank()) return true
        return savedHash == sha256(inputPin.trim())
    }

    fun hasBossPin(): Boolean = prefs.getString(KEY_LOCK_PIN_HASH, "").orEmpty().isNotBlank()

    fun loadHistory(): List<ChatMessage> {
        val json = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ChatMessage(
                            id = o.optString("id"),
                            text = o.optString("text"),
                            isUser = o.optBoolean("isUser"),
                            timestamp = o.optLong("timestamp"),
                            actionBadge = o.optString("actionBadge").takeIf { it.isNotBlank() },
                            source = o.optString("source", "local")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveHistory(messages: List<ChatMessage>) {
        val trimmed = messages.takeLast(120)
        val arr = JSONArray()
        trimmed.forEach { msg ->
            arr.put(
                JSONObject()
                    .put("id", msg.id)
                    .put("text", msg.text)
                    .put("isUser", msg.isUser)
                    .put("timestamp", msg.timestamp)
                    .put("actionBadge", msg.actionBadge ?: "")
                    .put("source", msg.source)
            )
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun loadReminders(): List<ReminderItem> {
        val json = prefs.getString(KEY_REMINDERS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ReminderItem(
                            id = o.optInt("id"),
                            title = o.optString("title"),
                            triggerAtMillis = o.optLong("triggerAtMillis"),
                            isDone = o.optBoolean("isDone")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveReminders(items: List<ReminderItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("triggerAtMillis", item.triggerAtMillis)
                    .put("isDone", item.isDone)
            )
        }
        prefs.edit().putString(KEY_REMINDERS, arr.toString()).apply()
    }

    fun loadNotes(): List<NoteItem> {
        val json = prefs.getString(KEY_NOTES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        NoteItem(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            content = o.optString("content"),
                            createdAtMillis = o.optLong("createdAtMillis")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveNotes(items: List<NoteItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("content", item.content)
                    .put("createdAtMillis", item.createdAtMillis)
            )
        }
        prefs.edit().putString(KEY_NOTES, arr.toString()).apply()
    }

    private fun sha256(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        return runCatching {
            val cipher = Cipher.getInstance(AES_TRANSFORM)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + encrypted.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    private fun decrypt(encoded: String): String {
        if (encoded.isBlank()) return ""
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val ivSize = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivSize)
            val cipherBytes = combined.copyOfRange(1 + ivSize, combined.size)
            val cipher = Cipher.getInstance(AES_TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrDefault("")
    }

    companion object {
        private const val PREFS_NAME = "jarvis_secure_prefs"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "jarvis_api_key_aes_v1"
        private const val AES_TRANSFORM = "AES/GCM/NoPadding"

        private const val KEY_ASSISTANT_NAME = "assistant_name"
        private const val KEY_BOSS_NAME = "boss_name"
        private const val KEY_WAKE_WORD = "wake_word"
        private const val KEY_API_ENCRYPTED = "gemini_api_key_enc"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_GEMINI_TTS_MODEL = "gemini_tts_model"
        private const val KEY_USE_GEMINI_TTS = "use_gemini_neural_tts"
        private const val KEY_GEMINI_NEURAL_VOICE = "gemini_neural_voice"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_VOICE_PRESET = "voice_preset"
        private const val KEY_SELECTED_VOICE = "selected_voice"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_SPEECH_PITCH = "speech_pitch"
        private const val KEY_STT_ENGINE = "stt_engine"
        private const val KEY_OFFLINE_STT = "prefer_offline_stt"
        private const val KEY_CHIMES_ENABLED = "sound_chimes_enabled"
        private const val KEY_AUTO_SPEAK = "auto_speak"
        private const val KEY_WAKE_ENABLED = "wake_enabled"
        private const val KEY_ORB_ENABLED = "orb_enabled"
        private const val KEY_LOCK_ENABLED = "lock_enabled"
        private const val KEY_LOCK_PIN_HASH = "lock_pin_hash"
        private const val KEY_VOICE_PASS = "voice_passphrase"
        private const val KEY_HISTORY = "chat_history_json"
        private const val KEY_REMINDERS = "reminders_json"
        private const val KEY_NOTES = "notes_json"
    }
}
