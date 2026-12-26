package com.example.lookbook

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.GeminiClient
import com.example.ai.GeminiSettingsStore
import com.example.ai.SimulatedCalendarEvent
import com.example.ai.SimulatedWeather
import com.example.ai.StyleMood
import com.example.camera.CapturedGarmentPhoto
import com.example.stylist.WardrobeStylingEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "LookbookViewModel"

class LookbookViewModel(
    private val storage: LookbookStorage,
    private val geminiClient: GeminiClient,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LookbookUiState())
    val uiState: StateFlow<LookbookUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val snapshot = storage.load()
            _uiState.update {
                it.copy(
                    savedLooks = snapshot.looks.sortedByDescending { look -> look.createdAtMillis },
                    wearHistory = snapshot.history.sortedByDescending { entry -> entry.wornAtMillis },
                    weeklySchedule = snapshot.weeklySchedule,
                    plannedOutfits = snapshot.plannedOutfits.sortedBy { plan -> plan.dateKey },
                )
            }
        }
    }

    fun selectPlannerSubTab(tab: PlannerSubTab) {
        _uiState.update { it.copy(activePlannerSubTab = tab) }
    }

    fun selectCollectionFilter(collection: LookbookCollection?) {
        _uiState.update { state ->
            val next = if (state.activeCollectionFilter == collection) null else collection
            state.copy(activeCollectionFilter = next)
        }
    }

    fun toggleFavoritesFilter() {
        _uiState.update { it.copy(showFavoritesOnly = !it.showFavoritesOnly) }
    }

    fun clearPlannerStatus() {
        _uiState.update { it.copy(plannerStatusMessage = null, futurePlanError = null) }
    }

    fun saveLook(
        title: String,
        garmentIds: List<String>,
        occasionLabel: String,
        weatherSummary: String,
        stylingSummary: String,
        tryOnImagePath: String?,
        collection: LookbookCollection = LookbookCollection.EVERYDAY,
    ) {
        if (garmentIds.isEmpty()) return
        val newLook = SavedOutfitLook(
            id = "look_${System.currentTimeMillis()}",
            title = title.ifBlank { "Curated Atelier Look" },
            garmentIds = garmentIds,
            occasionLabel = occasionLabel,
            weatherSummary = weatherSummary,
            stylingSummary = stylingSummary,
            tryOnImagePath = tryOnImagePath,
            isFavorite = true,
            collection = collection,
            createdAtMillis = System.currentTimeMillis(),
        )
        _uiState.update { state ->
            val updatedLooks = listOf(newLook) + state.savedLooks
            persist(updatedLooks, state.wearHistory, state.weeklySchedule, state.plannedOutfits)
            state.copy(
                savedLooks = updatedLooks,
                plannerStatusMessage = "Saved \"${newLook.title}\" to ${collection.label}.",
            )
        }
    }

    fun logOutfitWorn(
        outfitTitle: String,
        garmentIds: List<String>,
        occasionLabel: String,
        weatherSummary: String,
        lookId: String? = null,
    ) {
        if (garmentIds.isEmpty()) return
        val now = System.currentTimeMillis()
        val entry = WearLogEntry(
            id = "wear_$now",
            wornAtMillis = now,
            outfitTitle = outfitTitle.ifBlank { "Worn Outfit" },
            garmentIds = garmentIds,
            occasionLabel = occasionLabel,
            weatherSummary = weatherSummary,
            lookId = lookId,
        )
        _uiState.update { state ->
            val updatedHistory = listOf(entry) + state.wearHistory
            val updatedLooks = if (lookId != null) {
                state.savedLooks.map { look ->
                    if (look.id == lookId) {
                        look.copy(wornCount = look.wornCount + 1, lastWornAtMillis = now)
                    } else {
                        look
                    }
                }
            } else {
                state.savedLooks
            }
            persist(updatedLooks, updatedHistory, state.weeklySchedule, state.plannedOutfits)
            state.copy(
                savedLooks = updatedLooks,
                wearHistory = updatedHistory,
            )
        }
    }

    fun logOutfitWornForDate(
        dateKey: String,
        outfitTitle: String,
        garmentIds: List<String>,
        occasionLabel: String,
        weatherSummary: String,
        removeMatchingPlan: Boolean = false,
    ) {
        if (garmentIds.isEmpty()) return
        val todayKey = WardrobeStylingEngine.todayDateKey()
        val wornTimestamp = if (dateKey == todayKey) {
            System.currentTimeMillis()
        } else {
            runCatching {
                val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                val parsed = sdf.parse(dateKey)?.time ?: System.currentTimeMillis()
                parsed + 12L * 60L * 60L * 1000L // midday on selected calendar date
            }.getOrDefault(System.currentTimeMillis())
        }
        val entry = WearLogEntry(
            id = "wear_${dateKey}_${System.currentTimeMillis()}",
            wornAtMillis = wornTimestamp,
            outfitTitle = outfitTitle.ifBlank { "Logged Outfit" },
            garmentIds = garmentIds.distinct(),
            occasionLabel = occasionLabel.ifBlank { "Daily Styling" },
            weatherSummary = weatherSummary.ifBlank { "Calendar Log" },
        )
        _uiState.update { state ->
            val updatedHistory = (listOf(entry) + state.wearHistory)
                .sortedByDescending { it.wornAtMillis }
            val updatedPlans = if (removeMatchingPlan) {
                state.plannedOutfits.filterNot { it.dateKey == dateKey }
            } else {
                state.plannedOutfits
            }
            persist(state.savedLooks, updatedHistory, state.weeklySchedule, updatedPlans)
            state.copy(
                wearHistory = updatedHistory,
                plannedOutfits = updatedPlans,
                selectedCalendarDateKey = dateKey,
                plannerStatusMessage = "Logged \"${entry.outfitTitle}\" as worn on $dateKey.",
            )
        }
    }

    fun attachMirrorSelfieToWearEntry(entryId: String, mirrorSelfiePath: String) {
        if (mirrorSelfiePath.isBlank()) return
        _uiState.update { state ->
            val updatedHistory = state.wearHistory.map { entry ->
                if (entry.id == entryId) entry.copy(mirrorSelfiePath = mirrorSelfiePath) else entry
            }
            persist(state.savedLooks, updatedHistory, state.weeklySchedule, state.plannedOutfits)
            state.copy(
                wearHistory = updatedHistory,
                plannerStatusMessage = "Attached Mirror Selfie to your outfit log.",
            )
        }
    }

    fun toggleFavorite(lookId: String) {
        _uiState.update { state ->
            val updatedLooks = state.savedLooks.map { look ->
                if (look.id == lookId) look.copy(isFavorite = !look.isFavorite) else look
            }
            persist(updatedLooks, state.wearHistory, state.weeklySchedule, state.plannedOutfits)
            state.copy(savedLooks = updatedLooks)
        }
    }

    fun deleteLook(lookId: String) {
        _uiState.update { state ->
            val updatedLooks = state.savedLooks.filterNot { it.id == lookId }
            persist(updatedLooks, state.wearHistory, state.weeklySchedule, state.plannedOutfits)
            state.copy(savedLooks = updatedLooks)
        }
    }

    fun generateOrRefreshWeeklySchedule(
        wardrobe: List<CapturedGarmentPhoto>,
        weather: SimulatedWeather,
        mood: StyleMood,
    ) {
        val schedule = WardrobeStylingEngine.generateWeeklySchedule(wardrobe, weather, mood)
        _uiState.update { state ->
            persist(state.savedLooks, state.wearHistory, schedule, state.plannedOutfits)
            state.copy(
                weeklySchedule = schedule,
                plannerStatusMessage = if (schedule.isNotEmpty()) {
                    "Generated fresh 7-day non-repeating rotation."
                } else {
                    "Add clean clothes in My Closet to generate a 7-day schedule."
                },
            )
        }
    }

    fun swapWeeklyDay(
        dayIndex: Int,
        wardrobe: List<CapturedGarmentPhoto>,
        weather: SimulatedWeather,
        mood: StyleMood,
    ) {
        _uiState.update { state ->
            val updated = state.weeklySchedule.map { day ->
                if (day.dayIndex == dayIndex) {
                    WardrobeStylingEngine.swapDayLook(day, wardrobe, weather, mood)
                } else {
                    day
                }
            }
            persist(state.savedLooks, state.wearHistory, updated, state.plannedOutfits)
            state.copy(weeklySchedule = updated)
        }
    }

    fun selectCalendarDate(dateKey: String) {
        _uiState.update { it.copy(selectedCalendarDateKey = dateKey, futurePlanError = null) }
    }

    fun planOutfitForDate(
        dateKey: String,
        outfitTitle: String,
        garmentIds: List<String>,
        occasionNote: String,
    ) {
        if (garmentIds.isEmpty()) return
        val state = _uiState.value
        val variety = WardrobeStylingEngine.checkCalendarVariety(
            targetDateKey = dateKey,
            candidateGarmentIds = garmentIds,
            wearHistory = state.wearHistory,
            plannedOutfits = state.plannedOutfits,
        )
        val newPlan = PlannedCalendarOutfit(
            id = "plan_${dateKey}_${System.currentTimeMillis()}",
            dateKey = dateKey,
            outfitTitle = outfitTitle.ifBlank { "Planned Look" },
            garmentIds = garmentIds.distinct(),
            occasionNote = occasionNote.trim().ifBlank { "Planned Outfit" },
            varietyNote = variety.summary,
            hasOverlapWarning = !variety.isVaried,
            createdAtMillis = System.currentTimeMillis(),
        )
        _uiState.update { current ->
            val withoutSameDate = current.plannedOutfits.filterNot { it.dateKey == dateKey }
            val updated = (withoutSameDate + newPlan).sortedBy { it.dateKey }
            persist(current.savedLooks, current.wearHistory, current.weeklySchedule, updated)
            current.copy(
                plannedOutfits = updated,
                selectedCalendarDateKey = dateKey,
                plannerStatusMessage = "Scheduled \"${newPlan.outfitTitle}\" for $dateKey.",
            )
        }
    }

    fun deletePlannedOutfit(planId: String) {
        _uiState.update { state ->
            val updated = state.plannedOutfits.filterNot { it.id == planId }
            persist(state.savedLooks, state.wearHistory, state.weeklySchedule, updated)
            state.copy(plannedOutfits = updated)
        }
    }

    fun suggestVariedFutureOutfit(
        dateKey: String,
        occasionNote: String,
        wardrobe: List<CapturedGarmentPhoto>,
        weather: SimulatedWeather,
        mood: StyleMood,
    ) {
        val clean = wardrobe.filterNot { it.inLaundry }
        if (clean.isEmpty()) {
            _uiState.update {
                it.copy(futurePlanError = "Add clean clothes in your Closet to plan future outfits.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingFuturePlan = true, futurePlanError = null) }
            val state = _uiState.value
            val varietyContextIds = WardrobeStylingEngine.checkCalendarVariety(
                targetDateKey = dateKey,
                candidateGarmentIds = clean.map { it.id },
                wearHistory = state.wearHistory,
                plannedOutfits = state.plannedOutfits,
            ).repeatedGarmentIds

            try {
                val prompt = buildFuturePlanPrompt(
                    dateKey = dateKey,
                    occasionNote = occasionNote,
                    wardrobe = clean,
                    weather = weather,
                    mood = mood,
                    avoidIds = varietyContextIds,
                )
                val jsonText = geminiClient.generateStructuredJson(
                    prompt = prompt,
                    systemInstruction = "You are Atelier's wardrobe calendar planner. Recommend a fresh, varied outfit for a future date strictly using valid clean wardrobe IDs while avoiding items worn or planned on adjacent dates.",
                    jsonHintForRest = """{"outfitTitle":"string","garmentIds":["id1","id2"],"varietyNote":"string"}""",
                    temperature = 0.7f,
                )
                val obj = JSONObject(jsonText)
                val validIds = clean.map { it.id }.toSet()
                val arr = obj.optJSONArray("garmentIds")
                val picked = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val id = arr.optString(i)
                            if (id in validIds && id !in this) add(id)
                        }
                    }
                }
                if (picked.isEmpty()) throw IllegalStateException("No valid garment IDs returned.")
                val variety = WardrobeStylingEngine.checkCalendarVariety(
                    targetDateKey = dateKey,
                    candidateGarmentIds = picked,
                    wearHistory = state.wearHistory,
                    plannedOutfits = state.plannedOutfits,
                )
                val aiNote = obj.optString("varietyNote").ifBlank { variety.summary }
                savePlannedResult(
                    dateKey = dateKey,
                    title = obj.optString("outfitTitle", "AI Planned Look"),
                    garmentIds = picked,
                    occasionNote = occasionNote.ifBlank { "AI Curated" },
                    varietyNote = aiNote,
                    hasOverlap = !variety.isVaried,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cloud future plan fell back to local variety engine", e)
                val localLooks = WardrobeStylingEngine.generateDailyLooks(
                    wardrobe = clean,
                    weather = weather,
                    event = SimulatedCalendarEvent(
                        id = "cal_$dateKey",
                        title = occasionNote.ifBlank { "Planned Date" },
                        timeWindow = dateKey,
                        occasionType = occasionNote.ifBlank { "Daily Styling" },
                        dressCode = occasionNote.ifBlank { "Smart Casual" },
                        venueNotes = "",
                    ),
                    mood = mood,
                    avoidRecentlyWorn = true,
                    recentPlannedOrWornIds = varietyContextIds,
                )
                val pick = localLooks.firstOrNull()
                if (pick != null) {
                    val variety = WardrobeStylingEngine.checkCalendarVariety(
                        targetDateKey = dateKey,
                        candidateGarmentIds = pick.itemIds,
                        wearHistory = state.wearHistory,
                        plannedOutfits = state.plannedOutfits,
                    )
                    savePlannedResult(
                        dateKey = dateKey,
                        title = pick.title,
                        garmentIds = pick.itemIds,
                        occasionNote = occasionNote.ifBlank { "Fresh Rotation" },
                        varietyNote = variety.summary,
                        hasOverlap = !variety.isVaried,
                    )
                } else {
                    _uiState.update {
                        it.copy(
                            isGeneratingFuturePlan = false,
                            futurePlanError = e.localizedMessage ?: "Unable to plan outfit for this date.",
                        )
                    }
                }
            }
        }
    }

    private fun savePlannedResult(
        dateKey: String,
        title: String,
        garmentIds: List<String>,
        occasionNote: String,
        varietyNote: String,
        hasOverlap: Boolean,
    ) {
        val newPlan = PlannedCalendarOutfit(
            id = "plan_${dateKey}_${System.currentTimeMillis()}",
            dateKey = dateKey,
            outfitTitle = title,
            garmentIds = garmentIds,
            occasionNote = occasionNote,
            varietyNote = varietyNote,
            hasOverlapWarning = hasOverlap,
            createdAtMillis = System.currentTimeMillis(),
        )
        _uiState.update { current ->
            val withoutDate = current.plannedOutfits.filterNot { it.dateKey == dateKey }
            val updated = (withoutDate + newPlan).sortedBy { it.dateKey }
            persist(current.savedLooks, current.wearHistory, current.weeklySchedule, updated)
            current.copy(
                plannedOutfits = updated,
                isGeneratingFuturePlan = false,
                futurePlanError = null,
                plannerStatusMessage = "Planned \"${newPlan.outfitTitle}\" for $dateKey.",
            )
        }
    }

    private fun buildFuturePlanPrompt(
        dateKey: String,
        occasionNote: String,
        wardrobe: List<CapturedGarmentPhoto>,
        weather: SimulatedWeather,
        mood: StyleMood,
        avoidIds: Set<String>,
    ): String {
        val itemsJson = JSONArray().apply {
            wardrobe.forEach { item ->
                put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.displayTitle)
                        put("category", item.category.key)
                        put("color", item.color)
                        put("tags", JSONArray(item.tags))
                        put("wearCount", item.wearCount)
                    }
                )
            }
        }
        return buildString {
            appendLine("Plan a fresh, varied outfit for future date: $dateKey.")
            appendLine("Occasion / Note: ${occasionNote.ifBlank { "General day styling" }}")
            appendLine("Expected Weather: ${weather.temperatureCelsius}°C ${weather.label} (${weather.climateZone})")
            appendLine("Mood Preference: ${mood.displayName}")
            if (avoidIds.isNotEmpty()) {
                appendLine("AVOID REPEATING THESE RECENTLY WORN OR NEARBY PLANNED IDs: ${avoidIds.joinToString(", ")}")
            }
            appendLine("CLEAN CLOSET:")
            appendLine(itemsJson.toString(2))
        }
    }

    suspend fun exportBackupJson(): JSONObject = storage.exportJson()

    suspend fun importBackupJson(root: JSONObject) {
        val merged = storage.importJson(root)
        _uiState.update {
            it.copy(
                savedLooks = merged.looks,
                wearHistory = merged.history,
                weeklySchedule = merged.weeklySchedule,
                plannedOutfits = merged.plannedOutfits,
            )
        }
    }

    private fun persist(
        looks: List<SavedOutfitLook>,
        history: List<WearLogEntry>,
        weekly: List<WeeklyPlanDay>,
        planned: List<PlannedCalendarOutfit>,
    ) {
        viewModelScope.launch {
            try {
                storage.save(looks, history, weekly, planned)
            } catch (e: java.io.IOException) {
                _uiState.update { it.copy(plannerStatusMessage = "Could not save changes. Check device storage.") }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                LookbookViewModel(
                    storage = LookbookStorage(app.applicationContext),
                    geminiClient = GeminiClient(GeminiSettingsStore(app.applicationContext)),
                )
            }
        }
    }
}
