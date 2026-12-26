package com.example.notifications

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class NotificationPreferences(
    val dailyReminderEnabled: Boolean = false,
    val reminderHour: Int = 7,
    val reminderMinute: Int = 30,
    val dayToNightAlertsEnabled: Boolean = false,
    val transitionHour: Int = 15,
    val transitionMinute: Int = 30,
) {
    val formattedTime: String
        get() = formatTimeLabel(reminderHour, reminderMinute)

    val formattedTransitionTime: String
        get() = formatTimeLabel(transitionHour, transitionMinute)

    companion object {
        fun formatTimeLabel(hour24: Int, minute: Int): String {
            val h = hour24.coerceIn(0, 23)
            val m = minute.coerceIn(0, 59)
            val amPm = if (h < 12) "AM" else "PM"
            val hour12 = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            return String.format(Locale.getDefault(), "%d:%02d %s", hour12, m, amPm)
        }
    }
}

data class CachedDayToNightContext(
    val dateKey: String,
    val headline: String,
    val summary: String,
    val dayEventTitle: String,
    val nightEventTitle: String,
)

class NotificationPreferencesStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    private val _preferences = MutableStateFlow(readPreferences())
    val preferences: StateFlow<NotificationPreferences> = _preferences.asStateFlow()

    fun currentPreferences(): NotificationPreferences = readPreferences()

    fun setDailyReminderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DAILY_ENABLED, enabled).apply()
        _preferences.value = readPreferences()
    }

    fun setReminderTime(hour: Int, minute: Int) {
        val clampedHour = hour.coerceIn(0, 23)
        val clampedMinute = minute.coerceIn(0, 59)
        prefs.edit()
            .putInt(KEY_REMINDER_HOUR, clampedHour)
            .putInt(KEY_REMINDER_MINUTE, clampedMinute)
            .apply()
        _preferences.value = readPreferences()
    }

    fun setDayToNightAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DAY_TO_NIGHT_ENABLED, enabled).apply()
        _preferences.value = readPreferences()
    }

    fun setTransitionAlertTime(hour: Int, minute: Int) {
        val clampedHour = hour.coerceIn(0, 23)
        val clampedMinute = minute.coerceIn(0, 59)
        prefs.edit()
            .putInt(KEY_TRANSITION_HOUR, clampedHour)
            .putInt(KEY_TRANSITION_MINUTE, clampedMinute)
            .apply()
        _preferences.value = readPreferences()
    }

    fun saveDayToNightContext(context: CachedDayToNightContext?) {
        val editor = prefs.edit()
        if (context == null) {
            editor.remove(KEY_CACHED_D2N_DATE)
                .remove(KEY_CACHED_D2N_HEADLINE)
                .remove(KEY_CACHED_D2N_SUMMARY)
                .remove(KEY_CACHED_D2N_DAY_EVENT)
                .remove(KEY_CACHED_D2N_NIGHT_EVENT)
        } else {
            editor.putString(KEY_CACHED_D2N_DATE, context.dateKey)
                .putString(KEY_CACHED_D2N_HEADLINE, context.headline)
                .putString(KEY_CACHED_D2N_SUMMARY, context.summary)
                .putString(KEY_CACHED_D2N_DAY_EVENT, context.dayEventTitle)
                .putString(KEY_CACHED_D2N_NIGHT_EVENT, context.nightEventTitle)
        }
        editor.apply()
    }

    fun loadDayToNightContext(): CachedDayToNightContext? {
        val dateKey = prefs.getString(KEY_CACHED_D2N_DATE, null)?.takeIf { it.isNotBlank() } ?: return null
        val headline = prefs.getString(KEY_CACHED_D2N_HEADLINE, null)?.takeIf { it.isNotBlank() } ?: return null
        val summary = prefs.getString(KEY_CACHED_D2N_SUMMARY, null).orEmpty()
        val dayEvent = prefs.getString(KEY_CACHED_D2N_DAY_EVENT, null).orEmpty()
        val nightEvent = prefs.getString(KEY_CACHED_D2N_NIGHT_EVENT, null).orEmpty()
        return CachedDayToNightContext(
            dateKey = dateKey,
            headline = headline,
            summary = summary,
            dayEventTitle = dayEvent,
            nightEventTitle = nightEvent,
        )
    }

    fun getLastNotifiedTransitionSignature(): String =
        prefs.getString(KEY_LAST_TRANSITION_SIG, "").orEmpty()

    fun setLastNotifiedTransitionSignature(signature: String) {
        prefs.edit().putString(KEY_LAST_TRANSITION_SIG, signature).apply()
    }

    private fun readPreferences(): NotificationPreferences = NotificationPreferences(
        dailyReminderEnabled = prefs.getBoolean(KEY_DAILY_ENABLED, false),
        reminderHour = prefs.getInt(KEY_REMINDER_HOUR, 7).coerceIn(0, 23),
        reminderMinute = prefs.getInt(KEY_REMINDER_MINUTE, 30).coerceIn(0, 59),
        dayToNightAlertsEnabled = prefs.getBoolean(KEY_DAY_TO_NIGHT_ENABLED, false),
        transitionHour = prefs.getInt(KEY_TRANSITION_HOUR, 15).coerceIn(0, 23),
        transitionMinute = prefs.getInt(KEY_TRANSITION_MINUTE, 30).coerceIn(0, 59),
    )

    companion object {
        private const val PREFS_NAME = "atelier_notification_prefs"
        private const val KEY_DAILY_ENABLED = "daily_reminder_enabled"
        private const val KEY_REMINDER_HOUR = "daily_reminder_hour"
        private const val KEY_REMINDER_MINUTE = "daily_reminder_minute"
        private const val KEY_DAY_TO_NIGHT_ENABLED = "day_to_night_alerts_enabled"
        private const val KEY_TRANSITION_HOUR = "transition_alert_hour"
        private const val KEY_TRANSITION_MINUTE = "transition_alert_minute"
        private const val KEY_CACHED_D2N_DATE = "cached_d2n_date"
        private const val KEY_CACHED_D2N_HEADLINE = "cached_d2n_headline"
        private const val KEY_CACHED_D2N_SUMMARY = "cached_d2n_summary"
        private const val KEY_CACHED_D2N_DAY_EVENT = "cached_d2n_day_event"
        private const val KEY_CACHED_D2N_NIGHT_EVENT = "cached_d2n_night_event"
        private const val KEY_LAST_TRANSITION_SIG = "last_notified_transition_sig"
    }
}
