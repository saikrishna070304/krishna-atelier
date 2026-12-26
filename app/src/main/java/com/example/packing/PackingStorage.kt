package com.example.packing

import android.content.Context
import com.example.replaceText
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val TAG = "PackingStorage"

class PackingStorage(private val appContext: Context) {

    private val file: File
        get() = File(appContext.filesDir, PACKING_FILE_NAME)

    suspend fun loadPlans(): List<PackingPlan> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        try {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(parsePlan(obj))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load saved packing plans", e)
            emptyList()
        }
    }

    suspend fun savePlans(plans: List<PackingPlan>) = withContext(Dispatchers.IO) {
        val array = JSONArray().apply {
            plans.forEach { put(serializePlan(it)) }
        }
        file.replaceText(array.toString())
    }

    suspend fun exportPlansJson(): JSONArray = withContext(Dispatchers.IO) {
        JSONArray().apply {
            loadPlans().forEach { put(serializePlan(it)) }
        }
    }

    suspend fun importPlansJson(array: JSONArray): List<PackingPlan> = withContext(Dispatchers.IO) {
        val existing = loadPlans()
        val incoming = buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                add(parsePlan(obj))
            }
        }
        val merged = (incoming + existing)
            .distinctBy { it.id }
            .sortedByDescending { it.createdAtMillis }
        savePlans(merged)
        merged
    }

    private fun parsePlan(obj: JSONObject): PackingPlan {
        val itemsArr = obj.optJSONArray("items")
        val items = buildList {
            if (itemsArr != null) {
                for (i in 0 until itemsArr.length()) {
                    val itemObj = itemsArr.optJSONObject(i) ?: continue
                    add(
                        PackedGarmentEntry(
                            garmentId = itemObj.optString("garmentId"),
                            packingReason = itemObj.optString("packingReason"),
                            isPacked = itemObj.optBoolean("isPacked", false),
                        )
                    )
                }
            }
        }

        val dayArr = obj.optJSONArray("dayPlans")
        val dayPlans = buildList {
            if (dayArr != null) {
                for (i in 0 until dayArr.length()) {
                    val dayObj = dayArr.optJSONObject(i) ?: continue
                    add(
                        TripOutfitDayPlan(
                            dayLabel = dayObj.optString("dayLabel"),
                            activity = dayObj.optString("activity"),
                            outfitTitle = dayObj.optString("outfitTitle"),
                            garmentIds = parseStringArray(dayObj.optJSONArray("garmentIds")),
                        )
                    )
                }
            }
        }

        return PackingPlan(
            id = obj.optString("id"),
            destination = obj.optString("destination"),
            days = obj.optInt("days", 3),
            climate = obj.optString("climate"),
            activities = parseStringArray(obj.optJSONArray("activities")),
            capsuleSummary = obj.optString("capsuleSummary"),
            items = items,
            dayPlans = dayPlans,
            missingEssentials = parseStringArray(obj.optJSONArray("missingEssentials")),
            packingTips = parseStringArray(obj.optJSONArray("packingTips")),
            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
        )
    }

    private fun serializePlan(plan: PackingPlan): JSONObject = JSONObject().apply {
        put("id", plan.id)
        put("destination", plan.destination)
        put("days", plan.days)
        put("climate", plan.climate)
        put("activities", JSONArray(plan.activities))
        put("capsuleSummary", plan.capsuleSummary)
        put("items", JSONArray().apply {
            plan.items.forEach { entry ->
                put(
                    JSONObject().apply {
                        put("garmentId", entry.garmentId)
                        put("packingReason", entry.packingReason)
                        put("isPacked", entry.isPacked)
                    }
                )
            }
        })
        put("dayPlans", JSONArray().apply {
            plan.dayPlans.forEach { day ->
                put(
                    JSONObject().apply {
                        put("dayLabel", day.dayLabel)
                        put("activity", day.activity)
                        put("outfitTitle", day.outfitTitle)
                        put("garmentIds", JSONArray(day.garmentIds))
                    }
                )
            }
        })
        put("missingEssentials", JSONArray(plan.missingEssentials))
        put("packingTips", JSONArray(plan.packingTips))
        put("createdAtMillis", plan.createdAtMillis)
    }

    private fun parseStringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val value = array.optString(i)
                if (value.isNotBlank()) add(value)
            }
        }
    }

    companion object {
        private const val PACKING_FILE_NAME = "atelier_packing_plans.json"
    }
}
