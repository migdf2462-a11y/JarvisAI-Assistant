package com.myjarvis.assistant.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.ui.theme.JarvisColors

@Composable
fun BossLockScreen(
    assistantName: String,
    bossName: String,
    errorText: String?,
    onUnlockPin: (String) -> Unit,
    onVoiceUnlock: () -> Unit
) {
    var entered by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.Background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = JarvisColors.CyanDim,
            border = BorderStroke(1.5.dp, JarvisColors.Cyan),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Boss Lock",
                    tint = JarvisColors.Cyan,
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "BOSS LOCK GUARDIAN",
            color = JarvisColors.Cyan,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.4.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "$assistantName is protected. Verify identity, $bossName.",
            color = JarvisColors.TextSecondary,
            fontSize = 13.sp
        )

        Spacer(modifier = Modifier.height(22.dp))

        // PIN dots
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(4) { idx ->
                val filled = idx < entered.length
                Surface(
                    shape = CircleShape,
                    color = if (filled) JarvisColors.Cyan else JarvisColors.SurfaceElevated,
                    border = BorderStroke(1.dp, if (filled) JarvisColors.Cyan else JarvisColors.Border),
                    modifier = Modifier.size(16.dp)
                ) {}
            }
        }

        if (!errorText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = errorText,
                color = JarvisColors.Coral,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "DEL")
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    row.forEach { key ->
                        if (key.isEmpty()) {
                            Spacer(modifier = Modifier.size(68.dp))
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = JarvisColors.Surface,
                                border = BorderStroke(1.dp, JarvisColors.Border),
                                modifier = Modifier
                                    .size(68.dp)
                                    .clickable {
                                        if (key == "DEL") {
                                            if (entered.isNotEmpty()) entered = entered.dropLast(1)
                                        } else if (entered.length < 6) {
                                            entered += key
                                            if (entered.length == 4) {
                                                onUnlockPin(entered)
                                                entered = ""
                                            }
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (key == "DEL") {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                                            contentDescription = "Delete",
                                            tint = JarvisColors.TextSecondary
                                        )
                                    } else {
                                        Text(
                                            text = key,
                                            color = JarvisColors.TextPrimary,
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onVoiceUnlock,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = JarvisColors.CyanDim,
                contentColor = JarvisColors.Cyan
            ),
            border = BorderStroke(1.dp, JarvisColors.Cyan)
        ) {
            Icon(imageVector = Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text(text = "Unlock with Voice Passphrase", fontWeight = FontWeight.SemiBold)
        }

        if (entered.length >= 4) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    onUnlockPin(entered)
                    entered = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Cyan, contentColor = Color(0xFF001A22))
            ) {
                Text("Unlock")
            }
        }
    }
}
