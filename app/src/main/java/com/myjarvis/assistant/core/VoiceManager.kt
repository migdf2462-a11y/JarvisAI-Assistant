package com.myjarvis.assistant.core

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.myjarvis.assistant.R
import com.myjarvis.assistant.data.AssistantLanguage
import com.myjarvis.assistant.data.SttEngineMode
import com.myjarvis.assistant.data.VoiceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

class VoiceManager(
    private val context: Context,
    private val onResult: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit
) {
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var soundPool: SoundPool? = null
    private var bootChimeId = 0
    private var listenChimeId = 0
    private var doneChimeId = 0

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceInfo>>(emptyList())
    val availableVoices: StateFlow<List<VoiceInfo>> = _availableVoices.asStateFlow()

    private val _activeVoiceLabel = MutableStateFlow("Auto (Pyari Hindi)")
    val activeVoiceLabel: StateFlow<String> = _activeVoiceLabel.asStateFlow()

    val offlineVosk = OfflineVoskManager(
        context = context,
        onResult = { text ->
            _partialText.value = ""
            onResult(text)
        },
        onPartial = { partial ->
            _partialText.value = partial
            _rmsLevel.value = 0.52f
        },
        onError = { err ->
            _rmsLevel.value = 0f
            onError(err)
        },
        onListeningChanged = { listening ->
            if (!listening) _rmsLevel.value = 0f
            onListeningChanged(listening)
        }
    )

    val isTtsReady: Boolean get() = ttsReady
    val isSttAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context) || offlineVosk.isReady.value

    init {
        initSoundEffects()
        initTts()
    }

    private fun initSoundEffects() {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            soundPool = SoundPool.Builder()
                .setMaxStreams(3)
                .setAudioAttributes(attrs)
                .build()
                .also { pool ->
                    bootChimeId = pool.load(context, R.raw.jarvis_boot, 1)
                    listenChimeId = pool.load(context, R.raw.jarvis_listen, 1)
                    doneChimeId = pool.load(context, R.raw.jarvis_done, 1)
                }
        }
    }

    fun playChime(type: String, enabled: Boolean = true) {
        if (!enabled) return
        val id = when (type) {
            "boot" -> bootChimeId
            "listen" -> listenChimeId
            "done" -> doneChimeId
            else -> 0
        }
        if (id != 0) {
            runCatching { soundPool?.play(id, 0.7f, 0.7f, 1, 0, 1.0f) }
        }
    }

    private fun initTts() {
        tts = TextToSpeech(context) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
            if (ttsReady) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        onSpeakingChanged(true)
                    }

                    override fun onDone(utteranceId: String?) {
                        onSpeakingChanged(false)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        onSpeakingChanged(false)
                    }
                })
                refreshAvailableVoices()
            }
        }
    }

    fun refreshAvailableVoices() {
        val engine = tts ?: return
        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val indianVoices = voices
            .filter { v ->
                val tag = "${v.locale.language}_${v.locale.country}".lowercase()
                tag.startsWith("hi") || tag == "en_in"
            }
            .sortedByDescending { scoreSweetHindiVoice(it) }
            .map { v ->
                VoiceInfo(
                    name = v.name,
                    label = humanizeVoiceName(v),
                    locale = "${v.locale.language}-${v.locale.country}",
                    isFemaleHint = isLikelyFemaleVoice(v),
                    isOffline = !v.isNetworkConnectionRequired
                )
            }
        _availableVoices.value = indianVoices
    }

    fun startListening(
        language: AssistantLanguage,
        engineMode: SttEngineMode,
        preferOffline: Boolean = true,
        playSounds: Boolean = true
    ) {
        stopSpeaking()
        playChime("listen", playSounds)

        val useVosk = when (engineMode) {
            SttEngineMode.VOSK_OFFLINE -> true
            SttEngineMode.ANDROID_STT -> false
            SttEngineMode.AUTO_HYBRID -> (language != AssistantLanguage.ENGLISH && offlineVosk.isReady.value) || !SpeechRecognizer.isRecognitionAvailable(context)
        }

        if (useVosk) {
            _partialText.value = ""
            offlineVosk.startListening()
            return
        }

        startAndroidSpeechRecognizer(language, preferOffline)
    }

    private fun startAndroidSpeechRecognizer(language: AssistantLanguage, preferOffline: Boolean) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            offlineVosk.startListening()
            return
        }

        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _partialText.value = ""
                        onListeningChanged(true)
                    }

                    override fun onBeginningOfSpeech() {}

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _rmsLevel.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _rmsLevel.value = 0f
                    }

                    override fun onError(error: Int) {
                        _rmsLevel.value = 0f
                        onListeningChanged(false)
                        // Auto-fallback to offline Vosk on network errors!
                        if ((error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) &&
                            offlineVosk.isReady.value
                        ) {
                            offlineVosk.startListening()
                            return
                        }
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic permission denied"
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error — switch to Offline Vosk HI in Settings"
                            SpeechRecognizer.ERROR_NO_MATCH -> "Sun nahi payi, dubara boliye na"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out"
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mic busy, retry in a moment"
                            else -> "Voice error ($error)"
                        }
                        onError(msg)
                    }

                    override fun onResults(results: Bundle?) {
                        _rmsLevel.value = 0f
                        onListeningChanged(false)
                        val text = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        _partialText.value = ""
                        if (text.isNotBlank()) onResult(text) else onError("No speech recognized")
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (partial.isNotBlank()) _partialText.value = partial
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.sttLocale)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (preferOffline) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }

        runCatching {
            speechRecognizer?.startListening(intent)
        }.onFailure {
            onListeningChanged(false)
            offlineVosk.startListening()
        }
    }

    fun stopListening() {
        _rmsLevel.value = 0f
        offlineVosk.stopListening()
        runCatching { speechRecognizer?.stopListening() }
        onListeningChanged(false)
    }

    fun speak(
        text: String,
        language: AssistantLanguage,
        rate: Float = 0.96f,
        pitch: Float = 1.16f,
        preferredVoiceName: String = "",
        preferCuteFemale: Boolean = true
    ) {
        if (!ttsReady || text.isBlank()) return
        val engine = tts ?: return

        val locale = when (language) {
            AssistantLanguage.HINDI -> Locale("hi", "IN")
            AssistantLanguage.HINGLISH -> Locale("hi", "IN")
            AssistantLanguage.ENGLISH -> Locale("en", "IN")
        }

        // Select best sweet Hindi female voice automatically (or user's chosen voice)
        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val chosenVoice: Voice? = when {
            preferredVoiceName.isNotBlank() -> voices.firstOrNull { it.name == preferredVoiceName }
            preferCuteFemale -> voices
                .filter { v ->
                    val lang = v.locale.language.lowercase()
                    if (language == AssistantLanguage.ENGLISH) lang == "en" && v.locale.country.equals("IN", true)
                    else lang == "hi"
                }
                .maxByOrNull { scoreSweetHindiVoice(it) }
            else -> null
        }

        if (chosenVoice != null) {
            runCatching { engine.voice = chosenVoice }
            _activeVoiceLabel.value = humanizeVoiceName(chosenVoice)
        } else {
            val langResult = engine.setLanguage(locale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale("en", "IN"))
            }
            _activeVoiceLabel.value = if (language == AssistantLanguage.ENGLISH) "Default EN-IN" else "Default HI-IN"
        }

        engine.setSpeechRate(rate.coerceIn(0.6f, 1.6f))
        engine.setPitch(pitch.coerceIn(0.6f, 1.5f))
        val cleanText = text.replace(Regex("[*_`#⚡✨]"), "").trim()
        engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "jarvis_${System.currentTimeMillis()}")
    }

    fun playAudioBytes(wavOrMp3Bytes: ByteArray, voiceLabel: String = "Gemini Neural Cute"): Boolean {
        return runCatching {
            stopSpeaking()
            val isMp3 = wavOrMp3Bytes.size >= 3 &&
                ((wavOrMp3Bytes[0] == 'I'.code.toByte() && wavOrMp3Bytes[1] == 'D'.code.toByte()) ||
                    (wavOrMp3Bytes[0] == 0xFF.toByte() && (wavOrMp3Bytes[1].toInt() and 0xE0) == 0xE0))
            val tempFile = File.createTempFile("jarvis_neural_", if (isMp3) ".mp3" else ".wav", context.cacheDir)
            tempFile.writeBytes(wavOrMp3Bytes)

            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(tempFile.absolutePath)
                setOnPreparedListener { mp ->
                    _activeVoiceLabel.value = voiceLabel
                    onSpeakingChanged(true)
                    mp.start()
                }
                setOnCompletionListener { mp ->
                    onSpeakingChanged(false)
                    runCatching { mp.release() }
                    runCatching { tempFile.delete() }
                    if (mediaPlayer === mp) mediaPlayer = null
                }
                setOnErrorListener { mp, _, _ ->
                    onSpeakingChanged(false)
                    runCatching { mp.release() }
                    runCatching { tempFile.delete() }
                    if (mediaPlayer === mp) mediaPlayer = null
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
            true
        }.getOrDefault(false)
    }

    fun stopSpeaking() {
        runCatching {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
        runCatching { tts?.stop() }
        onSpeakingChanged(false)
    }

    fun release() {
        stopSpeaking()
        offlineVosk.release()
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        runCatching { soundPool?.release() }
        soundPool = null
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
    }

    private fun isLikelyFemaleVoice(v: Voice): Boolean {
        val n = v.name.lowercase()
        // Common Google TTS female voice IDs for Hindi/Indian-English
        if (n.contains("female") || n.contains("-hia") || n.contains("-hic") || n.contains("-hie") ||
            n.contains("-ena") || n.contains("-enc") || n.contains("aditi") || n.contains("lekha") ||
            n.contains("raveena") || n.contains("kajal") || n.contains("swara")
        ) return true
        if (n.contains("male") || n.contains("-hib") || n.contains("-hid") || n.contains("-enb") || n.contains("-end")) {
            return false
        }
        return false
    }

    private fun scoreSweetHindiVoice(v: Voice): Int {
        var score = 0
        if (v.locale.language.equals("hi", true)) score += 40
        if (v.locale.country.equals("IN", true)) score += 15
        if (isLikelyFemaleVoice(v)) score += 50
        if (v.quality >= Voice.QUALITY_HIGH) score += 20
        else if (v.quality >= Voice.QUALITY_NORMAL) score += 10
        if (!v.isNetworkConnectionRequired) score += 12 // Prefer reliable offline voice!
        return score
    }

    private fun humanizeVoiceName(v: Voice): String {
        val langTag = if (v.locale.language.equals("hi", true)) "Hindi" else "EN-IN"
        val gender = when {
            isLikelyFemaleVoice(v) -> "Sweet Female"
            v.name.lowercase().let { it.contains("-hib") || it.contains("-hid") || it.contains("male") } -> "Male"
            else -> "Standard"
        }
        val mode = if (v.isNetworkConnectionRequired) "HD Online" else "Offline"
        val shortId = v.name.substringAfterLast("-").take(6)
        return "$langTag • $gender ($mode • $shortId)"
    }
}
