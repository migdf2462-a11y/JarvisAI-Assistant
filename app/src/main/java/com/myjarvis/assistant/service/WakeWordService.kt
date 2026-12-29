package com.myjarvis.assistant.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.myjarvis.assistant.MainActivity
import com.myjarvis.assistant.R
import com.myjarvis.assistant.core.OfflineVoskManager
import com.myjarvis.assistant.data.JarvisStorage

/**
 * 100% Offline Background Wake Word Listener powered by the bundled Vosk Hindi neural model.
 * Zero Google SpeechRecognizer beeps and works with no internet connection.
 */
class WakeWordService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var voskManager: OfflineVoskManager? = null
    private var isActive = false
    private lateinit var storage: JarvisStorage

    override fun onCreate() {
        super.onCreate()
        storage = JarvisStorage(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (!isActive) {
            isActive = true
            isRunning = true
            initOfflineWakeListener()
        }
        return START_STICKY
    }

    private fun initOfflineWakeListener() {
        voskManager = OfflineVoskManager(
            context = this,
            onResult = { heard -> checkWakeWord(heard) },
            onPartial = { partial -> checkWakeWord(partial) },
            onError = { scheduleRestart(1800L) },
            onListeningChanged = { listening ->
                if (!listening && isActive) {
                    scheduleRestart(900L)
                }
            }
        ).also { mgr ->
            mgr.ensureInitialized {
                if (isActive) mgr.startListening()
            }
        }
    }

    private fun checkWakeWord(rawText: String) {
        if (!isActive || rawText.isBlank()) return
        val heard = rawText.lowercase()
        val customWake = storage.loadSettings().wakeWord.lowercase().ifBlank { "jarvis" }
        val wakeCandidates = listOf(customWake, "jarvis", "जार्विस", "जारविस", "हे जार्विस")
        val matched = wakeCandidates.firstOrNull { heard.contains(it) } ?: return

        val trailing = heard.substringAfter(matched).trim()
        handler.removeCallbacksAndMessages(null)
        voskManager?.stopListening()

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_WAKE_TRIGGERED, true)
            if (trailing.length > 2) {
                putExtra(EXTRA_WAKE_COMMAND, trailing)
            }
        }
        startActivity(launchIntent)
        // Pause briefly while the main HUD handles the voice command
        scheduleRestart(6500L)
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!isActive) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            if (isActive) voskManager?.startListening()
        }, delayMs)
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.wake_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Offline neural wake word detection"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openPi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this, 1,
            Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val wake = storage.loadSettings().wakeWord.replaceFirstChar { it.uppercase() }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Jarvis Offline Wake Active")
            .setContentText("Say \"$wake\" or \"जार्विस\" anytime (no internet needed)")
            .setContentIntent(openPi)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPi)
            .build()
    }

    override fun onDestroy() {
        isActive = false
        isRunning = false
        handler.removeCallbacksAndMessages(null)
        voskManager?.release()
        voskManager = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "jarvis_wake_channel"
        const val NOTIFICATION_ID = 4101
        const val ACTION_STOP = "com.myjarvis.assistant.STOP_WAKE"
        const val EXTRA_WAKE_TRIGGERED = "extra_wake_triggered"
        const val EXTRA_WAKE_COMMAND = "extra_wake_command"

        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
