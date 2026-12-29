package com.myjarvis.assistant.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import java.io.IOException

/**
 * 100% Offline Neural Speech-to-Text powered by Vosk Hindi model bundled in assets/model-hi.
 */
class OfflineVoskManager(
    private val context: Context,
    private val onResult: (String) -> Unit,
    private val onPartial: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit
) : RecognitionListener {

    private var model: Model? = null
    private var speechService: SpeechService? = null

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _status = MutableStateFlow("Preparing offline Hindi neural model...")
    val status: StateFlow<String> = _status.asStateFlow()

    private var isUnpacking = false

    fun ensureInitialized(onReady: (() -> Unit)? = null) {
        if (model != null) {
            _isReady.value = true
            onReady?.invoke()
            return
        }
        if (isUnpacking) return
        isUnpacking = true
        _status.value = "Unpacking offline Hindi model (first time only)..."

        StorageService.unpack(
            context,
            "model-hi",
            "vosk-model-hi",
            { loadedModel ->
                model = loadedModel
                isUnpacking = false
                _isReady.value = true
                _status.value = "Offline Vosk Hindi Ready"
                onReady?.invoke()
            },
            { exception ->
                isUnpacking = false
                _isReady.value = false
                _status.value = "Offline model error: ${exception.message}"
                onError("Offline model init failed: ${exception.message}")
            }
        )
    }

    fun startListening() {
        val loaded = model
        if (loaded == null) {
            ensureInitialized { startListening() }
            return
        }

        stopListening()
        runCatching {
            val recognizer = Recognizer(loaded, SAMPLE_RATE)
            speechService = SpeechService(recognizer, SAMPLE_RATE).apply {
                startListening(this@OfflineVoskManager)
            }
            onListeningChanged(true)
        }.onFailure { ex ->
            onListeningChanged(false)
            onError("Offline mic start failed: ${ex.message}")
        }
    }

    fun stopListening() {
        runCatching {
            speechService?.stop()
            speechService?.shutdown()
        }
        speechService = null
        onListeningChanged(false)
    }

    override fun onPartialResult(hypothesis: String?) {
        val text = extractText(hypothesis, "partial")
        if (text.isNotBlank()) onPartial(text)
    }

    override fun onResult(hypothesis: String?) {
        val text = extractText(hypothesis, "text")
        if (text.isNotBlank()) {
            stopListening()
            onResult(text)
        }
    }

    override fun onFinalResult(hypothesis: String?) {
        val text = extractText(hypothesis, "text")
        onListeningChanged(false)
        if (text.isNotBlank()) onResult(text)
    }

    override fun onError(exception: Exception?) {
        stopListening()
        onError(exception?.message ?: "Offline voice recognition error")
    }

    override fun onTimeout() {
        stopListening()
        onError("Offline listening timed out")
    }

    fun release() {
        stopListening()
        runCatching { model?.close() }
        model = null
        _isReady.value = false
    }

    private fun extractText(json: String?, key: String): String {
        if (json.isNullOrBlank()) return ""
        return runCatching { JSONObject(json).optString(key).trim() }.getOrDefault("")
    }

    companion object {
        private const val SAMPLE_RATE = 16000.0f
    }
}
