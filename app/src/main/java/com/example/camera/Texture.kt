package com.example.camera

import android.graphics.*
import kotlin.math.*

internal object Texture {
    private fun light(p: Int) = (Color.red(p)*3 + Color.green(p)*6 + Color.blue(p))/10

    /** Difference hash and a coarse color check. Similarity is advisory only. */
    fun signature(image: Bitmap): String {
        val small = Bitmap.createScaledBitmap(image, 9, 8, true)
        var hash = 0L
        for (y in 0..7) for (x in 0..7) {
            hash = (hash shl 1) or if (light(small.getPixel(x,y)) > light(small.getPixel(x+1,y))+5) 1L else 0L
        }
        if (small !== image) small.recycle()
        return hash.toString()
    }

    fun similar(a: CapturedGarmentPhoto, b: CapturedGarmentPhoto): Boolean {
        val x = a.signature.toLongOrNull() ?: return false
        val y = b.signature.toLongOrNull() ?: return false
        if (java.lang.Long.bitCount(x xor y) > 5) return false
        val p = a.colorHex.removePrefix("#").toIntOrNull(16) ?: return false
        val q = b.colorHex.removePrefix("#").toIntOrNull(16) ?: return false
        return abs(Color.red(p)-Color.red(q))+abs(Color.green(p)-Color.green(q))+abs(Color.blue(p)-Color.blue(q)) < 85
    }

    fun describe(bitmap: Bitmap, type: ClothingCategory, color: String): Triple<String,String,String> {
        // Repeated, high contrast transitions across the center of the garment.
        fun crossings(vertical: Boolean): Int {
            val lines = (46..82 step 4).map { pos ->
                var edges = 0
                var ref = 0
                for (step in 40..88) {
                    val l = light(if (vertical) bitmap.getPixel(pos, step) else bitmap.getPixel(step, pos))
                    if (step == 40) ref = l
                    if (abs(l-ref) >= 46) { edges++; ref = l }
                }
                edges
            }.sorted()
            return lines[lines.size/2]
        }
        val x = crossings(false)
        val y = crossings(true)
        val pattern = when {
            x >= 4 && x > 2*y -> "Vertical stripes"
            y >= 4 && y > 2*x -> "Horizontal stripes"
            min(x,y) >= 4 -> "Checks or print"
            max(x,y) >= 2 -> "Patterned"
            else -> "Solid"
        }
        val style = when {
            type == ClothingCategory.SHOES || type == ClothingCategory.ACCESSORY -> ""
            pattern.contains("stripes") -> "Classic"
            pattern == "Solid" -> "Minimalist"
            else -> "Statement"
        }
        val material = if ((type == ClothingCategory.BOTTOM || type == ClothingCategory.OUTERWEAR) &&
            ("Blue" in color || "Navy" in color) && pattern == "Solid") "Denim-like" else ""
        return Triple(pattern, style, material)
    }
}
