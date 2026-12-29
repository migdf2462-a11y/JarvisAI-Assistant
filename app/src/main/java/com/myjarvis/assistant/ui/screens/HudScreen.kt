package com.myjarvis.assistant.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.data.ChatMessage
import com.myjarvis.assistant.data.JarvisSettings
import com.myjarvis.assistant.data.JarvisState
import com.myjarvis.assistant.ui.components.JarvisOrb
import com.myjarvis.assistant.ui.components.stateAccentColor
import com.myjarvis.assistant.ui.theme.JarvisColors

private data class QuickAction(val label: String, val command: String, val icon: ImageVector)

@Composable
fun HudScreen(
    settings: JarvisSettings,
    state: JarvisState,
    statusMessage: String,
    partialText: String,
    rmsLevel: Float,
    messages: List<ChatMessage>,
    canLock: Boolean,
    onOrbClick: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onStopClick: () -> Unit,
    onLockClick: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val recentMessages = remember(messages) { messages.takeLast(6) }
    val accent = stateAccentColor(state)

    LaunchedEffect(recentMessages.size) {
        if (recentMessages.isNotEmpty()) {
            listState.animateScrollToItem(recentMessages.lastIndex)
        }
    }

    val quickActions = remember {
        listOf(
            QuickAction("Battery", "battery status", Icons.Default.BatteryChargingFull),
            QuickAction("Torch On", "flashlight on", Icons.Default.FlashlightOn),
            QuickAction("Torch Off", "flashlight off", Icons.Default.FlashlightOn),
            QuickAction("Screenshot", "take screenshot", Icons.Default.Screenshot),
            QuickAction("YouTube", "open youtube", Icons.Default.PlayArrow),
            QuickAction("5m Timer", "set timer 5 minutes", Icons.Default.Timer),
            QuickAction("Mute", "mute volume", Icons.AutoMirrored.Filled.VolumeOff)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF071122),
                        JarvisColors.Background,
                        Color(0xFF040810)
                    )
                )
            )
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // Top HUD Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = settings.assistantName.uppercase(),
                    color = JarvisColors.Cyan,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 3.sp
                )
                Text(
                    text = "BOSS: ${settings.bossName.uppercase()} • ${settings.language.displayName.uppercase()}",
                    color = JarvisColors.TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.2.sp
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (settings.geminiApiKey.isNotBlank()) JarvisColors.Emerald.copy(alpha = 0.14f) else JarvisColors.Amber.copy(alpha = 0.14f),
                    border = BorderStroke(
                        1.dp,
                        if (settings.geminiApiKey.isNotBlank()) JarvisColors.Emerald.copy(alpha = 0.45f) else JarvisColors.Amber.copy(alpha = 0.45f)
                    )
                ) {
                    Text(
                        text = if (settings.geminiApiKey.isNotBlank()) "GEMINI LIVE" else "OFFLINE MODE",
                        color = if (settings.geminiApiKey.isNotBlank()) JarvisColors.Emerald else JarvisColors.Amber,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                if (canLock) {
                    IconButton(
                        onClick = onLockClick,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(JarvisColors.SurfaceElevated)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Lock Jarvis",
                            tint = JarvisColors.CyanSoft,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Arc Reactor Orb
        JarvisOrb(
            state = state,
            rmsLevel = rmsLevel,
            size = 205.dp,
            onClick = {
                if (state == JarvisState.LISTENING || state == JarvisState.SPEAKING) {
                    onStopClick()
                } else {
                    onOrbClick()
                }
            }
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Live Partial Transcript or Status
        Text(
            text = when {
                state == JarvisState.LISTENING && partialText.isNotBlank() -> "\"$partialText\""
                else -> statusMessage
            },
            color = if (state == JarvisState.LISTENING) JarvisColors.CyanSoft else JarvisColors.TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Quick Action Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickActions.forEach { qa ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = JarvisColors.Surface,
                    border = BorderStroke(1.dp, JarvisColors.Border),
                    modifier = Modifier.clickable { onSubmitCommand(qa.command) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = qa.icon,
                            contentDescription = qa.label,
                            tint = JarvisColors.Cyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = qa.label,
                            color = JarvisColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Compact Recent Conversation Feed
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = JarvisColors.Surface.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, JarvisColors.Border)
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(recentMessages, key = { it.id }) { msg ->
                    MessageBubble(msg = msg)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Command Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        text = "Bolo ya type karo (e.g. Open YouTube)...",
                        color = JarvisColors.TextMuted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = JarvisColors.Cyan,
                    unfocusedBorderColor = JarvisColors.Border,
                    focusedContainerColor = JarvisColors.Surface,
                    unfocusedContainerColor = JarvisColors.Surface,
                    focusedTextColor = JarvisColors.TextPrimary,
                    unfocusedTextColor = JarvisColors.TextPrimary,
                    cursorColor = JarvisColors.Cyan
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (inputText.isNotBlank()) {
                        onSubmitCommand(inputText)
                        inputText = ""
                    }
                }),
                modifier = Modifier.weight(1f)
            )

            if (inputText.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = JarvisColors.Cyan,
                    modifier = Modifier
                        .size(50.dp)
                        .clickable {
                            onSubmitCommand(inputText)
                            inputText = ""
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                            tint = Color(0xFF001A22),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            } else {
                val active = state == JarvisState.LISTENING || state == JarvisState.SPEAKING
                Surface(
                    shape = CircleShape,
                    color = if (active) accent else JarvisColors.SurfaceElevated,
                    border = BorderStroke(1.5.dp, accent),
                    modifier = Modifier
                        .size(50.dp)
                        .clickable {
                            if (active) onStopClick() else onOrbClick()
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (active) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (active) "Stop" else "Listen",
                            tint = if (active) Color(0xFF001218) else accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MessageBubble(msg: ChatMessage) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (msg.isUser) 14.dp else 4.dp,
                bottomEnd = if (msg.isUser) 4.dp else 14.dp
            ),
            color = if (msg.isUser) JarvisColors.CyanDim else JarvisColors.SurfaceElevated,
            border = BorderStroke(
                1.dp,
                if (msg.isUser) JarvisColors.Cyan.copy(alpha = 0.45f) else JarvisColors.Border
            )
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!msg.isUser && msg.actionBadge != null) {
                    Text(
                        text = msg.actionBadge,
                        color = when (msg.source) {
                            "gemini" -> JarvisColors.Violet
                            "action" -> JarvisColors.Amber
                            else -> JarvisColors.Cyan
                        },
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                Text(
                    text = msg.text,
                    color = JarvisColors.TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
