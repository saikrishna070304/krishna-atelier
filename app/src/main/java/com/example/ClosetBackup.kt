package com.example

import android.graphics.BitmapFactory
import com.example.camera.CapturedGarmentPhoto
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Only garment images are portable. Never resolve a filesystem path supplied by a backup. */
internal object ClosetBackup {
    private const val MANIFEST = "atelier.json"
    private const val JSON_LIMIT = 8L * 1024 * 1024
    private const val IMAGE_LIMIT = 48L * 1024 * 1024
    private const val TOTAL_LIMIT = 1024L * 1024 * 1024
    private val garmentId = Regex("garment_(top|bottom|outerwear|dress|shoes|accessory)_[0-9]{1,19}")

    fun write(
        output: OutputStream,
        photos: List<CapturedGarmentPhoto>,
        metadata: JSONObject,
        lookbook: JSONObject,
        packing: JSONArray,
    ) {
        val items = JSONObject()
        val images = linkedMapOf<String, File>()
        for (photo in photos) {
            val id = photo.id
            require(garmentId.matches(id) && !items.has(id))
            val record = metadata.optJSONObject(id) ?: JSONObject()
            record.remove("originalFilePath")
            record.put("category", photo.category.key)
            images["photos/$id.jpg"] = File(photo.filePath)
            val original = photo.originalFilePath?.let(::File)?.takeIf { it.isFile }
            record.put("hasOriginal", original != null)
            if (original != null) images["originals/$id.jpg"] = original
            items.put(id, record)
        }
        stripPrivatePaths(lookbook)
        val manifest = JSONObject()
            .put("version", 2)
            .put("exportedAtMillis", System.currentTimeMillis())
            .put("wardrobeMetadata", items)
            .put("lookbookAndCalendar", lookbook)
            .put("packingPlans", packing)
            .toString().toByteArray()
        require(manifest.size <= JSON_LIMIT && images.size <= 10000)
        require(images.values.sumOf { it.length() } <= TOTAL_LIMIT)
        ZipOutputStream(output.buffered()).use { zip ->
            zip.setLevel(1)
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(manifest)
            zip.closeEntry()
            for ((name, image) in images) {
                require(image.length() in 1..IMAGE_LIMIT)
                zip.putNextEntry(ZipEntry(name))
                image.inputStream().use { it.copyLimited(zip, IMAGE_LIMIT) }
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("complete"))
            zip.closeEntry()
        }
    }

    // A truncated or unrecognized archive must fail before modifying the closet.
    fun restore(input: InputStream, filesDir: File, cacheDir: File): JSONObject {
        val stream = input.buffered()
        stream.mark(2)
        val isArchive = stream.read() == 'P'.code && stream.read() == 'K'.code
        stream.reset()
        if (!isArchive) return parseManifest(stream, 1)

        val stage = File.createTempFile("restore-", ".tmp", cacheDir)
        check(stage.delete() && stage.mkdir())
        try {
            ZipInputStream(stream).use { zip ->
                require(zip.nextEntry?.name == MANIFEST)
                val root = parseManifest(zip, 2)
                val items = root.getJSONObject("wardrobeMetadata")
                val expected = mutableMapOf<String, File>()
                for (id in items.keys()) {
                    expected["photos/$id.jpg"] = File(filesDir, "closet_photos/$id.jpg")
                    if (items.getJSONObject(id).optBoolean("hasOriginal")) {
                        expected["originals/$id.jpg"] = File(filesDir, "flatlay_originals/${id}_orig.jpg")
                    }
                }
                require(expected.size <= 10000)
                val staged = mutableMapOf<File, File>()
                var remaining = TOTAL_LIMIT
                while (expected.isNotEmpty()) {
                    val name = requireNotNull(zip.nextEntry).name
                    val target = requireNotNull(expected.remove(name))
                    val temp = File(stage, staged.size.toString())
                    temp.outputStream().use { remaining -= zip.copyLimited(it, minOf(remaining, IMAGE_LIMIT)) }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    temp.inputStream().buffered().use { BitmapFactory.decodeStream(it,null,bounds) }
                    require(bounds.outWidth > 0 && bounds.outHeight > 0 &&
                        bounds.outWidth.toLong() * bounds.outHeight <= 200_000_000)
                    staged[temp] = target
                }
                require(zip.nextEntry?.name == "complete" && zip.read() == -1 && zip.nextEntry == null)
                // Existing photos win, so restoring a backup cannot overwrite a newer image.
                for ((temp, target) in staged) {
                    target.parentFile?.mkdirs()
                    if (!target.exists() && !temp.renameTo(target)) {
                        // A provider may place cache and files on different volumes.
                        if (!target.exists()) {
                            target.replaceSafely { out -> temp.inputStream().use { it.copyTo(out) } }
                        }
                    }
                }
                return root
            }
        } finally {
            stage.deleteRecursively()
        }
    }

    private fun parseManifest(input: InputStream, version: Int): JSONObject {
        val bytes = ByteArrayOutputStream()
        input.copyLimited(bytes, JSON_LIMIT)
        val root = JSONObject(bytes.toString("UTF-8"))
        require(root.getInt("version") == version)
        val items = root.getJSONObject("wardrobeMetadata")
        for (id in items.keys()) {
            require(garmentId.matches(id))
            items.getJSONObject(id).remove("originalFilePath")
        }
        val lookbook = root.getJSONObject("lookbookAndCalendar")
        stripPrivatePaths(lookbook)
        for (array in listOf(lookbook.getJSONArray("looks"), lookbook.getJSONArray("history"),
            lookbook.getJSONArray("plannedOutfits"), root.getJSONArray("packingPlans"))) {
            val ids = mutableSetOf<String>()
            for (i in 0 until array.length()) {
                val id = array.getJSONObject(i).getString("id")
                require(id.isNotBlank() && ids.add(id))
            }
        }
        val weekly = lookbook.getJSONArray("weeklySchedule")
        for (i in 0 until weekly.length()) weekly.getJSONObject(i)
        return root
    }

    private fun stripPrivatePaths(book: JSONObject) {
        for ((name, field) in listOf("looks" to "tryOnImagePath", "history" to "mirrorSelfiePath")) {
            val array = book.getJSONArray(name)
            for (index in 0 until array.length()) array.getJSONObject(index).remove(field)
        }
    }

    private fun InputStream.copyLimited(output: OutputStream, limit: Long): Long {
        val buffer = ByteArray(32 * 1024)
        var total = 0L
        while (true) {
            val n = read(buffer)
            if (n < 0) return total
            total += n
            require(total <= limit)
            output.write(buffer, 0, n)
        }
    }
}
