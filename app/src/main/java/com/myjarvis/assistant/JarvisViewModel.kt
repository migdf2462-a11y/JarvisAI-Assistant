package com.myjarvis.assistant

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myjarvis.assistant.core.CommandEngine
import com.myjarvis.assistant.core.GeminiClient
import com.myjarvis.assistant.core.PhoneController
import com.myjarvis.assistant.core.VoiceManager
import com.myjarvis.assistant.data.ChatMessage
import com.myjarvis.assistant.data.DiagnosticItem
import com.myjarvis.assistant.data.JarvisSettings
import com.myjarvis.assistant.data.JarvisState
import com.myjarvis.assistant.data.JarvisStorage
import com.myjarvis.assistant.data.NoteItem
import com.myjarvis.assistant.data.ParsedCommand
import com.myjarvis.assistant.data.ReminderItem
import com.myjarvis.assistant.data.VoicePreset
import com.myjarvis.assistant.service.FloatingOrbService
import com.myjarvis.assistant.service.JarvisAccessibilityService
import com.myjarvis.assistant.service.WakeWordService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val appCtx = application.applicationContext
    private val storage = JarvisStorage(appCtx)
    private val phoneController = PhoneController(appCtx)
    private val geminiClient = GeminiClient()

    private val _settings = MutableStateFlow(storage.loadSettings())
    val settings: StateFlow<JarvisSettings> = _settings.asStateFlow()

    private val _state = MutableStateFlow(JarvisState.IDLE)
    val state: StateFlow<JarvisState> = _state.asStateFlow()

    private val _statusMessage = MutableStateFlow("Preparing offline Hindi neural engine...")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(storage.loadHistory().ifEmpty {
        listOf(welcomeMessage(_settings.value))
    })
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _reminders = MutableStateFlow(storage.loadReminders())
    val reminders: StateFlow<List<ReminderItem>> = _reminders.asStateFlow()

    private val _notes = MutableStateFlow(storage.loadNotes())
    val notes: StateFlow<List<NoteItem>> = _notes.asStateFlow()

    private val _diagnostics = MutableStateFlow<List<DiagnosticItem>>(emptyList())
    val diagnostics: StateFlow<List<DiagnosticItem>> = _diagnostics.asStateFlow()

    private val _geminiTestResult = MutableStateFlow<String?>(null)
    val geminiTestResult: StateFlow<String?> = _geminiTestResult.asStateFlow()

    private val _discoveredChatModels = MutableStateFlow(
        listOf("gemini-flash-latest", "gemini-3.5-flash-lite", "gemini-3.6-flash", "gemini-3.8-flash")
    )
    val discoveredChatModels: StateFlow<List<String>> = _discoveredChatModels.asStateFlow()

    private val _isLocked = MutableStateFlow(_settings.value.bossLockEnabled && storage.hasBossPin())
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _lockError = MutableStateFlow<String?>(null)
    val lockError: StateFlow<String?> = _lockError.asStateFlow()

    val voiceManager = VoiceManager(
        context = appCtx,
        onResult = { heard ->
            if (_isLocked.value) {
                unlockWithVoice(heard)
            } else {
                submitCommand(heard)
            }
        },
        onError = { err ->
            _statusMessage.value = err
            if (_state.value == JarvisState.LISTENING) {
                _state.value = JarvisState.IDLE
            }
        },
        onListeningChanged = { listening ->
            _state.value = if (listening) JarvisState.LISTENING else if (_state.value == JarvisState.LISTENING) JarvisState.IDLE else _state.value
            if (listening) {
                _statusMessage.value = if (_isLocked.value) "Speak your secret Boss passphrase..." else "Listening..."
            }
        },
        onSpeakingChanged = { speaking ->
            if (speaking) {
                _state.value = JarvisState.SPEAKING
            } else if (_state.value == JarvisState.SPEAKING) {
                _state.value = JarvisState.IDLE
                _statusMessage.value = "Standing by, ${_settings.value.bossName}."
            }
        }
    )

    init {
        voiceManager.offlineVosk.ensureInitialized {
            _statusMessage.value = "Offline Hindi AI ready! Tap the orb & speak."
            voiceManager.playChime("boot", _settings.value.soundChimesEnabled)
            refreshDiagnostics()
        }
        refreshDiagnostics()
    }

    fun startVoiceListen() {
        val hasMic = ContextCompat.checkSelfPermission(
            appCtx,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _statusMessage.value = "Microphone permission required."
            _state.value = JarvisState.ERROR
            return
        }
        val s = _settings.value
        voiceManager.startListening(
            language = s.language,
            engineMode = s.sttEngine,
            preferOffline = s.preferOfflineStt,
            playSounds = s.soundChimesEnabled
        )
    }

    fun stopVoiceOrSpeech() {
        voiceManager.stopListening()
        voiceManager.stopSpeaking()
        _state.value = JarvisState.IDLE
        _statusMessage.value = "Standing by, ${_settings.value.bossName}."
    }

    fun submitCommand(rawInput: String) {
        val text = rawInput.trim()
        if (text.isBlank()) return

        appendMessage(
            ChatMessage(
                id = "u_${System.currentTimeMillis()}",
                text = text,
                isUser = true
            )
        )

        val currentSettings = _settings.value
        val parsed = CommandEngine.parse(
            input = text,
            assistantName = currentSettings.assistantName,
            bossName = currentSettings.bossName,
            language = currentSettings.language
        )

        if (parsed !is ParsedCommand.Unknown) {
            executeParsedCommand(parsed, customReply = null, source = "local")
            return
        }

        if (currentSettings.geminiApiKey.isNotBlank()) {
            _state.value = JarvisState.THINKING
            _statusMessage.value = "${currentSettings.assistantName} is thinking..."
            viewModelScope.launch {
                val aiResp = geminiClient.ask(
                    userMessage = text,
                    history = _messages.value.dropLast(1),
                    settings = currentSettings
                )
                if (!aiResp.resolvedModel.isNullOrBlank() && aiResp.resolvedModel != _settings.value.geminiModel) {
                    updateSettings { it.copy(geminiModel = aiResp.resolvedModel) }
                }
                if (aiResp.error != null) {
                    val fallback = "माफ़ कीजिए ${_settings.value.bossName}, Gemini अभी कनेक्ट नहीं हो पाया (${aiResp.error})। Settings में 'Test & Auto-Detect' दबाएँ!"
                    reply(fallback, badge = "AI ERROR", source = "local", stateAfter = JarvisState.ERROR)
                } else if (aiResp.suggestedCommand != null) {
                    executeParsedCommand(aiResp.suggestedCommand, customReply = aiResp.reply, source = "gemini")
                } else {
                    reply(aiResp.reply, badge = "GEMINI AI", source = "gemini")
                }
            }
        } else {
            val hint = "जी ${_settings.value.bossName}, ये स्मार्ट सवाल है! Settings में अपनी Gemini API key डाल दीजिए, फिर मैं हर बात का प्यारा जवाब दूँगी। अभी ऑफलाइन कमांड जैसे 'यूट्यूब खोलो', 'टॉर्च चालू', 'बैटरी कितनी है', या 'टाइमर 5 मिनट' बोलिए।"
            reply(hint, badge = "ADD API KEY", source = "local")
        }
    }

    private fun executeParsedCommand(command: ParsedCommand, customReply: String?, source: String) {
        if (command is ParsedCommand.StopSpeaking) {
            voiceManager.stopSpeaking()
            reply("जी ${_settings.value.bossName}, मैं चुप हूँ।", badge = "QUIET", source = "local", speak = false)
            return
        }

        _state.value = JarvisState.ACTION
        _statusMessage.value = "Executing command..."

        val result = phoneController.execute(command)
        if (result.success) {
            voiceManager.playChime("done", _settings.value.soundChimesEnabled)
        }
        result.createdReminder?.let { item ->
            val updated = listOf(item) + _reminders.value
            _reminders.value = updated
            storage.saveReminders(updated)
        }
        result.createdNote?.let { item ->
            val updated = listOf(item) + _notes.value
            _notes.value = updated
            storage.saveNotes(updated)
        }

        val finalReply = if (!customReply.isNullOrBlank() && result.success) customReply else result.reply
        reply(
            text = finalReply,
            badge = result.badge,
            source = if (source == "gemini") "gemini" else "action",
            stateAfter = if (result.success) JarvisState.IDLE else JarvisState.ERROR
        )
    }

    private fun reply(
        text: String,
        badge: String? = null,
        source: String = "local",
        speak: Boolean = true,
        stateAfter: JarvisState = JarvisState.IDLE
    ) {
        appendMessage(
            ChatMessage(
                id = "a_${System.currentTimeMillis()}",
                text = text,
                isUser = false,
                actionBadge = badge,
                source = source
            )
        )
        _statusMessage.value = text.take(90)
        val s = _settings.value
        if (speak && s.autoSpeak) {
            _state.value = JarvisState.SPEAKING
            speakWithCurrentSettings(text)
        } else {
            _state.value = stateAfter
        }
    }

    fun speakWithCurrentSettings(text: String) {
        val s = _settings.value
        if (s.useGeminiNeuralTts && s.geminiApiKey.isNotBlank()) {
            viewModelScope.launch {
                val (wavBytes, usedTtsModel) = geminiClient.synthesizeSpeech(
                    text = text,
                    apiKey = s.geminiApiKey,
                    preferredTtsModel = s.geminiTtsModel,
                    voice = s.geminiNeuralVoice
                )
                if (wavBytes != null) {
                    if (!usedTtsModel.isNullOrBlank() && usedTtsModel != _settings.value.geminiTtsModel) {
                        updateSettings { it.copy(geminiTtsModel = usedTtsModel) }
                    }
                    val played = voiceManager.playAudioBytes(
                        wavBytes,
                        "Gemini Neural • ${s.geminiNeuralVoice.displayName}"
                    )
                    if (played) return@launch
                }
                // Graceful offline/error fallback to Android TTS
                voiceManager.speak(
                    text = text,
                    language = s.language,
                    rate = s.speechRate,
                    pitch = s.speechPitch,
                    preferredVoiceName = s.selectedVoiceName,
                    preferCuteFemale = s.voicePreset != VoicePreset.CLASSIC_JARVIS
                )
            }
            return
        }

        voiceManager.speak(
            text = text,
            language = s.language,
            rate = s.speechRate,
            pitch = s.speechPitch,
            preferredVoiceName = s.selectedVoiceName,
            preferCuteFemale = s.voicePreset != VoicePreset.CLASSIC_JARVIS
        )
    }

    fun previewVoice(sampleText: String? = null) {
        val s = _settings.value
        val msg = sampleText ?: "अरे वाह ${s.bossName}! मैं ${s.assistantName} हूँ। अब मेरी आवाज़ बिल्कुल असली, प्यारी और मीठी लग रही है ना?"
        speakWithCurrentSettings(msg)
    }

    private fun appendMessage(msg: ChatMessage) {
        val updated = (_messages.value + msg).takeLast(120)
        _messages.value = updated
        storage.saveHistory(updated)
    }

    fun clearHistory() {
        val fresh = listOf(welcomeMessage(_settings.value))
        _messages.value = fresh
        storage.saveHistory(fresh)
    }

    fun addManualReminder(title: String, delayMinutes: Int) {
        if (title.isBlank()) return
        val res = phoneController.scheduleReminder(title.trim(), delayMinutes)
        res.createdReminder?.let {
            val updated = listOf(it) + _reminders.value
            _reminders.value = updated
            storage.saveReminders(updated)
        }
    }

    fun toggleReminderDone(id: Int) {
        val updated = _reminders.value.map { if (it.id == id) it.copy(isDone = !it.isDone) else it }
        _reminders.value = updated
        storage.saveReminders(updated)
    }

    fun deleteReminder(id: Int) {
        val updated = _reminders.value.filterNot { it.id == id }
        _reminders.value = updated
        storage.saveReminders(updated)
    }

    fun addManualNote(title: String, content: String) {
        if (content.isBlank()) return
        val item = NoteItem(
            id = "note_${System.currentTimeMillis()}",
            title = title.trim().ifBlank { content.trim().take(32) },
            content = content.trim()
        )
        val updated = listOf(item) + _notes.value
        _notes.value = updated
        storage.saveNotes(updated)
    }

    fun deleteNote(id: String) {
        val updated = _notes.value.filterNot { it.id == id }
        _notes.value = updated
        storage.saveNotes(updated)
    }

    fun updateSettings(transform: (JarvisSettings) -> JarvisSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        storage.saveSettings(next)
        refreshDiagnostics()
    }

    fun saveBossPin(rawPin: String) {
        storage.setBossPin(rawPin)
        val updated = storage.loadSettings()
        _settings.value = updated
        refreshDiagnostics()
    }

    fun unlockWithPin(pin: String) {
        if (storage.verifyBossPin(pin)) {
            _isLocked.value = false
            _lockError.value = null
            _statusMessage.value = "Welcome back, ${_settings.value.bossName}."
        } else {
            _lockError.value = "Incorrect Boss PIN"
        }
    }

    private fun unlockWithVoice(spoken: String) {
        val phrase = _settings.value.voicePassphrase.lowercase().trim()
        if (phrase.isNotEmpty() && spoken.lowercase().contains(phrase)) {
            _isLocked.value = false
            _lockError.value = null
            speakWithCurrentSettings("आवाज़ पहचान ली! वापस स्वागत है ${_settings.value.bossName}।")
        } else {
            _lockError.value = "Passphrase mismatch: \"$spoken\""
        }
    }

    fun lockNow() {
        if (storage.hasBossPin()) {
            _isLocked.value = true
            _lockError.value = null
        }
    }

    fun setWakeWordService(enabled: Boolean) {
        val intent = Intent(appCtx, WakeWordService::class.java)
        if (enabled) {
            ContextCompat.startForegroundService(appCtx, intent)
        } else {
            appCtx.stopService(intent)
        }
        updateSettings { it.copy(wakeWordEnabled = enabled) }
    }

    fun setFloatingOrbService(enabled: Boolean) {
        val intent = Intent(appCtx, FloatingOrbService::class.java)
        if (enabled && Settings.canDrawOverlays(appCtx)) {
            ContextCompat.startForegroundService(appCtx, intent)
            updateSettings { it.copy(floatingOrbEnabled = true) }
        } else {
            appCtx.stopService(intent)
            updateSettings { it.copy(floatingOrbEnabled = false) }
        }
    }

    fun testGeminiConnection() {
        val s = _settings.value
        _geminiTestResult.value = "Detecting live models..."
        viewModelScope.launch {
            val (ok, msg, discovered) = geminiClient.testConnection(s.geminiApiKey, s.geminiModel)
            if (discovered != null && discovered.chatModels.isNotEmpty()) {
                _discoveredChatModels.value = discovered.chatModels
                val bestChat = if (s.geminiModel in discovered.chatModels) s.geminiModel else (discovered.bestChatModel ?: s.geminiModel)
                val bestTts = discovered.bestTtsModel ?: s.geminiTtsModel
                updateSettings { it.copy(geminiModel = bestChat, geminiTtsModel = bestTts) }
            }
            _geminiTestResult.value = if (ok) "OK: $msg" else "Error: $msg"
            refreshDiagnostics()
        }
    }

    fun refreshDiagnostics() {
        voiceManager.refreshAvailableVoices()
        viewModelScope.launch(Dispatchers.Default) {
            val hasMic = ContextCompat.checkSelfPermission(
                appCtx, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    appCtx, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else true
            val hasOverlay = Settings.canDrawOverlays(appCtx)
            val accessOn = JarvisAccessibilityService.isRunning
            val appCount = phoneController.getLaunchableApps().size
            val s = _settings.value
            val voskReady = voiceManager.offlineVosk.isReady.value
            val voiceCount = voiceManager.availableVoices.value.size

            val items = listOf(
                DiagnosticItem(
                    title = "Offline Vosk Hindi Neural STT",
                    detail = if (voskReady) "Bundled model loaded (100% offline Hindi ready)" else voiceManager.offlineVosk.status.value,
                    ok = voskReady
                ),
                DiagnosticItem(
                    title = "Cute Hindi Voice (TTS)",
                    detail = "Active: ${voiceManager.activeVoiceLabel.value} • $voiceCount Indian voices detected • Preset: ${s.voicePreset.displayName}",
                    ok = voiceManager.isTtsReady,
                    actionLabel = "Test",
                    actionKey = "test_voice"
                ),
                DiagnosticItem(
                    title = "Microphone Permission",
                    detail = if (hasMic) "Granted — Voice commands & offline wake ready" else "Needed for voice input & wake word",
                    ok = hasMic,
                    actionLabel = if (!hasMic) "Grant" else null,
                    actionKey = "mic"
                ),
                DiagnosticItem(
                    title = "Gemini AI Brain",
                    detail = if (s.geminiApiKey.isNotBlank()) "Key encrypted (Keystore AES-256) • ${s.geminiModel}" else "Add your free API key for smart AI replies",
                    ok = s.geminiApiKey.isNotBlank(),
                    actionLabel = "Test",
                    actionKey = "test_gemini"
                ),
                DiagnosticItem(
                    title = "Accessibility Automation",
                    detail = if (accessOn) "Active — Screenshot, Lock, Scroll, Tap & Read ready" else "Enable for full hands-free control",
                    ok = accessOn,
                    actionLabel = if (!accessOn) "Enable" else null,
                    actionKey = "accessibility"
                ),
                DiagnosticItem(
                    title = "Floating Orb Overlay",
                    detail = if (hasOverlay) "Allowed — Orb can float over any app" else "Enable Display Over Other Apps",
                    ok = hasOverlay,
                    actionLabel = if (!hasOverlay) "Allow" else null,
                    actionKey = "overlay"
                ),
                DiagnosticItem(
                    title = "Notifications & Offline Rules",
                    detail = "Alerts: ${if (hasNotif) "Allowed" else "Blocked"} • ${CommandEngine.SUPPORTED_COMMAND_COUNT} Hindi/English rules • $appCount apps indexed",
                    ok = hasNotif,
                    actionLabel = if (!hasNotif) "Grant" else null,
                    actionKey = "notif"
                )
            )
            withContext(Dispatchers.Main) {
                _diagnostics.value = items
            }
        }
    }

    override fun onCleared() {
        voiceManager.release()
        super.onCleared()
    }

    private fun welcomeMessage(s: JarvisSettings) = ChatMessage(
        id = "welcome",
        text = "नमस्ते ${s.bossName}! मैं ${s.assistantName} हूँ — अब 100% ऑफलाइन हिंदी मॉडल (Vosk) और प्यारी आवाज़ के साथ! माइक दबाकर बोलिए — 'यूट्यूब खोलो', 'टॉर्च चालू', या 'बैटरी कितनी है'!",
        isUser = false,
        actionBadge = "OFFLINE HI READY",
        source = "local"
    )
}
