package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.ai.SimulatedContextPresets
import com.example.camera.ClothingPhotoStorage
import com.example.context.ContextSyncService
import com.example.lookbook.LookbookStorage
import com.example.stylist.WardrobeStylingEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

private const val TAG = "OutfitReminderReceiver"

class OutfitReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext
        val prefsStore = NotificationPreferencesStore(appContext)
        val prefs = prefsStore.currentPreferences()

        if (action == Intent.ACTION_BOOT_COMPLETED) {
            OutfitReminderScheduler.syncSchedule(appContext, prefs)
            return
        }

        val isDailyReminder = action == OutfitReminderScheduler.ACTION_DAILY_OUTFIT_REMINDER
        val isTransitionReminder = action == OutfitReminderScheduler.ACTION_DAY_TO_NIGHT_REMINDER
        if (!isDailyReminder && !isTransitionReminder) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val todayKey = WardrobeStylingEngine.todayDateKey()

                if (isDailyReminder && prefs.dailyReminderEnabled) {
                    val lookbookSnapshot = LookbookStorage(appContext).load()
                    val wardrobe = ClothingPhotoStorage(appContext).loadSavedPhotos()
                    val wardrobeById = wardrobe.associateBy { it.id }

                    val todayPlanned = lookbookSnapshot.plannedOutfits.firstOrNull { it.dateKey == todayKey }
                    val garmentNames = todayPlanned?.garmentIds
                        ?.mapNotNull { wardrobeById[it]?.displayTitle }
                        .orEmpty()
                    val dayOfWeekOffset = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7
                    val weeklyFallback = lookbookSnapshot.weeklySchedule
                        .firstOrNull { it.dayIndex == dayOfWeekOffset }
                        ?.outfitTitle

                    AtelierNotificationHelper.showDailyCalendarReminder(
                        context = appContext,
                        plannedOutfit = todayPlanned,
                        garmentNames = garmentNames,
                        weeklyFallbackTitle = weeklyFallback,
                    )
                }

                if (isTransitionReminder && prefs.dayToNightAlertsEnabled) {
                    val cached = prefsStore.loadDayToNightContext()
                    val liveCalendarEvents = runCatching {
                        ContextSyncService(appContext).fetchUpcomingCalendarEvents().getOrNull()
                    }.getOrNull().orEmpty()

                    val detectedLiveAlert = if (liveCalendarEvents.isNotEmpty()) {
                        WardrobeStylingEngine.detectDayToNightAlert(
                            events = liveCalendarEvents,
                            weather = SimulatedContextPresets.weatherScenarios.first(),
                        )
                    } else {
                        null
                    }

                    when {
                        detectedLiveAlert != null -> {
                            AtelierNotificationHelper.showDayToNightTransitionAlert(
                                context = appContext,
                                headline = detectedLiveAlert.headline,
                                summary = detectedLiveAlert.summary,
                                dayEventTitle = detectedLiveAlert.dayEventTitle,
                                nightEventTitle = detectedLiveAlert.nightEventTitle,
                            )
                        }

                        cached != null && cached.dateKey == todayKey -> {
                            AtelierNotificationHelper.showDayToNightTransitionAlert(
                                context = appContext,
                                headline = cached.headline,
                                summary = cached.summary,
                                dayEventTitle = cached.dayEventTitle,
                                nightEventTitle = cached.nightEventTitle,
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error running scheduled outfit notification check", e)
            } finally {
                if (isDailyReminder && prefs.dailyReminderEnabled) {
                    OutfitReminderScheduler.scheduleDailyReminder(
                        context = appContext,
                        hour = prefs.reminderHour,
                        minute = prefs.reminderMinute,
                        forceNextDay = true,
                    )
                }
                if (isTransitionReminder && prefs.dayToNightAlertsEnabled) {
                    OutfitReminderScheduler.scheduleDayToNightAlert(
                        context = appContext,
                        hour = prefs.transitionHour,
                        minute = prefs.transitionMinute,
                        forceNextDay = true,
                    )
                }
                pendingResult.finish()
            }
        }
    }
}
