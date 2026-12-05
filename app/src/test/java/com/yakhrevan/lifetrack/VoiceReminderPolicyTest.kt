package com.yakhrevan.lifetrack

import org.junit.Assert.*
import org.junit.Test

class VoiceReminderPolicyTest {
    @Test fun voiceModeUsesDedicatedChannelAndBoundedText() {
        assertEquals("Voice", EngineeringAlarmSetup.enabledSettings(AppSettings(), "Voice").notificationSound)
        assertEquals("lifetrack_tasks_v2_voice_high", NotificationPolicy.daytimeTaskChannelId(AppSettings(notificationSound = "Voice")))
        assertEquals("LifeTrack. Time for your hydration break.", VoiceReminderWorker.phrase(NotificationPolicy.Module.WATER, "private"))
        assertEquals("LifeTrack. Task: robotics", VoiceReminderWorker.phrase(NotificationPolicy.Module.TASKS, "Task:\nrobotics"))
        assertTrue(VoiceReminderWorker.phrase(NotificationPolicy.Module.STUDY, "a".repeat(400)).length <= 130)
    }
}
