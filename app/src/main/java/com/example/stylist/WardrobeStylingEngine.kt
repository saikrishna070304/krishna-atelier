package com.example.stylist

import android.graphics.Color
import com.example.ai.ColorHarmonyInfo
import com.example.ai.DailyLookOption
import com.example.ai.DayToNightAlert
import com.example.ai.SimulatedCalendarEvent
import com.example.ai.SimulatedWeather
import com.example.ai.StyleMood
import com.example.camera.CapturedGarmentPhoto
import com.example.camera.ClothingCategory
import com.example.lookbook.PlannedCalendarOutfit
import com.example.lookbook.WearLogEntry
import com.example.lookbook.WeeklyPlanDay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

data class WardrobeGapRecommendation(
    val stapleTitle: String,
    val categoryLabel: String,
    val reason: String,
    val unlockedPairsCount: Int,
)

data class CalendarVarietyCheck(
    val isVaried: Boolean,
    val summary: String,
    val repeatedGarmentIds: Set<String>,
)

object WardrobeStylingEngine {

    fun isRainyWeather(weather: SimulatedWeather): Boolean {
        val text = "${weather.label} ${weather.condition} ${weather.climateZone}".lowercase(Locale.US)
        return weather.precipitationChance >= 50 ||
            listOf("rain", "monsoon", "drizzle", "storm", "shower").any { it in text }
    }

    fun evaluateColorHarmony(garments: List<CapturedGarmentPhoto>): ColorHarmonyInfo {
        if (garments.isEmpty()) {
            return ColorHarmonyInfo(
                score = 85,
                paletteLabel = "Clean Neutral Base",
                swatchHexes = listOf("#1C1A17", "#D4B98C"),
            )
        }
        val swatches = garments.map { it.colorHex.ifBlank { "#8C7A6B" } }.distinct().take(5)
        val hsvList = swatches.map { hexToHsv(it) }
        val nonNeutrals = hsvList.filter { it[1] >= 0.18f && it[2] >= 0.16f }

        val (score, label) = when {
            nonNeutrals.isEmpty() -> 96 to "Monochrome Neutral Classic"
            nonNeutrals.size == 1 -> 94 to "Neutral + Signature Accent"
            else -> {
                val hueDiffs = mutableListOf<Float>()
                for (i in 0 until nonNeutrals.size) {
                    for (j in i + 1 until nonNeutrals.size) {
                        val raw = abs(nonNeutrals[i][0] - nonNeutrals[j][0])
                        hueDiffs += min(raw, 360f - raw)
                    }
                }
                val avgDiff = hueDiffs.average().toFloat()
                when {
                    avgDiff <= 22f -> 95 to "Tonal Monochrome Harmony"
                    avgDiff <= 55f -> 92 to "Analogous Editorial Flow"
                    avgDiff in 145f..215f -> 90 to "Complementary Statement Pop"
                    avgDiff in 95f..144f -> 87 to "Balanced Earthy Contrast"
                    else -> 82 to "Eclectic Creative Mix"
                }
            }
        }

        return ColorHarmonyInfo(
            score = score,
            paletteLabel = label,
            swatchHexes = swatches,
        )
    }

    fun detectDayToNightAlert(
        events: List<SimulatedCalendarEvent>,
        weather: SimulatedWeather,
    ): DayToNightAlert? {
        val daytime = events.firstOrNull { ev ->
            val t = "${ev.timeWindow} ${ev.occasionType} ${ev.title}".lowercase(Locale.US)
            listOf("am", "morning", "10:", "11:", "12:", "1:", "2:", "work", "meeting", "office", "brunch").any { it in t }
        }
        val evening = events.firstOrNull { ev ->
            val t = "${ev.timeWindow} ${ev.occasionType} ${ev.title}".lowercase(Locale.US)
            listOf("pm", "evening", "7:", "8:", "9:", "date", "dinner", "party", "cocktail", "gallery").any { it in t } &&
                ev.id != daytime?.id
        }

        if (daytime != null && evening != null && !daytime.dressCode.equals(evening.dressCode, ignoreCase = true)) {
            return DayToNightAlert(
                headline = "Day-to-Night Dress Shift Detected",
                summary = "${daytime.title} (${daytime.dressCode}) → ${evening.title} (${evening.dressCode}). Build on a tailored base and add an evening outer layer or statement accessory.",
                dayEventTitle = daytime.title,
                nightEventTitle = evening.title,
            )
        }

        if (weather.temperatureCelsius in 14..24 && weather.windKph >= 16) {
            return DayToNightAlert(
                headline = "Evening Temperature Dip Alert",
                summary = "Mild daytime (${weather.temperatureCelsius}°C) with ${weather.windKph} km/h breeze — bring a removable layer for after sunset.",
                dayEventTitle = daytime?.title ?: "Daytime",
                nightEventTitle = evening?.title ?: "Evening",
            )
        }
        return null
    }

    fun generateDailyLooks(
        wardrobe: List<CapturedGarmentPhoto>,
        weather: SimulatedWeather,
        event: SimulatedCalendarEvent,
        mood: StyleMood,
        avoidRecentlyWorn: Boolean,
        recentPlannedOrWornIds: Set<String> = emptySet(),
        forceFeatureGarmentId: String? = null,
        transitionMode: Boolean = false,
        preferences: StyleMemory.Preferences = StyleMemory.Preferences(),
        limit:Int=4,
    ): List<DailyLookOption> {
        val clean = wardrobe.filterNot { it.inLaundry }
        if (clean.isEmpty()) return emptyList()

        val rainy = isRainyWeather(weather)
        val scores = clean.associate { item ->
            item.id to (scoreGarment(item, weather, event, mood, avoidRecentlyWorn,
                recentPlannedOrWornIds, forceFeatureGarmentId) + preferences.bonus(item))
        }
        val scored = clean.sortedByDescending { scores.getValue(it.id) }
        fun pool(type: ClothingCategory) = scored.filter { it.category == type }.take(10)
        val tops = pool(ClothingCategory.TOP)
        val bottoms = pool(ClothingCategory.BOTTOM)
        val bases = tops.flatMap { top -> bottoms.map { bottom -> listOf(top,bottom) } }.toMutableList()
        bases += pool(ClothingCategory.DRESS).map { listOf(it) }
        if (bases.isEmpty()) bases += (tops + bottoms).map { listOf(it) }
        if (bases.isEmpty()) bases.add(emptyList())
        val feature = clean.find { it.id == forceFeatureGarmentId }
        if (feature != null && feature.category in listOf(ClothingCategory.TOP, ClothingCategory.BOTTOM, ClothingCategory.DRESS)
            && bases.none { feature in it }) bases += listOf(feature)
        val extras = listOf(ClothingCategory.OUTERWEAR, ClothingCategory.SHOES, ClothingCategory.ACCESSORY)
            .associateWith { pool(it) }
        val candidates = mutableListOf<List<CapturedGarmentPhoto>>()
        for (base in bases) {
            for (i in 0..3) {
                val combo = base.toMutableList()
                for ((type, options) in extras) {
                    if (options.isEmpty()) continue
                    val required = feature?.takeIf { it.category == type }
                    if (type == ClothingCategory.OUTERWEAR && weather.feelsLikeCelsius > 18 && !rainy &&
                        !transitionMode && required == null && base.isNotEmpty()) continue
                    val piece = required ?: options[i % options.size]
                    combo.add(piece)
                }
                if (combo.isNotEmpty()) candidates.add(combo)
            }
        }
        // Score complete looks, then prefer different base garments for subsequent choices.
        val ranked = candidates.filter { feature==null || feature in it }.distinctBy { it.map { p -> p.id } }.associateWith { combo ->
            val ids = combo.map { it.id }
            val rating = preferences.votes[StyleMemory.key(ids)] ?: 0
            combo.map { scores.getValue(it.id) }.average() + evaluateColorHarmony(combo).score * .7 +
                preferences.pairing(ids) + (if (feature in combo) 200 else 0) + (if (rating < 0) -250 else rating*6)
        }.toMutableMap()
        val uniqueCombos = mutableListOf<List<CapturedGarmentPhoto>>()
        while (ranked.isNotEmpty() && uniqueCombos.size < limit.coerceIn(1,5)) {
            val next = ranked.maxBy { (combo,score) ->
                score - uniqueCombos.sumOf { chosen -> chosen.count { it in combo } * 7 }
            }.key
            ranked.remove(next)
            if (uniqueCombos.isEmpty() || preferences.votes[StyleMemory.key(next.map { it.id })] != -1) uniqueCombos += next
        }
        val lookLabels = listOf(
            if (transitionMode) "Day to night" else "${mood.shortLabel} · ${event.occasionType}",
            "Another pairing", "A different palette", "One more option", "Final pairing",
        )

        return uniqueCombos.take(5).mapIndexed { index, combo ->
            val harmony = evaluateColorHarmony(combo)
            val rainGearPiece = combo.firstOrNull { rainy && it.effectiveRainGear }
            val rainNote = when {
                rainGearPiece != null -> "Rain Gear Attached: ${rainGearPiece.displayTitle}"
                rainy -> "Auto Rain Layer: Bring a compact umbrella"
                else -> null
            }
            val piecesSummary = combo.joinToString(" + ") { it.displayTitle }
            val transitionTip = if (transitionMode) {
                "Start sleek for daytime, then layer on outerwear or evening accessories after dark."
            } else {
                null
            }
            DailyLookOption(
                id = "daily_look_${index}_${combo.joinToString("_") { it.id }}",
                title = lookLabels.getOrElse(index) { "Atelier Look ${index + 1}" },
                itemIds = combo.map { it.id },
                moodLabel = mood.displayName,
                harmony = harmony,
                rainGearNote = rainNote,
                stylingSummary = "Pairs $piecesSummary for ${weather.temperatureCelsius}°C ${weather.label} and ${event.dressCode}.",
                transitionNote = transitionTip,
                matchScore = (harmony.score - index * 2).coerceIn(76, 99),
            )
        }
    }

    fun generateWeeklySchedule(
        wardrobe: List<CapturedGarmentPhoto>,
        weather: SimulatedWeather,
        mood: StyleMood,
    ): List<WeeklyPlanDay> {
        val clean = wardrobe.filterNot { it.inLaundry }
        if (clean.isEmpty()) return emptyList()

        val dayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        val dayOccasions = listOf(
            "Work Focus",
            "Client Meetings",
            "Midweek Smart Casual",
            "Studio / Creative",
            "Desk to Dinner",
            "Weekend Brunch",
            "Relaxed Sunday",
        )
        val usedRecently = mutableSetOf<String>()
        val result = mutableListOf<WeeklyPlanDay>()

        for (dayIdx in 0 until 7) {
            val mockEvent = SimulatedCalendarEvent(
                id = "week_$dayIdx",
                title = dayOccasions[dayIdx],
                timeWindow = "All Day",
                occasionType = dayOccasions[dayIdx],
                dressCode = if (dayIdx < 4) "Smart Business" else if (dayIdx == 4) "Day to Night" else "Relaxed Chic",
                venueNotes = "",
            )
            val looks = generateDailyLooks(
                wardrobe = clean,
                weather = weather,
                event = mockEvent,
                mood = mood,
                avoidRecentlyWorn = true,
                recentPlannedOrWornIds = usedRecently,
            )
            val chosen = looks.firstOrNull() ?: continue
            usedRecently.clear()
            usedRecently.addAll(chosen.itemIds)

            result += WeeklyPlanDay(
                dayIndex = dayIdx,
                dayName = dayNames[dayIdx],
                occasionLabel = dayOccasions[dayIdx],
                outfitTitle = chosen.title,
                garmentIds = chosen.itemIds,
                swatchHexes = chosen.harmony.swatchHexes,
                harmonyLabel = chosen.harmony.paletteLabel,
            )
        }
        return result
    }

    fun swapDayLook(
        currentDay: WeeklyPlanDay,
        wardrobe: List<CapturedGarmentPhoto>,
        weather: SimulatedWeather,
        mood: StyleMood,
    ): WeeklyPlanDay {
        val mockEvent = SimulatedCalendarEvent(
            id = "swap_${currentDay.dayIndex}",
            title = currentDay.occasionLabel,
            timeWindow = "All Day",
            occasionType = currentDay.occasionLabel,
            dressCode = currentDay.occasionLabel,
            venueNotes = "",
        )
        val options = generateDailyLooks(
            wardrobe = wardrobe,
            weather = weather,
            event = mockEvent,
            mood = mood,
            avoidRecentlyWorn = true,
            recentPlannedOrWornIds = currentDay.garmentIds.toSet(),
        )
        val next = options.firstOrNull { it.itemIds.toSet() != currentDay.garmentIds.toSet() }
            ?: options.lastOrNull()
            ?: return currentDay

        return currentDay.copy(
            outfitTitle = next.title,
            garmentIds = next.itemIds,
            swatchHexes = next.harmony.swatchHexes,
            harmonyLabel = next.harmony.paletteLabel,
        )
    }

    fun analyzeWardrobeGaps(wardrobe: List<CapturedGarmentPhoto>): List<WardrobeGapRecommendation> {
        val topsCount = wardrobe.count { it.category == ClothingCategory.TOP }
        val bottomsCount = wardrobe.count { it.category == ClothingCategory.BOTTOM }
        val outerwearCount = wardrobe.count { it.category == ClothingCategory.OUTERWEAR }
        val shoesCount = wardrobe.count { it.category == ClothingCategory.SHOES }
        val accessoriesCount = wardrobe.count { it.category == ClothingCategory.ACCESSORY }
        val hasRainGear = wardrobe.any { it.effectiveRainGear }
        val hasFormal = wardrobe.any { "formal" in it.tags || "business" in it.tags || it.formality.contains("Business", true) }

        val gaps = mutableListOf<WardrobeGapRecommendation>()
        val outfits=topsCount*bottomsCount+wardrobe.count{it.category==ClothingCategory.DRESS}
        if(topsCount==0 && bottomsCount>0) gaps+=WardrobeGapRecommendation(
            stapleTitle="Everyday top",categoryLabel="Top",reason="Pair one top with the bottoms already in your closet.",unlockedPairsCount=bottomsCount)
        if (outerwearCount == 0) {
            val unlocks = outfits
            gaps += WardrobeGapRecommendation(
                stapleTitle = "Structured Neutral Blazer or Trench",
                categoryLabel = "Outerwear",
                reason = "Elevates day-to-night transitions and cool-weather layering across your existing pieces.",
                unlockedPairsCount = unlocks,
            )
        }
        if (!hasRainGear) {
            val unlocks = outfits
            gaps += WardrobeGapRecommendation(
                stapleTitle = "Compact Umbrella or Waterproof Shell",
                categoryLabel = "Rain Gear",
                reason = "Unlocks automatic Monsoon & Rainy-day outfit layering without sacrificing style.",
                unlockedPairsCount = unlocks,
            )
        }
        if (bottomsCount < 2) {
            val unlocks = topsCount
            gaps += WardrobeGapRecommendation(
                stapleTitle = "Tailored Dark Neutral Trousers",
                categoryLabel = "Bottom",
                reason = "Pairs effortlessly with nearly every top for both office and evening events.",
                unlockedPairsCount = unlocks,
            )
        }
        if (shoesCount == 0) {
            val unlocks = outfits
            gaps += WardrobeGapRecommendation(
                stapleTitle = "Minimalist Leather Loafers or Clean Sneakers",
                categoryLabel = "Shoes",
                reason = "Completes head-to-toe outfit pairings and raises daily styling variety.",
                unlockedPairsCount = unlocks,
            )
        }
        if (accessoriesCount == 0) {
            val unlocks = outfits
            gaps += WardrobeGapRecommendation(
                stapleTitle = "Signature Watch, Belt, or Structured Tote",
                categoryLabel = "Accessory",
                reason = "Transforms daytime outfits into polished evening looks in seconds.",
                unlockedPairsCount = unlocks,
            )
        }
        if (!hasFormal) {
            gaps += WardrobeGapRecommendation(
                stapleTitle = "Crisp Formal Shirt or Evening Piece",
                categoryLabel = "Formal / Business",
                reason = "Prepares your digital closet for executive reviews, weddings, and cocktail events.",
                unlockedPairsCount = bottomsCount,
            )
        }
        return gaps.sortedByDescending { it.unlockedPairsCount }.take(4)
    }

    fun checkCalendarVariety(
        targetDateKey: String,
        candidateGarmentIds: List<String>,
        wearHistory: List<WearLogEntry>,
        plannedOutfits: List<PlannedCalendarOutfit>,
    ): CalendarVarietyCheck {
        if (candidateGarmentIds.isEmpty()) {
            return CalendarVarietyCheck(true, "Pick garments to check wardrobe variety.", emptySet())
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val targetMillis = runCatching { sdf.parse(targetDateKey)?.time }.getOrNull() ?: System.currentTimeMillis()
        val windowMs = 4L * 24L * 60L * 60L * 1000L

        val nearbyIds = mutableSetOf<String>()
        wearHistory.forEach { entry ->
            if (abs(entry.wornAtMillis - targetMillis) <= windowMs) {
                nearbyIds.addAll(entry.garmentIds)
            }
        }
        plannedOutfits.forEach { planned ->
            if (planned.dateKey != targetDateKey) {
                val plannedMs = runCatching { sdf.parse(planned.dateKey)?.time }.getOrNull()
                if (plannedMs != null && abs(plannedMs - targetMillis) <= windowMs) {
                    nearbyIds.addAll(planned.garmentIds)
                }
            }
        }

        val repeats = candidateGarmentIds.filter { it in nearbyIds }.toSet()
        return if (repeats.isEmpty()) {
            CalendarVarietyCheck(
                isVaried = true,
                summary = "100% Fresh Rotation — zero overlap with nearby worn or planned dates.",
                repeatedGarmentIds = emptySet(),
            )
        } else {
            CalendarVarietyCheck(
                isVaried = false,
                summary = "${repeats.size} piece(s) overlap within 4 days — consider swapping for extra variety.",
                repeatedGarmentIds = repeats,
            )
        }
    }

    fun formatDateKey(year: Int, monthZeroBased: Int, dayOfMonth: Int): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, monthZeroBased + 1, dayOfMonth)

    fun todayDateKey(): String {
        val cal = Calendar.getInstance()
        return formatDateKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
    }

    fun dateKeyFromMillis(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(millis))
    }

    private fun scoreGarment(
        item: CapturedGarmentPhoto,
        weather: SimulatedWeather,
        event: SimulatedCalendarEvent,
        mood: StyleMood,
        avoidRecentlyWorn: Boolean,
        recentIds: Set<String>,
        forceId: String?,
    ): Int {
        var score = 50
        if (item.id == forceId) score += 500
        if (avoidRecentlyWorn && item.id in recentIds) score -= 35
        if (avoidRecentlyWorn) {
            val days = item.lastWornAtMillis?.let { (System.currentTimeMillis()-it)/86400000L }
            if (days != null) score += when {
                days < 3 -> -42
                days < 7 -> -12
                days >= 30 -> 20
                else -> 0
            }
            score += when {
                item.wearCount == 0 -> 24
                item.wearCount == 1 -> 12
                else -> -(item.wearCount * 4).coerceAtMost(24)
            }
        }

        val itemText = "${item.title} ${item.fabric} ${item.aesthetic} ${item.formality} ${item.warmthLevel} ${item.tags.joinToString(" ")}".lowercase(Locale.US)

        // Mood weighting
        score += mood.preferredTags.count { it in itemText } * 12

        // Weather weighting
        when {
            weather.temperatureCelsius <= 10 -> {
                if (listOf("winter", "warm", "heavy", "wool", "coat", "layering").any { it in itemText }) score += 18
                if ("summer" in itemText || "lightweight" in itemText) score -= 12
            }
            weather.temperatureCelsius >= 25 -> {
                if (listOf("summer", "lightweight", "linen", "breathable").any { it in itemText }) score += 18
                if ("winter" in itemText || "heavy" in itemText) score -= 16
            }
        }
        if (isRainyWeather(weather) && item.effectiveRainGear) score += 22

        // Calendar dress code weighting
        val eventText = "${event.occasionType} ${event.dressCode} ${event.venueNotes} ${event.title}".lowercase(Locale.US)
        if (listOf("walking","hike","outdoor","park","market").any { it in eventText } &&
            listOf("sneaker","trainer","athletic","flat","comfortable").any { it in itemText }) score += 24
        if (listOf("beach","pool","coast").any { it in eventText } &&
            listOf("linen","sandals","summer","shorts").any { it in itemText }) score += 20
        if (listOf("office","wedding","formal").any { it in eventText } &&
            listOf("formal","business","tailored","blazer").any { it in itemText }) score += 22
        if ("business" in eventText && listOf("business", "formal", "smart", "minimalist").any { it in itemText }) score += 16
        if ("date" in eventText && listOf("date-night", "chic", "romantic", "cocktail").any { it in itemText }) score += 16
        if ("party" in eventText && listOf("party", "cocktail", "chic", "bold").any { it in itemText }) score += 16
        if ("casual" in eventText && listOf("casual", "relaxed", "streetwear").any { it in itemText }) score += 14

        return score
    }

    private fun hexToHsv(hex: String): FloatArray {
        val hsv = FloatArray(3)
        val colorInt = runCatching { Color.parseColor(hex) }.getOrDefault(Color.rgb(140, 122, 107))
        Color.colorToHSV(colorInt, hsv)
        return hsv
    }
}
