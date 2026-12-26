package com.example.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.DayToNightAlert
import com.example.lookbook.PlannedCalendarOutfit
import com.example.stylist.WardrobeStylingEngine

object AtelierNotificationHelper {

    const val CHANNEL_DAILY_OUTFIT = "atelier_daily_outfit_channel"
    const val CHANNEL_DAY_TO_NIGHT = "atelier_day_to_night_channel"

    const val NOTIFICATION_ID_DAILY_OUTFIT = 4101
    const val NOTIFICATION_ID_DAY_TO_NIGHT = 4102

    const val EXTRA_TARGET_DESTINATION = "atelier_target_destination"
    const val EXTRA_APPLY_TRANSITION = "atelier_apply_transition"

    const val DEST_CALENDAR = "CALENDAR"
    const val DEST_STYLIST = "STYLIST"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val dailyChannel = NotificationChannel(
            CHANNEL_DAILY_OUTFIT,
            context.getString(R.string.notif_channel_daily_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notif_channel_daily_desc)
        }

        val transitionChannel = NotificationChannel(
            CHANNEL_DAY_TO_NIGHT,
            context.getString(R.string.notif_channel_transition_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notif_channel_transition_desc)
        }

        manager.createNotificationChannel(dailyChannel)
        manager.createNotificationChannel(transitionChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun showDailyCalendarReminder(
        context: Context,
        plannedOutfit: PlannedCalendarOutfit?,
        garmentNames: List<String>,
        weeklyFallbackTitle: String? = null,
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val title: String
        val body: String
        if (plannedOutfit != null) {
            title = context.getString(R.string.notif_daily_planned_title, plannedOutfit.outfitTitle)
            val piecesText = garmentNames.take(4).joinToString(" · ")
            body = buildString {
                if (plannedOutfit.occasionNote.isNotBlank()) {
                    append(plannedOutfit.occasionNote)
                    append(". ")
                }
                if (piecesText.isNotBlank()) {
                    append("Pieces: $piecesText. ")
                }
                append(plannedOutfit.varietyNote.ifBlank { "Tap to view today's look in your Atelier Calendar." })
            }
        } else if (!weeklyFallbackTitle.isNullOrBlank()) {
            title = context.getString(R.string.notif_daily_weekly_title, weeklyFallbackTitle)
            body = context.getString(R.string.notif_daily_weekly_body)
        } else {
            title = context.getString(R.string.notif_daily_empty_title)
            body = context.getString(R.string.notif_daily_empty_body)
        }

        val openCalendarIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TARGET_DESTINATION, DEST_CALENDAR)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_DAILY_OUTFIT,
            openCalendarIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_DAILY_OUTFIT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_DAILY_OUTFIT, notification)
        return true
    }

    @SuppressLint("MissingPermission")
    fun showDayToNightTransitionAlert(
        context: Context,
        headline: String,
        summary: String,
        dayEventTitle: String = "",
        nightEventTitle: String = "",
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val title = context.getString(R.string.notif_transition_title, headline)
        val body = buildString {
            if (dayEventTitle.isNotBlank() && nightEventTitle.isNotBlank()) {
                append("$dayEventTitle → $nightEventTitle. ")
            }
            append(summary.ifBlank { context.getString(R.string.notif_transition_fallback_body) })
        }

        val openStylistIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TARGET_DESTINATION, DEST_STYLIST)
            putExtra(EXTRA_APPLY_TRANSITION, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_DAY_TO_NIGHT,
            openStylistIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_DAY_TO_NIGHT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_DAY_TO_NIGHT, notification)
        return true
    }

    fun syncAndMaybeNotifyDayToNight(
        context: Context,
        alert: DayToNightAlert?,
        prefsStore: NotificationPreferencesStore,
    ) {
        val todayKey = WardrobeStylingEngine.todayDateKey()
        if (alert == null) {
            prefsStore.saveDayToNightContext(null)
            return
        }

        prefsStore.saveDayToNightContext(
            CachedDayToNightContext(
                dateKey = todayKey,
                headline = alert.headline,
                summary = alert.summary,
                dayEventTitle = alert.dayEventTitle,
                nightEventTitle = alert.nightEventTitle,
            )
        )

        val prefs = prefsStore.currentPreferences()
        if (!prefs.dayToNightAlertsEnabled || !hasNotificationPermission(context)) return

        val signature = "$todayKey|${alert.headline}|${alert.dayEventTitle}|${alert.nightEventTitle}"
        if (prefsStore.getLastNotifiedTransitionSignature() == signature) return

        val sent = showDayToNightTransitionAlert(
            context = context,
            headline = alert.headline,
            summary = alert.summary,
            dayEventTitle = alert.dayEventTitle,
            nightEventTitle = alert.nightEventTitle,
        )
        if (sent) {
            prefsStore.setLastNotifiedTransitionSignature(signature)
        }
    }
}
