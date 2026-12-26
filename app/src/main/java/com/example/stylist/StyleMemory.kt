package com.example.stylist

import android.content.Context
import com.example.camera.CapturedGarmentPhoto
import com.example.lookbook.SavedOutfitLook
import com.example.DAY

/** A vote belongs to the set of garments, independent of display order. */
object StyleMemory {
    fun key(ids: List<String>) = ids.distinct().sorted().joinToString("|")

    fun read(context: Context) = context.getSharedPreferences("look_feedback",Context.MODE_PRIVATE)
        .all.mapValues { it.value as? Int ?: 0 }

    fun vote(context: Context, ids: List<String>, value: Int): Map<String,Int> {
        val edit = context.getSharedPreferences("look_feedback",Context.MODE_PRIVATE).edit()
        if (value == 0) edit.remove(key(ids)) else edit.putInt(key(ids),value)
        edit.apply()
        return read(context)
    }

    fun fit(wardrobe: List<CapturedGarmentPhoto>, votes: Map<String,Int>, saved: List<SavedOutfitLook>): Preferences {
        val signals = saved.filter { it.isFavorite }.associate { key(it.garmentIds) to 1 } + votes
        val scores = mutableMapOf<String,Int>()
        for ((key,value) in signals) for (id in key.split("|")) scores[id] = (scores[id] ?: 0) + value*4
        val colors = mutableMapOf<String,Int>()
        val styles = mutableMapOf<String,Int>()
        for (p in wardrobe) {
            val signal = (scores[p.id] ?: 0) + p.wearCount.coerceIn(0,3)
            if (signal == 0) continue
            if (p.color.isNotBlank()) colors[p.color] = (colors[p.color] ?: 0)+signal
            for (style in stylesOf(p)) styles[style] = (styles[style] ?: 0)+signal
        }
        val pairs=mutableMapOf<String,Int>()
        for((key,value) in signals) {
            val parts=key.split("|").distinct().sorted().take(12)
            for(i in parts.indices) for(j in i+1 until parts.size) {
                val pair=parts[i]+"|"+parts[j]
                pairs[pair]=pairs.getOrDefault(pair,0)+value
            }
        }
        return Preferences(scores,colors,styles,signals,pairs=pairs)
    }

    private fun stylesOf(p: CapturedGarmentPhoto) = (listOf(p.aesthetic.lowercase()) +
        p.tags.filter { it in com.example.camera.GarmentTagPresets.styleTags }).filter(String::isNotBlank).distinct()

    data class Preferences(
        val pieces: Map<String,Int> = emptyMap(),
        val colors: Map<String,Int> = emptyMap(),
        val styles: Map<String,Int> = emptyMap(),
        val votes: Map<String,Int> = emptyMap(),
        val preferred:Set<String> = emptySet(),val cut:String="",val size:String="",val shoe:String="",val pairs:Map<String,Int> = emptyMap(),
    ) {
        fun pairing(ids:List<String>):Int {
            val parts=ids.distinct().sorted()
            var score=0
            for(i in parts.indices)for(j in i+1 until parts.size)score+=pairs.getOrDefault(parts[i]+"|"+parts[j],0)
            return (score*2).coerceIn(-12,12)
        }
        private fun personal(p: CapturedGarmentPhoto):Int {
            val words=when(cut) {
                "Relaxed" -> listOf("relaxed","oversized","loose","boxy")
                "Fitted" -> listOf("slim","fitted","tailored")
                "Regular" -> listOf("regular","classic","straight")
                else -> emptyList()
            }
            val desired=if(p.category==com.example.camera.ClothingCategory.SHOES) shoe else size
            val tags=(p.tags+listOf(p.title,p.styleNotes)).joinToString(" ").lowercase()
            return (if(p.colorHex.uppercase() in preferred) 8 else 0) +
                (if(words.any(tags::contains)) 5 else 0) +
                (if(desired.isNotBlank() && p.tags.any { it.equals("size $desired",true) || it.equals("size-$desired",true) }) 4 else 0)
        }
        fun bonus(p: CapturedGarmentPhoto): Int = personal(p) +
            (pieces.getOrDefault(p.id,0)*2).coerceIn(-16,16) +
                colors.getOrDefault(p.color,0).coerceIn(-8,8) +
                stylesOf(p).sumOf { styles.getOrDefault(it,0) }.coerceIn(-8,8)
        fun top(map: Map<String,Int>) = map.filterValues { it > 0 }.entries.sortedByDescending { it.value }
            .take(3).joinToString(" · ") { it.key.replaceFirstChar(Char::uppercase) }
    }

    fun forgotten(wardrobe: List<CapturedGarmentPhoto>, now: Long = System.currentTimeMillis()) =
        wardrobe.filter { !it.inLaundry && (it.wearCount == 0 || now-(it.lastWornAtMillis ?: it.capturedAtMillis) >= 30*DAY) }
            .sortedBy { it.lastWornAtMillis ?: it.capturedAtMillis }
}
