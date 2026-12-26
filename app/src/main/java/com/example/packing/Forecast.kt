package com.example.packing

import com.example.ai.*
import com.example.camera.*
import com.example.stylist.WardrobeStylingEngine
import java.net.*
import org.json.JSONObject
import kotlin.math.roundToInt

internal object Forecast {
    private fun get(url:String):JSONObject {
        val conn=URL(url).openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout=8500
            conn.readTimeout=11000
            conn.instanceFollowRedirects=false
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally { conn.disconnect() }
    }
    fun fetch(query:String):List<SimulatedWeather> {
        val geo=get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&name="+URLEncoder.encode(query.trim(),"UTF-8"))
            .getJSONArray("results").getJSONObject(0)
        val city=geo.getString("name")+", "+geo.optString("country_code")
        val daily=get("https://api.open-meteo.com/v1/forecast?latitude=${geo.getDouble("latitude")}&longitude=${geo.getDouble("longitude")}&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=16")
            .getJSONObject("daily")
        return parse(daily,city)
    }
    fun parse(daily:JSONObject, city:String) = List(daily.getJSONArray("time").length()) { i ->
        val date=daily.getJSONArray("time").getString(i)
        val high=daily.getJSONArray("temperature_2m_max").getDouble(i).roundToInt()
        val low=daily.getJSONArray("temperature_2m_min").getDouble(i).roundToInt()
        val rain=daily.getJSONArray("precipitation_probability_max").optInt(i,0).coerceIn(0,100)
        SimulatedWeather(date,"$low–$high°C · $rain% precipitation",city,high,low,
            if(rain>=50) "Showers" else "Variable",0,0,rain,isLive=true)
    }
    fun plan(s:PackingPlannerUiState, wardrobe:List<CapturedGarmentPhoto>, days:List<SimulatedWeather>,preferences:com.example.stylist.StyleMemory.Preferences=com.example.stylist.StyleMemory.Preferences()):PackingPlan {
        val clean=wardrobe.filterNot { it.inLaundry }
        require(clean.isNotEmpty())
        val acts=s.selectedActivities.ifEmpty { setOf("Casual Cafe") }.toList()
        val preset=SimulatedContextPresets.weatherScenarios[listOf(1,2,0,3,4,2)[PackingOptions.climates.indexOf(s.selectedClimate).coerceIn(0,5)]]
        var recent=emptySet<String>()
        val missing=linkedSetOf<String>()
        val outfits=List(s.tripDays) { i ->
            val w=days.getOrNull(i+s.startOffset) ?: preset
            val act=acts[i%acts.size]
            val mood=when(act) {
                "Business" -> StyleMood.CONFIDENT_SHARP
                "Fine Dining" -> StyleMood.ROMANTIC_EVENING
                "Nightlife" -> StyleMood.BOLD_CREATIVE
                else -> StyleMood.RELAXED_EFFORTLESS
            }
            val event=SimulatedCalendarEvent("trip$i",act,"",act,
                if(act=="Business") "Business" else if(act=="Fine Dining") "formal" else "Casual",
                if(act=="Sightseeing" || act=="Active / Walk") "Outdoor walking" else act)
            val options=WardrobeStylingEngine.generateDailyLooks(clean,w,event,mood,true,recent,preferences=preferences)
            val look=options.firstOrNull{it.itemIds.toSet()!=recent} ?: options.first()
            recent=look.itemIds.toSet()
            val picked=clean.filter { it.id in recent }
            val types=picked.map { it.category }
            if (ClothingCategory.DRESS !in types && !(ClothingCategory.TOP in types && ClothingCategory.BOTTOM in types))
                missing.add("Complete the base outfit with a top and bottom or dress.")
            if (ClothingCategory.SHOES !in types) missing.add("Bring suitable footwear.")
            if (w.feelsLikeCelsius<=15 && ClothingCategory.OUTERWEAR !in types) missing.add("Pack an extra layer for cool evenings.")
            if (WardrobeStylingEngine.isRainyWeather(w) && picked.none { it.effectiveRainGear }) missing.add("Bring an umbrella.")
            TripOutfitDayPlan(if(w.isLive) w.id else "Day ${i+1}",act,
                if(w.isLive) w.label else "${mood.shortLabel} · ${s.selectedClimate}",look.itemIds)
        }
        val items=outfits.flatMap { it.garmentIds }.distinct().map { id ->
            PackedGarmentEntry(id,outfits.filter { id in it.garmentIds }.joinToString(" · ") { it.dayLabel })
        }
        if(s.tripDays>=4 && items.size<6)missing.add("Plan a laundry stop or pack a spare change for repeated looks.")
        val live=(days.size-s.startOffset).coerceIn(0,s.tripDays)
        val summary=if(live>0) "Open-Meteo · ${days.first().locationName} · $live of ${s.tripDays} days forecast. Remaining days use the selected climate."
            else "Offline plan using ${s.selectedClimate}. No live forecast."
        return PackingPlan("trip_${System.currentTimeMillis()}",s.destination,s.tripDays,s.selectedClimate,acts,
            summary,items,outfits,missing.toList(),listOf("Recheck the weather before leaving.",s.notes).filter(String::isNotBlank))
    }
}
