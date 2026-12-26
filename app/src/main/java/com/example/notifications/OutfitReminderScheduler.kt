package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.ai.SimulatedCalendarEvent
import java.util.Calendar
import java.util.Locale

object OutfitReminderScheduler {

    const val ACTION_DAILY_OUTFIT_REMINDER = "com.example.action.DAILY_OUTFIT_REMINDER"
    const val ACTION_DAY_TO_NIGHT_REMINDER = "com.example.action.DAY_TO_NIGHT_REMINDER"

    private const val REQUEST_CODE_DAILY_REMINDER = 4190
    private const val REQUEST_CODE_DAY_TO_NIGHT = 4191

    fun syncSchedule(
        context: Context,
        prefs: NotificationPreferences,
        calendarEvents: List<SimulatedCalendarEvent> = emptyList(),
    ) {
        if (prefs.dailyReminderEnabled) {
            scheduleDailyReminder(context, prefs.reminderHour, prefs.reminderMinute)
        } else {
            cancelDailyReminder(context)
        }

        if (prefs.dayToNightAlertsEnabled) {
            val (alertHour, alertMinute) = resolveTransitionTriggerTime(
                defaultHour = prefs.transitionHour,
                defaultMinute = prefs.transitionMinute,
                calendarEvents = calendarEvents,
            )
            scheduleDayToNightAlert(context, alertHour, alertMinute)
        } else {
            cancelDayToNightAlert(context)
        }
    }

    fun scheduleDailyReminder(
        context: Context,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false,
    ) {
        scheduleAlarm(
            context = context,
            pendingIntent = buildReminderPendingIntent(
                context = context,
                action = ACTION_DAILY_OUTFIT_REMINDER,
                requestCode = REQUEST_CODE_DAILY_REMINDER,
            ),
            hour = hour,
            minute = minute,
            forceNextDay = forceNextDay,
        )
    }

    fun scheduleDayToNightAlert(
        context: Context,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false,
    ) {
        scheduleAlarm(
            context = context,
            pendingIntent = buildReminderPendingIntent(
                context = context,
                action = ACTION_DAY_TO_NIGHT_REMINDER,
                requestCode = REQUEST_CODE_DAY_TO_NIGHT,
            ),
            hour = hour,
            minute = minute,
            forceNextDay = forceNextDay,
        )
    }

    fun cancelDailyReminder(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(
            buildReminderPendingIntent(
                context = context,
                action = ACTION_DAILY_OUTFIT_REMINDER,
                requestCode = REQUEST_CODE_DAILY_REMINDER,
            )
        )
    }

    fun cancelDayToNightAlert(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(
            buildReminderPendingIntent(
                context = context,
                action = ACTION_DAY_TO_NIGHT_REMINDER,
                requestCode = REQUEST_CODE_DAY_TO_NIGHT,
            )
        )
    }

    /**
     * If the user has an evening calendar event with a recognizable clock time (e.g., "7:00 PM"),
     * schedules the Day-to-Night transition alert 90 minutes before it so the user has time to
     * pack or swap layers. Otherwise falls back to their configured transition check time.
     */
    fun resolveTransitionTriggerTime(
        defaultHour: Int,
        defaultMinute: Int,
        calendarEvents: List<SimulatedCalendarEvent>,
    ): Pair<Int, Int> {
        val eveningRegex = Regex("""(\d{1,2})(?::(\d{2}))?\s*(pm|PM)""")
        val eveningStartMinutes = calendarEvents.mapNotNull { event ->
            val match = eveningRegex.find(event.timeWindow) ?: return@mapNotNull null
            val rawHour = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val rawMin = match.groupValues[2].toIntOrNull() ?: 0
            val hour24 = if (rawHour == 12) 12 else (rawHour + 12).coerceIn(12, 23)
            if (hour24 >= 17) hour24 * 60 + rawMin else null
        }.minOrNull()

        return if (eveningStartMinutes != null) {
            val preAlertMinutes = (eveningStartMinutes - 90).coerceIn(12 * 60, 21 * 60)
            (preAlertMinutes / 60) to (preAlertMinutes % 60)
        } else {
            defaultHour.coerceIn(0, 23) to defaultMinute.coerceIn(0, 59)
        }
    }

    private fun scheduleAlarm(
        context: Context,
        pendingIntent: PendingIntent,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean,
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (forceNextDay || !after(now)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        alarmManager.cancel(pendingIntent)
        // Uses Play-policy-compliant non-exact Doze-friendly alarm (no SCHEDULE_EXACT_ALARM needed)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            target.timeInMillis,
            pendingIntent,
        )
    }

    private fun buildReminderPendingIntent(
        context: Context,
        action: String,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, OutfitReminderReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
