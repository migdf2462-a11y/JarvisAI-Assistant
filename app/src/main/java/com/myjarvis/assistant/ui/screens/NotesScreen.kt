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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.data.NoteItem
import com.myjarvis.assistant.data.ReminderItem
import com.myjarvis.assistant.ui.theme.JarvisColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotesScreen(
    reminders: List<ReminderItem>,
    notes: List<NoteItem>,
    onAddReminder: (String, Int) -> Unit,
    onToggleReminder: (Int) -> Unit,
    onDeleteReminder: (Int) -> Unit,
    onAddNote: (String, String) -> Unit,
    onDeleteNote: (String) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }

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
                    text = "NOTES & ALERTS",
                    color = JarvisColors.Cyan,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                )
                Text(
                    text = "Voice-created & scheduled reminders stay local",
                    color = JarvisColors.TextMuted,
                    fontSize = 11.sp
                )
            }
            Button(
                onClick = { if (tab == 0) showReminderDialog = true else showNoteDialog = true },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = JarvisColors.Cyan,
                    contentColor = Color(0xFF001A22)
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text(if (tab == 0) "Reminder" else "Note", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Reminders (${reminders.size})", "Notes (${notes.size})").forEachIndexed { idx, label ->
                val active = tab == idx
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) JarvisColors.CyanDim else JarvisColors.Surface,
                    border = BorderStroke(1.dp, if (active) JarvisColors.Cyan else JarvisColors.Border),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { tab = idx }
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

        if (tab == 0) {
            if (reminders.isEmpty()) {
                EmptyState(text = "No reminders yet.\nTry saying: \"Remind me in 10 minutes to stretch\"")
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(reminders, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = JarvisColors.Surface,
                            border = BorderStroke(1.dp, JarvisColors.Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { onToggleReminder(item.id) }) {
                                    Icon(
                                        imageVector = if (item.isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = "Toggle done",
                                        tint = if (item.isDone) JarvisColors.Emerald else JarvisColors.Cyan
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = if (item.isDone) JarvisColors.TextMuted else JarvisColors.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Default.Alarm, contentDescription = null, tint = JarvisColors.Amber, modifier = Modifier.size(12.dp))
                                        Text(
                                            text = fmt.format(Date(item.triggerAtMillis)),
                                            color = JarvisColors.TextMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteReminder(item.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = JarvisColors.Coral)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (notes.isEmpty()) {
                EmptyState(text = "No notes saved.\nTry saying: \"Note buy coffee tomorrow\"")
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(notes, key = { it.id }) { note ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = JarvisColors.Surface,
                            border = BorderStroke(1.dp, JarvisColors.Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = note.title,
                                        color = JarvisColors.CyanSoft,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = note.content,
                                        color = JarvisColors.TextPrimary,
                                        fontSize = 13.sp
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = fmt.format(Date(note.createdAtMillis)),
                                        color = JarvisColors.TextMuted,
                                        fontSize = 10.sp
                                    )
                                }
                                IconButton(onClick = { onDeleteNote(note.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = JarvisColors.Coral)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReminderDialog) {
        var title by remember { mutableStateOf("") }
        var mins by remember { mutableStateOf("10") }
        AlertDialog(
            onDismissRequest = { showReminderDialog = false },
            containerColor = JarvisColors.SurfaceElevated,
            title = { Text("New Reminder", color = JarvisColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("What should I remind you?") },
                        colors = hudFieldColors(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = mins,
                        onValueChange = { mins = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Delay in minutes") },
                        colors = hudFieldColors(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddReminder(title, mins.toIntOrNull()?.coerceAtLeast(1) ?: 10)
                        showReminderDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Cyan, contentColor = Color(0xFF001A22))
                ) { Text("Schedule") }
            },
            dismissButton = {
                TextButton(onClick = { showReminderDialog = false }) { Text("Cancel", color = JarvisColors.TextSecondary) }
            }
        )
    }

    if (showNoteDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            containerColor = JarvisColors.SurfaceElevated,
            title = { Text("New Note", color = JarvisColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title (optional)") },
                        colors = hudFieldColors(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Note content") },
                        colors = hudFieldColors(),
                        minLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddNote(title, body)
                        showNoteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.Cyan, contentColor = Color(0xFF001A22))
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) { Text("Cancel", color = JarvisColors.TextSecondary) }
            }
        )
    }
}

@Composable
private fun EmptyState(text: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = JarvisColors.Surface,
        border = BorderStroke(1.dp, JarvisColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            color = JarvisColors.TextMuted,
            fontSize = 13.sp,
            modifier = Modifier.padding(24.dp),
            lineHeight = 20.sp
        )
    }
}

@Composable
fun hudFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = JarvisColors.Cyan,
    unfocusedBorderColor = JarvisColors.Border,
    focusedTextColor = JarvisColors.TextPrimary,
    unfocusedTextColor = JarvisColors.TextPrimary,
    focusedLabelColor = JarvisColors.CyanSoft,
    unfocusedLabelColor = JarvisColors.TextMuted,
    cursorColor = JarvisColors.Cyan
)
