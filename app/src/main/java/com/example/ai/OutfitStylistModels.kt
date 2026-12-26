package com.example.ai

import android.graphics.Bitmap
import com.example.camera.CapturedGarmentPhoto

enum class StyleMood(
    val displayName: String,
    val shortLabel: String,
    val preferredTags: List<String>,
) {
    CONFIDENT_SHARP(
        displayName = "Confident & Sharp",
        shortLabel = "Sharp",
        preferredTags = listOf("business", "formal", "chic", "structured", "tailored"),
    ),
    RELAXED_EFFORTLESS(
        displayName = "Relaxed & Effortless",
        shortLabel = "Relaxed",
        preferredTags = listOf("casual", "relaxed", "layering", "cotton", "linen"),
    ),
    MINIMAL_CLEAN(
        displayName = "Minimal & Clean",
        shortLabel = "Minimal",
        preferredTags = listOf("minimalist", "smart", "monochrome", "classic"),
    ),
    BOLD_CREATIVE(
        displayName = "Bold & Creative",
        shortLabel = "Bold",
        preferredTags = listOf("streetwear", "vintage", "party", "statement"),
    ),
    ROMANTIC_EVENING(
        displayName = "Romantic & Evening",
        shortLabel = "Romantic",
        preferredTags = listOf("date-night", "chic", "cocktail", "formal", "silk"),
    ),
}

enum class TryOnMode {
    USER_PHOTO,
    STUDIO_MODEL,
}

data class ColorHarmonyInfo(
    val score: Int,
    val paletteLabel: String,
    val swatchHexes: List<String>,
)

data class DailyLookOption(
    val id: String,
    val title: String,
    val itemIds: List<String>,
    val moodLabel: String,
    val harmony: ColorHarmonyInfo,
    val rainGearNote: String? = null,
    val stylingSummary: String = "",
    val transitionNote: String? = null,
    val matchScore: Int = 90,
)

data class DayToNightAlert(
    val headline: String,
    val summary: String,
    val dayEventTitle: String,
    val nightEventTitle: String,
)

data class SimulatedWeather(
    val id: String,
    val label: String,
    val locationName: String,
    val temperatureCelsius: Int,
    val feelsLikeCelsius: Int,
    val condition: String,
    val humidityPercent: Int,
    val windKph: Int,
    val precipitationChance: Int,
    val climateZone: String = "Temperate Mild",
    val isLive: Boolean = false,
) {
    val temperatureFahrenheit: Int
        get() = ((temperatureCelsius * 9) / 5) + 32
}

data class SimulatedCalendarEvent(
    val id: String,
    val title: String,
    val timeWindow: String,
    val occasionType: String,
    val dressCode: String,
    val venueNotes: String,
    val isLive: Boolean = false,
)

data class OutfitRecommendation(
    val outfitTitle: String,
    val selectedItemIds: List<String>,
    val stylingSummary: String,
    val weatherAdaptationTip: String,
    val occasionAlignmentNote: String,
    val colorHarmonyNote: String,
    val repeatCheckNote: String,
    val suggestedAdditions: List<String>,
    val confidenceScore: Int,
    val rainGearNote: String? = null,
)

data class AnalyzedGarmentMetadata(
    val title: String,
    val categoryKey: String = "",
    val color: String,
    val colorHex: String = "#8C7A6B",
    val fabric: String,
    val warmthLevel: String,
    val formality: String,
    val styleNotes: String,
    val isRainGear: Boolean = false,
    val suggestedTags: List<String> = emptyList(),
    val pattern: String = "",
    val aesthetic: String = "",
)

sealed interface StylistRecommendationState {
    data object Idle : StylistRecommendationState
    data object Loading : StylistRecommendationState
    data class Success(val recommendation: OutfitRecommendation) : StylistRecommendationState
    data class Error(val message: String) : StylistRecommendationState
}

sealed interface GarmentAnalysisState {
    data object Idle : GarmentAnalysisState
    data class Analyzing(val garmentId: String) : GarmentAnalysisState
    data class Success(val garmentId: String, val metadata: AnalyzedGarmentMetadata) : GarmentAnalysisState
    data class Error(val message: String) : GarmentAnalysisState
}

sealed interface VirtualTryOnState {
    data object Idle : VirtualTryOnState
    data object Generating : VirtualTryOnState
    data class Success(
        val previewBitmap: Bitmap,
        val savedImagePath: String?,
    ) : VirtualTryOnState
    data class Error(val message: String) : VirtualTryOnState
}

data class PinnedOutfit(val ids: List<String>, val title: String, val preview: String?)

data class OutfitStylistUiState(
    val pinned: PinnedOutfit? = null,
    val votes: Map<String,Int> = emptyMap(),
    val profile: com.example.stylist.StyleMemory.Preferences = com.example.stylist.StyleMemory.Preferences(),
    val weatherPresets: List<SimulatedWeather> = SimulatedContextPresets.weatherScenarios,
    val selectedWeather: SimulatedWeather = SimulatedContextPresets.weatherScenarios[2],
    val calendarPresets: List<SimulatedCalendarEvent> = SimulatedContextPresets.calendarEvents,
    val selectedEvent: SimulatedCalendarEvent = SimulatedContextPresets.calendarEvents.last(),
    val selectedMood: StyleMood = StyleMood.RELAXED_EFFORTLESS,
    val dailyLooks: List<DailyLookOption> = emptyList(),
    val selectedDailyLookId: String? = null,
    val dayToNightAlert: DayToNightAlert? = null,
    val isTransitionApplied: Boolean = false,
    val isSyncingWeather: Boolean = false,
    val weatherSyncNote: String? = null,
    val isSyncingCalendar: Boolean = false,
    val calendarSyncNote: String? = null,
    val customStylingNote: String = "",
    val avoidRecentlyWorn: Boolean = true,
    val tryOnMode: TryOnMode = TryOnMode.USER_PHOTO,
    val recommendationState: StylistRecommendationState = StylistRecommendationState.Idle,
    val analysisState: GarmentAnalysisState = GarmentAnalysisState.Idle,
    val tryOnState: VirtualTryOnState = VirtualTryOnState.Idle,
    val lastWornConfirmation: String? = null,
    val lookSavedConfirmation: String? = null,
) {
    val isUsingLiveContext: Boolean
        get() = selectedWeather.isLive || selectedEvent.isLive

    fun resolveSelectedGarments(wardrobe: List<CapturedGarmentPhoto>): List<CapturedGarmentPhoto> {
        val success = recommendationState as? StylistRecommendationState.Success ?: return emptyList()
        val byId = wardrobe.associateBy { it.id }
        return success.recommendation.selectedItemIds.mapNotNull { byId[it] }
    }
}

object SimulatedContextPresets {
    val weatherScenarios: List<SimulatedWeather> = listOf(
        SimulatedWeather(
            id = "crisp_rain",
            label = "Crisp Rain",
            locationName = "San Francisco, CA",
            temperatureCelsius = 12,
            feelsLikeCelsius = 10,
            condition = "Light rain & coastal breeze",
            humidityPercent = 82,
            windKph = 21,
            precipitationChance = 75,
            climateZone = "Rainy / Wet",
        ),
        SimulatedWeather(
            id = "sunny_warm",
            label = "Warm Sun",
            locationName = "Los Angeles, CA",
            temperatureCelsius = 27,
            feelsLikeCelsius = 28,
            condition = "Clear bright sunshine",
            humidityPercent = 44,
            windKph = 10,
            precipitationChance = 5,
            climateZone = "Warm Arid",
        ),
        SimulatedWeather(
            id = "mild_spring",
            label = "Mild Breeze",
            locationName = "New York, NY",
            temperatureCelsius = 19,
            feelsLikeCelsius = 18,
            condition = "Partly cloudy & pleasant",
            humidityPercent = 55,
            windKph = 14,
            precipitationChance = 15,
            climateZone = "Temperate Mild",
        ),
        SimulatedWeather(
            id = "winter_frost",
            label = "Chilly Frost",
            locationName = "Chicago, IL",
            temperatureCelsius = 2,
            feelsLikeCelsius = -3,
            condition = "Cold dry wind, overcast",
            humidityPercent = 48,
            windKph = 29,
            precipitationChance = 20,
            climateZone = "Cold Winter",
        ),
        SimulatedWeather(
            id = "monsoon_downpour",
            label = "Monsoon Rain",
            locationName = "Mumbai, IN",
            temperatureCelsius = 26,
            feelsLikeCelsius = 29,
            condition = "Warm monsoon showers",
            humidityPercent = 88,
            windKph = 24,
            precipitationChance = 90,
            climateZone = "Monsoon / Humid Rain",
        ),
    )

    val calendarEvents: List<SimulatedCalendarEvent> = listOf(
        SimulatedCalendarEvent(
            id = "client_meeting",
            title = "Executive Strategy Review",
            timeWindow = "10:00 AM – 12:00 PM",
            occasionType = "Work Meeting",
            dressCode = "Smart Business",
            venueNotes = "Air-conditioned downtown boardroom",
        ),
        SimulatedCalendarEvent(
            id = "dinner_date",
            title = "Candlelit Bistro Date",
            timeWindow = "7:30 PM – 10:00 PM",
            occasionType = "Date Night",
            dressCode = "Elevated Chic",
            venueNotes = "Heated patio & intimate indoor lounge",
        ),
        SimulatedCalendarEvent(
            id = "cocktail_party",
            title = "Gallery Opening & Party",
            timeWindow = "8:00 PM – 11:30 PM",
            occasionType = "Party",
            dressCode = "Cocktail Statement",
            venueNotes = "Standing art exhibition with rooftop terrace",
        ),
        SimulatedCalendarEvent(
            id = "casual_brunch",
            title = "Weekend Coffee & Market",
            timeWindow = "11:00 AM – 2:00 PM",
            occasionType = "Casual Outing",
            dressCode = "Relaxed Effortless",
            venueNotes = "Outdoor walking neighborhood & cafe",
        ),
    )
}
