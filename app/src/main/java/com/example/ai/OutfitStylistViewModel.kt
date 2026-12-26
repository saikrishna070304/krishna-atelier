package com.example.ai

import android.content.Context
import com.example.stylist.StyleMemory
import com.example.camera.LocalCutout
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.camera.CapturedGarmentPhoto
import com.example.context.ContextSyncService
import com.example.lookbook.SavedOutfitLook
import com.example.stylist.WardrobeStylingEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.DateFormat
import java.util.Date
import com.example.Fit
import com.example.privatePrefs
import kotlin.math.max

private const val TAG = "OutfitStylistVM"
private const val MAX_ANALYSIS_IMAGE_DIM = 1024

class OutfitStylistViewModel(
    private val appContext: Context,
    private val contextSyncService: ContextSyncService,
    private val geminiClient: GeminiClient,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        OutfitStylistUiState(
            votes = StyleMemory.read(appContext),
            dayToNightAlert = WardrobeStylingEngine.detectDayToNightAlert(
                events = SimulatedContextPresets.calendarEvents,
                weather = SimulatedContextPresets.weatherScenarios.first(),
            ),
        )
    )
    val uiState: StateFlow<OutfitStylistUiState> = _uiState.asStateFlow()

    private var plans = emptySet<String>()
    private var favorites = emptyList<SavedOutfitLook>()
    private var available = emptyList<CapturedGarmentPhoto>()

    private fun personalized(items:List<CapturedGarmentPhoto>,votes:Map<String,Int>):StyleMemory.Preferences {
        val fit=Fit.read(appContext)
        return StyleMemory.fit(items,votes,favorites).copy(
            cut=if(appContext.privatePrefs.contains("fit")) fit.fit else "",
            size=fit.size,shoe=fit.shoe,preferred=appContext.privatePrefs.getStringSet("palette",emptySet()).orEmpty().toSet())
    }
    fun updatePersonalization() {
        _uiState.update { it.copy(profile=personalized(available,it.votes)) }
        refreshDailyLooks(available)
    }

    fun wardrobeChanged(items: List<CapturedGarmentPhoto>, upcoming: Set<String>, looks: List<SavedOutfitLook>) {
        val grew = items.size > available.size
        plans = upcoming
        favorites = looks
        available = items
        val state = _uiState.value
        val ids = items.filterNot { it.inLaundry }.map { it.id }.toSet()
        val current = (state.recommendationState as? StylistRecommendationState.Success)?.recommendation
        val missing = current?.selectedItemIds?.any { it !in ids } == true
        _uiState.update { it.copy(profile=personalized(items, it.votes),
            pinned=it.pinned?.takeIf { pin -> pin.ids.all { id -> id in ids } }) }
        refreshDailyLooks(items, keepSelection = !grew && !missing && current != null)
    }

    fun vote(items: List<CapturedGarmentPhoto>, rating: Int) {
        val votes = StyleMemory.vote(appContext,items.map { it.id },rating)
        _uiState.update { it.copy(votes=votes,profile=personalized(available,votes)) }
        refreshDailyLooks(available,keepSelection=true)
    }

    internal val undoStack=androidx.compose.runtime.mutableStateListOf<com.example.Decision>()
    fun undoDecision(book:com.example.lookbook.LookbookViewModel) {
        if(undoStack.isEmpty()) return
        val change=undoStack.removeAt(0)
        val parts=change.ids.mapNotNull { id -> available.find { it.id==id } }
        if(parts.size==change.ids.size && _uiState.value.votes[StyleMemory.key(change.ids)]==change.rating) {
            vote(parts,change.before)
            mix(parts)
        }
        // Never remove a look that has since been edited, worn or scheduled.
        change.saved?.let { look ->
            val state=book.uiState.value
            if(look in state.savedLooks && state.plannedOutfits.none { it.garmentIds.toSet()==change.ids.toSet() }) {
                if(change.created) book.deleteLook(look.id) else book.toggleFavorite(look.id)
            }
        }
    }

    fun pin(pin: PinnedOutfit?) { _uiState.update { it.copy(pinned=pin) } }

    fun nextLook() {
        val state = _uiState.value
        val options = state.dailyLooks
        if (options.isEmpty()) return
        val current = state.resolveSelectedGarments(available).map { it.id }.toSet()
        val index = options.indexOfFirst { it.itemIds.toSet() == current }
        selectDailyLook(options[(index+1)%options.size])
    }

    fun mix(pieces: List<CapturedGarmentPhoto>) {
        if (pieces.isEmpty() || pieces.any { it.inLaundry }) return
        val state = _uiState.value
        val harmony = WardrobeStylingEngine.evaluateColorHarmony(pieces)
        val look = DailyLookOption("mix","My combination",pieces.map { it.id },state.selectedMood.displayName,
            harmony, stylingSummary = pieces.joinToString(" · ") { it.displayTitle }, matchScore = harmony.score)
        selectDailyLook(look)
    }

    fun refreshDailyLooks(
        wardrobe: List<CapturedGarmentPhoto>,
        recentOrPlannedIds: Set<String> = plans,
        keepSelection: Boolean = false,
        forceFeatureGarmentId: String? = null,
    ) {
        val state = _uiState.value
        val alert = WardrobeStylingEngine.detectDayToNightAlert(
            events = state.calendarPresets,
            weather = state.selectedWeather,
        )
        val looks = WardrobeStylingEngine.generateDailyLooks(
            preferences = state.profile,
            wardrobe = wardrobe,
            weather = state.selectedWeather,
            event = state.selectedEvent,
            mood = state.selectedMood,
            avoidRecentlyWorn = state.avoidRecentlyWorn,
            recentPlannedOrWornIds = recentOrPlannedIds,
            forceFeatureGarmentId = forceFeatureGarmentId,
            transitionMode = state.isTransitionApplied,
        )
        val first = looks.firstOrNull()
        _uiState.update {
            it.copy(
                dailyLooks = looks,
                selectedDailyLookId = if (keepSelection) state.selectedDailyLookId else first?.id,
                dayToNightAlert = alert,
                recommendationState = if (keepSelection) state.recommendationState else if (first == null)
                    StylistRecommendationState.Idle else StylistRecommendationState.Success(
                        dailyLookToRecommendation(first,state.selectedWeather,state.selectedEvent)),
                tryOnState = if (keepSelection) state.tryOnState else VirtualTryOnState.Idle,
            )
        }
    }

    fun selectDailyLook(look: DailyLookOption) {
        val state = _uiState.value
        val rec = dailyLookToRecommendation(look, state.selectedWeather, state.selectedEvent)
        _uiState.update {
            it.copy(
                selectedDailyLookId = look.id,
                recommendationState = StylistRecommendationState.Success(rec),
                tryOnState = VirtualTryOnState.Idle,
                lastWornConfirmation = null,
                lookSavedConfirmation = null,
            )
        }
    }

    fun selectMood(mood: StyleMood, wardrobe: List<CapturedGarmentPhoto>) {
        _uiState.update {
            it.copy(
                selectedMood = mood,
                isTransitionApplied = false,
                lastWornConfirmation = null,
                lookSavedConfirmation = null,
            )
        }
        refreshDailyLooks(wardrobe)
    }

    fun applyDayToNightTransition(wardrobe: List<CapturedGarmentPhoto>) {
        val state = _uiState.value
        val looks = WardrobeStylingEngine.generateDailyLooks(
            preferences = state.profile,
            wardrobe = wardrobe,
            weather = state.selectedWeather,
            event = state.selectedEvent,
            mood = state.selectedMood,
            avoidRecentlyWorn = state.avoidRecentlyWorn,
            transitionMode = true,
        )
        val transitionLook = looks.firstOrNull()
        _uiState.update {
            it.copy(
                isTransitionApplied = true,
                tryOnState = VirtualTryOnState.Idle,
                dailyLooks = looks,
                selectedDailyLookId = transitionLook?.id,
                recommendationState = if (transitionLook != null) {
                    StylistRecommendationState.Success(
                        dailyLookToRecommendation(transitionLook, state.selectedWeather, state.selectedEvent)
                    )
                } else {
                    it.recommendationState
                },
                customStylingNote = "Day-to-Night transition look with removable evening layer",
            )
        }
    }

    fun styleSpecificGarmentToday(
        garment: CapturedGarmentPhoto,
        wardrobe: List<CapturedGarmentPhoto>,
    ) {
        val state = _uiState.value
        val looks = WardrobeStylingEngine.generateDailyLooks(
            preferences = state.profile,
            wardrobe = wardrobe,
            weather = state.selectedWeather,
            event = state.selectedEvent,
            mood = state.selectedMood,
            recentPlannedOrWornIds = plans,
            avoidRecentlyWorn = true,
            forceFeatureGarmentId = garment.id,
        )
        val featured = looks.firstOrNull()
        _uiState.update {
            it.copy(
                dailyLooks = looks,
                selectedDailyLookId = featured?.id,
                customStylingNote = "Feature my ${garment.displayTitle}",
                recommendationState = if (featured != null) {
                    StylistRecommendationState.Success(
                        dailyLookToRecommendation(featured, state.selectedWeather, state.selectedEvent)
                            .copy(outfitTitle = "Featuring ${garment.displayTitle}")
                    )
                } else {
                    it.recommendationState
                },
                tryOnState = VirtualTryOnState.Idle,
            )
        }
    }

    fun loadSavedLookIntoStylist(look: SavedOutfitLook) {
        val rec = OutfitRecommendation(
            outfitTitle = look.title,
            selectedItemIds = look.garmentIds,
            stylingSummary = look.stylingSummary,
            weatherAdaptationTip = "Saved for ${look.weatherSummary}",
            occasionAlignmentNote = "Collection: ${look.collection.label} · ${look.occasionLabel}",
            colorHarmonyNote = "Reloaded from your Atelier Lookbook.",
            repeatCheckNote = if (look.wornCount > 0) "Previously worn ${look.wornCount}× — ready to style again." else "Fresh look ready to wear.",
            suggestedAdditions = emptyList(),
            confidenceScore = 95,
        )
        val tryOnBitmap = look.tryOnImagePath?.takeIf { File(it).exists() }?.let {
            BitmapFactory.decodeFile(it)
        }
        _uiState.update {
            it.copy(
                recommendationState = StylistRecommendationState.Success(rec),
                tryOnState = if (tryOnBitmap != null) {
                    VirtualTryOnState.Success(tryOnBitmap, look.tryOnImagePath)
                } else {
                    VirtualTryOnState.Idle
                },
                lastWornConfirmation = null,
                lookSavedConfirmation = null,
            )
        }
    }

    fun loadCustomMatchedOutfit(
        outfitTitle: String,
        garmentIds: List<String>,
        stylingSummary: String,
        sourceLabel: String,
    ) {
        if (garmentIds.isEmpty()) return
        val rec = OutfitRecommendation(
            outfitTitle = outfitTitle.ifBlank { "Curated Look" },
            selectedItemIds = garmentIds.distinct(),
            stylingSummary = stylingSummary.ifBlank { "Loaded into your Atelier Virtual Try-On studio." },
            weatherAdaptationTip = "Ready to try on and layer for ${_uiState.value.selectedWeather.temperatureCelsius}°C ${_uiState.value.selectedWeather.label}.",
            occasionAlignmentNote = sourceLabel,
            colorHarmonyNote = "Styled from $sourceLabel.",
            repeatCheckNote = "Tap Virtual Try-On below to preview yourself wearing this look.",
            suggestedAdditions = emptyList(),
            confidenceScore = 94,
        )
        _uiState.update {
            it.copy(
                recommendationState = StylistRecommendationState.Success(rec),
                tryOnState = VirtualTryOnState.Idle,
                lastWornConfirmation = null,
                lookSavedConfirmation = null,
            )
        }
    }

    fun setTryOnMode(mode: TryOnMode) {
        _uiState.update { it.copy(tryOnMode = mode, tryOnState = VirtualTryOnState.Idle) }
    }

    fun selectWeather(weather: SimulatedWeather, wardrobe: List<CapturedGarmentPhoto> = emptyList()) {
        _uiState.update {
            it.copy(
                selectedWeather = weather,
                dayToNightAlert = WardrobeStylingEngine.detectDayToNightAlert(it.calendarPresets, weather),
                lastWornConfirmation = null,
                lookSavedConfirmation = null,
            )
        }
        if (wardrobe.isNotEmpty()) refreshDailyLooks(wardrobe)
    }

    fun selectCalendarEvent(event: SimulatedCalendarEvent, wardrobe: List<CapturedGarmentPhoto> = emptyList()) {
        _uiState.update {
            it.copy(
                selectedEvent = event,
                lastWornConfirmation = null,
                lookSavedConfirmation = null,
            )
        }
        if (wardrobe.isNotEmpty()) refreshDailyLooks(wardrobe)
    }

    fun addCustomCalendarEvent(
        title: String,
        timeWindow: String,
        occasionType: String,
        dressCode: String,
        venueNotes: String,
        wardrobe: List<CapturedGarmentPhoto> = emptyList(),
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        val event = SimulatedCalendarEvent(
            id = "custom_${System.currentTimeMillis()}",
            title = cleanTitle,
            timeWindow = timeWindow.trim().ifBlank { "Today" },
            occasionType = occasionType.trim().ifBlank { "Custom Event" },
            dressCode = dressCode.trim().ifBlank { "Smart Casual" },
            venueNotes = venueNotes.trim().ifBlank { "Added to your daily agenda" },
            isLive = true,
        )
        _uiState.update { state ->
            val updated = listOf(event) + state.calendarPresets
            state.copy(
                calendarPresets = updated,
                selectedEvent = event,
                dayToNightAlert = WardrobeStylingEngine.detectDayToNightAlert(updated, state.selectedWeather),
                calendarSyncNote = "Added \"$cleanTitle\" to your schedule.",
            )
        }
        if (wardrobe.isNotEmpty()) refreshDailyLooks(wardrobe)
    }

    fun syncLiveWeather(wardrobe: List<CapturedGarmentPhoto> = emptyList()) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingWeather = true, weatherSyncNote = null) }
            val result = contextSyncService.fetchLiveWeather()
            result.fold(
                onSuccess = { liveWeather ->
                    _uiState.update { state ->
                        val withoutOldLive = state.weatherPresets.filterNot { it.id == "live_weather" }
                        state.copy(
                            isSyncingWeather = false,
                            weatherPresets = listOf(liveWeather) + withoutOldLive,
                            selectedWeather = liveWeather,
                            dayToNightAlert = WardrobeStylingEngine.detectDayToNightAlert(state.calendarPresets, liveWeather),
                            weatherSyncNote = "Live weather: ${liveWeather.locationName} (${liveWeather.temperatureCelsius}°C · ${liveWeather.climateZone})",
                        )
                    }
                    if (wardrobe.isNotEmpty()) refreshDailyLooks(wardrobe)
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSyncingWeather = false,
                            weatherSyncNote = error.localizedMessage ?: "Unable to fetch live weather right now.",
                        )
                    }
                },
            )
        }
    }

    fun syncWeatherByCity(cityQuery: String, wardrobe: List<CapturedGarmentPhoto> = emptyList()) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingWeather = true, weatherSyncNote = null) }
            val result = contextSyncService.fetchWeatherForCity(cityQuery)
            result.fold(
                onSuccess = { cityWeather ->
                    _uiState.update { state ->
                        val withoutOldLive = state.weatherPresets.filterNot { it.id == "live_weather" }
                        state.copy(
                            isSyncingWeather = false,
                            weatherPresets = listOf(cityWeather) + withoutOldLive,
                            selectedWeather = cityWeather,
                            dayToNightAlert = WardrobeStylingEngine.detectDayToNightAlert(state.calendarPresets, cityWeather),
                            weatherSyncNote = "Synced ${cityWeather.locationName}: ${cityWeather.temperatureCelsius}°C · ${cityWeather.climateZone}",
                        )
                    }
                    if (wardrobe.isNotEmpty()) refreshDailyLooks(wardrobe)
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSyncingWeather = false,
                            weatherSyncNote = error.localizedMessage ?: "City weather sync failed.",
                        )
                    }
                },
            )
        }
    }

    fun notifyLocationDenied(message: String) {
        _uiState.update { it.copy(weatherSyncNote = message) }
    }

    fun syncDeviceCalendar(wardrobe: List<CapturedGarmentPhoto> = emptyList()) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingCalendar = true, calendarSyncNote = null) }
            val result = contextSyncService.fetchUpcomingCalendarEvents()
            result.fold(
                onSuccess = { liveEvents ->
                    if (liveEvents.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                isSyncingCalendar = false,
                                calendarSyncNote = "No events found in the next 48 hours — add a custom event or pick a preset.",
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            val nonLive = state.calendarPresets.filterNot { it.id.startsWith("live_cal_") }
                            val merged = liveEvents + nonLive
                            state.copy(
                                isSyncingCalendar = false,
                                calendarPresets = merged,
                                selectedEvent = liveEvents.first(),
                                dayToNightAlert = WardrobeStylingEngine.detectDayToNightAlert(merged, state.selectedWeather),
                                calendarSyncNote = "Synced ${liveEvents.size} upcoming calendar event(s).",
                            )
                        }
                        if (wardrobe.isNotEmpty()) refreshDailyLooks(wardrobe)
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSyncingCalendar = false,
                            calendarSyncNote = error.localizedMessage ?: "Unable to read calendar events.",
                        )
                    }
                },
            )
        }
    }

    fun notifyCalendarDenied(message: String) {
        _uiState.update { it.copy(calendarSyncNote = message) }
    }

    fun updateCustomNote(note: String) {
        _uiState.update { it.copy(customStylingNote = note) }
    }

    fun toggleAvoidRecentlyWorn(enabled: Boolean) {
        _uiState.update { it.copy(avoidRecentlyWorn = enabled) }
        refreshDailyLooks(available)
    }

    fun notifyOutfitLogged(confirmationText: String) {
        _uiState.update { it.copy(lastWornConfirmation = confirmationText) }
    }

    fun notifyLookSaved(confirmationText: String) {
        _uiState.update { it.copy(lookSavedConfirmation = confirmationText) }
    }

    fun clearAnalysisState() {
        _uiState.update { it.copy(analysisState = GarmentAnalysisState.Idle) }
    }

    fun generateOutfitRecommendation(
        wardrobe: List<CapturedGarmentPhoto>,
        requestFreshAlternative: Boolean = false,
        plannedUpcomingIds: Set<String> = emptySet(),
    ) {
        if (wardrobe.isEmpty()) {
            _uiState.update {
                it.copy(
                    recommendationState = StylistRecommendationState.Error(
                        "Your closet is empty. Capture or import at least one garment first."
                    )
                )
            }
            return
        }

        val cleanWardrobe = wardrobe.filterNot { it.inLaundry }
        if (cleanWardrobe.isEmpty()) {
            _uiState.update {
                it.copy(
                    recommendationState = StylistRecommendationState.Error(
                        "All garments are currently marked In Laundry. Tap Wash All in your Closet to curate an outfit."
                    )
                )
            }
            return
        }

        val snapshotState = _uiState.value
        val previousIds = (snapshotState.recommendationState as? StylistRecommendationState.Success)
            ?.recommendation
            ?.selectedItemIds
            .orEmpty()

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    recommendationState = StylistRecommendationState.Loading,
                    tryOnState = VirtualTryOnState.Idle,
                    lastWornConfirmation = null,
                    lookSavedConfirmation = null,
                )
            }
            try {
                val prompt = buildRecommendationPrompt(
                    wardrobe = cleanWardrobe,
                    weather = snapshotState.selectedWeather,
                    event = snapshotState.selectedEvent,
                    mood = snapshotState.selectedMood,
                    customNote = snapshotState.customStylingNote,
                    avoidRecentlyWorn = snapshotState.avoidRecentlyWorn,
                    previousSelectionIds = if (requestFreshAlternative) previousIds else emptyList(),
                    plannedUpcomingIds = plannedUpcomingIds,
                    transitionMode = snapshotState.isTransitionApplied,
                )

                val jsonText = geminiClient.generateStructuredJson(
                    prompt = prompt,
                    systemInstruction = "You are Atelier, an editorial personal wardrobe stylist. " +
                        "Curate practical, stylish outfit pairings strictly using valid IDs from the user's clean closet.",
                    jsonHintForRest = """{"outfitTitle":"string","selectedItemIds":["id"],"stylingSummary":"string","weatherAdaptationTip":"string","occasionAlignmentNote":"string","colorHarmonyNote":"string","repeatCheckNote":"string","suggestedAdditions":["string"],"confidenceScore":92}""",
                    temperature = 0.7f,
                )

                val parsed = parseOutfitRecommendation(jsonText, cleanWardrobe, snapshotState.selectedWeather)
                _uiState.update {
                    it.copy(recommendationState = StylistRecommendationState.Success(parsed))
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Outfit recommendation timed out", e)
                _uiState.update {
                    it.copy(
                        recommendationState = StylistRecommendationState.Error(
                            "Outfit curation timed out after 60 seconds. Please try again."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini outfit recommendation failed", e)
                _uiState.update {
                    it.copy(
                        recommendationState = StylistRecommendationState.Error(
                            e.localizedMessage ?: "Failed to generate outfit recommendation via Gemini."
                        )
                    )
                }
            }
        }
    }

    fun useLocalPreview(image: Bitmap) {
        val request = _uiState.value.recommendationState
        _uiState.update { it.copy(tryOnState=VirtualTryOnState.Generating) }
        viewModelScope.launch {
            val saved = persistTryOnPreview(image)
            _uiState.update {
                if (it.recommendationState != request || it.tryOnState !is VirtualTryOnState.Generating) it
                else it.copy(tryOnState=VirtualTryOnState.Success(image,saved))
            }
        }
    }

    internal val portraits=DailyPortraits()

    internal suspend fun showDaily(shot:DailyShot,items:List<CapturedGarmentPhoto>) {
        portraits.show(shot) {
            val photos=mutableListOf<Bitmap>()
            try {
                check(items.size in 1..6)
                for(path in listOf(shot.source)+items.map {it.filePath}) {
                    photos.add(checkNotNull(decodeScaledBitmap(path)) {"A reference image is missing. Check your photo and closet."})
                }
                geminiClient.generateTryOnImage(studioInstructions(items),photos,daily=true)
            } finally { photos.forEach { it.recycle() } }
        }
    }

    fun generateVirtualTryOn(
        userPortraitPath: String?,
        selectedGarments: List<CapturedGarmentPhoto>,
        outfitTitle: String,
        onVirtualSelfieSuccess: (() -> Unit)? = null,
    ) {
        if (selectedGarments.isEmpty()) {
            _uiState.update {
                it.copy(tryOnState = VirtualTryOnState.Error("No garments selected for virtual try-on."))
            }
            return
        }

        val stateSnapshot = _uiState.value
        val useStudioModel = stateSnapshot.tryOnMode == TryOnMode.STUDIO_MODEL || userPortraitPath.isNullOrBlank()
        val currentWeather = stateSnapshot.selectedWeather
        val currentEvent = stateSnapshot.selectedEvent

        viewModelScope.launch {
            _uiState.update { it.copy(tryOnState = VirtualTryOnState.Generating) }
            try {
                val inputBitmaps = mutableListOf<Bitmap>()
                if (!useStudioModel && !userPortraitPath.isNullOrBlank()) {
                    val portraitBitmap = decodeScaledBitmap(userPortraitPath)
                        ?: throw IllegalStateException("Could not decode your portrait photo.")
                    inputBitmaps += portraitBitmap
                }
                val garmentPairs = selectedGarments.take(6).mapNotNull { garment ->
                    decodeScaledBitmap(garment.filePath)?.let { bmp -> garment to bmp }
                }
                if (garmentPairs.size != selectedGarments.size) {
                    throw IllegalStateException("Could not load the selected garment photos.")
                }
                garmentPairs.forEach { (_, bmp) -> inputBitmaps += bmp }

                val garmentDescriptions = garmentPairs.joinToString("\n") { (item, _) ->
                    val details = listOf(item.displayTitle, item.color, item.fabric)
                        .filter { it.isNotBlank() }
                        .joinToString(", ")
                    "- ${item.category.key}: $details"
                }

                val promptText = buildString {
                    appendLine("Create a photorealistic, high-fashion editorial Virtual Try-On photograph.")
                    if (!useStudioModel) {
                        appendLine("The FIRST image is the user's full-body or portrait photo. Preserve their exact face, identity, hair, skin tone, and natural body proportions faithfully.")
                        appendLine("The FOLLOWING images are the exact garments from their closet to dress them in:")
                    } else {
                        appendLine("Render a natural full-body fashion studio model wearing the EXACT garments shown in the provided images:")
                    }
                    appendLine(garmentDescriptions)
                    appendLine("Outfit concept: $outfitTitle (${stateSnapshot.selectedMood.displayName}) for ${currentEvent.occasionType} in ${currentWeather.condition}, ${currentWeather.temperatureCelsius}°C.")
                    appendLine("Render realistic fabric drape, natural creases, authentic fit, shadows, and studio lighting—never flat cut-and-paste stickers.")
                }

                val generatedBitmap = geminiClient.generateTryOnImage(
                    prompt = promptText,
                    images = inputBitmaps,
                )
                if (_uiState.value.recommendationState != stateSnapshot.recommendationState ||
                    _uiState.value.tryOnState !is VirtualTryOnState.Generating) return@launch
                val savedPath = persistTryOnPreview(generatedBitmap)
                if (_uiState.value.recommendationState != stateSnapshot.recommendationState ||
                    _uiState.value.tryOnState !is VirtualTryOnState.Generating) return@launch
                onVirtualSelfieSuccess?.invoke()
                _uiState.update {
                    it.copy(
                        tryOnState = VirtualTryOnState.Success(
                            previewBitmap = generatedBitmap,
                            savedImagePath = savedPath,
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Virtual try-on timed out", e)
                _uiState.update {
                    it.copy(
                        tryOnState = VirtualTryOnState.Error(
                            "Virtual try-on timed out after 60 seconds. Please try again."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Virtual try-on generation failed", e)
                _uiState.update {
                    it.copy(
                        tryOnState = VirtualTryOnState.Error(
                            e.localizedMessage ?: "Virtual try-on failed."
                        )
                    )
                }
            }
        }
    }

    fun analyzeGarmentPhoto(
        photo: CapturedGarmentPhoto,
        onMetadataExtracted: (String, AnalyzedGarmentMetadata) -> Unit,
        onError: ((String) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(analysisState = GarmentAnalysisState.Analyzing(photo.id))
            }
            try {
                val bitmap = decodeScaledBitmap(photo.filePath)
                    ?: throw IllegalStateException("Could not decode the garment photo.")

                val jsonText = geminiClient.generateStructuredJson(
                    prompt = "Inspect this garment photo (${photo.category.key}) and return accurate digital closet metadata including garment name, categoryKey, color, colorHex, pattern, aesthetic style, fabric (leave blank if unsure), warmthLevel, formality, isRainGear boolean, styleNotes, and suggestedTags.",
                    systemInstruction = "You are a fashion archivist inspecting a single garment photograph. Return concise, accurate visual clothing metadata.",
                    jsonHintForRest = """{"title":"string","categoryKey":"top|bottom|outerwear|dress|shoes|accessory","color":"string","colorHex":"#RRGGBB","pattern":"string","aesthetic":"string","fabric":"string","warmthLevel":"Lightweight|Midweight|Warm|Heavy Winter","formality":"Casual|Smart Casual|Business|Cocktail / Evening","isRainGear":false,"styleNotes":"string","suggestedTags":["casual","autumn"]}""",
                    temperature = 0.3f,
                    images = listOf(bitmap),
                )

                val parsed = parseGarmentMetadata(jsonText)
                onMetadataExtracted(photo.id, parsed)
                _uiState.update {
                    it.copy(analysisState = GarmentAnalysisState.Success(photo.id, parsed))
                }
            } catch (e: TimeoutCancellationException) {
                val msg = "Garment vision scan timed out after 60 seconds."
                Log.e(TAG, msg, e)
                onError?.invoke(msg)
                _uiState.update { it.copy(analysisState = GarmentAnalysisState.Error(msg)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to scan garment photo with Gemini Vision."
                Log.e(TAG, "Gemini garment analysis failed", e)
                onError?.invoke(msg)
                _uiState.update { it.copy(analysisState = GarmentAnalysisState.Error(msg)) }
            }
        }
    }

    private fun dailyLookToRecommendation(
        look: DailyLookOption,
        weather: SimulatedWeather,
        event: SimulatedCalendarEvent,
    ): OutfitRecommendation = OutfitRecommendation(
        outfitTitle = look.title,
        selectedItemIds = look.itemIds,
        stylingSummary = look.stylingSummary,
        weatherAdaptationTip = buildString {
            append("Tuned for ${weather.temperatureCelsius}°C ${weather.label} (${weather.climateZone}).")
            if (!look.rainGearNote.isNullOrBlank()) append(" ${look.rainGearNote}.")
        },
        occasionAlignmentNote = "Aligned with ${event.title} (${event.dressCode}) and ${look.moodLabel} mood.",
        colorHarmonyNote = "${look.harmony.score}% ${look.harmony.paletteLabel}",
        repeatCheckNote = look.transitionNote ?: "Weighted for fresh, non-repeating closet rotation.",
        suggestedAdditions = listOfNotNull(look.rainGearNote),
        confidenceScore = look.matchScore,
        rainGearNote = look.rainGearNote,
    )

    private suspend fun persistTryOnPreview(bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
        try {
            val dir = File(appContext.filesDir, "tryon_previews").apply {
                if (!exists()) mkdirs()
            }
            val file = File(dir, "tryon_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            file.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save try-on preview image", e)
            null
        }
    }

    private fun buildRecommendationPrompt(
        wardrobe: List<CapturedGarmentPhoto>,
        weather: SimulatedWeather,
        event: SimulatedCalendarEvent,
        mood: StyleMood,
        customNote: String,
        avoidRecentlyWorn: Boolean,
        previousSelectionIds: List<String>,
        plannedUpcomingIds: Set<String>,
        transitionMode: Boolean,
    ): String {
        val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM)
        val wardrobeJson = JSONArray().apply {
            wardrobe.forEach { item ->
                put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("category", item.category.key)
                        put("title", item.displayTitle)
                        put("tags", JSONArray(item.tags))
                        put("colorHex", item.colorHex)
                        put("isRainGear", item.effectiveRainGear)
                        if (item.color.isNotBlank()) put("color", item.color)
                        if (item.pattern.isNotBlank()) put("pattern", item.pattern)
                        if (item.aesthetic.isNotBlank()) put("style", item.aesthetic)
                        if (item.fabric.isNotBlank()) put("fabric", item.fabric)
                        if (item.warmthLevel.isNotBlank()) put("warmthLevel", item.warmthLevel)
                        if (item.formality.isNotBlank()) put("formality", item.formality)
                        if (item.styleNotes.isNotBlank()) put("styleNotes", item.styleNotes)
                        put("wearCount", item.wearCount)
                        item.lastWornAtMillis?.let { wornAt ->
                            put("lastWornDate", dateFormat.format(Date(wornAt)))
                        }
                    }
                )
            }
        }

        return buildString {
            appendLine("Curate the best outfit pairing from the user's clean, available digital closet.")
            appendLine("TODAY'S MOOD: ${mood.displayName}")
            appendLine("WEATHER: ${weather.temperatureCelsius}°C (feels like ${weather.feelsLikeCelsius}°C), ${weather.condition}, Climate: ${weather.climateZone}, Rain: ${weather.precipitationChance}%, Wind: ${weather.windKph} km/h")
            appendLine("CALENDAR EVENT: ${event.occasionType}, Dress Code: ${event.dressCode}")
            if (transitionMode) {
                appendLine("DAY-TO-NIGHT TRANSITION ACTIVE: Build an outfit that transitions seamlessly from daytime work/activity to evening wear with a removable layer or accessory.")
            }
            if (WardrobeStylingEngine.isRainyWeather(weather)) {
                appendLine("RAIN GEAR RULE: Weather is rainy/monsoon — automatically attach any available isRainGear garment or umbrella from the closet, or include a compact umbrella in suggestedAdditions.")
            }
            appendLine("AVAILABLE CLEAN CLOSET:")
            appendLine(wardrobeJson.toString(2))
            appendLine("STYLING RULES:")
            appendLine("- Select ONLY item IDs from AVAILABLE CLEAN CLOSET.")
            appendLine("- Weight heavily for Today's Mood (${mood.displayName}), garment tags, color harmony, and thermal fit.")
            if (avoidRecentlyWorn) {
                appendLine("- Prioritize unworn or lowest wearCount pieces to maximize closet variety.")
            }
            if (plannedUpcomingIds.isNotEmpty()) {
                appendLine("- Avoid repeating these items already planned on nearby calendar dates if alternatives exist: ${plannedUpcomingIds.joinToString(", ")}")
            }
            if (previousSelectionIds.isNotEmpty()) {
                appendLine("- User asked for a NEW alternative pairing different from: ${previousSelectionIds.joinToString(", ")}")
            }
            if (customNote.isNotBlank()) appendLine("- User styling note: $customNote")
        }
    }

    private fun parseOutfitRecommendation(
        jsonString: String,
        wardrobe: List<CapturedGarmentPhoto>,
        weather: SimulatedWeather,
    ): OutfitRecommendation {
        val json = JSONObject(jsonString)
        val validIds = wardrobe.map { it.id }.toSet()
        val rawSelected = json.optJSONArray("selectedItemIds")
        val selectedIds = buildList {
            if (rawSelected != null) {
                for (i in 0 until rawSelected.length()) {
                    val id = rawSelected.optString(i)
                    if (id in validIds && id !in this) add(id)
                }
            }
        }.toMutableList()

        // Auto-attach rain gear if weather is rainy/monsoon and user owns clean rain gear not yet included
        var rainNote: String? = null
        if (WardrobeStylingEngine.isRainyWeather(weather)) {
            val rainItem = wardrobe.firstOrNull { it.effectiveRainGear && it.id !in selectedIds }
            if (rainItem != null) {
                selectedIds.add(rainItem.id)
                rainNote = "Auto-layered Rain Gear: ${rainItem.displayTitle}"
            } else if (selectedIds.any { id -> wardrobe.firstOrNull { it.id == id }?.effectiveRainGear == true }) {
                rainNote = "Rain-ready layering included"
            } else {
                rainNote = "Rainy Forecast: Add a compact umbrella"
            }
        }

        val additionsArray = json.optJSONArray("suggestedAdditions")
        val suggestedAdditions = buildList {
            if (additionsArray != null) {
                for (i in 0 until additionsArray.length()) {
                    val value = additionsArray.optString(i).trim()
                    if (value.isNotBlank()) add(value)
                }
            }
        }

        return OutfitRecommendation(
            outfitTitle = json.optString("outfitTitle", "Curated Atelier Look"),
            selectedItemIds = selectedIds,
            stylingSummary = json.optString("stylingSummary", ""),
            weatherAdaptationTip = json.optString("weatherAdaptationTip", ""),
            occasionAlignmentNote = json.optString("occasionAlignmentNote", ""),
            colorHarmonyNote = json.optString("colorHarmonyNote", ""),
            repeatCheckNote = json.optString("repeatCheckNote", ""),
            suggestedAdditions = suggestedAdditions,
            confidenceScore = json.optInt("confidenceScore", 90).coerceIn(1, 100),
            rainGearNote = rainNote,
        )
    }

    private fun parseGarmentMetadata(jsonString: String): AnalyzedGarmentMetadata {
        val json = JSONObject(jsonString)
        val rawTags = json.optJSONArray("suggestedTags")
        val suggestedTags = buildList {
            if (rawTags != null) {
                for (i in 0 until rawTags.length()) {
                    val value = rawTags.optString(i).trim()
                    if (value.isNotBlank()) add(value)
                }
            }
        }
        return AnalyzedGarmentMetadata(
            title = json.optString("title", ""),
            categoryKey = json.optString("categoryKey", ""),
            color = json.optString("color", ""),
            colorHex = json.optString("colorHex", "#8C7A6B"),
            pattern = json.optString("pattern", ""),
            aesthetic = json.optString("aesthetic", ""),
            fabric = json.optString("fabric", ""),
            warmthLevel = json.optString("warmthLevel", ""),
            formality = json.optString("formality", ""),
            styleNotes = json.optString("styleNotes", ""),
            isRainGear = json.optBoolean("isRainGear", false),
            suggestedTags = suggestedTags,
        )
    }

    private suspend fun decodeScaledBitmap(filePath: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext null

        val bitmap = LocalCutout.decode(file) ?: return@withContext null
        val scale = MAX_ANALYSIS_IMAGE_DIM.toFloat() / max(bitmap.width, bitmap.height)
        if (scale >= 1f) bitmap else Bitmap.createScaledBitmap(bitmap,
            (bitmap.width*scale).toInt().coerceAtLeast(1), (bitmap.height*scale).toInt().coerceAtLeast(1),true)
            .also { if (it !== bitmap) bitmap.recycle() }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val settingsStore = GeminiSettingsStore(app.applicationContext)
                OutfitStylistViewModel(
                    appContext = app.applicationContext,
                    contextSyncService = ContextSyncService(app.applicationContext),
                    geminiClient = GeminiClient(settingsStore),
                )
            }
        }
    }
}
