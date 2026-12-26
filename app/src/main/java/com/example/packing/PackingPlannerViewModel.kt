package com.example.packing

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.GeminiClient
import com.example.ai.GeminiSettingsStore
import com.example.camera.CapturedGarmentPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "PackingPlannerVM"

class PackingPlannerViewModel(
    private val storage: PackingStorage,
    private val context:android.content.Context?=null,
    private val geminiClient: GeminiClient,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PackingPlannerUiState())
    val uiState: StateFlow<PackingPlannerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val loaded = storage.loadPlans().sortedByDescending { it.createdAtMillis }
            _uiState.update {
                it.copy(
                    savedPlans = loaded,
                    activePlanId = loaded.firstOrNull()?.id,
                    showBuilderForm = loaded.isEmpty(),
                )
            }
        }
    }

    fun mode(mode:String, offset:Int) {
        _uiState.update { it.copy(route=mode, startOffset=offset.coerceIn(0,15)) }
    }

    fun updateDestination(destination: String) {
        _uiState.update { it.copy(destination = destination) }
    }

    fun updateTripDays(days: Int) {
        _uiState.update { it.copy(tripDays = days.coerceIn(1, 14)) }
    }

    fun selectClimate(climate: String) {
        _uiState.update { it.copy(selectedClimate = climate) }
    }

    fun toggleActivity(activity: String) {
        _uiState.update { state ->
            val next = if (activity in state.selectedActivities) {
                state.selectedActivities - activity
            } else {
                state.selectedActivities + activity
            }
            state.copy(selectedActivities = next)
        }
    }

    fun updateNotes(notes: String) {
        _uiState.update { it.copy(notes = notes) }
    }

    fun setShowBuilderForm(show: Boolean) {
        _uiState.update { it.copy(showBuilderForm = show, generationState = PackingGenerationState.Idle) }
    }

    fun selectSavedPlan(planId: String) {
        _uiState.update { it.copy(activePlanId = planId, showBuilderForm = false) }
    }

    fun toggleItemPacked(planId: String, garmentId: String) {
        _uiState.update { state ->
            val updatedPlans = state.savedPlans.map { plan ->
                if (plan.id == planId) {
                    plan.copy(
                        items = plan.items.map { item ->
                            if (item.garmentId == garmentId) item.copy(isPacked = !item.isPacked) else item
                        }
                    )
                } else {
                    plan
                }
            }
            persist(updatedPlans)
            state.copy(savedPlans = updatedPlans)
        }
    }

    fun deletePlan(planId: String) {
        _uiState.update { state ->
            val remaining = state.savedPlans.filterNot { it.id == planId }
            persist(remaining)
            state.copy(
                savedPlans = remaining,
                activePlanId = if (state.activePlanId == planId) remaining.firstOrNull()?.id else state.activePlanId,
                showBuilderForm = remaining.isEmpty() || state.showBuilderForm,
            )
        }
    }

    fun generatePackingPlan(wardrobe: List<CapturedGarmentPhoto>) {
        val snapshot = _uiState.value
        val destination = snapshot.destination.trim()
        if (destination.isBlank()) {
            _uiState.update {
                it.copy(generationState = PackingGenerationState.Error("Enter a trip destination first."))
            }
            return
        }

        val cleanWardrobe = wardrobe.filterNot { it.inLaundry }
        if (cleanWardrobe.isEmpty()) {
            _uiState.update {
                it.copy(
                    generationState = PackingGenerationState.Error(
                        "Add clean clothing pieces in your Closet so Atelier can build a packing capsule."
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(generationState = PackingGenerationState.Loading) }
            try {
                if (snapshot.route != "Gemini") {
                    val plan=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val forecast=if(snapshot.route=="Forecast") runCatching { Forecast.fetch(destination) }.getOrElse { emptyList() } else emptyList()
                        val preferences=com.example.stylist.StyleMemory.fit(cleanWardrobe,context?.let{ com.example.stylist.StyleMemory.read(it) }.orEmpty(),emptyList())
                        Forecast.plan(snapshot,cleanWardrobe,forecast,preferences)
                    }
                    val plans=listOf(plan)+_uiState.value.savedPlans
                    persist(plans)
                    _uiState.update { it.copy(savedPlans=plans,activePlanId=plan.id,showBuilderForm=false,generationState=PackingGenerationState.Idle) }
                    return@launch
                }
                val prompt = buildPackingPrompt(
                    wardrobe = cleanWardrobe,
                    destination = destination,
                    days = snapshot.tripDays,
                    climate = snapshot.selectedClimate,
                    activities = snapshot.selectedActivities.toList(),
                    notes = snapshot.notes,
                )

                val jsonText = geminiClient.generateStructuredJson(
                    prompt = prompt,
                    systemInstruction = "You are Atelier's travel capsule stylist. Build efficient, mix-and-match packing lists strictly using valid garment IDs from the user's clean closet metadata.",
                    jsonHintForRest = """{"capsuleSummary":"string","packedItems":[{"garmentId":"id","packingReason":"string"}],"dayPlans":[{"dayLabel":"Day 1","activity":"string","outfitTitle":"string","garmentIds":["id"]}],"missingEssentials":["string"],"packingTips":["string"]}""",
                    temperature = 0.65f,
                )

                val plan = parsePackingPlan(
                    jsonString = jsonText,
                    wardrobe = cleanWardrobe,
                    destination = destination,
                    days = snapshot.tripDays,
                    climate = snapshot.selectedClimate,
                    activities = snapshot.selectedActivities.toList(),
                )

                _uiState.update { state ->
                    val updatedPlans = listOf(plan) + state.savedPlans
                    persist(updatedPlans)
                    state.copy(
                        savedPlans = updatedPlans,
                        activePlanId = plan.id,
                        showBuilderForm = false,
                        generationState = PackingGenerationState.Idle,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Packing plan generation timed out", e)
                _uiState.update {
                    it.copy(
                        generationState = PackingGenerationState.Error(
                            "Packing planner timed out after 60 seconds. Please try again."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate packing plan", e)
                _uiState.update {
                    it.copy(
                        generationState = PackingGenerationState.Error(
                            e.localizedMessage ?: "Could not generate packing list with Gemini."
                        )
                    )
                }
            }
        }
    }

    private fun buildPackingPrompt(
        wardrobe: List<CapturedGarmentPhoto>,
        destination: String,
        days: Int,
        climate: String,
        activities: List<String>,
        notes: String,
    ): String {
        val wardrobeJson = JSONArray().apply {
            wardrobe.forEach { item ->
                put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("category", item.category.key)
                        put("title", item.displayTitle)
                        put("tags", JSONArray(item.tags))
                        if (item.color.isNotBlank()) put("color", item.color)
                        if (item.fabric.isNotBlank()) put("fabric", item.fabric)
                        if (item.warmthLevel.isNotBlank()) put("warmthLevel", item.warmthLevel)
                        if (item.formality.isNotBlank()) put("formality", item.formality)
                    }
                )
            }
        }

        return buildString {
            appendLine("Create a compact, mix-and-match travel capsule packing plan from the user's clean closet.")
            appendLine()
            appendLine("TRIP BRIEF:")
            appendLine("- Destination: $destination")
            appendLine("- Duration: $days days")
            appendLine("- Expected Climate: $climate")
            appendLine("- Planned Activities: ${activities.ifEmpty { listOf("General travel") }.joinToString(", ")}")
            if (notes.isNotBlank()) appendLine("- Additional Notes: $notes")
            appendLine()
            appendLine("AVAILABLE CLEAN CLOSET:")
            appendLine(wardrobeJson.toString(2))
            appendLine()
            appendLine("RULES:")
            appendLine("- Use ONLY valid garment IDs from AVAILABLE CLEAN CLOSET.")
            appendLine("- Leverage garment `tags` (e.g., winter, summer, business, casual, formal, layering) to align with climate and activities.")
            appendLine("- Reuse versatile pieces across the $days dayPlans to keep packing light.")
        }
    }

    private fun parsePackingPlan(
        jsonString: String,
        wardrobe: List<CapturedGarmentPhoto>,
        destination: String,
        days: Int,
        climate: String,
        activities: List<String>,
    ): PackingPlan {
        val json = JSONObject(jsonString)
        val validIds = wardrobe.map { it.id }.toSet()

        val rawItems = json.optJSONArray("packedItems")
        val seenIds = mutableSetOf<String>()
        val items = buildList {
            if (rawItems != null) {
                for (i in 0 until rawItems.length()) {
                    val obj = rawItems.optJSONObject(i) ?: continue
                    val id = obj.optString("garmentId")
                    if (id in validIds && seenIds.add(id)) {
                        add(
                            PackedGarmentEntry(
                                garmentId = id,
                                packingReason = obj.optString("packingReason", "Versatile capsule staple"),
                                isPacked = false,
                            )
                        )
                    }
                }
            }
        }

        val rawDays = json.optJSONArray("dayPlans")
        val dayPlans = buildList {
            if (rawDays != null) {
                for (i in 0 until rawDays.length()) {
                    val obj = rawDays.optJSONObject(i) ?: continue
                    val gArr = obj.optJSONArray("garmentIds")
                    val ids = buildList {
                        if (gArr != null) {
                            for (j in 0 until gArr.length()) {
                                val id = gArr.optString(j)
                                if (id in validIds && id !in this) add(id)
                            }
                        }
                    }
                    add(
                        TripOutfitDayPlan(
                            dayLabel = obj.optString("dayLabel", "Day ${i + 1}"),
                            activity = obj.optString("activity", ""),
                            outfitTitle = obj.optString("outfitTitle", "Travel Look"),
                            garmentIds = ids,
                        )
                    )
                }
            }
        }

        val missing = parseStringList(json.optJSONArray("missingEssentials"))
        val tips = parseStringList(json.optJSONArray("packingTips"))

        return PackingPlan(
            id = "trip_${System.currentTimeMillis()}",
            destination = destination,
            days = days,
            climate = climate,
            activities = activities,
            capsuleSummary = json.optString("capsuleSummary", ""),
            items = items,
            dayPlans = dayPlans,
            missingEssentials = missing,
            packingTips = tips,
            createdAtMillis = System.currentTimeMillis(),
        )
    }

    private fun parseStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val value = array.optString(i).trim()
                if (value.isNotBlank()) add(value)
            }
        }
    }

    suspend fun exportPlansJson(): JSONArray = storage.exportPlansJson()

    suspend fun importPlansJson(array: JSONArray) {
        val merged = storage.importPlansJson(array)
        _uiState.update {
            it.copy(
                savedPlans = merged,
                activePlanId = it.activePlanId ?: merged.firstOrNull()?.id,
                showBuilderForm = merged.isEmpty(),
            )
        }
    }

    private fun persist(plans: List<PackingPlan>) {
        viewModelScope.launch {
            try {
                storage.savePlans(plans)
            } catch (e: java.io.IOException) {
                _uiState.update { it.copy(generationState = PackingGenerationState.Error("Could not save packing plans. Check device storage.")) }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                PackingPlannerViewModel(
                    storage = PackingStorage(app.applicationContext),
                    context=app.applicationContext,
                    geminiClient = GeminiClient(GeminiSettingsStore(app.applicationContext)),
                )
            }
        }
    }
}
