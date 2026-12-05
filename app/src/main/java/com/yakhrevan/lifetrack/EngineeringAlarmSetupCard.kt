package com.yakhrevan.lifetrack

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
internal fun EngineeringAlarmSetupCard() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var version by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf("") }
    val settings = remember(version) { UserProfileRepository.getSettings(context) }
    val exact = remember(version) { PreciseTaskAlarmScheduler.isAvailable(context) }
    val notify = remember(version) { NotificationPolicy.canNotify(context, NotificationPolicy.Module.TASKS) }
    val quiet = NotificationPolicy.inQuietHours(settings)
    val channel = remember(version) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .getNotificationChannel(NotificationPolicy.daytimeTaskChannelId(settings))
    }
    var lastExact by remember { mutableStateOf(exact) }
    var sound by remember(settings.notificationSound) { mutableStateOf(settings.notificationSound) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        version++
    }

    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                version++
                val available = PreciseTaskAlarmScheduler.isAvailable(context)
                if (available != lastExact && UserProfileRepository.getSettings(context).preciseTaskAlarms)
                    ReminderReconciliationScheduler.requestNow(context)
                lastExact = available
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    fun openSettings(action: String, packageUri: Boolean = false) {
        val intent = Intent(action).apply {
            if (packageUri) data = Uri.parse("package:${context.packageName}")
            else putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        if (runCatching { context.startActivity(intent) }.isFailure)
            feedback = "Open Android Settings > Apps > LifeTrack manually."
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Alarm & notification setup", style = MaterialTheme.typography.titleMedium)
            Text(if (notify) "Notifications: allowed" else "Notifications: action required")
            Text(if (exact && settings.preciseTaskAlarms) "Task timing: exact alarm access enabled"
                else "Task timing: background fallback; delivery can be delayed")
            Text(if (quiet) "Quiet hours are active: sound is muted" else "Quiet hours are not active")
            Text(when {
                channel == null -> "Daytime alert channel: not configured yet"
                channel.importance == NotificationManager.IMPORTANCE_NONE -> "Daytime alert channel: blocked in Android"
                channel.importance < NotificationManager.IMPORTANCE_HIGH -> "Daytime floating alerts: Android channel importance is too low"
                channel.sound == null -> "Daytime sound: muted in Android"
                else -> "Daytime channel: high importance and sound configured; test on your phone"
            })
            Text("Select a sound. Voice announces the reminder using an installed offline English voice; Chime uses LifeTrack's own sound. Setup enables Task and Study reminders and precise task timing, adds missing routine tasks, and preserves quiet hours.")
            listOf("Chime", "Alarm", "Voice", "System", "Silent").forEach { option ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    RadioButton(selected = sound == option, onClick = { sound = option })
                    TextButton(onClick = { sound = option }) { Text(option) }
                }
            }
            Button(onClick = {
                EngineeringAlarmSetup.apply(context, sound)
                NotificationPolicy.prepareDaytimeTaskChannel(context)
                val count = EngineeringLearningPlan.importMissing(context)
                version++
                feedback = "Alarm preferences saved; $count missing learning tasks added. Complete Android permissions below."
            }, modifier = Modifier.fillMaxWidth()) { Text("Set up routine & alarms") }
            var ring by remember { mutableStateOf(PersistentLearningAlarmService.enabled(context)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Switch(checked = ring, onCheckedChange = { ring = it; PersistentLearningAlarmService.setEnabled(context, it) })
                Text("Ring study alarms until stopped (max 2 min; requires exact access)")
            }
            if (!notify) {
                OutlinedButton(onClick = {
                    if (Build.VERSION.SDK_INT >= 33 &&
                        androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else openSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                }) { Text("Allow notifications") }
            }
            if (Build.VERSION.SDK_INT >= 31 && !exact) {
                OutlinedButton(onClick = {
                    openSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, true)
                }) { Text("Allow exact alarms") }
            }
            OutlinedButton(onClick = {
                // Register the current task channel before Android opens its settings.
                val channelId = NotificationPolicy.prepareDaytimeTaskChannel(context)
                if (runCatching {
                    context.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
                    })
                }.isFailure) openSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            }) { Text("Floating alerts & sound settings") }
            OutlinedButton(enabled = notify, onClick = {
                val task = EngineeringAlarmSetup.scheduleTest(context)
                feedback = "Test scheduled for ${task.dueDate} ${task.reminderTime}. It uses the same delivery path as learning tasks. Lock your screen to test."
            }) { Text("Schedule test alarm (1–2 min)") }
            if (feedback.isNotEmpty()) Text(feedback, style = MaterialTheme.typography.bodySmall)
            Text("Android Do Not Disturb, channel settings, battery restrictions and exact-alarm access still apply. Optional ringing applies to exact engineering learning task alarms only; fallback reminders remain ordinary notifications. Test tasks can be deleted in Tasks.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
