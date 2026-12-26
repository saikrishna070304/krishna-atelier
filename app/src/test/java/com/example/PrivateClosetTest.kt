package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.test.core.app.ApplicationProvider
import com.example.ai.*
import com.example.camera.*
import com.example.studio.StudioHubStorage
import com.example.studio.StudioHubViewModel
import com.example.stylist.WardrobeStylingEngine
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrivateClosetTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val id = "garment_top_100"
    private fun book() = JSONObject("""{"looks":[{"id":"look","tryOnImagePath":"/private/test.jpg"}],
        "history":[{"id":"wear","mirrorSelfiePath":"/private/selfie.jpg"}],"weeklySchedule":[],"plannedOutfits":[]}""")
    internal fun sample(file: File, shade: Int = Color.rgb(28, 78, 194)) {
        val image = Bitmap.createBitmap(420, 480, Bitmap.Config.ARGB_8888)
        val outline = Path().apply {
            moveTo(67f, 138f); lineTo(163f, 64f); quadTo(210f, 135f, 257f, 64f)
            lineTo(353f, 138f); lineTo(315f, 202f); lineTo(291f, 183f)
            lineTo(291f, 402f); lineTo(129f, 402f); lineTo(129f, 183f); lineTo(105f, 202f); close()
        }
        Canvas(image).apply {
            drawColor(Color.rgb(235, 212, 188))
            drawPath(outline, Paint().apply { color = shade })
        }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 96, it) }
    }

    @Test fun scanAndSavePreservesOriginalAndDetectsBlueShirt() = runBlocking {
        val storage = ClothingPhotoStorage(context)
        val file = storage.createPendingCaptureFile()
        sample(file)
        val original = file.readBytes()
        val (scan, result) = storage.scan(file, ClothingCategory.BOTTOM)
        val clean = checkNotNull(result) { "The on-device model must produce a mask." }
        assertTrue(scan.dominantColorName.contains("Blue"))
        assertEquals(ClothingCategory.TOP, scan.suggestedCategory)
        val preview = BitmapFactory.decodeFile(clean.path)
        assertEquals(preview.width, preview.height)
        assertTrue(Color.blue(preview.getPixel(4, 4)) > 225)
        assertTrue(Color.red(preview.getPixel(preview.width / 2, preview.height / 2)) < 60)
        val saved = storage.commitPendingPhoto(CapturedGarmentPhoto(
            "pending", clean.path, ClothingCategory.TOP, 1, title = "My tee",
            originalFilePath = file.path, isEnhancedFlatlay = true,
        ))
        assertArrayEquals(original, File(saved.originalFilePath!!).readBytes())
        assertFalse(file.exists())
        val recategorized = storage.updatePhotoCategory(saved, ClothingCategory.OUTERWEAR)
        assertEquals(saved.id, recategorized.id)
        val read = storage.loadSavedPhotos().single()
        assertEquals(ClothingCategory.OUTERWEAR, read.category)
        assertEquals("My tee", read.title)
        val reverted = storage.revertEnhancedFlatlay(read)
        assertArrayEquals(original, File(reverted.filePath).readBytes())
    }

    @Test fun zipTransfersGarmentsAndExcludesPrivatePaths() = runBlocking {
        val file = File(context.cacheDir, "test.jpg")
        sample(file)
        val piece = CapturedGarmentPhoto(id, file.path, ClothingCategory.DRESS, 100, originalFilePath = file.path)
        val meta = JSONObject().put(id, JSONObject().put("wearCount", 3).put("originalFilePath", "/private/orig.jpg"))
        val bytes = ByteArrayOutputStream()
        ClosetBackup.write(bytes, listOf(piece), meta, book(), JSONArray())
        val root = ClosetBackup.restore(bytes.toByteArray().inputStream(), context.filesDir, context.cacheDir)
        assertFalse(root.toString().contains("private"))
        val store = ClothingPhotoStorage(context)
        store.importMetadataJson(root.getJSONObject("wardrobeMetadata"))
        val restored = store.loadSavedPhotos().single()
        assertEquals(3, restored.wearCount)
        assertEquals(ClothingCategory.DRESS, restored.category)
        assertArrayEquals(file.readBytes(), File(restored.filePath).readBytes())
        assertArrayEquals(file.readBytes(), File(restored.originalFilePath!!).readBytes())
    }

    @Test fun rejectsUnknownJsonAndUnlistedImagesBeforeWriting() {
        assertThrows(Exception::class.java) {
            ClosetBackup.restore("{}".byteInputStream(), context.filesDir, context.cacheDir)
        }
        val root = JSONObject().put("version", 2).put("wardrobeMetadata", JSONObject().put(id, JSONObject()))
            .put("lookbookAndCalendar", book()).put("packingPlans", JSONArray())
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use {
            it.putNextEntry(ZipEntry("atelier.json"))
            it.write(root.toString().toByteArray())
            it.closeEntry()
            it.putNextEntry(ZipEntry("not-a-garment.jpg"))
            it.write(byteArrayOf(1,2,3))
        }
        assertThrows(Exception::class.java) {
            ClosetBackup.restore(out.toByteArray().inputStream(), context.filesDir, context.cacheDir)
        }
        assertFalse(File(context.filesDir, "closet_photos/$id.jpg").exists())
        val old = root.put("version", 1).toString()
        assertEquals(1, ClosetBackup.restore(old.byteInputStream(), context.filesDir, context.cacheDir).getInt("version"))
    }

    @Test fun inviteAndDailyLooksExcludeLaundryAndInviteHasNoPhotoOrHistory() {
        val piece = CapturedGarmentPhoto(id, "/private/test.jpg", ClothingCategory.TOP, 100, title = "Tee", wearCount = 8)
        val other = piece.copy(id = "dirty", title = "Secret", inLaundry = true)
        val wardrobe = listOf(piece, other, piece.copy(id = "pants", category = ClothingCategory.BOTTOM))
        val model = StudioHubViewModel(StudioHubStorage(context), GeminiClient(GeminiSettingsStore(context)))
        val invite = model.buildClosetShareInviteText("Party", wardrobe)
        assertTrue(invite.contains("Tee"))
        assertFalse(invite.contains("Secret") || invite.contains("/private") || invite.contains("wearCount"))
        val looks = WardrobeStylingEngine.generateDailyLooks(wardrobe, SimulatedContextPresets.weatherScenarios.first(),
            SimulatedContextPresets.calendarEvents.first(), StyleMood.MINIMAL_CLEAN, true)
        assertTrue(looks.isNotEmpty())
        assertTrue(looks.none { "dirty" in it.itemIds })
    }

    @Test fun noKeyDisablesGemini() {
        val keyStore = GeminiSettingsStore(context)
        assertFalse(keyStore.hasApiKey())
        val failure = assertThrows(IllegalStateException::class.java) {
            runBlocking { GeminiClient(keyStore).generateChatReply("private", "hello") }
        }
        assertTrue(failure.message.orEmpty().contains("Gemini is off"))
    }
}
