package com.myjarvis.assistant.core

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.data.NoteItem
import com.myjarvis.assistant.data.ParsedCommand
import com.myjarvis.assistant.data.ReminderItem
import com.myjarvis.assistant.service.JarvisAccessibilityService
import com.myjarvis.assistant.service.ReminderReceiver
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class CommandExecutionResult(
    val reply: String,
    val badge: String? = null,
    val success: Boolean = true,
    val createdReminder: ReminderItem? = null,
    val createdNote: NoteItem? = null
)

class PhoneController(private val context: Context) {

    private var torchEnabled = false

    fun getLaunchableApps(): List<Pair<String, String>> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolved.map {
            it.loadLabel(pm).toString() to it.activityInfo.packageName
        }.distinctBy { it.second }.sortedBy { it.first.lowercase() }
    }

    fun execute(command: ParsedCommand): CommandExecutionResult {
        return when (command) {
            is ParsedCommand.OpenApp -> openApp(command.appQuery)
            is ParsedCommand.Call -> makeCall(command.target)
            is ParsedCommand.SendWhatsApp -> sendWhatsApp(command.phoneOrName, command.message)
            is ParsedCommand.SendSms -> sendSms(command.target, command.message)
            is ParsedCommand.Flashlight -> setFlashlight(command.on)
            is ParsedCommand.Volume -> controlVolume(command.action, command.percent)
            is ParsedCommand.OpenSettingsPanel -> openSettingsPanel(command.panel)
            is ParsedCommand.SearchWeb -> searchWeb(command.query)
            is ParsedCommand.SearchYouTube -> searchYouTube(command.query)
            is ParsedCommand.SetTimer -> setTimer(command.seconds, command.label)
            is ParsedCommand.SetAlarm -> setAlarm(command.hour, command.minute, command.label)
            is ParsedCommand.CreateReminder -> scheduleReminder(command.title, command.delayMinutes)
            is ParsedCommand.CreateNote -> {
                val note = NoteItem(
                    id = "note_${System.currentTimeMillis()}",
                    title = command.text.take(36),
                    content = command.text
                )
                CommandExecutionResult(
                    reply = "Note save kar diya Boss: \"${command.text}\"",
                    badge = "NOTE SAVED",
                    createdNote = note
                )
            }
            is ParsedCommand.OpenUrl -> openUrl(command.url)
            is ParsedCommand.AccessibilityAction -> performAccessibility(command.action, command.argument)
            ParsedCommand.BatteryStatus -> getBatteryStatus()
            ParsedCommand.TimeAndDate -> getTimeAndDate()
            ParsedCommand.DeviceStatus -> getDeviceStatus()
            ParsedCommand.StopSpeaking -> CommandExecutionResult("Theek hai Boss, chup hoon.", "MUTED")
            ParsedCommand.ShowHelp -> CommandExecutionResult(
                reply = "Main ye kar sakta hoon: apps kholna ('Open YouTube'), call/SMS/WhatsApp, flashlight on/off, volume set karna, alarm/timer, reminders & notes, Google/YouTube search, battery/time/status, aur Accessibility ke saath screenshot, lock screen, scroll, home, back, tap text, ya screen read karna.",
                badge = "HELP"
            )
            is ParsedCommand.LocalReply -> CommandExecutionResult(command.reply)
            is ParsedCommand.Unknown -> CommandExecutionResult(
                reply = "Command samajh nahi aaya. Gemini API key add karein smart AI chat ke liye.",
                success = false
            )
        }
    }

    private fun openApp(query: String): CommandExecutionResult {
        val clean = query.lowercase().trim()
        val aliases = mapOf(
            "insta" to "instagram",
            "yt" to "youtube",
            "wa" to "whatsapp",
            "wp" to "whatsapp",
            "fb" to "facebook",
            "tg" to "telegram",
            "cam" to "camera",
            "calc" to "calculator",
            "settings" to "settings",
            "setting" to "settings",
            "playstore" to "play store",
            "maps" to "maps",
            "gmap" to "maps",
            "mail" to "gmail",
            "browser" to "chrome",
            "music" to "music"
        )
        val normalized = aliases[clean] ?: clean

        if (normalized == "settings") {
            return launchIntent(Intent(Settings.ACTION_SETTINGS), "Settings open kar di Boss.", "APP OPEN")
        }

        val apps = getLaunchableApps()
        val exact = apps.firstOrNull { it.first.lowercase() == normalized }
        val startsWith = apps.firstOrNull { it.first.lowercase().startsWith(normalized) }
        val contains = apps.firstOrNull {
            it.first.lowercase().contains(normalized) || it.second.lowercase().contains(normalized.replace(" ", ""))
        }
        val match = exact ?: startsWith ?: contains

        if (match != null) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(match.second)
            if (launchIntent != null) {
                return launchIntent(launchIntent, "${match.first} open kar raha hoon Boss.", "OPEN: ${match.first.uppercase()}")
            }
        }
        return CommandExecutionResult(
            reply = "Sorry Boss, \"$query\" app phone me nahi mila.",
            badge = "NOT FOUND",
            success = false
        )
    }

    private fun makeCall(target: String): CommandExecutionResult {
        val digits = target.filter { it.isDigit() || it == '+' }
        val number = if (digits.length >= 6) digits else findContactNumber(target)

        if (number.isNullOrBlank()) {
            return CommandExecutionResult(
                reply = "\"$target\" ka number nahi mila Boss. Number bolein ya Contacts permission allow karein.",
                badge = "CALL FAILED",
                success = false
            )
        }

        val hasCallPerm = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:$number"))
        return launchIntent(
            intent,
            if (hasCallPerm) "$target ($number) ko call laga raha hoon Boss." else "Dialer me $target ($number) khol diya Boss.",
            if (hasCallPerm) "CALLING" else "DIALER"
        )
    }

    private fun findContactNumber(nameQuery: String): String? {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return null

        return runCatching {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(
                uri,
                projection,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$nameQuery%"),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(1)?.replace(Regex("[^+\\d]"), "")
                } else null
            }
        }.getOrNull()
    }

    private fun sendWhatsApp(phoneOrName: String, message: String): CommandExecutionResult {
        val digits = phoneOrName.filter { it.isDigit() }
        val number = if (digits.length >= 8) digits else findContactNumber(phoneOrName)?.filter { it.isDigit() }
        val encodedMsg = URLEncoder.encode(message, "UTF-8")

        val url = if (!number.isNullOrBlank()) {
            val finalNum = if (number.length == 10) "91$number" else number
            "https://wa.me/$finalNum?text=$encodedMsg"
        } else {
            "https://api.whatsapp.com/send?text=$encodedMsg"
        }

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage("com.whatsapp")
        }
        return if (intent.resolveActivity(context.packageManager) != null) {
            launchIntent(intent, "WhatsApp chat ready kar di Boss! Tap karke send kar dein.", "WHATSAPP")
        } else {
            launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "WhatsApp link browser me khol diya Boss.", "WHATSAPP")
        }
    }

    private fun sendSms(target: String, message: String): CommandExecutionResult {
        val digits = target.filter { it.isDigit() || it == '+' }
        val number = if (digits.length >= 5) digits else findContactNumber(target).orEmpty()
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
            putExtra("sms_body", message)
        }
        return launchIntent(intent, "SMS ready kar diya Boss.", "SMS")
    }

    private fun setFlashlight(on: Boolean): CommandExecutionResult {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return CommandExecutionResult("Is device me flashlight available nahi hai.", "NO FLASH", false)
            cm.setTorchMode(cameraId, on)
            torchEnabled = on
            CommandExecutionResult(
                reply = if (on) "Flashlight ON kar di Boss!" else "Flashlight OFF kar di Boss!",
                badge = if (on) "TORCH ON" else "TORCH OFF"
            )
        }.getOrElse {
            CommandExecutionResult("Flashlight control nahi ho paya: ${it.message}", "ERROR", false)
        }
    }

    private fun controlVolume(action: String, percent: Int?): CommandExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val stream = AudioManager.STREAM_MUSIC
        val max = am.getStreamMaxVolume(stream)
        return runCatching {
            when (action) {
                "set" -> {
                    val target = (((percent ?: 50).coerceIn(0, 100) / 100f) * max).roundToInt()
                    am.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
                    CommandExecutionResult("Volume ${percent ?: 50}% kar diya Boss.", "VOL ${percent ?: 50}%")
                }
                "max" -> {
                    am.setStreamVolume(stream, max, AudioManager.FLAG_SHOW_UI)
                    CommandExecutionResult("Volume full kar diya Boss!", "VOL 100%")
                }
                "mute" -> {
                    am.setStreamVolume(stream, 0, AudioManager.FLAG_SHOW_UI)
                    CommandExecutionResult("Media volume mute kar diya Boss.", "MUTED")
                }
                "unmute" -> {
                    val mid = (max * 0.6f).roundToInt()
                    am.setStreamVolume(stream, mid, AudioManager.FLAG_SHOW_UI)
                    CommandExecutionResult("Volume normal (60%) kar diya Boss.", "UNMUTED")
                }
                "down" -> {
                    am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    val cur = (am.getStreamVolume(stream) * 100 / max.coerceAtLeast(1))
                    CommandExecutionResult("Volume kam kar diya ($cur%).", "VOL DOWN")
                }
                else -> {
                    am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    val cur = (am.getStreamVolume(stream) * 100 / max.coerceAtLeast(1))
                    CommandExecutionResult("Volume badha diya ($cur%).", "VOL UP")
                }
            }
        }.getOrElse {
            CommandExecutionResult("Volume change nahi ho paya Boss.", "ERROR", false)
        }
    }

    private fun openSettingsPanel(panel: String): CommandExecutionResult {
        val action = when (panel) {
            "wifi" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "data" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIRELESS_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return launchIntent(Intent(action), "${panel.uppercase()} settings open kar di Boss.", panel.uppercase())
    }

    private fun searchWeb(query: String): CommandExecutionResult {
        val url = "https://www.google.com/search?q=${URLEncoder.encode(query, "UTF-8")}"
        return launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Google pe \"$query\" search kar raha hoon Boss.", "WEB SEARCH")
    }

    private fun searchYouTube(query: String): CommandExecutionResult {
        val url = "https://www.youtube.com/results?search_query=${URLEncoder.encode(query, "UTF-8")}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage("com.google.android.youtube")
        }
        return if (intent.resolveActivity(context.packageManager) != null) {
            launchIntent(intent, "YouTube par \"$query\" chala raha hoon Boss.", "YOUTUBE")
        } else {
            launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "YouTube par \"$query\" search kar raha hoon Boss.", "YOUTUBE")
        }
    }

    private fun setTimer(seconds: Int, label: String): CommandExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        val pretty = if (seconds >= 60) "${seconds / 60} min" else "$seconds sec"
        return launchIntent(intent, "$pretty ka timer set kar diya Boss!", "TIMER $pretty")
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): CommandExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        val formatted = String.format(Locale.US, "%02d:%02d", hour, minute)
        return launchIntent(intent, "$formatted ka alarm set kar diya Boss!", "ALARM $formatted")
    }

    fun scheduleReminder(title: String, delayMinutes: Int): CommandExecutionResult {
        val triggerAt = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1) * 60_000L
        val id = (System.currentTimeMillis() % 1_000_000).toInt()
        val item = ReminderItem(id = id, title = title, triggerAtMillis = triggerAt)
        scheduleReminderAlarm(item)
        return CommandExecutionResult(
            reply = "Done Boss! $delayMinutes minute baad \"$title\" ka reminder set kar diya.",
            badge = "REMINDER",
            createdReminder = item
        )
    }

    fun scheduleReminderAlarm(item: ReminderItem) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("reminder_id", item.id)
            putExtra("reminder_title", item.title)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            item.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAtMillis, pi)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAtMillis, pi)
            }
        }.onFailure {
            alarmManager.set(AlarmManager.RTC_WAKEUP, item.triggerAtMillis, pi)
        }
    }

    private fun openUrl(url: String): CommandExecutionResult {
        return launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Website open kar raha hoon Boss.", "BROWSER")
    }

    private fun performAccessibility(action: String, argument: String?): CommandExecutionResult {
        val service = JarvisAccessibilityService.instance
            ?: return CommandExecutionResult(
                reply = "Boss, ye action ke liye Settings me 'Jarvis Accessibility Service' ON kar dein.",
                badge = "ACCESSIBILITY OFF",
                success = false
            )

        return when (action) {
            "home" -> {
                service.goHome()
                CommandExecutionResult("Home screen pe aa gaye Boss.", "HOME")
            }
            "back" -> {
                service.goBack()
                CommandExecutionResult("Back kar diya Boss.", "BACK")
            }
            "recents" -> {
                service.openRecents()
                CommandExecutionResult("Recent apps open kar diye Boss.", "RECENTS")
            }
            "notifications" -> {
                service.openNotifications()
                CommandExecutionResult("Notifications panel khol diya Boss.", "NOTIFICATIONS")
            }
            "quick_settings" -> {
                service.openQuickSettings()
                CommandExecutionResult("Quick settings panel khol diya Boss.", "QUICK SETTINGS")
            }
            "screenshot" -> {
                val ok = service.takeScreenshotNow()
                CommandExecutionResult(
                    if (ok) "Screenshot le liya Boss!" else "Screenshot Android 9+ me support hota hai.",
                    if (ok) "SCREENSHOT" else "UNSUPPORTED",
                    ok
                )
            }
            "lock_screen" -> {
                val ok = service.lockScreenNow()
                CommandExecutionResult(
                    if (ok) "Phone lock kar diya Boss." else "Lock screen Android 9+ me support hota hai.",
                    if (ok) "LOCKED" else "UNSUPPORTED",
                    ok
                )
            }
            "scroll_down" -> {
                service.scrollScreen(down = true)
                CommandExecutionResult("Neeche scroll kar diya Boss.", "SCROLL DOWN")
            }
            "scroll_up" -> {
                service.scrollScreen(down = false)
                CommandExecutionResult("Upar scroll kar diya Boss.", "SCROLL UP")
            }
            "read_screen" -> {
                val text = service.readVisibleText()
                if (text.isBlank()) {
                    CommandExecutionResult("Screen par padhne layak text nahi mila Boss.", "SCREEN READ", false)
                } else {
                    CommandExecutionResult("Screen par ye dikh raha hai: ${text.take(360)}", "SCREEN READ")
                }
            }
            "tap_text" -> {
                val target = argument.orEmpty()
                val ok = service.tapNodeByText(target)
                CommandExecutionResult(
                    if (ok) "\"$target\" par tap kar diya Boss." else "Screen par \"$target\" button nahi mila.",
                    if (ok) "TAPPED" else "NOT FOUND",
                    ok
                )
            }
            else -> CommandExecutionResult("Ye accessibility action supported nahi hai.", "ERROR", false)
        }
    }

    private fun getBatteryStatus(): CommandExecutionResult {
        val statusIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = statusIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = statusIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val msg = if (pct >= 0) {
            "Battery $pct% hai Boss${if (charging) " aur abhi charging ho rahi hai ⚡" else "."}"
        } else {
            "Battery status read nahi ho paya."
        }
        return CommandExecutionResult(msg, if (pct >= 0) "BAT $pct%" else "BATTERY")
    }

    private fun getTimeAndDate(): CommandExecutionResult {
        val now = Date()
        val time = SimpleDateFormat("hh:mm a", Locale.US).format(now)
        val date = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.US).format(now)
        return CommandExecutionResult("Abhi time $time hai Boss, aur aaj $date hai.", "TIME")
    }

    private fun getDeviceStatus(): CommandExecutionResult {
        val bat = getBatteryStatus()
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val availGb = memInfo.availMem / (1024f * 1024f * 1024f)
        val totalGb = memInfo.totalMem / (1024f * 1024f * 1024f)

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeStorageGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024f * 1024f * 1024f)
        val msg = String.format(
            Locale.US,
            "%s RAM free: %.1f / %.1f GB. Storage free: %.1f GB. Device: %s %s (Android %s).",
            bat.reply,
            availGb,
            totalGb,
            freeStorageGb,
            Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            Build.MODEL,
            Build.VERSION.RELEASE
        )
        return CommandExecutionResult(msg, "DIAGNOSTICS")
    }

    private fun launchIntent(intent: Intent, message: String, badge: String): CommandExecutionResult {
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            CommandExecutionResult(message, badge, true)
        }.getOrElse {
            CommandExecutionResult("Action launch nahi ho paya: ${it.message}", "ERROR", false)
        }
    }
}
