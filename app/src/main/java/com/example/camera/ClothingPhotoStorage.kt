package com.example.camera

import android.content.Context
import com.example.DAY
import android.graphics.Bitmap
import android.net.Uri
import com.example.replaceSafely
import com.example.replaceText
import com.example.ai.AnalyzedGarmentMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

private const val MAX_TAGS_PER_GARMENT = 12

class ClothingPhotoStorage(private val appContext: Context) {

    private val closetDir: File
        get() = File(appContext.filesDir, CLOSET_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private val pendingDir: File
        get() = File(appContext.cacheDir, PENDING_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private val metadataFile: File
        get() = File(appContext.filesDir, METADATA_FILE_NAME)

    private val legacy = java.util.concurrent.ConcurrentHashMap<String,String>()

    suspend fun duplicate(scanned: CapturedGarmentPhoto, saved: List<CapturedGarmentPhoto>): String? =
        withContext(Dispatchers.IO) {
            if (scanned.signature.isEmpty()) return@withContext null
            // Older installations lack fingerprints. Backfill in memory from a small thumbnail.
            saved.firstOrNull { piece ->
                val indexed = if (piece.signature.isNotBlank()) piece else {
                    val file = File(piece.filePath)
                    val signature = legacy[file.path] ?: runCatching {
                        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        android.graphics.BitmapFactory.decodeFile(file.path,opts)
                        opts.inJustDecodeBounds = false
                        while (maxOf(opts.outWidth,opts.outHeight) / opts.inSampleSize.coerceAtLeast(1) > 256)
                            opts.inSampleSize = opts.inSampleSize.coerceAtLeast(1)*2
                        val thumb = android.graphics.BitmapFactory.decodeFile(file.path,opts)
                        thumb?.let { Texture.signature(it).also { _ -> thumb.recycle() } }
                    }.getOrNull()
                    if (signature!=null) legacy[file.path] = signature
                    piece.copy(signature=signature.orEmpty())
                }
                Texture.similar(scanned,indexed)
            }?.id
        }

    suspend fun scan(file: File, fallback: ClothingCategory): Pair<LocalGarmentScanResult, File?> =
        withContext(Dispatchers.Default) {
            val source = LocalCutout.decode(file) ?: error("Could not open this photo.")
            val isolated = try {
                LocalCutout.isolate(appContext, source, fallback)
            } catch (_: Exception) {
                null
            } catch (_: LinkageError) {
                null
            }
            val bitmap = isolated?.first ?: source
            try {
                val details = GarmentImageScanner.analyze(bitmap, isolated?.second ?: fallback, isolated != null)
                val cleaned = if (isolated != null) File(pendingDir, "scan_${file.name}").apply {
                    replaceSafely { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 97, it)) }
                } else null
                details to cleaned
            } finally {
                if (bitmap !== source) bitmap.recycle()
                source.recycle()
            }
        }

    fun createPendingCaptureFile(): File {
        val timestamp = System.currentTimeMillis()
        return File(pendingDir, "pending_$timestamp.jpg")
    }

    private val trash get() = appContext.getSharedPreferences("deleted_garments", Context.MODE_PRIVATE)

    suspend fun loadSavedPhotos(deleted: Boolean = false): List<CapturedGarmentPhoto> = withContext(Dispatchers.IO) {
        purgeExpired(System.currentTimeMillis())
        if(deleted && trash.all.isEmpty()) return@withContext emptyList()
        val metadataRoot = readMetadataRoot()
        val files = closetDir.listFiles { file ->
            file.isFile && (file.extension.equals("jpg", ignoreCase = true) ||
                file.extension.equals("jpeg", ignoreCase = true) ||
                file.extension.equals("png", ignoreCase = true))
        } ?: return@withContext emptyList()

        files.filter { trash.contains(it.nameWithoutExtension) == deleted }.map { file ->
            parseGarmentFile(file, metadataRoot)
        }.sortedByDescending { it.capturedAtMillis }
    }

    suspend fun commitPendingPhoto(
        pending: CapturedGarmentPhoto,
    ): CapturedGarmentPhoto = withContext(Dispatchers.IO) {
        val pendingFile = File(pending.filePath)
        require(pendingFile.exists()) { "Captured photo file is missing." }
        val timestamp = System.currentTimeMillis()
        val targetFile = File(closetDir, "garment_${pending.category.key}_$timestamp.jpg")
        check(!targetFile.exists())
        val source = pending.originalFilePath?.let(::File)?.takeIf { it.isFile && it.parentFile == pendingDir }
        val original = source?.let {
            File(appContext.filesDir, FLATLAY_ORIGINALS_DIR).apply { mkdirs() }
                .resolve("${targetFile.nameWithoutExtension}_orig.jpg")
        }
        val normalizedTags = sanitizeTags(pending.tags)
        val saved = pending.copy(
            id = targetFile.nameWithoutExtension,
            filePath = targetFile.absolutePath,
            capturedAtMillis = timestamp,
            tags = normalizedTags,
            originalFilePath = original?.absolutePath,
        )
        try {
            if (source != null && original != null) source.copyTo(original)
            pendingFile.copyTo(targetFile)
            persistPhotoMetadata(saved)
        } catch (failure: Exception) {
            targetFile.delete()
            original?.delete()
            throw failure
        }
        pendingFile.delete()
        source?.delete()
        saved
    }

    suspend fun importFromUri(uri: Uri): File = withContext(Dispatchers.IO) {
        val target = createPendingCaptureFile()
        try {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val chunk = ByteArray(32 * 1024)
                    var size = 0L
                    while (true) {
                        val n = input.read(chunk)
                        if (n < 0) break
                        size += n
                        require(size <= 48L * 1024 * 1024)
                        output.write(chunk, 0, n)
                    }
                }
            } ?: error("Unable to open selected image stream.")
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            target.inputStream().buffered().use{android.graphics.BitmapFactory.decodeStream(it,null,bounds)}
            require(bounds.outWidth > 0 && bounds.outHeight > 0)
            target
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    suspend fun discardFile(filePath: String) = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (file.exists()) file.delete()
    }

    suspend fun deleteSavedPhoto(photo: CapturedGarmentPhoto): Boolean = withContext(Dispatchers.IO) {
        check(File(photo.filePath).isFile)
        trash.edit().putLong(photo.id, System.currentTimeMillis()).commit()
    }

    suspend fun recover(photo: CapturedGarmentPhoto) = withContext(Dispatchers.IO) {
        check(File(photo.filePath).isFile && trash.contains(photo.id))
        check(trash.edit().remove(photo.id).commit())
    }

    internal fun purgeExpired(now: Long) {
        for ((id, stamp) in trash.all) {
            if (stamp !is Long || now - stamp < 30 * DAY || !id.matches(Regex("garment_[a-z]+_[0-9]+"))) continue
            val images = listOf("jpg", "png", "jpeg").map { File(closetDir, "$id.$it") } + listOfNotNull(originalFor(id))
            if (images.any { it.exists() && !it.delete() }) continue
            val root = readMetadataRoot()
            root.remove(id)
            writeMetadataRoot(root)
            trash.edit().remove(id).apply()
        }
    }

    private fun originalFor(id: String): File? =
        File(File(appContext.filesDir, FLATLAY_ORIGINALS_DIR), "${id}_orig.jpg").takeIf { it.isFile }

    suspend fun updatePhotoCategory(
        photo: CapturedGarmentPhoto,
        newCategory: ClothingCategory,
    ): CapturedGarmentPhoto = withContext(Dispatchers.IO) {
        if (photo.category == newCategory) return@withContext photo
        // File names double as IDs in outfits, wear history, and trip plans.
        val updated = photo.copy(category = newCategory)
        persistPhotoMetadata(updated)
        updated
    }

    suspend fun updatePhotoTags(
        photo: CapturedGarmentPhoto,
        tags: List<String>,
    ): CapturedGarmentPhoto = withContext(Dispatchers.IO) {
        val updated = photo.copy(tags = sanitizeTags(tags))
        persistPhotoMetadata(updated)
        updated
    }

    suspend fun updatePhotoPricingAndRainGear(
        photo: CapturedGarmentPhoto,
        priceAmount: Double?,
        isRainGear: Boolean,
    ): CapturedGarmentPhoto = withContext(Dispatchers.IO) {
        val updated = photo.copy(
            priceAmount = priceAmount?.takeIf { it > 0.0 },
            isRainGear = isRainGear,
        )
        persistPhotoMetadata(updated)
        updated
    }

    suspend fun saveAnalyzedMetadata(
        photo: CapturedGarmentPhoto,
        analyzed: AnalyzedGarmentMetadata,
    ): CapturedGarmentPhoto = withContext(Dispatchers.IO) {
        val mergedTags = sanitizeTags(photo.tags + analyzed.suggestedTags)
        val updated = photo.copy(
            tags = mergedTags,
            title = analyzed.title.ifBlank { photo.title },
            color = analyzed.color.ifBlank { photo.color },
            colorHex = analyzed.colorHex.takeIf { it.startsWith("#") && it.length == 7 } ?: photo.colorHex,
            pattern = analyzed.pattern.ifBlank { photo.pattern },
            aesthetic = analyzed.aesthetic.ifBlank { photo.aesthetic },
            fabric = analyzed.fabric.ifBlank { photo.fabric },
            warmthLevel = analyzed.warmthLevel.ifBlank { photo.warmthLevel },
            formality = analyzed.formality.ifBlank { photo.formality },
            styleNotes = analyzed.styleNotes.ifBlank { photo.styleNotes },
            isRainGear = analyzed.isRainGear || photo.isRainGear,
        )
        persistPhotoMetadata(updated)
        updated
    }

    suspend fun updateLaundryStatus(
        photo: CapturedGarmentPhoto,
        inLaundry: Boolean,
    ): CapturedGarmentPhoto = withContext(Dispatchers.IO) {
        val updated = photo.copy(inLaundry = inLaundry)
        persistPhotoMetadata(updated)
        updated
    }

    suspend fun batchUpdateLaundry(
        photos: List<CapturedGarmentPhoto>,
        inLaundry: Boolean,
    ): Map<String, CapturedGarmentPhoto> = withContext(Dispatchers.IO) {
        val root = readMetadataRoot()
        val updatedMap = mutableMapOf<String, CapturedGarmentPhoto>()
        for (photo in photos) {
            val updated = photo.copy(inLaundry = inLaundry)
            root.put(updated.id, toMetadataJson(updated))
            updatedMap[updated.id] = updated
        }
        writeMetadataRoot(root)
        updatedMap
    }

    suspend fun batchAddTag(
        photos: List<CapturedGarmentPhoto>,
        rawTag: String,
    ): Map<String, CapturedGarmentPhoto> = withContext(Dispatchers.IO) {
        val normalized = GarmentTagPresets.normalize(rawTag)
        if (normalized.isBlank()) return@withContext emptyMap()
        val root = readMetadataRoot()
        val updatedMap = mutableMapOf<String, CapturedGarmentPhoto>()
        for (photo in photos) {
            val merged = sanitizeTags(photo.tags + normalized)
            val updated = photo.copy(tags = merged)
            root.put(updated.id, toMetadataJson(updated))
            updatedMap[updated.id] = updated
        }
        writeMetadataRoot(root)
        updatedMap
    }

    suspend fun saveUserPortraitFromUri(uri: Uri): String = withContext(Dispatchers.IO) {
        val profileDir = File(appContext.filesDir, PROFILE_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
        val previous = profileDir.listFiles().orEmpty()
        val target = File(profileDir, "user_portrait_${System.currentTimeMillis()}.jpg")
        val checked = importFromUri(uri)
        try { target.replaceSafely { output -> checked.inputStream().use { it.copyTo(output) } } }
        finally { checked.delete() }
        previous.filterNot { it == target }.forEach { it.delete() }
        target.absolutePath
    }

    suspend fun loadUserPortraitPath(): String? = withContext(Dispatchers.IO) {
        val profileDir = File(appContext.filesDir, PROFILE_DIR_NAME)
        if (!profileDir.exists()) return@withContext null
        profileDir.listFiles { file ->
            file.isFile && (file.extension.equals("jpg", ignoreCase = true) ||
                file.extension.equals("jpeg", ignoreCase = true) ||
                file.extension.equals("png", ignoreCase = true))
        }?.maxByOrNull { it.lastModified() }?.absolutePath
    }

    suspend fun markGarmentsWorn(
        photos: List<CapturedGarmentPhoto>,
        autoLaundry: Boolean = false,
        wornAtMillis: Long = System.currentTimeMillis(),
    ): Map<String, CapturedGarmentPhoto> = withContext(Dispatchers.IO) {
        val root = readMetadataRoot()
        val updatedMap = mutableMapOf<String, CapturedGarmentPhoto>()
        for (photo in photos) {
            val shouldLaundry = autoLaundry &&
                photo.category != ClothingCategory.SHOES &&
                photo.category != ClothingCategory.ACCESSORY
            val updated = photo.copy(
                wearCount = photo.wearCount + 1,
                lastWornAtMillis = wornAtMillis,
                inLaundry = if (shouldLaundry) true else photo.inLaundry,
            )
            root.put(updated.id, toMetadataJson(updated))
            updatedMap[updated.id] = updated
        }
        writeMetadataRoot(root)
        updatedMap
    }

    suspend fun saveEnhancedFlatlayForSaved(
        photo: CapturedGarmentPhoto,
        enhancedBitmap: Bitmap,
    ): CapturedGarmentPhoto = withContext(Dispatchers.IO) {
        val backupDir = File(appContext.filesDir, FLATLAY_ORIGINALS_DIR).apply {
            if (!exists()) mkdirs()
        }
        val currentFile = File(photo.filePath)
        val backupPath = photo.originalFilePath?.takeIf { File(it).exists() } ?: run {
            val backupFile = File(backupDir, "${photo.id}_orig.jpg")
            if (currentFile.exists()) {
                currentFile.copyTo(backupFile, overwrite = true)
            }
            backupFile.absolutePath
        }
        val flatlayFile = currentFile
        flatlayFile.replaceSafely { out ->
            check(enhancedBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out))
        }
        val updated = photo.copy(
            filePath = flatlayFile.absolutePath,
            originalFilePath = backupPath,
            isEnhancedFlatlay = true,
        )
        persistPhotoMetadata(updated)
        updated
    }

    suspend fun saveEnhancedFlatlayForPending(
        pending: CapturedGarmentPhoto,
        enhancedBitmap: Bitmap,
    ): CapturedGarmentPhoto = withContext(Dispatchers.IO) {
        val enhancedFile = File(pendingDir, "pending_flatlay_${System.currentTimeMillis()}.jpg")
        FileOutputStream(enhancedFile).use { out ->
            enhancedBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        pending.copy(
            filePath = enhancedFile.absolutePath,
            originalFilePath = pending.originalFilePath ?: pending.filePath,
            isEnhancedFlatlay = true,
        )
    }

    suspend fun revertEnhancedFlatlay(photo: CapturedGarmentPhoto): CapturedGarmentPhoto = withContext(Dispatchers.IO) {
        val backupPath = photo.originalFilePath ?: return@withContext photo
        val backupFile = File(backupPath)
        if (!backupFile.exists()) return@withContext photo
        val targetFile = File(photo.filePath)
        targetFile.replaceSafely { out -> backupFile.inputStream().use { it.copyTo(out) } }
        val updated = photo.copy(
            isEnhancedFlatlay = false,
            originalFilePath = null,
        )
        persistPhotoMetadata(updated)
        backupFile.delete()
        updated
    }

    suspend fun exportMetadataJson(): JSONObject = withContext(Dispatchers.IO) {
        readMetadataRoot()
    }

    suspend fun importMetadataJson(incomingRoot: JSONObject) = withContext(Dispatchers.IO) {
        val current = readMetadataRoot()
        val keys = incomingRoot.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val obj = incomingRoot.optJSONObject(key)
            if (obj != null) {
                current.put(key, obj)
            }
        }
        writeMetadataRoot(current)
    }

    private fun sanitizeTags(rawTags: List<String>): List<String> =
        rawTags.map { GarmentTagPresets.normalize(it) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(MAX_TAGS_PER_GARMENT)

    @Synchronized
    private fun persistPhotoMetadata(photo: CapturedGarmentPhoto) {
        val root = readMetadataRoot()
        root.put(photo.id, toMetadataJson(photo))
        writeMetadataRoot(root)
    }

    private fun toMetadataJson(photo: CapturedGarmentPhoto): JSONObject = JSONObject().apply {
        put("category", photo.category.key)
        put("tags", JSONArray(photo.tags))
        put("title", photo.title)
        put("color", photo.color)
        put("colorHex", photo.colorHex)
        put("pattern", photo.pattern)
        put("aesthetic", photo.aesthetic)
        put("signature", photo.signature)
        put("fabric", photo.fabric)
        put("warmthLevel", photo.warmthLevel)
        put("formality", photo.formality)
        put("styleNotes", photo.styleNotes)
        put("wearCount", photo.wearCount)
        put("inLaundry", photo.inLaundry)
        put("isRainGear", photo.isRainGear)
        put("isEnhancedFlatlay", photo.isEnhancedFlatlay)
        if (!photo.originalFilePath.isNullOrBlank()) {
            put("originalFilePath", photo.originalFilePath)
        }
        if (photo.priceAmount != null && photo.priceAmount > 0.0) {
            put("priceAmount", photo.priceAmount)
        }
        if (photo.lastWornAtMillis != null) {
            put("lastWornAtMillis", photo.lastWornAtMillis)
        }
    }

    private fun readMetadataRoot(): JSONObject {
        if (!metadataFile.exists()) return JSONObject()
        return JSONObject(metadataFile.readText())
    }

    private fun writeMetadataRoot(root: JSONObject) = metadataFile.replaceText(root.toString())

    private fun parseGarmentFile(file: File, metadataRoot: JSONObject): CapturedGarmentPhoto {
        val id = file.nameWithoutExtension
        val nameParts = id.split("_")
        val legacyCategory = if (nameParts.size >= 3 && nameParts[0] == "garment") {
            ClothingCategory.fromKey(nameParts[1])
        } else {
            ClothingCategory.TOP
        }
        val timestamp = nameParts.lastOrNull()?.toLongOrNull() ?: file.lastModified()
        val meta = metadataRoot.optJSONObject(id)
        val parsedTags = buildList {
            val array = meta?.optJSONArray("tags")
            if (array != null) {
                for (i in 0 until array.length()) {
                    val normalized = GarmentTagPresets.normalize(array.optString(i))
                    if (normalized.isNotBlank() && normalized !in this) add(normalized)
                }
            }
        }
        return CapturedGarmentPhoto(
            id = id,
            filePath = file.absolutePath,
            category = meta?.optString("category")?.takeIf { it.isNotBlank() }?.let { ClothingCategory.fromKey(it) } ?: legacyCategory,
            capturedAtMillis = timestamp,
            tags = parsedTags,
            title = meta?.optString("title", "").orEmpty(),
            color = meta?.optString("color", "").orEmpty(),
            colorHex = meta?.optString("colorHex", "#8C7A6B").orEmpty().ifBlank { "#8C7A6B" },
            pattern = meta?.optString("pattern").orEmpty(),
            aesthetic = meta?.optString("aesthetic").orEmpty(),
            signature = meta?.optString("signature").orEmpty(),
            fabric = meta?.optString("fabric", "").orEmpty(),
            warmthLevel = meta?.optString("warmthLevel", "").orEmpty(),
            formality = meta?.optString("formality", "").orEmpty(),
            styleNotes = meta?.optString("styleNotes", "").orEmpty(),
            wearCount = meta?.optInt("wearCount", 0) ?: 0,
            lastWornAtMillis = if (meta != null && meta.has("lastWornAtMillis")) {
                meta.optLong("lastWornAtMillis")
            } else {
                null
            },
            inLaundry = meta?.optBoolean("inLaundry", false) ?: false,
            priceAmount = if (meta != null && meta.has("priceAmount")) {
                meta.optDouble("priceAmount").takeIf { !it.isNaN() && it > 0.0 }
            } else {
                null
            },
            isRainGear = meta?.optBoolean("isRainGear", false) ?: false,
            originalFilePath = originalFor(id)?.absolutePath,
            isEnhancedFlatlay = meta?.optBoolean("isEnhancedFlatlay", false) ?: false,
        )
    }

    companion object {
        private const val CLOSET_DIR_NAME = "closet_photos"
        private const val PENDING_DIR_NAME = "pending_capture"
        private const val PROFILE_DIR_NAME = "user_profile"
        private const val FLATLAY_ORIGINALS_DIR = "flatlay_originals"
        private const val METADATA_FILE_NAME = "closet_metadata.json"
    }
}
