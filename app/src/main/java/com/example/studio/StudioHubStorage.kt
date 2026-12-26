package com.example.studio

import android.content.Context
import com.example.replaceText
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "StudioHubStorage"

data class StudioHubSnapshot(
    val inspirationPins: List<InspirationPin>,
    val friendStyledLooks: List<FriendStyledLook>,
)

class StudioHubStorage(private val appContext: Context) {

    private val hubFile: File
        get() = File(appContext.filesDir, HUB_FILE_NAME)

    private val inspirationDir: File
        get() = File(appContext.filesDir, INSPIRATION_DIR).apply {
            if (!exists()) mkdirs()
        }

    private val mirrorSelfieDir: File
        get() = File(appContext.filesDir, MIRROR_SELFIE_DIR).apply {
            if (!exists()) mkdirs()
        }

    private val selfiePrefs = appContext.getSharedPreferences(
        SELFIE_PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun loadVirtualSelfieAllowance(): VirtualSelfieAllowance {
        val currentMonth = currentMonthKey()
        val storedMonth = selfiePrefs.getString(KEY_MONTH, "").orEmpty()
        val used = if (storedMonth == currentMonth) {
            selfiePrefs.getInt(KEY_USED_COUNT, 0).coerceAtLeast(0)
        } else {
            selfiePrefs.edit()
                .putString(KEY_MONTH, currentMonth)
                .putInt(KEY_USED_COUNT, 0)
                .apply()
            0
        }
        return VirtualSelfieAllowance(
            usedThisMonth = used,
            monthlyLimit = MONTHLY_VIRTUAL_SELFIE_LIMIT,
            monthKey = currentMonth,
        )
    }

    fun incrementVirtualSelfieUsed(): VirtualSelfieAllowance {
        val current = loadVirtualSelfieAllowance()
        val nextUsed = (current.usedThisMonth + 1).coerceAtMost(current.monthlyLimit)
        selfiePrefs.edit()
            .putString(KEY_MONTH, current.monthKey)
            .putInt(KEY_USED_COUNT, nextUsed)
            .apply()
        return current.copy(usedThisMonth = nextUsed)
    }

    suspend fun importInspirationImage(uri: Uri): String = withContext(Dispatchers.IO) {
        val target = File(inspirationDir, "inspo_${System.currentTimeMillis()}.jpg")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        } ?: error("Unable to open inspiration photo stream.")
        target.absolutePath
    }

    suspend fun importMirrorSelfieImage(uri: Uri): String = withContext(Dispatchers.IO) {
        val target = File(mirrorSelfieDir, "mirror_${System.currentTimeMillis()}.jpg")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        } ?: error("Unable to open mirror selfie photo stream.")
        target.absolutePath
    }

    suspend fun load(): StudioHubSnapshot = withContext(Dispatchers.IO) {
        if (!hubFile.exists()) return@withContext StudioHubSnapshot(emptyList(), emptyList())
        try {
            val root = JSONObject(hubFile.readText())
            val pins = parsePins(root.optJSONArray("inspirationPins"))
            val looks = parseFriendLooks(root.optJSONArray("friendStyledLooks"))
            StudioHubSnapshot(pins, looks)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load studio hub storage", e)
            StudioHubSnapshot(emptyList(), emptyList())
        }
    }

    suspend fun save(
        pins: List<InspirationPin>,
        friendLooks: List<FriendStyledLook>,
    ) = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject().apply {
                put("inspirationPins", serializePins(pins))
                put("friendStyledLooks", serializeFriendLooks(friendLooks))
            }
            hubFile.replaceText(root.toString())
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save studio hub storage", e)
        }
    }

    suspend fun deleteFile(path: String) = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(path)
            if (f.exists()) f.delete()
        }
    }

    private fun parsePins(array: JSONArray?): List<InspirationPin> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val path = obj.optString("imagePath")
                if (path.isBlank() || !File(path).exists()) continue
                add(
                    InspirationPin(
                        id = obj.optString("id").ifBlank { "pin_$i" },
                        imagePath = path,
                        title = obj.optString("title", "Style Reference"),
                        styleVibe = obj.optString("styleVibe", "Editorial"),
                        notes = obj.optString("notes"),
                        matchedGarmentIds = parseStringArray(obj.optJSONArray("matchedGarmentIds")),
                        createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                    )
                )
            }
        }
    }

    private fun parseFriendLooks(array: JSONArray?): List<FriendStyledLook> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                add(
                    FriendStyledLook(
                        id = obj.optString("id").ifBlank { "social_$i" },
                        stylistName = obj.optString("stylistName", "Friend Stylist"),
                        outfitTitle = obj.optString("outfitTitle", "Friend-Styled Look"),
                        stylingNote = obj.optString("stylingNote"),
                        garmentIds = parseStringArray(obj.optJSONArray("garmentIds")),
                        isFavorite = obj.optBoolean("isFavorite", false),
                        createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                    )
                )
            }
        }
    }

    private fun serializePins(pins: List<InspirationPin>): JSONArray = JSONArray().apply {
        pins.forEach { pin ->
            put(
                JSONObject().apply {
                    put("id", pin.id)
                    put("imagePath", pin.imagePath)
                    put("title", pin.title)
                    put("styleVibe", pin.styleVibe)
                    put("notes", pin.notes)
                    put("matchedGarmentIds", JSONArray(pin.matchedGarmentIds))
                    put("createdAtMillis", pin.createdAtMillis)
                }
            )
        }
    }

    private fun serializeFriendLooks(looks: List<FriendStyledLook>): JSONArray = JSONArray().apply {
        looks.forEach { look ->
            put(
                JSONObject().apply {
                    put("id", look.id)
                    put("stylistName", look.stylistName)
                    put("outfitTitle", look.outfitTitle)
                    put("stylingNote", look.stylingNote)
                    put("garmentIds", JSONArray(look.garmentIds))
                    put("isFavorite", look.isFavorite)
                    put("createdAtMillis", look.createdAtMillis)
                }
            )
        }
    }

    private fun parseStringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val v = array.optString(i).trim()
                if (v.isNotBlank()) add(v)
            }
        }
    }

    private fun currentMonthKey(): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    companion object {
        private const val HUB_FILE_NAME = "atelier_studio_hub.json"
        private const val INSPIRATION_DIR = "inspiration_pins"
        private const val MIRROR_SELFIE_DIR = "mirror_selfies"
        private const val SELFIE_PREFS_NAME = "atelier_virtual_selfie_quota"
        private const val KEY_MONTH = "quota_month_key"
        private const val KEY_USED_COUNT = "quota_used_count"
        const val MONTHLY_VIRTUAL_SELFIE_LIMIT = 50
    }
}
