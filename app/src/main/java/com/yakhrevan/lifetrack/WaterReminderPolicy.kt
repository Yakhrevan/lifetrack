package com.yakhrevan.lifetrack

internal object WaterReminderPolicy {
    fun activeHour(hour: Int, start: Int, end: Int, restricted: Boolean): Boolean =
        !restricted || start == end || if (start < end) hour in start until end else hour >= start || hour < end

    fun shouldNotify(settings: WaterSettings, hour: Int, now: Long, total: Int, lastAlert: Long): Boolean =
        settings.remindersEnabled && settings.snoozeUntilMs <= now &&
            activeHour(hour, settings.activeStartHour, settings.activeEndHour, settings.quietHoursEnabled) &&
            total < settings.dailyGoalMl &&
            (lastAlert <= 0L || now < lastAlert || now - lastAlert >= 60_000L)
}
