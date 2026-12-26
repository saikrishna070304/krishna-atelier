package com.example.lookbook

import android.content.Context
import com.example.replaceText
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val TAG = "LookbookStorage"

data class LookbookStorageSnapshot(
    val looks: List<SavedOutfitLook>,
    val history: List<WearLogEntry>,
    val weeklySchedule: List<WeeklyPlanDay>,
    val plannedOutfits: List<PlannedCalendarOutfit>,
)

class LookbookStorage(private val appContext: Context) {

    private val file: File
        get() = File(appContext.filesDir, LOOKBOOK_FILE_NAME)

    suspend fun load(): LookbookStorageSnapshot = withContext(Dispatchers.IO) {
        if (!file.exists()) {
            return@withContext LookbookStorageSnapshot(
                looks = emptyList(),
                history = emptyList(),
                weeklySchedule = emptyList(),
                plannedOutfits = emptyList(),
            )
        }
        try {
            val root = JSONObject(file.readText())
            parseSnapshot(root)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read lookbook storage", e)
            LookbookStorageSnapshot(emptyList(), emptyList(), emptyList(), emptyList())
        }
    }

    suspend fun save(
        looks: List<SavedOutfitLook>,
        history: List<WearLogEntry>,
        weeklySchedule: List<WeeklyPlanDay>,
        plannedOutfits: List<PlannedCalendarOutfit>,
    ) = withContext(Dispatchers.IO) {
        val root = serializeSnapshot(looks, history, weeklySchedule, plannedOutfits)
        file.replaceText(root.toString())
    }

    suspend fun exportJson(): JSONObject = withContext(Dispatchers.IO) {
        val snapshot = load()
        serializeSnapshot(
            looks = snapshot.looks,
            history = snapshot.history,
            weeklySchedule = snapshot.weeklySchedule,
            plannedOutfits = snapshot.plannedOutfits,
        )
    }

    suspend fun importJson(root: JSONObject): LookbookStorageSnapshot = withContext(Dispatchers.IO) {
        val existing = load()
        val incoming = parseSnapshot(root)

        val oldLooks = existing.looks.associateBy { it.id }
        val oldHistory = existing.history.associateBy { it.id }
        val mergedLooks = (incoming.looks.map { it.copy(tryOnImagePath = oldLooks[it.id]?.tryOnImagePath) } + existing.looks)
            .distinctBy { it.id }
            .sortedByDescending { it.createdAtMillis }
        val mergedHistory = (incoming.history.map { it.copy(mirrorSelfiePath = oldHistory[it.id]?.mirrorSelfiePath) } + existing.history)
            .distinctBy { it.id }
            .sortedByDescending { it.wornAtMillis }
        val mergedWeekly = incoming.weeklySchedule.ifEmpty { existing.weeklySchedule }
        val mergedPlanned = (incoming.plannedOutfits + existing.plannedOutfits)
            .distinctBy { it.id }
            .sortedBy { it.dateKey }

        save(mergedLooks, mergedHistory, mergedWeekly, mergedPlanned)
        LookbookStorageSnapshot(mergedLooks, mergedHistory, mergedWeekly, mergedPlanned)
    }

    private fun parseSnapshot(root: JSONObject): LookbookStorageSnapshot =
        LookbookStorageSnapshot(
            looks = parseLooks(root.optJSONArray("looks")),
            history = parseHistory(root.optJSONArray("history")),
            weeklySchedule = parseWeeklySchedule(root.optJSONArray("weeklySchedule")),
            plannedOutfits = parsePlannedOutfits(root.optJSONArray("plannedOutfits")),
        )

    private fun serializeSnapshot(
        looks: List<SavedOutfitLook>,
        history: List<WearLogEntry>,
        weeklySchedule: List<WeeklyPlanDay>,
        plannedOutfits: List<PlannedCalendarOutfit>,
    ): JSONObject = JSONObject().apply {
        put("looks", serializeLooks(looks))
        put("history", serializeHistory(history))
        put("weeklySchedule", serializeWeeklySchedule(weeklySchedule))
        put("plannedOutfits", serializePlannedOutfits(plannedOutfits))
    }

    private fun parseLooks(array: JSONArray?): List<SavedOutfitLook> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                add(
                    SavedOutfitLook(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        garmentIds = parseStringList(obj.optJSONArray("garmentIds")),
                        occasionLabel = obj.optString("occasionLabel"),
                        weatherSummary = obj.optString("weatherSummary"),
                        stylingSummary = obj.optString("stylingSummary"),
                        tryOnImagePath = obj.optString("tryOnImagePath").takeIf { it.isNotBlank() },
                        isFavorite = obj.optBoolean("isFavorite", false),
                        collection = LookbookCollection.fromKey(obj.optString("collection", "everyday")),
                        createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                        wornCount = obj.optInt("wornCount", 0),
                        lastWornAtMillis = if (obj.has("lastWornAtMillis")) obj.optLong("lastWornAtMillis") else null,
                    )
                )
            }
        }
    }

    private fun parseHistory(array: JSONArray?): List<WearLogEntry> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                add(
                    WearLogEntry(
                        id = obj.optString("id"),
                        wornAtMillis = obj.optLong("wornAtMillis", System.currentTimeMillis()),
                        outfitTitle = obj.optString("outfitTitle"),
                        garmentIds = parseStringList(obj.optJSONArray("garmentIds")),
                        occasionLabel = obj.optString("occasionLabel"),
                        weatherSummary = obj.optString("weatherSummary"),
                        lookId = obj.optString("lookId").takeIf { it.isNotBlank() },
                        mirrorSelfiePath = obj.optString("mirrorSelfiePath").takeIf { it.isNotBlank() },
                    )
                )
            }
        }
    }

    private fun parseWeeklySchedule(array: JSONArray?): List<WeeklyPlanDay> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                add(
                    WeeklyPlanDay(
                        dayIndex = obj.optInt("dayIndex", i),
                        dayName = obj.optString("dayName", "Day ${i + 1}"),
                        occasionLabel = obj.optString("occasionLabel"),
                        outfitTitle = obj.optString("outfitTitle"),
                        garmentIds = parseStringList(obj.optJSONArray("garmentIds")),
                        swatchHexes = parseStringList(obj.optJSONArray("swatchHexes")),
                        harmonyLabel = obj.optString("harmonyLabel"),
                    )
                )
            }
        }
    }

    private fun parsePlannedOutfits(array: JSONArray?): List<PlannedCalendarOutfit> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val dateKey = obj.optString("dateKey")
                if (dateKey.isBlank()) continue
                add(
                    PlannedCalendarOutfit(
                        id = obj.optString("id").ifBlank { "plan_${dateKey}_$i" },
                        dateKey = dateKey,
                        outfitTitle = obj.optString("outfitTitle", "Planned Outfit"),
                        garmentIds = parseStringList(obj.optJSONArray("garmentIds")),
                        occasionNote = obj.optString("occasionNote"),
                        varietyNote = obj.optString("varietyNote"),
                        hasOverlapWarning = obj.optBoolean("hasOverlapWarning", false),
                        createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                    )
                )
            }
        }
    }

    private fun serializeLooks(looks: List<SavedOutfitLook>): JSONArray = JSONArray().apply {
        looks.forEach { look ->
            put(
                JSONObject().apply {
                    put("id", look.id)
                    put("title", look.title)
                    put("garmentIds", JSONArray(look.garmentIds))
                    put("occasionLabel", look.occasionLabel)
                    put("weatherSummary", look.weatherSummary)
                    put("stylingSummary", look.stylingSummary)
                    if (!look.tryOnImagePath.isNullOrBlank()) put("tryOnImagePath", look.tryOnImagePath)
                    put("isFavorite", look.isFavorite)
                    put("collection", look.collection.key)
                    put("createdAtMillis", look.createdAtMillis)
                    put("wornCount", look.wornCount)
                    look.lastWornAtMillis?.let { put("lastWornAtMillis", it) }
                }
            )
        }
    }

    private fun serializeHistory(history: List<WearLogEntry>): JSONArray = JSONArray().apply {
        history.forEach { entry ->
            put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("wornAtMillis", entry.wornAtMillis)
                    put("outfitTitle", entry.outfitTitle)
                    put("garmentIds", JSONArray(entry.garmentIds))
                    put("occasionLabel", entry.occasionLabel)
                    put("weatherSummary", entry.weatherSummary)
                    if (!entry.lookId.isNullOrBlank()) put("lookId", entry.lookId)
                    if (!entry.mirrorSelfiePath.isNullOrBlank()) put("mirrorSelfiePath", entry.mirrorSelfiePath)
                }
            )
        }
    }

    private fun serializeWeeklySchedule(days: List<WeeklyPlanDay>): JSONArray = JSONArray().apply {
        days.forEach { day ->
            put(
                JSONObject().apply {
                    put("dayIndex", day.dayIndex)
                    put("dayName", day.dayName)
                    put("occasionLabel", day.occasionLabel)
                    put("outfitTitle", day.outfitTitle)
                    put("garmentIds", JSONArray(day.garmentIds))
                    put("swatchHexes", JSONArray(day.swatchHexes))
                    put("harmonyLabel", day.harmonyLabel)
                }
            )
        }
    }

    private fun serializePlannedOutfits(plans: List<PlannedCalendarOutfit>): JSONArray = JSONArray().apply {
        plans.forEach { plan ->
            put(
                JSONObject().apply {
                    put("id", plan.id)
                    put("dateKey", plan.dateKey)
                    put("outfitTitle", plan.outfitTitle)
                    put("garmentIds", JSONArray(plan.garmentIds))
                    put("occasionNote", plan.occasionNote)
                    put("varietyNote", plan.varietyNote)
                    put("hasOverlapWarning", plan.hasOverlapWarning)
                    put("createdAtMillis", plan.createdAtMillis)
                }
            )
        }
    }

    private fun parseStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val value = array.optString(i)
                if (value.isNotBlank()) add(value)
            }
        }
    }

    companion object {
        private const val LOOKBOOK_FILE_NAME = "atelier_lookbook.json"
    }
}
