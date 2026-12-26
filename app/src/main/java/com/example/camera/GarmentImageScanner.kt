package com.example.camera

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

data class LocalGarmentScanResult(
    val suggestedCategory: ClothingCategory,
    val dominantColorHex: String,
    val dominantColorName: String,
    val suggestedTitle: String,
    val pattern: String,
    val style: String,
    val material: String,
    val signature: String,
)

object GarmentImageScanner {

    fun analyze(source: Bitmap, category: ClothingCategory, isolated: Boolean): LocalGarmentScanResult {
        val bitmap = Bitmap.createScaledBitmap(source, 128, 128, true)
        // Pick the largest color cluster, so a pattern doesn't average to gray.
        val bins = IntArray(512)
        val sums = Array(3) { IntArray(512) }
        val corner = bitmap.getPixel(0, 0)
        for (y in 8 until 120) for (x in 8 until 120) {
            val p = bitmap.getPixel(x, y)
            val r = Color.red(p)
            val g = Color.green(p)
            val b = Color.blue(p)
            val contrast = abs(r - Color.red(corner)) + abs(g - Color.green(corner)) + abs(b - Color.blue(corner))
            if (contrast < 15 && (isolated || x !in 42..85 || y !in 42..85)) continue
            val bin = (r / 32) * 64 + (g / 32) * 8 + b / 32
            val weight = if (x in 36..91 && y in 30..97) 3 else 1
            bins[bin] += weight
            sums[0][bin] += r * weight
            sums[1][bin] += g * weight
            sums[2][bin] += b * weight
        }
        val winner = bins.indices.maxBy { bins[it] }
        val center = bitmap.getPixel(64, 64)

        val avgR = if (bins[winner] == 0) Color.red(center) else sums[0][winner] / bins[winner]
        val avgG = if (bins[winner] == 0) Color.green(center) else sums[1][winner] / bins[winner]
        val avgB = if (bins[winner] == 0) Color.blue(center) else sums[2][winner] / bins[winner]
        val hex = String.format("#%02X%02X%02X", avgR, avgG, avgB)
        val hsv = FloatArray(3)
        Color.RGBToHSV(avgR, avgG, avgB, hsv)
        val colorName = classifyColorName(hsv[0], hsv[1], hsv[2])

        val (pattern, style, material) = Texture.describe(bitmap, category, colorName)
        val signature = Texture.signature(bitmap)
        if (bitmap !== source) bitmap.recycle()
        return LocalGarmentScanResult(category, hex, colorName, title(colorName, category),
            pattern, style, material, signature)
    }

    fun title(color: String, category: ClothingCategory) =
        "$color ${category.key.replaceFirstChar { it.uppercase() }}".trim()

    private fun classifyColorName(hue: Float, sat: Float, value: Float): String {
        if (value < 0.16f) return "Obsidian Black"
        if (sat < 0.12f) {
            return when {
                value > 0.86f -> "Ivory White"
                value > 0.62f -> "Stone Gray"
                value > 0.36f -> "Slate Charcoal"
                else -> "Deep Charcoal"
            }
        }
        return when {
            hue < 15f || hue >= 345f -> if (value < 0.45f) "Burgundy" else "Crimson Red"
            hue < 36f -> if (sat < 0.45f) "Warm Camel" else "Terracotta"
            hue < 56f -> if (value > 0.72f) "Cream Beige" else "Ochre Gold"
            hue < 85f -> "Olive Sage"
            hue < 160f -> if (value < 0.42f) "Forest Green" else "Emerald Green"
            hue < 205f -> "Teal Blue"
            hue < 252f -> if (value < 0.42f) "Midnight Navy" else "Cobalt Blue"
            hue < 292f -> "Plum Violet"
            else -> "Rose Mauve"
        }
    }
}
