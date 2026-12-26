package com.example.camera

import androidx.annotation.StringRes
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import com.example.R

enum class ClothingCategory(
    val key: String,
    @StringRes val labelResId: Int,
) {
    TOP("top", R.string.category_top),
    BOTTOM("bottom", R.string.category_bottom),
    OUTERWEAR("outerwear", R.string.category_outerwear),
    DRESS("dress", R.string.category_dress),
    SHOES("shoes", R.string.category_shoes),
    ACCESSORY("accessory", R.string.category_accessory);

    companion object {
        fun fromKey(raw: String): ClothingCategory =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: TOP
    }
}

object GarmentTagPresets {
    val occasionTags: List<String> = listOf(
        "casual",
        "formal",
        "business",
        "party",
        "date-night",
        "athletic",
    )

    val climateTags: List<String> = listOf(
        "winter",
        "summer",
        "spring",
        "autumn",
        "rainy",
        "layering",
    )

    val styleTags: List<String> = listOf(
        "minimalist",
        "chic",
        "streetwear",
        "vintage",
    )

    val allPresetTags: List<String> = occasionTags + climateTags + styleTags

    fun normalize(raw: String): String =
        raw.trim()
            .lowercase()
            .replace(Regex("\\s+"), "-")
            .replace(Regex("[^a-z0-9\\-]"), "")
            .take(24)

    fun formatForDisplay(tag: String): String =
        tag.split("-")
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
}

enum class CameraFlashSetting {
    OFF,
    AUTO,
    ON;

    fun next(): CameraFlashSetting = when (this) {
        OFF -> AUTO
        AUTO -> ON
        ON -> OFF
    }

    fun toCameraXMode(): Int = when (this) {
        OFF -> ImageCapture.FLASH_MODE_OFF
        AUTO -> ImageCapture.FLASH_MODE_AUTO
        ON -> ImageCapture.FLASH_MODE_ON
    }
}

data class CapturedGarmentPhoto(
    val id: String,
    val filePath: String,
    val category: ClothingCategory,
    val capturedAtMillis: Long,
    val tags: List<String> = emptyList(),
    val title: String = "",
    val color: String = "",
    val colorHex: String = "#8C7A6B",
    val pattern: String = "",
    val aesthetic: String = "",
    val signature: String = "",
    val fabric: String = "",
    val warmthLevel: String = "",
    val formality: String = "",
    val styleNotes: String = "",
    val wearCount: Int = 0,
    val lastWornAtMillis: Long? = null,
    val inLaundry: Boolean = false,
    val priceAmount: Double? = null,
    val isRainGear: Boolean = false,
    val originalFilePath: String? = null,
    val isEnhancedFlatlay: Boolean = false,
) {
    val displayTitle: String
        get() = title.ifBlank { category.key.replaceFirstChar { it.uppercase() } }

    val costPerWear: Double?
        get() {
            val price = priceAmount ?: return null
            if (price <= 0.0) return null
            return price / wearCount.coerceAtLeast(1)
        }

    val effectiveRainGear: Boolean
        get() = isRainGear ||
            "rainy" in tags ||
            "waterproof" in tags ||
            "monsoon" in tags ||
            listOf("umbrella", "raincoat", "trench", "poncho", "waterproof")
                .any { keyword -> title.contains(keyword, ignoreCase = true) }
}

enum class ClosetSortOrder {
    NEWEST_FIRST,
    OLDEST_FIRST;

    fun toggled(): ClosetSortOrder = when (this) {
        NEWEST_FIRST -> OLDEST_FIRST
        OLDEST_FIRST -> NEWEST_FIRST
    }
}

data class ClothingCameraUiState(
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val flashSetting: CameraFlashSetting = CameraFlashSetting.OFF,
    val selectedCategory: ClothingCategory = ClothingCategory.TOP,
    val activeFilterCategory: ClothingCategory? = null,
    val activeFilterTag: String? = null,
    val searchQuery: String = "",
    val hideLaundryItems: Boolean = false,
    val autoLaundryWorn: Boolean = false,
    val sortOrder: ClosetSortOrder = ClosetSortOrder.NEWEST_FIRST,
    val isBatchMode: Boolean = false,
    val selectedBatchIds: Set<String> = emptySet(),
    val importingPortrait:Boolean=false,
    val userPortraitPath: String? = null,
    val remainingImports: Int = 0,
    val duplicateOf: String? = null,
    val isCapturing: Boolean = false,
    val isScanningPending: Boolean = false,
    val isLocalScan: Boolean = false,
    val isSavingPiece: Boolean = false,
    val cleanedPath: String? = null,
    val sourcePath: String? = null,
    val isEnhancingFlatlay: Boolean = false,
    val enhancingPhotoId: String? = null,
    val pendingScanMessage: String? = null,
    val pendingReviewPhoto: CapturedGarmentPhoto? = null,
    val deletedPhotos: List<CapturedGarmentPhoto> = emptyList(),
    val savedPhotos: List<CapturedGarmentPhoto> = emptyList(),
    val showClosetSheet: Boolean = false,
    val inspectedPhoto: CapturedGarmentPhoto? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
) {
    val laundryCount: Int
        get() = savedPhotos.count { it.inLaundry }

    val cleanPhotos: List<CapturedGarmentPhoto>
        get() = savedPhotos.filterNot { it.inLaundry }

    val allUsedTags: List<String>
        get() = savedPhotos
            .flatMap { it.tags }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }

    val filteredPhotos: List<CapturedGarmentPhoto>
        get() {
            val byAvailability = if (hideLaundryItems) {
                savedPhotos.filterNot { it.inLaundry }
            } else {
                savedPhotos
            }
            val byCategory = if (activeFilterCategory == null) {
                byAvailability
            } else {
                byAvailability.filter { it.category == activeFilterCategory }
            }
            val byTag = if (activeFilterTag == null) {
                byCategory
            } else {
                byCategory.filter { activeFilterTag in it.tags }
            }
            val terms = searchQuery.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            val matches = if (terms.isEmpty()) byTag else byTag.filter { photo ->
                val fields = listOf(photo.displayTitle, photo.category.key, photo.pattern, photo.aesthetic, photo.fabric, photo.color,
                    photo.formality, photo.styleNotes, photo.tags.joinToString(" ")).joinToString(" ")
                terms.all { fields.contains(it, ignoreCase = true) }
            }
            return when (sortOrder) {
                ClosetSortOrder.NEWEST_FIRST -> matches.sortedByDescending { it.capturedAtMillis }
                ClosetSortOrder.OLDEST_FIRST -> matches.sortedBy { it.capturedAtMillis }
            }
        }
}
