package com.example.lookbook

import com.example.stylist.WardrobeStylingEngine

enum class LookbookCollection(val key: String, val label: String) {
    WORK_STAPLES("work_staples", "Work Staples"),
    DATE_NIGHTS("date_nights", "Date Nights"),
    EVERYDAY("everyday", "Everyday"),
    MONSOON_READY("monsoon_ready", "Monsoon Ready");

    companion object {
        fun fromKey(raw: String): LookbookCollection =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true) }
                ?: EVERYDAY
    }
}

enum class PlannerSubTab {
    WEEKLY_SCHEDULE,
    TRAVEL_PACK,
    LOOKBOOKS,
    INSPIRATION,
    SOCIAL_STYLING,
    INSIGHTS,
}

data class SavedOutfitLook(
    val id: String,
    val title: String,
    val garmentIds: List<String>,
    val occasionLabel: String,
    val weatherSummary: String,
    val stylingSummary: String,
    val tryOnImagePath: String? = null,
    val isFavorite: Boolean = false,
    val collection: LookbookCollection = LookbookCollection.EVERYDAY,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val wornCount: Int = 0,
    val lastWornAtMillis: Long? = null,
)

data class WearLogEntry(
    val id: String,
    val wornAtMillis: Long,
    val outfitTitle: String,
    val garmentIds: List<String>,
    val occasionLabel: String,
    val weatherSummary: String,
    val lookId: String? = null,
    val mirrorSelfiePath: String? = null,
)

data class WeeklyPlanDay(
    val dayIndex: Int,
    val dayName: String,
    val occasionLabel: String,
    val outfitTitle: String,
    val garmentIds: List<String>,
    val swatchHexes: List<String> = emptyList(),
    val harmonyLabel: String = "",
)

data class PlannedCalendarOutfit(
    val id: String,
    val dateKey: String,
    val outfitTitle: String,
    val garmentIds: List<String>,
    val occasionNote: String = "",
    val varietyNote: String = "",
    val hasOverlapWarning: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

data class LookbookUiState(
    val activePlannerSubTab: PlannerSubTab = PlannerSubTab.WEEKLY_SCHEDULE,
    val activeCollectionFilter: LookbookCollection? = null,
    val savedLooks: List<SavedOutfitLook> = emptyList(),
    val wearHistory: List<WearLogEntry> = emptyList(),
    val weeklySchedule: List<WeeklyPlanDay> = emptyList(),
    val plannedOutfits: List<PlannedCalendarOutfit> = emptyList(),
    val selectedCalendarDateKey: String = WardrobeStylingEngine.todayDateKey(),
    val showFavoritesOnly: Boolean = false,
    val isGeneratingFuturePlan: Boolean = false,
    val futurePlanError: String? = null,
    val plannerStatusMessage: String? = null,
) {
    val visibleLooks: List<SavedOutfitLook>
        get() {
            val byCollection = if (activeCollectionFilter != null) {
                savedLooks.filter { it.collection == activeCollectionFilter }
            } else {
                savedLooks
            }
            return if (showFavoritesOnly) {
                byCollection.filter { it.isFavorite }
            } else {
                byCollection
            }
        }
}
