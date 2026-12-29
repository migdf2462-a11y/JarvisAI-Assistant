package com.myjarvis.assistant.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.myjarvis.assistant.core.PhoneController
import com.myjarvis.assistant.data.JarvisStorage

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val storage = JarvisStorage(context)
        val controller = PhoneController(context)
        val now = System.currentTimeMillis()
        storage.loadReminders()
            .filter { !it.isDone && it.triggerAtMillis > now }
            .forEach { controller.scheduleReminderAlarm(it) }
    }
}
