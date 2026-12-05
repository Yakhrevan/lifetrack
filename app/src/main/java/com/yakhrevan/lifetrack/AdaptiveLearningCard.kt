package com.yakhrevan.lifetrack

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
internal fun AdaptiveLearningCard(logs: List<LogEntry>, topics: List<Topic>, today: String) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val date = runCatching { LocalDate.parse(today) }.getOrDefault(LocalDate.now())
    val result = remember(logs, topics, date, refresh) {
        AdaptiveLearningEngine.analyze(date, logs, TaskRepository.getTasks(context), topics)
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Adaptive study insights", style = MaterialTheme.typography.titleMedium)
            Text("Last 7 days: ${result.minutes} min · ${result.activeDays}/7 active days")
            Text("Previous 7 days: ${result.previousMinutes} min · Change: ${result.minutes - result.previousMinutes} min")
            Text(if (result.scheduled == 0) "No historical learning occurrences yet"
                else "Past scheduled sessions: ${result.completed}/${result.scheduled} completed")
            if (result.scheduled > 0) LinearProgressIndicator(
                progress = { result.completed.toFloat() / result.scheduled }, modifier = Modifier.fillMaxWidth())
            Text("Revision topics: ${result.dueRevisions}")
            Text("Suggested next focus: ${result.nextFocus}")
            Text("${result.suggestedMinutes} min · ${result.explanation}")
            Text("Local rule-based suggestions; your saved schedule is not changed.", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { refresh++ }) { Text("Refresh insights") }
        }
    }
}
