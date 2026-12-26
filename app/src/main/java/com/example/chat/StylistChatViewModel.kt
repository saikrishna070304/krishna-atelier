package com.example.chat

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

private const val TAG = "StylistChatVM"

data class StylistChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isOfflineFallback: Boolean = false,
)

data class StylistChatUiState(
    val isOpen: Boolean = false,
    val draftInput: String = "",
    val isSending: Boolean = false,
    val messages: List<StylistChatMessage> = listOf(
        StylistChatMessage(
            id = "welcome",
            isUser = false,
            text = "Ask me what to wear today, how to layer for the weather, or how to style an unworn piece from your closet.",
        )
    ),
)

class StylistChatViewModel(
    private val geminiClient: GeminiClient,
    private val settingsStore: GeminiSettingsStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StylistChatUiState())
    val uiState: StateFlow<StylistChatUiState> = _uiState.asStateFlow()

    fun toggleOpen() {
        _uiState.update { it.copy(isOpen = !it.isOpen) }
    }

    fun close() {
        _uiState.update { it.copy(isOpen = false) }
    }

    fun updateDraft(input: String) {
        _uiState.update { it.copy(draftInput = input) }
    }

    fun sendMessage(
        promptOverride: String? = null,
        wardrobe: List<CapturedGarmentPhoto>,
        weather: SimulatedWeather,
        event: SimulatedCalendarEvent,
        mood: StyleMood,
    ) {
        val text = (promptOverride ?: _uiState.value.draftInput).trim()
        if (text.isBlank() || _uiState.value.isSending) return

        val userMsg = StylistChatMessage(
            id = "u_${System.currentTimeMillis()}",
            isUser = true,
            text = text,
        )
        _uiState.update {
            it.copy(
                draftInput = if (promptOverride == null) "" else it.draftInput,
                isSending = true,
                messages = it.messages + userMsg,
            )
        }

        viewModelScope.launch {
            if (!settingsStore.hasApiKey()) {
                val reply=buildLocalClosetFallback(text,wardrobe,weather,event,mood,false)
                _uiState.update { it.copy(isSending=false,messages=it.messages+StylistChatMessage("local_${System.nanoTime()}",false,reply,true)) }
                return@launch
            }
            val systemContext = buildContextPrompt(wardrobe, weather, event, mood)
            try {
                val reply = geminiClient.generateChatReply(
                    systemContext = systemContext,
                    userPrompt = text,
                )
                _uiState.update {
                    it.copy(
                        isSending = false,
                        messages = it.messages + StylistChatMessage(
                            id = "a_${System.currentTimeMillis()}",
                            isUser = false,
                            text = reply,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Gemini chat fell back to closet-aware local stylist", e)
                val fallback = buildLocalClosetFallback(
                    query = text,
                    wardrobe = wardrobe,
                    weather = weather,
                    event = event,
                    mood = mood,
                    hasCustomKey = settingsStore.hasApiKey(),
                )
                _uiState.update {
                    it.copy(
                        isSending = false,
                        messages = it.messages + StylistChatMessage(
                            id = "f_${System.currentTimeMillis()}",
                            isUser = false,
                            text = fallback,
                            isOfflineFallback = true,
                        ),
                    )
                }
            }
        }
    }

    private fun buildContextPrompt(
        wardrobe: List<CapturedGarmentPhoto>,
        weather: SimulatedWeather,
        event: SimulatedCalendarEvent,
        mood: StyleMood,
    ): String {
        val clean = wardrobe.filterNot { it.inLaundry }
        val laundry = wardrobe.filter { it.inLaundry }
        val closetSummary = if (clean.isEmpty()) {
            "No clean garments uploaded yet."
        } else {
            clean.take(20).joinToString("; ") { item ->
                "${item.displayTitle} (${item.category.key}, ${item.color.ifBlank { item.colorHex }}, tags: ${item.tags.joinToString("/")}, worn ${item.wearCount}x)"
            }
        }
        return buildString {
            appendLine("You are Atelier's concise, editorial personal stylist inside a digital closet app.")
            appendLine("Keep responses warm, practical, and under 100 words. Reference the user's real garments by name whenever possible.")
            appendLine("WEATHER: ${weather.temperatureCelsius}°C, ${weather.label}, ${weather.climateZone}, Rain ${weather.precipitationChance}%")
            appendLine("TODAY'S MOOD: ${mood.displayName}")
            appendLine("OCCASION: ${event.occasionType} — ${event.dressCode}")
            appendLine("CLEAN CLOSET (${clean.size} items): $closetSummary")
            if (laundry.isNotEmpty()) {
                appendLine("IN LAUNDRY (exclude): ${laundry.joinToString(", ") { it.displayTitle }}")
            }
        }
    }

    private fun buildLocalClosetFallback(
        query: String,
        wardrobe: List<CapturedGarmentPhoto>,
        weather: SimulatedWeather,
        event: SimulatedCalendarEvent,
        mood: StyleMood,
        hasCustomKey: Boolean,
    ): String {
        val clean = wardrobe.filterNot { it.inLaundry }
        val lower = query.lowercase()
        val keyHint = if (!hasCustomKey) {
            "\n(Tip: Add your Gemini API key in Settings ⚙ for live Gemini 2.5 Flash replies.)"
        } else {
            ""
        }

        if (clean.isEmpty()) {
            return "Your clean closet is currently empty! Capture or import a few pieces (or tap Wash All if items are in laundry) and I'll pair looks for ${weather.temperatureCelsius}°C ${weather.label} and ${event.title}.$keyHint"
        }

        if ("laundry" in lower) return wardrobe.filter { it.inLaundry }.joinToString { it.displayTitle }.ifEmpty { "Nothing in laundry." }
        if ("most worn" in lower) return clean.sortedByDescending { it.wearCount }.take(4).joinToString { "${it.displayTitle} · ${it.wearCount} wears" }
        val terms=lower.split(Regex("[^a-z0-9]+")).filter { it.length>2 && it !in listOf("what","with","the","and","wear","should","style","that","this","for","can","show","have","match","would") }
        fun score(piece:CapturedGarmentPhoto):Int {
            val words=listOf(piece.displayTitle,piece.color,piece.category.key,piece.fabric,piece.pattern,piece.tags.joinToString(" ")).joinToString(" ").lowercase()
            return terms.count { it in words }
        }
        val featured=clean.maxByOrNull(::score)?.takeIf { score(it)>0 }
        if (featured!=null && listOf("show","how many","find","do i have").any { it in lower }) {
            val matches=clean.filter { score(it)==score(featured) }
            return "${matches.size} matches · "+matches.take(8).joinToString { it.displayTitle }
        }
        val unworn = clean.filter { it.wearCount == 0 }
        val looks = WardrobeStylingEngine.generateDailyLooks(
            wardrobe = clean,
            weather = weather,
            event = event,
            mood = mood,
            avoidRecentlyWorn = true, forceFeatureGarmentId=featured?.id,
        )
        val topLook = looks.firstOrNull()
        val topPieces = topLook?.itemIds?.mapNotNull { id -> clean.firstOrNull { it.id == id } }.orEmpty()

        return when {
            featured!=null -> "For ${featured.displayTitle}, try ${topPieces.filter { it.id!=featured.id }.joinToString { it.displayTitle }.ifEmpty { "adding another clean category to complete the outfit" }}."
            "unworn" in lower || "new" in lower -> {
                if (unworn.isEmpty()) {
                    "Great rotation — every clean item in your closet has already been worn! For ${event.title}, try pairing ${topPieces.joinToString(" + ") { it.displayTitle }}."
                } else {
                    "Try debuting ${unworn.take(3).joinToString(", ") { it.displayTitle }} today. It fits your ${mood.displayName} vibe for ${weather.temperatureCelsius}°C ${weather.label}."
                }
            }
            "rain" in lower || "weather" in lower || "cold" in lower || "hot" in lower -> {
                val rainNote = if (WardrobeStylingEngine.isRainyWeather(weather)) {
                    val rainItem = clean.firstOrNull { it.effectiveRainGear }
                    if (rainItem != null) " Layer on your ${rainItem.displayTitle}." else " Don't forget a compact umbrella."
                } else {
                    ""
                }
                "For ${weather.locationName} (${weather.temperatureCelsius}°C · ${weather.climateZone}), go with ${topPieces.joinToString(" + ") { it.displayTitle }}.$rainNote"
            }
            else -> {
                val harmony = topLook?.harmony?.let { "${it.score}% ${it.paletteLabel}" } ?: "Balanced palette"
                "For ${event.title} (${event.dressCode}) in a ${mood.displayName} mood, pair ${topPieces.joinToString(" + ") { it.displayTitle }} ($harmony).${topLook?.rainGearNote?.let { " $it." } ?: ""}"
            }
        } + keyHint
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val settingsStore = GeminiSettingsStore(app.applicationContext)
                StylistChatViewModel(
                    geminiClient = GeminiClient(settingsStore),
                    settingsStore = settingsStore,
                )
            }
        }
    }
}
