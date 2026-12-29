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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.data.ChatMessage
import com.myjarvis.assistant.ui.theme.JarvisColors

private data class CommandPreset(val category: String, val title: String, val command: String)

@Composable
fun CommandsScreen(
    messages: List<ChatMessage>,
    onRunCommand: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    val presets = remember {
        listOf(
            CommandPreset("Phone Automation", "Launch YouTube", "Open YouTube"),
            CommandPreset("Phone Automation", "Launch WhatsApp", "Open WhatsApp"),
            CommandPreset("Phone Automation", "Launch Camera", "Open Camera"),
            CommandPreset("Phone Automation", "Flashlight ON", "Flashlight on"),
            CommandPreset("Phone Automation", "Flashlight OFF", "Flashlight off"),
            CommandPreset("Phone Automation", "Volume 70%", "Volume 70%"),
            CommandPreset("Phone Automation", "Mute Media", "Mute volume"),
            CommandPreset("Phone Automation", "Wi-Fi Panel", "Open Wi-Fi settings"),
            CommandPreset("Phone Automation", "Bluetooth Settings", "Open Bluetooth settings"),
            CommandPreset("Accessibility Hands-Free", "Take Screenshot", "Take screenshot"),
            CommandPreset("Accessibility Hands-Free", "Lock Screen", "Lock screen"),
            CommandPreset("Accessibility Hands-Free", "Scroll Down", "Scroll down"),
            CommandPreset("Accessibility Hands-Free", "Go Home", "Go home"),
            CommandPreset("Accessibility Hands-Free", "Open Notifications", "Open notifications"),
            CommandPreset("Accessibility Hands-Free", "Read Screen Aloud", "Read screen"),
            CommandPreset("Utilities & AI", "Battery Status", "Battery status"),
            CommandPreset("Utilities & AI", "Device Diagnostics", "Device status"),
            CommandPreset("Utilities & AI", "Current Time & Date", "Time kya hua hai"),
            CommandPreset("Utilities & AI", "5 Min Timer", "Set timer 5 minutes"),
            CommandPreset("Utilities & AI", "Quick Reminder", "Remind me in 15 minutes to drink water"),
            CommandPreset("Utilities & AI", "Save Note", "Note buy milk and coffee"),
            CommandPreset("Utilities & AI", "Google Search", "Search Google for latest AI news"),
            CommandPreset("Utilities & AI", "YouTube Music", "Play lo-fi beats on YouTube")
        )
    }

    val grouped = remember(presets) { presets.groupBy { it.category } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.Background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "COMMAND DECK",
                    color = JarvisColors.Cyan,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                )
                Text(
                    text = "Tap any command to run instantly or review history",
                    color = JarvisColors.TextMuted,
                    fontSize = 11.sp
                )
            }
            if (selectedTab == 1) {
                IconButton(onClick = onClearHistory) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Clear history",
                        tint = JarvisColors.Coral
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Voice Commands", "Chat History (${messages.size})").forEachIndexed { idx, label ->
                val active = selectedTab == idx
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) JarvisColors.CyanDim else JarvisColors.Surface,
                    border = BorderStroke(1.dp, if (active) JarvisColors.Cyan else JarvisColors.Border),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTab = idx }
                ) {
                    Text(
                        text = label,
                        color = if (active) JarvisColors.Cyan else JarvisColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedTab == 0) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                grouped.forEach { (category, list) ->
                    item(key = "header_$category") {
                        Text(
                            text = category.uppercase(),
                            color = JarvisColors.CyanSoft,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(list, key = { it.title }) { preset ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = JarvisColors.Surface,
                            border = BorderStroke(1.dp, JarvisColors.Border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onRunCommand(preset.command) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.title,
                                        color = JarvisColors.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "\"${preset.command}\"",
                                        color = JarvisColors.TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Run",
                                    tint = JarvisColors.Cyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(messages.asReversed(), key = { it.id }) { msg ->
                    MessageBubble(msg = msg)
                }
            }
        }
    }
}
