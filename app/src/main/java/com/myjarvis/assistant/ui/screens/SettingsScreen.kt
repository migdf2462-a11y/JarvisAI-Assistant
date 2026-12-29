package com.myjarvis.assistant.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.data.AssistantLanguage
import com.myjarvis.assistant.data.DiagnosticItem
import com.myjarvis.assistant.data.GeminiNeuralVoice
import com.myjarvis.assistant.data.JarvisSettings
import com.myjarvis.assistant.data.SttEngineMode
import com.myjarvis.assistant.data.VoiceInfo
import com.myjarvis.assistant.data.VoicePreset
import com.myjarvis.assistant.ui.theme.JarvisColors

@Composable
fun SettingsScreen(
    settings: JarvisSettings,
    diagnostics: List<DiagnosticItem>,
    geminiTestResult: String?,
    discoveredModels: List<String>,
    availableVoices: List<VoiceInfo>,
    activeVoiceLabel: String,
    onUpdateSettings: ((JarvisSettings) -> JarvisSettings) -> Unit,
    onSavePin: (String) -> Unit,
    onTestGemini: () -> Unit,
    onTestVoice: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleFloatingOrb: (Boolean) -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onDiagnosticAction: (String) -> Unit
) {
    var apiKeyDraft by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var assistantNameDraft by remember(settings.assistantName) { mutableStateOf(settings.assistantName) }
    var bossNameDraft by remember(settings.bossName) { mutableStateOf(settings.bossName) }
    var wakeWordDraft by remember(settings.wakeWord) { mutableStateOf(settings.wakeWord) }
    var pinDraft by remember { mutableStateOf("") }
    var voicePassDraft by remember(settings.voicePassphrase) { mutableStateOf(settings.voicePassphrase) }

    val models = remember(discoveredModels) {
        discoveredModels.ifEmpty {
            listOf("gemini-flash-latest", "gemini-3.5-flash-lite", "gemini-3.6-flash", "gemini-3.8-flash")
        }.take(4)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.Background)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "SYSTEM CONFIG v3.0",
                    color = JarvisColors.Cyan,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                )
                Text(
                    text = "Live Gemini 3.x Auto-Detect + Studio Cute Neural Voice + Offline Vosk HI",
                    color = JarvisColors.TextMuted,
                    fontSize = 11.sp
                )
            }
        }

        // 1. Offline Speech & Cute Hindi Voice
        item {
            HudCard(title = "OFFLINE VOSK & PYARI HINDI VOICE") {
                Text("Speech Recognition Engine", color = JarvisColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SttEngineMode.entries.forEach { mode ->
                        val active = settings.sttEngine == mode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) JarvisColors.CyanDim else JarvisColors.Background,
                            border = BorderStroke(1.dp, if (active) JarvisColors.Cyan else JarvisColors.Border),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onUpdateSettings { it.copy(sttEngine = mode) } }
                        ) {
                            Text(
                                text = mode.displayName,
                                color = if (active) JarvisColors.Cyan else JarvisColors.TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                SettingToggle(
                    "Real Cute AI Voice (Gemini Neural)",
                    "Studio-quality sweet Hindi girl voice using your API key",
                    settings.useGeminiNeuralTts
                ) { v ->
                    onUpdateSettings { it.copy(useGeminiNeuralTts = v) }
                }
                if (settings.useGeminiNeuralTts) {
                    Spacer(Modifier.height(4.dp))
                    Text("Neural Voice Character (tap to test)", color = JarvisColors.TextSecondary, fontSize = 10.sp)
                    Spacer(Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GeminiNeuralVoice.entries.chunked(3).forEach { rowVoices ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowVoices.forEach { nv ->
                                    val active = settings.geminiNeuralVoice == nv
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (active) JarvisColors.CyanDim else JarvisColors.Background,
                                        border = BorderStroke(1.dp, if (active) JarvisColors.Cyan else JarvisColors.Border),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                onUpdateSettings { it.copy(geminiNeuralVoice = nv) }
                                                onTestVoice()
                                            }
                                    ) {
                                        Text(
                                            text = nv.displayName,
                                            color = if (active) JarvisColors.Cyan else JarvisColors.TextSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "TTS Model: ${settings.geminiTtsModel}",
                        color = JarvisColors.TextMuted,
                        fontSize = 9.sp
                    )
                }

                Spacer(Modifier.height(10.dp))
                Text("Offline Android Voice Preset (fallback)", color = JarvisColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(VoicePreset.CUTE_HINDI, VoicePreset.SOFT_WARM, VoicePreset.CLASSIC_JARVIS).forEach { preset ->
                        val active = settings.voicePreset == preset
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) JarvisColors.CyanDim else JarvisColors.Background,
                            border = BorderStroke(1.dp, if (active) JarvisColors.Cyan else JarvisColors.Border),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    onUpdateSettings {
                                        it.copy(
                                            voicePreset = preset,
                                            speechRate = preset.rate,
                                            speechPitch = preset.pitch,
                                            selectedVoiceName = ""
                                        )
                                    }
                                }
                        ) {
                            Text(
                                text = preset.displayName,
                                color = if (active) JarvisColors.Cyan else JarvisColors.TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Active Voice: $activeVoiceLabel",
                    color = JarvisColors.Emerald,
                    fontSize = 11.sp
                )

                if (availableVoices.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Installed Hindi / Indian Voices (tap to pick)", color = JarvisColors.TextSecondary, fontSize = 10.sp)
                    Spacer(Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        availableVoices.take(6).forEach { v ->
                            val selected = settings.selectedVoiceName == v.name
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) JarvisColors.CyanDim else JarvisColors.Background,
                                border = BorderStroke(1.dp, if (selected) JarvisColors.Cyan else JarvisColors.Border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onUpdateSettings { it.copy(selectedVoiceName = v.name) }
                                        onTestVoice()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = v.label,
                                        color = if (selected) JarvisColors.Cyan else JarvisColors.TextPrimary,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = if (v.isFemaleHint) "SWEET" else if (v.isOffline) "OFFLINE" else "HD",
                                        color = if (v.isFemaleHint) JarvisColors.Violet else JarvisColors.TextMuted,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Speech Rate: ${"%.2f".format(settings.speechRate)}x", color = JarvisColors.TextSecondary, fontSize = 11.sp)
                Slider(
                    value = settings.speechRate,
                    onValueChange = { r -> onUpdateSettings { it.copy(speechRate = r, voicePreset = VoicePreset.CUSTOM) } },
                    valueRange = 0.7f..1.4f,
                    colors = SliderDefaults.colors(thumbColor = JarvisColors.Cyan, activeTrackColor = JarvisColors.Cyan)
                )
                Text("Voice Sweetness / Pitch: ${"%.2f".format(settings.speechPitch)}", color = JarvisColors.TextSecondary, fontSize = 11.sp)
                Slider(
                    value = settings.speechPitch,
                    onValueChange = { p -> onUpdateSettings { it.copy(speechPitch = p, voicePreset = VoicePreset.CUSTOM) } },
                    valueRange = 0.75f..1.4f,
                    colors = SliderDefaults.colors(thumbColor = JarvisColors.Cyan, activeTrackColor = JarvisColors.Cyan)
                )

                SettingToggle("Auto-Speak Replies (TTS)", "Read replies aloud in selected Hindi voice", settings.autoSpeak) { v ->
                    onUpdateSettings { it.copy(autoSpeak = v) }
                }
                SettingToggle("Cute Sound Chimes", "Play soft boot, listen & confirm chimes", settings.soundChimesEnabled) { v ->
                    onUpdateSettings { it.copy(soundChimesEnabled = v) }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onTestVoice,
                    border = BorderStroke(1.dp, JarvisColors.Cyan),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Test Pyari Hindi Voice", color = JarvisColors.Cyan) }
            }
        }

        // 2. Gemini AI Brain
        item {
            HudCard(title = "GEMINI AI BRAIN") {
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text("Your Gemini API Key") },
                    placeholder = { Text("AIza...") },
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle key visibility",
                                tint = JarvisColors.TextSecondary
                            )
                        }
                    },
                    colors = hudFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text("Live Model (auto-updated when you test your key)", color = JarvisColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    models.chunked(2).forEach { rowModels ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowModels.forEach { m ->
                                val active = settings.geminiModel == m
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) JarvisColors.CyanDim else JarvisColors.Background,
                                    border = BorderStroke(1.dp, if (active) JarvisColors.Cyan else JarvisColors.Border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onUpdateSettings { it.copy(geminiModel = m) } }
                                ) {
                                    Text(
                                        text = m.removePrefix("gemini-"),
                                        color = if (active) JarvisColors.Cyan else JarvisColors.TextSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onUpdateSettings { it.copy(geminiApiKey = apiKeyDraft.trim()) }
                            onTestGemini()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Cyan, contentColor = Color(0xFF001A22)),
                        modifier = Modifier.weight(1f)
                    ) { Text("Save & Detect", fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = {
                            onUpdateSettings { it.copy(geminiApiKey = apiKeyDraft.trim()) }
                            onTestGemini()
                        },
                        border = BorderStroke(1.dp, JarvisColors.Cyan),
                        modifier = Modifier.weight(1f)
                    ) { Text("Test AI", color = JarvisColors.Cyan, fontSize = 12.sp) }
                }
                if (!geminiTestResult.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = geminiTestResult,
                        color = if (geminiTestResult.startsWith("OK")) JarvisColors.Emerald else JarvisColors.Coral,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // 3. Persona & Language
        item {
            HudCard(title = "PERSONA & LANGUAGE") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = assistantNameDraft,
                        onValueChange = { assistantNameDraft = it },
                        label = { Text("Assistant Name") },
                        singleLine = true,
                        colors = hudFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = bossNameDraft,
                        onValueChange = { bossNameDraft = it },
                        label = { Text("Boss Name") },
                        singleLine = true,
                        colors = hudFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = wakeWordDraft,
                    onValueChange = { wakeWordDraft = it },
                    label = { Text("Wake Word (e.g. jarvis, जार्विस)") },
                    singleLine = true,
                    colors = hudFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        onUpdateSettings {
                            it.copy(
                                assistantName = assistantNameDraft.trim().ifBlank { "Jarvis" },
                                bossName = bossNameDraft.trim().ifBlank { "Boss" },
                                wakeWord = wakeWordDraft.trim().lowercase().ifBlank { "jarvis" }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.CyanDim, contentColor = JarvisColors.Cyan),
                    border = BorderStroke(1.dp, JarvisColors.Cyan),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Persona") }

                Spacer(Modifier.height(10.dp))
                Text("Language Mode", color = JarvisColors.TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistantLanguage.entries.forEach { lang ->
                        val active = settings.language == lang
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) JarvisColors.CyanDim else JarvisColors.Background,
                            border = BorderStroke(1.dp, if (active) JarvisColors.Cyan else JarvisColors.Border),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onUpdateSettings { it.copy(language = lang) } }
                        ) {
                            Text(
                                text = lang.displayName,
                                color = if (active) JarvisColors.Cyan else JarvisColors.TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4. Hands-Free Services
        item {
            HudCard(title = "HANDS-FREE & AUTOMATION") {
                SettingToggle(
                    title = "Offline Wake Word Listener",
                    subtitle = "Vosk Hindi background detection (\"${settings.wakeWord}\" / \"जार्विस\")",
                    checked = settings.wakeWordEnabled,
                    onCheckedChange = onToggleWakeWord
                )
                SettingToggle(
                    title = "Floating Jarvis Orb Overlay",
                    subtitle = "Draggable glowing orb over any app",
                    checked = settings.floatingOrbEnabled,
                    onCheckedChange = onToggleFloatingOrb
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onDiagnosticAction("accessibility") },
                        border = BorderStroke(1.dp, JarvisColors.BorderGlow),
                        modifier = Modifier.weight(1f)
                    ) { Text("Accessibility", color = JarvisColors.CyanSoft, fontSize = 11.sp) }
                    OutlinedButton(
                        onClick = { onDiagnosticAction("overlay") },
                        border = BorderStroke(1.dp, JarvisColors.BorderGlow),
                        modifier = Modifier.weight(1f)
                    ) { Text("Overlay Perm", color = JarvisColors.CyanSoft, fontSize = 11.sp) }
                }
            }
        }

        // 5. Boss Lock Guardian
        item {
            HudCard(title = "BOSS LOCK GUARDIAN") {
                SettingToggle(
                    title = "Enable Boss Lock on App Open",
                    subtitle = "Protect Jarvis with PIN + secret voice phrase",
                    checked = settings.bossLockEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(bossLockEnabled = v) } }
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pinDraft,
                        onValueChange = { pinDraft = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("New PIN (4-6 digits)") },
                        singleLine = true,
                        colors = hudFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (pinDraft.length >= 4) {
                                onSavePin(pinDraft)
                                pinDraft = ""
                            }
                        },
                        enabled = pinDraft.length >= 4,
                        colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Cyan, contentColor = Color(0xFF001A22)),
                        modifier = Modifier.align(Alignment.CenterVertically)
                    ) { Text("Set PIN") }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = voicePassDraft,
                    onValueChange = { voicePassDraft = it },
                    label = { Text("Secret Voice Passphrase") },
                    singleLine = true,
                    colors = hudFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { onUpdateSettings { it.copy(voicePassphrase = voicePassDraft.trim().lowercase()) } },
                    border = BorderStroke(1.dp, JarvisColors.BorderGlow),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Voice Passphrase", color = JarvisColors.CyanSoft, fontSize = 12.sp) }
            }
        }

        // 6. Self-Diagnostics
        item {
            HudCard(
                title = "SELF-DIAGNOSTICS",
                trailing = {
                    IconButton(onClick = onRefreshDiagnostics, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = JarvisColors.Cyan)
                    }
                }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    diagnostics.forEach { d ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = JarvisColors.Background,
                            border = BorderStroke(1.dp, if (d.ok) JarvisColors.Emerald.copy(alpha = 0.35f) else JarvisColors.Amber.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (d.ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (d.ok) JarvisColors.Emerald else JarvisColors.Amber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.size(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(d.title, color = JarvisColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(d.detail, color = JarvisColors.TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                                }
                                if (d.actionLabel != null && d.actionKey != null) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = JarvisColors.CyanDim,
                                        border = BorderStroke(1.dp, JarvisColors.Cyan),
                                        modifier = Modifier.clickable { onDiagnosticAction(d.actionKey) }
                                    ) {
                                        Text(
                                            text = d.actionLabel,
                                            color = JarvisColors.Cyan,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudCard(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = JarvisColors.Surface,
        border = BorderStroke(1.dp, JarvisColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = JarvisColors.CyanSoft,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                )
                trailing?.invoke()
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = JarvisColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = JarvisColors.TextMuted, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF001A22),
                checkedTrackColor = JarvisColors.Cyan,
                uncheckedThumbColor = JarvisColors.TextMuted,
                uncheckedTrackColor = JarvisColors.Background
            )
        )
    }
}
