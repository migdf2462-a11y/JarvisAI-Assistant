package com.myjarvis.assistant.core

import com.myjarvis.assistant.data.AssistantLanguage
import com.myjarvis.assistant.data.ChatMessage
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
import java.util.concurrent.TimeUnit

data class GeminiResponse(
    val reply: String,
    val suggestedCommand: ParsedCommand? = null,
    val error: String? = null
)

class GeminiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun ask(
        userMessage: String,
        history: List<ChatMessage>,
        settings: JarvisSettings
    ): GeminiResponse = withContext(Dispatchers.IO) {
        val apiKey = settings.geminiApiKey.trim()
        if (apiKey.isBlank()) {
            return@withContext GeminiResponse(
                reply = "",
                error = "Gemini API key not configured"
            )
        }

        val model = settings.geminiModel.trim().ifBlank { "gemini-2.5-flash" }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"

        val langRule = when (settings.language) {
            AssistantLanguage.HINGLISH -> "Reply in sweet, cute, warm Hindi written in Devanagari script (or natural gentle Hinglish when technical words appear) so a female Hindi TTS voice sounds adorable, friendly, and clear."
            AssistantLanguage.HINDI -> "Reply in sweet, cute, natural Hindi (Devanagari script), gentle, affectionate, respectful, and concise."
            AssistantLanguage.ENGLISH -> "Reply in warm, sweet, smart, friendly English, concise and clear."
        }

        val systemInstruction = """
            You are ${settings.assistantName}, a cute, caring, smart, futuristic personal Android AI assistant.
            Address the user warmly as "${settings.bossName}".
            $langRule
            Keep answers short (1 to 3 crisp sentences unless asked for detail) because they will be spoken aloud via TTS.

            If the user wants to control their Android phone, respond with a strict JSON object on the FIRST line ONLY in this format:
            ACTION_JSON:{"action":"<type>","target":"<optional>","extra":"<optional>","reply":"<short sweet spoken reply>"}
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

            If it is just a normal conversation or question (not a phone control command), reply normally as plain text (no ACTION_JSON prefix, no markdown symbols, no emojis).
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

        val payload = JSONObject()
            .put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            )
            .put("contents", contents)
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.68)
                    .put("maxOutputTokens", 420)
            )

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(body).getJSONObject("error").getString("message")
                    }.getOrDefault("HTTP ${response.code}")
                    return@withContext GeminiResponse(reply = "", error = errMsg)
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
                    return@withContext GeminiResponse(reply = "", error = "Empty response from Gemini")
                }

                parseActionJson(rawText)
            }
        }.getOrElse { ex ->
            GeminiResponse(reply = "", error = ex.message ?: "Network error")
        }
    }

    suspend fun testConnection(apiKey: String, model: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext false to "API key missing"
        val cleanModel = model.trim().ifBlank { "gemini-2.5-flash" }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=${apiKey.trim()}"
        val payload = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Reply only: OK")))
                )
            )
            .put("generationConfig", JSONObject().put("maxOutputTokens", 8))

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    true to "Connected ($cleanModel)"
                } else {
                    val err = runCatching {
                        JSONObject(resp.body?.string().orEmpty()).getJSONObject("error").getString("message")
                    }.getOrDefault("HTTP ${resp.code}")
                    false to err.take(80)
                }
            }
        }.getOrElse {
            false to (it.message?.take(80) ?: "Connection failed")
        }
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
    }
}
