package com.myjarvis.assistant

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.service.WakeWordService
import com.myjarvis.assistant.ui.screens.BossLockScreen
import com.myjarvis.assistant.ui.screens.CommandsScreen
import com.myjarvis.assistant.ui.screens.HudScreen
import com.myjarvis.assistant.ui.screens.NotesScreen
import com.myjarvis.assistant.ui.screens.SettingsScreen
import com.myjarvis.assistant.ui.theme.JarvisColors
import com.myjarvis.assistant.ui.theme.JarvisTheme

private data class NavTab(val label: String, val icon: ImageVector)

class MainActivity : ComponentActivity() {

    private val viewModel: JarvisViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleWakeIntent(intent)

        setContent {
            JarvisTheme {
                val settings by viewModel.settings.collectAsState()
                val state by viewModel.state.collectAsState()
                val statusMessage by viewModel.statusMessage.collectAsState()
                val messages by viewModel.messages.collectAsState()
                val reminders by viewModel.reminders.collectAsState()
                val notes by viewModel.notes.collectAsState()
                val diagnostics by viewModel.diagnostics.collectAsState()
                val geminiTestResult by viewModel.geminiTestResult.collectAsState()
                val discoveredChatModels by viewModel.discoveredChatModels.collectAsState()
                val isLocked by viewModel.isLocked.collectAsState()
                val lockError by viewModel.lockError.collectAsState()
                val rmsLevel by viewModel.voiceManager.rmsLevel.collectAsState()
                val partialText by viewModel.voiceManager.partialText.collectAsState()
                val availableVoices by viewModel.voiceManager.availableVoices.collectAsState()
                val activeVoiceLabel by viewModel.voiceManager.activeVoiceLabel.collectAsState()

                var selectedTab by remember { mutableIntStateOf(0) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    viewModel.refreshDiagnostics()
                }

                LaunchedEffect(Unit) {
                    val perms = buildList {
                        add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    permissionLauncher.launch(perms.toTypedArray())
                }

                if (isLocked) {
                    BossLockScreen(
                        assistantName = settings.assistantName,
                        bossName = settings.bossName,
                        errorText = lockError,
                        onUnlockPin = { viewModel.unlockWithPin(it) },
                        onVoiceUnlock = { viewModel.startVoiceListen() }
                    )
                } else {
                    val tabs = remember {
                        listOf(
                            NavTab("Jarvis", Icons.Default.Mic),
                            NavTab("Commands", Icons.Default.Bolt),
                            NavTab("Notes", Icons.Default.Notifications),
                            NavTab("Settings", Icons.Default.Settings)
                        )
                    }

                    Scaffold(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(JarvisColors.Background),
                        containerColor = JarvisColors.Background,
                        bottomBar = {
                            NavigationBar(
                                containerColor = JarvisColors.Surface,
                                contentColor = JarvisColors.Cyan
                            ) {
                                tabs.forEachIndexed { index, tab ->
                                    NavigationBarItem(
                                        selected = selectedTab == index,
                                        onClick = {
                                            selectedTab = index
                                            if (index == 3) viewModel.refreshDiagnostics()
                                        },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label, fontSize = 11.sp) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = JarvisColors.Cyan,
                                            selectedTextColor = JarvisColors.Cyan,
                                            unselectedIconColor = JarvisColors.TextMuted,
                                            unselectedTextColor = JarvisColors.TextMuted,
                                            indicatorColor = JarvisColors.CyanDim
                                        )
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (selectedTab) {
                                0 -> HudScreen(
                                    settings = settings,
                                    state = state,
                                    statusMessage = statusMessage,
                                    partialText = partialText,
                                    rmsLevel = rmsLevel,
                                    messages = messages,
                                    canLock = settings.bossPin.isNotBlank(),
                                    onOrbClick = { viewModel.startVoiceListen() },
                                    onSubmitCommand = { viewModel.submitCommand(it) },
                                    onStopClick = { viewModel.stopVoiceOrSpeech() },
                                    onLockClick = { viewModel.lockNow() }
                                )

                                1 -> CommandsScreen(
                                    messages = messages,
                                    onRunCommand = { cmd ->
                                        selectedTab = 0
                                        viewModel.submitCommand(cmd)
                                    },
                                    onClearHistory = { viewModel.clearHistory() }
                                )

                                2 -> NotesScreen(
                                    reminders = reminders,
                                    notes = notes,
                                    onAddReminder = { title, mins -> viewModel.addManualReminder(title, mins) },
                                    onToggleReminder = { viewModel.toggleReminderDone(it) },
                                    onDeleteReminder = { viewModel.deleteReminder(it) },
                                    onAddNote = { title, body -> viewModel.addManualNote(title, body) },
                                    onDeleteNote = { viewModel.deleteNote(it) }
                                )

                                3 -> SettingsScreen(
                                    settings = settings,
                                    diagnostics = diagnostics,
                                    geminiTestResult = geminiTestResult,
                                    discoveredModels = discoveredChatModels,
                                    availableVoices = availableVoices,
                                    activeVoiceLabel = activeVoiceLabel,
                                    onUpdateSettings = { viewModel.updateSettings(it) },
                                    onSavePin = { viewModel.saveBossPin(it) },
                                    onTestGemini = { viewModel.testGeminiConnection() },
                                    onTestVoice = { viewModel.previewVoice() },
                                    onToggleWakeWord = { enabled ->
                                        if (enabled) {
                                            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                        }
                                        viewModel.setWakeWordService(enabled)
                                    },
                                    onToggleFloatingOrb = { enabled ->
                                        if (enabled && !Settings.canDrawOverlays(this@MainActivity)) {
                                            openOverlaySettings()
                                        } else {
                                            viewModel.setFloatingOrbService(enabled)
                                        }
                                    },
                                    onRefreshDiagnostics = { viewModel.refreshDiagnostics() },
                                    onDiagnosticAction = { key ->
                                        when (key) {
                                            "mic" -> permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                            "notif" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                                            }
                                            "accessibility" -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                            "overlay" -> openOverlaySettings()
                                            "test_gemini" -> viewModel.testGeminiConnection()
                                            "test_voice" -> viewModel.previewVoice()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleWakeIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDiagnostics()
    }

    private fun handleWakeIntent(intent: Intent?) {
        if (intent == null) return
        val trailing = intent.getStringExtra(WakeWordService.EXTRA_WAKE_COMMAND)
        val woke = intent.getBooleanExtra(WakeWordService.EXTRA_WAKE_TRIGGERED, false)
        if (!trailing.isNullOrBlank()) {
            viewModel.submitCommand(trailing)
            intent.removeExtra(WakeWordService.EXTRA_WAKE_COMMAND)
        } else if (woke) {
            viewModel.startVoiceListen()
            intent.removeExtra(WakeWordService.EXTRA_WAKE_TRIGGERED)
        }
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        runCatching { startActivity(intent) }
    }
}
