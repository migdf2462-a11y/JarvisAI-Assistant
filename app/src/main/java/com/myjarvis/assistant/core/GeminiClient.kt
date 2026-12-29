package com.myjarvis.assistant.core

import android.util.Base64
import com.myjarvis.assistant.data.AssistantLanguage
import com.myjarvis.assistant.data.ChatMessage
import com.myjarvis.assistant.data.GeminiNeuralVoice
import com.myjarvis.assistant.data.JarvisSettings
import com.myjarvis.assistant.data.ParsedCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

data class GeminiResponse(
    val reply: String,
    val suggestedCommand: ParsedCommand? = null,
    val resolvedModel: String? = null,
    val error: String? = null
)

data class DiscoveredModels(
    val chatModels: List<String>,
    val ttsModels: List<String>,
    val bestChatModel: String?,
    val bestTtsModel: String?,
    val error: String? = null
)

class GeminiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    /**
     * Queries Google AI Studio for every live model enabled on the user's API key
     * so deprecated model names (like gemini-2.5-flash or gemini-1.5-flash) never break the app.
     */
    suspend fun discoverModels(apiKey: String): DiscoveredModels = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext DiscoveredModels(emptyList(), emptyList(), null, null, "API key missing")
        }

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?key=$cleanKey&pageSize=100")
            .get()
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val err = parseApiError(body, resp.code)
                    return@withContext DiscoveredModels(emptyList(), emptyList(), null, null, err)
                }

                val modelsArr = JSONObject(body).optJSONArray("models") ?: JSONArray()
                val chat = mutableListOf<String>()
                val tts = mutableListOf<String>()

                for (i in 0 until modelsArr.length()) {
                    val obj = modelsArr.optJSONObject(i) ?: continue
                    val fullName = obj.optString("name") // e.g. "models/gemini-3.5-flash-lite"
                    val id = fullName.removePrefix("models/").trim()
                    val methods = obj.optJSONArray("supportedGenerationMethods")
                    val supportsGen = buildList {
                        if (methods != null) {
                            for (j in 0 until methods.length()) add(methods.optString(j))
                        }
                    }.contains("generateContent")
                    if (!supportsGen) continue

                    val low = id.lowercase()
                    if (!low.startsWith("gemini")) continue

                    when {
                        low.contains("tts") -> tts.add(id)
                        low.contains("embedding") || low.contains("imagen") ||
                            low.contains("image") || low.contains("transcribe") ||
                            low.contains("translate") || low.contains("live") ||
                            low.contains("audio") || low.contains("robotics") -> Unit
                        else -> chat.add(id)
                    }
                }

                val sortedChat = chat.sortedBy { rankChatModel(it) }
                val sortedTts = tts.sortedBy { rankTtsModel(it) }

                DiscoveredModels(
                    chatModels = sortedChat.take(8),
                    ttsModels = sortedTts.take(6),
                    bestChatModel = sortedChat.firstOrNull(),
                    bestTtsModel = sortedTts.firstOrNull()
                )
            }
        }.getOrElse { ex ->
            DiscoveredModels(emptyList(), emptyList(), null, null, ex.message ?: "Network error")
        }
    }

    suspend fun ask(
        userMessage: String,
        history: List<ChatMessage>,
        settings: JarvisSettings
    ): GeminiResponse = withContext(Dispatchers.IO) {
        val apiKey = settings.geminiApiKey.trim()
        if (apiKey.isBlank()) {
            return@withContext GeminiResponse(reply = "", error = "Gemini API key not configured")
        }

        val candidates = buildList {
            add(settings.geminiModel.trim().ifBlank { "gemini-flash-latest" })
            addAll(FALLBACK_CHAT_MODELS)
        }.distinct()

        var lastError = "Unable to connect to Gemini"
        for (model in candidates.take(4)) {
            val attempt = callGenerateContent(userMessage, history, settings, apiKey, model, includeTemperature = !isGemini3OrLater(model))
            if (attempt.error == null) return@withContext attempt.copy(resolvedModel = model)

            lastError = attempt.error
            // Retry without temperature if the model rejects custom temperature
            if (lastError.contains("temperature", true)) {
                val noTemp = callGenerateContent(userMessage, history, settings, apiKey, model, includeTemperature = false)
                if (noTemp.error == null) return@withContext noTemp.copy(resolvedModel = model)
                lastError = noTemp.error
            }
            // Stop immediately on invalid API key (no point trying other models)
            if (lastError.contains("API key", true) || lastError.contains("API_KEY_INVALID", true) || lastError.contains("HTTP 401")) {
                return@withContext GeminiResponse(reply = "", error = lastError)
            }
        }

        // Dynamic auto-discovery rescue when hardcoded models aren't available on this key
        val discovered = discoverModels(apiKey)
        val bestLive = discovered.bestChatModel
        if (!bestLive.isNullOrBlank() && bestLive !in candidates) {
            val rescue = callGenerateContent(userMessage, history, settings, apiKey, bestLive, includeTemperature = false)
            if (rescue.error == null) return@withContext rescue.copy(resolvedModel = bestLive)
            lastError = rescue.error ?: lastError
        }

        GeminiResponse(reply = "", error = lastError)
    }

    private fun callGenerateContent(
        userMessage: String,
        history: List<ChatMessage>,
        settings: JarvisSettings,
        apiKey: String,
        model: String,
        includeTemperature: Boolean
    ): GeminiResponse {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"

        val langRule = when (settings.language) {
            AssistantLanguage.HINGLISH -> "Reply in very sweet, cute, warm Hindi written in Devanagari script (use natural simple English words only for app names/tech terms) so a young female voice sounds super adorable and natural."
            AssistantLanguage.HINDI -> "Reply in very sweet, cute, natural Hindi (Devanagari script), gentle, caring, and concise."
            AssistantLanguage.ENGLISH -> "Reply in sweet, warm, cheerful, concise English."
        }

        val systemInstruction = """
            You are ${settings.assistantName}, a super cute, sweet, caring, smart personal Android AI assistant.
            Address the user warmly as "${settings.bossName}".
            $langRule
            Keep answers short (1 to 3 crisp sentences unless asked for detail) because they will be spoken aloud via TTS.

            If the user wants to control their Android phone, respond with a strict JSON object on the FIRST line ONLY in this format:
            ACTION_JSON:{"action":"<type>","target":"<optional>","extra":"<optional>","reply":"<short super cute spoken reply>"}
            Supported action types:
            - open_app (target = app name)
            - flashlight_on / flashlight_off
            - volume_up / volume_down / volume_mute / volume_max
            - volume_set (target = 0..100)
            - call (target = name or number)
            - whatsapp (target = name or number, extra = message text)
            - search_web (target = query)
            - search_youtube (target = query)
            - timer (target = seconds integer)
            - alarm (target = HH:mm 24h format)
            - reminder (target = title, extra = delay minutes integer)
            - note (target = note content)
            - battery / time / device_status
            - home / back / recents / screenshot / lock_screen / scroll_down / scroll_up / notifications / read_screen
            - tap_text (target = button label)
            - wifi / bluetooth / data / display

            If it is just normal conversation or a question, reply normally as plain text (no ACTION_JSON prefix, no markdown symbols, no emojis).
        """.trimIndent()

        val contents = JSONArray()
        history.takeLast(8).forEach { msg ->
            contents.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
            )
        }
        contents.put(
            JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
        )

        val genCfg = JSONObject().put("maxOutputTokens", 420)
        if (includeTemperature) genCfg.put("temperature", 0.7)

        val payload = JSONObject()
            .put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            )
            .put("contents", contents)
            .put("generationConfig", genCfg)

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@use GeminiResponse(reply = "", error = parseApiError(body, response.code))
                }

                val root = JSONObject(body)
                val rawText = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    ?.trim()
                    .orEmpty()

                if (rawText.isBlank()) {
                    return@use GeminiResponse(reply = "", error = "Empty response from $model")
                }
                parseActionJson(rawText)
            }
        }.getOrElse { ex ->
            GeminiResponse(reply = "", error = ex.message ?: "Network error")
        }
    }

    /**
     * Synthesizes genuinely cute, expressive, natural Hindi/English female audio using
     * Gemini 3.8 Neural TTS (`gemini-3.8-flash-lite-tts` / `gemini-3.8-flash-tts`).
     * Returns ready-to-play WAV bytes (or null on failure so caller can fall back smoothly).
     */
    suspend fun synthesizeSpeech(
        text: String,
        apiKey: String,
        preferredTtsModel: String,
        voice: GeminiNeuralVoice
    ): Pair<ByteArray?, String?> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanText = text.replace(Regex("[*_`#⚡✨]"), "").trim().take(500)
        if (cleanKey.isBlank() || cleanText.isBlank()) return@withContext null to null

        val ttsCandidates = buildList {
            if (preferredTtsModel.isNotBlank()) add(preferredTtsModel.trim())
            addAll(FALLBACK_TTS_MODELS)
        }.distinct()

        for (model in ttsCandidates) {
            val wav = callTtsModel(cleanText, cleanKey, model, voice, useNewSchema = model.contains("3.8"))
            if (wav != null) return@withContext wav to model
            // Retry alternate schema in case Google route expects prebuiltVoiceConfig
            val altWav = callTtsModel(cleanText, cleanKey, model, voice, useNewSchema = !model.contains("3.8"))
            if (altWav != null) return@withContext altWav to model
        }
        null to null
    }

    private fun callTtsModel(
        text: String,
        apiKey: String,
        model: String,
        voice: GeminiNeuralVoice,
        useNewSchema: Boolean
    ): ByteArray? {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"

        val partObj = JSONObject().put("text", text)
        if (useNewSchema) {
            partObj.put("speechMetadata", JSONObject().put("style", voice.styleHint))
        }

        val voiceConfig = if (useNewSchema) {
            JSONObject().put("voice", voice.voiceId)
        } else {
            JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice.voiceId))
        }

        val payload = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put("parts", JSONArray().put(partObj))
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put("speechConfig", JSONObject().put("voiceConfig", voiceConfig))
            )

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string().orEmpty())
                val parts = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts") ?: return@use null

                for (i in 0 until parts.length()) {
                    val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                    val b64 = inline.optString("data")
                    val mime = inline.optString("mimeType").lowercase()
                    if (b64.isBlank()) continue
                    val rawBytes = Base64.decode(b64, Base64.DEFAULT)
                    if (rawBytes.size < 16) continue
                    // If already WAV (starts with "RIFF"), return directly; otherwise wrap raw 24kHz 16-bit PCM
                    return@use if (isRiffWav(rawBytes) || mime.contains("wav") || mime.contains("mpeg") || mime.contains("mp3")) {
                        rawBytes
                    } else {
                        wrapPcm16AsWav(rawBytes, sampleRate = 24000, channels = 1)
                    }
                }
                null
            }
        }.getOrNull()
    }

    suspend fun testConnection(apiKey: String, preferredModel: String): Triple<Boolean, String, DiscoveredModels?> =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) return@withContext Triple(false, "API key missing", null)

            // First auto-discover real models available on this API key!
            val discovered = discoverModels(cleanKey)
            if (discovered.error != null && discovered.chatModels.isEmpty()) {
                return@withContext Triple(false, discovered.error, discovered)
            }

            val modelToTest = when {
                preferredModel in discovered.chatModels -> preferredModel
                !discovered.bestChatModel.isNullOrBlank() -> discovered.bestChatModel
                else -> preferredModel.ifBlank { "gemini-flash-latest" }
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelToTest:generateContent?key=$cleanKey"
            val payload = JSONObject()
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Reply only: OK")))
                    )
                )
                .put("generationConfig", JSONObject().put("maxOutputTokens", 12))

            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            runCatching {
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val ttsNote = discovered.bestTtsModel?.let { " • Voice: $it" } ?: ""
                        Triple(true, "Connected ($modelToTest)$ttsNote", discovered)
                    } else {
                        val err = parseApiError(resp.body?.string().orEmpty(), resp.code)
                        Triple(false, err, discovered)
                    }
                }
            }.getOrElse {
                Triple(false, it.message?.take(80) ?: "Connection failed", discovered)
            }
        }

    private fun isGemini3OrLater(model: String): Boolean {
        val m = model.lowercase()
        return m.contains("gemini-3") || m.contains("gemini-4") || m.contains("latest")
    }

    private fun rankChatModel(id: String): Int {
        val low = id.lowercase()
        return when {
            low == "gemini-flash-latest" -> 0
            low == "gemini-3.5-flash-lite" -> 1
            low == "gemini-3.6-flash" -> 2
            low == "gemini-3.8-flash" -> 3
            low.contains("flash-lite") && !low.contains("2.0") -> 4
            low.contains("flash") && !low.contains("2.5") && !low.contains("2.0") && !low.contains("1.5") -> 5
            low.contains("flash") -> 6
            else -> 10
        }
    }

    private fun rankTtsModel(id: String): Int {
        val low = id.lowercase()
        return when {
            low == "gemini-3.8-flash-lite-tts" -> 0
            low == "gemini-3.8-flash-tts" -> 1
            low.contains("flash-lite") -> 2
            low.contains("flash") -> 3
            else -> 5
        }
    }

    private fun parseApiError(body: String, code: Int): String {
        return runCatching {
            JSONObject(body).getJSONObject("error").getString("message").take(120)
        }.getOrDefault("HTTP $code")
    }

    private fun isRiffWav(bytes: ByteArray): Boolean {
        return bytes.size >= 4 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
    }

    private fun wrapPcm16AsWav(pcm: ByteArray, sampleRate: Int, channels: Int): ByteArray {
        val byteRate = sampleRate * channels * 2
        val dataSize = pcm.size
        val out = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1.toShort()) // PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * 2).toShort())
        header.putShort(16.toShort())
        header.put("data".toByteArray())
        header.putInt(dataSize)
        out.write(header.array())
        out.write(pcm)
        return out.toByteArray()
    }

    private fun parseActionJson(rawText: String): GeminiResponse {
        val marker = "ACTION_JSON:"
        val idx = rawText.indexOf(marker)
        if (idx == -1) {
            return GeminiResponse(reply = rawText.replace("**", "").replace("*", ""))
        }

        val jsonPart = rawText.substring(idx + marker.length).lineSequence().firstOrNull()?.trim().orEmpty()
        return runCatching {
            val obj = JSONObject(jsonPart)
            val action = obj.optString("action").lowercase().trim()
            val target = obj.optString("target").trim()
            val extra = obj.optString("extra").trim()
            val reply = obj.optString("reply").trim().ifBlank { "जी बॉस, हो गया!" }

            val cmd: ParsedCommand? = when (action) {
                "open_app" -> target.takeIf { it.isNotEmpty() }?.let { ParsedCommand.OpenApp(it) }
                "flashlight_on" -> ParsedCommand.Flashlight(true)
                "flashlight_off" -> ParsedCommand.Flashlight(false)
                "volume_up" -> ParsedCommand.Volume("up")
                "volume_down" -> ParsedCommand.Volume("down")
                "volume_mute" -> ParsedCommand.Volume("mute")
                "volume_max" -> ParsedCommand.Volume("max")
                "volume_set" -> ParsedCommand.Volume("set", target.toIntOrNull()?.coerceIn(0, 100) ?: 50)
                "call" -> target.takeIf { it.isNotEmpty() }?.let { ParsedCommand.Call(it) }
                "whatsapp" -> target.takeIf { it.isNotEmpty() }?.let { ParsedCommand.SendWhatsApp(it, extra) }
                "search_web" -> target.takeIf { it.isNotEmpty() }?.let { ParsedCommand.SearchWeb(it) }
                "search_youtube" -> target.takeIf { it.isNotEmpty() }?.let { ParsedCommand.SearchYouTube(it) }
                "timer" -> target.toIntOrNull()?.takeIf { it > 0 }?.let { ParsedCommand.SetTimer(it) }
                "alarm" -> {
                    val parts = target.split(":")
                    val h = parts.getOrNull(0)?.toIntOrNull()
                    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                    if (h != null && h in 0..23 && m in 0..59) ParsedCommand.SetAlarm(h, m) else null
                }
                "reminder" -> target.takeIf { it.isNotEmpty() }?.let {
                    ParsedCommand.CreateReminder(it, extra.toIntOrNull()?.coerceAtLeast(1) ?: 10)
                }
                "note" -> target.takeIf { it.isNotEmpty() }?.let { ParsedCommand.CreateNote(it) }
                "battery" -> ParsedCommand.BatteryStatus
                "time" -> ParsedCommand.TimeAndDate
                "device_status" -> ParsedCommand.DeviceStatus
                "home", "back", "recents", "screenshot", "lock_screen",
                "scroll_down", "scroll_up", "notifications", "read_screen" ->
                    ParsedCommand.AccessibilityAction(action)
                "tap_text" -> target.takeIf { it.isNotEmpty() }?.let {
                    ParsedCommand.AccessibilityAction("tap_text", it)
                }
                "wifi", "bluetooth", "data", "display" -> ParsedCommand.OpenSettingsPanel(action)
                else -> null
            }

            GeminiResponse(reply = reply, suggestedCommand = cmd)
        }.getOrElse {
            GeminiResponse(reply = rawText.replace(marker, "").trim())
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val FALLBACK_CHAT_MODELS = listOf(
            "gemini-flash-latest",
            "gemini-3.5-flash-lite",
            "gemini-3.6-flash",
            "gemini-3.8-flash",
            "gemini-flash-lite-latest"
        )
        private val FALLBACK_TTS_MODELS = listOf(
            "gemini-3.8-flash-lite-tts",
            "gemini-3.8-flash-tts"
        )
    }
}
