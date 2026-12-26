package com.example.studio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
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
import com.example.camera.ClothingCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val TAG = "StudioHubViewModel"

class StudioHubViewModel(
    private val storage: StudioHubStorage,
    private val geminiClient: GeminiClient,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        StudioHubUiState(virtualSelfieAllowance = storage.loadVirtualSelfieAllowance())
    )
    val uiState: StateFlow<StudioHubUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val snap = storage.load()
            _uiState.update {
                it.copy(
                    inspirationPins = snap.inspirationPins.sortedByDescending { p -> p.createdAtMillis },
                    friendStyledLooks = snap.friendStyledLooks.sortedByDescending { l -> l.createdAtMillis },
                    virtualSelfieAllowance = storage.loadVirtualSelfieAllowance(),
                )
            }
        }
    }

    fun recordVirtualSelfieGenerated() {
        val updated = storage.incrementVirtualSelfieUsed()
        _uiState.update { it.copy(virtualSelfieAllowance = updated) }
    }

    suspend fun importMirrorSelfie(uri: Uri): String = storage.importMirrorSelfieImage(uri)

    fun addInspirationPin(
        uri: Uri,
        title: String,
        styleVibe: String,
        notes: String,
    ) {
        viewModelScope.launch {
            try {
                val savedPath = storage.importInspirationImage(uri)
                val pin = InspirationPin(
                    id = "inspo_${System.currentTimeMillis()}",
                    imagePath = savedPath,
                    title = title.trim().ifBlank { "$styleVibe Style Reference" },
                    styleVibe = styleVibe.trim().ifBlank { "Editorial" },
                    notes = notes.trim(),
                )
                _uiState.update { state ->
                    val updated = listOf(pin) + state.inspirationPins
                    persist(updated, state.friendStyledLooks)
                    state.copy(
                        inspirationPins = updated,
                        statusMessage = "Saved \"${pin.title}\" to your Inspiration board.",
                        errorMessage = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to add inspiration pin", e)
                _uiState.update { it.copy(errorMessage = "Could not import style reference image.") }
            }
        }
    }

    fun deleteInspirationPin(pin: InspirationPin) {
        viewModelScope.launch {
            storage.deleteFile(pin.imagePath)
            _uiState.update { state ->
                val updated = state.inspirationPins.filterNot { it.id == pin.id }
                persist(updated, state.friendStyledLooks)
                state.copy(inspirationPins = updated)
            }
        }
    }

    fun recreateInspirationFromCloset(
        pin: InspirationPin,
        wardrobe: List<CapturedGarmentPhoto>,
        onMatched: (title: String, garmentIds: List<String>, summary: String) -> Unit,
    ) {
        val clean = wardrobe.filterNot { it.inLaundry }
        if (clean.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "Add clean garments in My Closet first to recreate this look.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isMatchingInspirationId = pin.id, errorMessage = null) }
            val validIds = clean.map { it.id }.toSet()
            try {
                val bitmap = decodeScaledBitmap(pin.imagePath)
                val wardrobeJson = JSONArray().apply {
                    clean.forEach { item ->
                        put(
                            JSONObject().apply {
                                put("id", item.id)
                                put("title", item.displayTitle)
                                put("category", item.category.key)
                                put("color", item.color)
                                put("tags", JSONArray(item.tags))
                            }
                        )
                    }
                }
                val prompt = buildString {
                    appendLine("Inspect this style inspiration photo titled '${pin.title}' (vibe: ${pin.styleVibe}).")
                    if (pin.notes.isNotBlank()) appendLine("User notes: ${pin.notes}")
                    appendLine("Pick 2 to 4 exact garment IDs from the user's CLEAN CLOSET below to recreate the silhouette, color mood, and vibe.")
                    appendLine("CLEAN CLOSET:")
                    appendLine(wardrobeJson.toString(2))
                }
                val jsonText = geminiClient.generateStructuredJson(
                    prompt = prompt,
                    systemInstruction = "You are Atelier's editorial stylist recreating an inspiration reference strictly using valid IDs from the user's closet.",
                    jsonHintForRest = """{"outfitTitle":"string","garmentIds":["id"],"stylingSummary":"string"}""",
                    temperature = 0.55f,
                    images = listOfNotNull(bitmap),
                )
                val obj = JSONObject(jsonText)
                val matchedIds = buildList {
                    val arr = obj.optJSONArray("garmentIds")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val id = arr.optString(i)
                            if (id in validIds && id !in this) add(id)
                        }
                    }
                }.ifEmpty { fallbackMatchPinToCloset(pin, clean) }
                val matchedTitle = obj.optString("outfitTitle").ifBlank { "Inspired by ${pin.title}" }
                val summary = obj.optString("stylingSummary")
                    .ifBlank { "Recreated your ${pin.styleVibe} reference using pieces from your clean closet." }

                updatePinMatches(pin.id, matchedIds)
                _uiState.update {
                    it.copy(
                        isMatchingInspirationId = null,
                        statusMessage = "Matched ${matchedIds.size} closet pieces to \"${pin.title}\".",
                    )
                }
                onMatched(matchedTitle, matchedIds, summary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Gemini inspiration matching failed, using local closet matcher", e)
                val matchedIds = fallbackMatchPinToCloset(pin, clean)
                val matchedTitle = "Inspired by ${pin.title}"
                val summary = "Recreated your ${pin.styleVibe} reference using coordinated pieces from your closet."
                updatePinMatches(pin.id, matchedIds)
                _uiState.update {
                    it.copy(
                        isMatchingInspirationId = null,
                        statusMessage = "Matched ${matchedIds.size} closet pieces locally to \"${pin.title}\".",
                    )
                }
                onMatched(matchedTitle, matchedIds, summary)
            }
        }
    }

    fun saveFriendStyledLook(
        stylistName: String,
        outfitTitle: String,
        stylingNote: String,
        garmentIds: List<String>,
    ) {
        if (garmentIds.isEmpty()) return
        val look = FriendStyledLook(
            id = "social_${System.currentTimeMillis()}",
            stylistName = stylistName.trim().ifBlank { "Friend Stylist" },
            outfitTitle = outfitTitle.trim().ifBlank { "Friend-Styled Look" },
            stylingNote = stylingNote.trim(),
            garmentIds = garmentIds.distinct(),
        )
        _uiState.update { state ->
            val updated = listOf(look) + state.friendStyledLooks
            persist(state.inspirationPins, updated)
            state.copy(
                friendStyledLooks = updated,
                statusMessage = "Saved \"${look.outfitTitle}\" styled by ${look.stylistName}.",
                errorMessage = null,
            )
        }
    }

    fun buildClosetShareInviteText(
        occasionPrompt: String,
        wardrobe: List<CapturedGarmentPhoto>,
    ): String {
        val clean = wardrobe.filterNot { it.inLaundry }
        val compactItems = JSONArray().apply {
            clean.take(30).forEach { item ->
                put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("name", item.displayTitle)
                        put("cat", item.category.key)
                        if (item.color.isNotBlank()) put("color", item.color)
                    }
                )
            }
        }
        val payload = JSONObject().apply {
            put("atelierInvite", 1)
            put("prompt", occasionPrompt.ifBlank { "Style a fresh outfit from my closet!" })
            put("items", compactItems)
        }
        return buildString {
            appendLine("Style my Atelier Digital Closet!")
            appendLine("Request: ${occasionPrompt.ifBlank { "Put together a look from my pieces below" }}")
            appendLine()
            clean.take(30).forEachIndexed { idx, item ->
                appendLine("${idx + 1}. ${item.displayTitle} (${item.category.key}${if (item.color.isNotBlank()) ", ${item.color}" else ""}) [ID: ${item.id}]")
            }
            appendLine()
            appendLine("Reply with a Styled Look JSON for Atelier Social Styling:")
            appendLine("""{"stylistName":"Your Name","outfitTitle":"Look Title","stylingNote":"Why it works","garmentIds":["paste_item_ids_here"]}""")
            appendLine()
            appendLine("--- ATELIER CLOSET PACK ---")
            appendLine(payload.toString())
        }
    }

    fun buildShareableStyledLookReply(look: FriendStyledLook): String {
        val payload = JSONObject().apply {
            put("stylistName", look.stylistName)
            put("outfitTitle", look.outfitTitle)
            put("stylingNote", look.stylingNote)
            put("garmentIds", JSONArray(look.garmentIds))
        }
        return buildString {
            appendLine("Styled Look from ${look.stylistName} on Atelier: \"${look.outfitTitle}\"")
            if (look.stylingNote.isNotBlank()) appendLine("Stylist Note: ${look.stylingNote}")
            appendLine()
            appendLine(payload.toString())
        }
    }

    fun importFriendStyledLookText(
        rawText: String,
        wardrobe: List<CapturedGarmentPhoto>,
    ): Boolean {
        val start = rawText.indexOf('{')
        val end = rawText.lastIndexOf('}')
        if (start < 0 || end <= start) {
            _uiState.update {
                it.copy(errorMessage = "Paste a valid Atelier Friend-Styled Look JSON reply.")
            }
            return false
        }
        return runCatching {
            val obj = JSONObject(rawText.substring(start, end + 1))
            val validIds = wardrobe.map { it.id }.toSet()
            val arr = obj.optJSONArray("garmentIds")
            val parsedIds = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val id = arr.optString(i).trim()
                        if (id in validIds && id !in this) add(id)
                    }
                }
            }
            if (parsedIds.isEmpty()) {
                error("None of the garment IDs in that reply matched pieces in your closet.")
            }
            saveFriendStyledLook(
                stylistName = obj.optString("stylistName", "Friend Stylist"),
                outfitTitle = obj.optString("outfitTitle", "Imported Friend Look"),
                stylingNote = obj.optString("stylingNote", ""),
                garmentIds = parsedIds,
            )
            true
        }.getOrElse { err ->
            _uiState.update {
                it.copy(errorMessage = err.localizedMessage ?: "Could not import friend-styled look.")
            }
            false
        }
    }

    fun toggleFriendLookFavorite(lookId: String) {
        _uiState.update { state ->
            val updated = state.friendStyledLooks.map { look ->
                if (look.id == lookId) look.copy(isFavorite = !look.isFavorite) else look
            }
            persist(state.inspirationPins, updated)
            state.copy(friendStyledLooks = updated)
        }
    }

    fun deleteFriendLook(lookId: String) {
        _uiState.update { state ->
            val updated = state.friendStyledLooks.filterNot { it.id == lookId }
            persist(state.inspirationPins, updated)
            state.copy(friendStyledLooks = updated)
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun updatePinMatches(pinId: String, ids: List<String>) {
        _uiState.update { state ->
            val updated = state.inspirationPins.map {
                if (it.id == pinId) it.copy(matchedGarmentIds = ids) else it
            }
            persist(updated, state.friendStyledLooks)
            state.copy(inspirationPins = updated)
        }
    }

    private fun fallbackMatchPinToCloset(
        pin: InspirationPin,
        cleanWardrobe: List<CapturedGarmentPhoto>,
    ): List<String> {
        val keywords = "${pin.title} ${pin.styleVibe} ${pin.notes}"
            .lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 }
            .toSet()

        fun score(item: CapturedGarmentPhoto): Int {
            val text = "${item.displayTitle} ${item.color} ${item.fabric} ${item.formality} ${item.tags.joinToString(" ")}".lowercase()
            return keywords.count { it in text } * 10 + if (item.wearCount == 0) 3 else 0
        }

        val sorted = cleanWardrobe.sortedByDescending { score(it) }
        val result = mutableListOf<CapturedGarmentPhoto>()
        val dress = sorted.firstOrNull { it.category == ClothingCategory.DRESS }
        val top = sorted.firstOrNull { it.category == ClothingCategory.TOP }
        val bottom = sorted.firstOrNull { it.category == ClothingCategory.BOTTOM }
        if (top != null && bottom != null) {
            result += top
            result += bottom
        } else if (dress != null) {
            result += dress
        } else {
            result += sorted.take(2)
        }
        sorted.firstOrNull { it.category == ClothingCategory.OUTERWEAR }?.let { result += it }
        sorted.firstOrNull { it.category == ClothingCategory.SHOES }?.let { result += it }
        return result.map { it.id }.distinct().take(4)
    }

    private fun persist(pins: List<InspirationPin>, looks: List<FriendStyledLook>) {
        viewModelScope.launch {
            storage.save(pins, looks)
        }
    }

    private suspend fun decodeScaledBitmap(path: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists()) return@withContext null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        var sample = 1
        while (opts.outWidth / sample > 1024 || opts.outHeight / sample > 1024) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                StudioHubViewModel(
                    storage = StudioHubStorage(app.applicationContext),
                    geminiClient = GeminiClient(GeminiSettingsStore(app.applicationContext)),
                )
            }
        }
    }
}
