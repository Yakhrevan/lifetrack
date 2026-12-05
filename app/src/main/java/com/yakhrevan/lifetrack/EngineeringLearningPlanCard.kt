package com.yakhrevan.lifetrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
internal fun EngineeringLearningPlanCard() {
    val context = LocalContext.current
    var showPreview by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Engineering learning plan", style = MaterialTheme.typography.titleMedium)
            Text("Robotics, programming, OpenCV, AI/ML, embedded systems, CAD and research. Short weekday sessions and a longer weekly lab.")
            Text("Preview and add recurring tasks. Edit their times in Tasks. Existing tasks and history are preserved.")
            Button(onClick = { showPreview = true }) { Text("Preview study routine") }
            result?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
    EngineeringAlarmSetupCard()
    if (showPreview) {
        AlertDialog(
            onDismissRequest = { showPreview = false },
            title = { Text("Add engineering learning routine?") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Times are defaults and can be edited in Tasks. Notifications follow your LifeTrack and Android settings. Weekly lab assumes Sunday is free.")
                    EngineeringLearningPlan.sessions.forEach { session ->
                        val day = if (session.weekday == 0) "Every day" else
                            java.time.DayOfWeek.of(session.weekday).name.lowercase().replaceFirstChar { it.uppercase() }
                        Text("$day • ${session.time} • ${session.minutes} min — ${session.title}")
                    }
                    Text("This adds only missing template tasks; it will not replace edited or archived tasks.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val count = EngineeringLearningPlan.importMissing(context)
                    result = if (count == 0) "Routine already added. Edit it in Tasks." else "Added $count recurring tasks. Open Tasks to adjust reminders."
                    showPreview = false
                }) { Text("Add tasks") }
            },
            dismissButton = { TextButton(onClick = { showPreview = false }) { Text("Cancel") } }
        )
    }
}
