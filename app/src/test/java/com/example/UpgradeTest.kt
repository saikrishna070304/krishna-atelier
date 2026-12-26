package com.example

import android.content.Context
import android.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import com.example.ai.*
import com.example.camera.*
import com.example.stylist.*
import java.io.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UpgradeTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val top = CapturedGarmentPhoto("top","",ClothingCategory.TOP,1, color="Blue",aesthetic="classic")
    private val bottom = top.copy(id="pant",category=ClothingCategory.BOTTOM,color="Cream",aesthetic="casual")

    @Test fun vaultAuthenticatesEveryFrameAndTheEnd() {
        val plain = ByteArray(590000) { (it*53).toByte() }
        val out = ByteArrayOutputStream()
        val pass = "my test password"
        Vault.seal(plain.inputStream(),out,pass.toCharArray())
        val encrypted = out.toByteArray()
        fun decrypt(data: ByteArray, key: String): ByteArray {
            val bytes = ByteArrayOutputStream()
            Vault.open(data.inputStream(),bytes,key.toCharArray())
            return bytes.toByteArray()
        }
        assertArrayEquals(plain,decrypt(encrypted,pass))
        assertThrows(Exception::class.java) { decrypt(encrypted,"incorrect password") }
        assertThrows(Exception::class.java) { decrypt(encrypted.copyOf(encrypted.size-20),pass) }
        encrypted[270000] = (encrypted[270000].toInt() xor 1).toByte()
        assertThrows(Exception::class.java) { decrypt(encrypted,pass) }
    }

    @Test fun deletedPieceRestoresWithPhotoAndExpiresAfterThirtyDays() = runBlocking {
        val store = ClothingPhotoStorage(context)
        val file = store.createPendingCaptureFile()
        PrivateClosetTest().sample(file)
        val saved = store.commitPendingPhoto(top.copy(filePath=file.path,pattern="Solid"))
        assertTrue(store.deleteSavedPhoto(saved))
        assertTrue(store.loadSavedPhotos().isEmpty())
        assertEquals(saved.id, store.loadSavedPhotos(true).single().id)
        store.recover(saved)
        assertEquals("Solid",store.loadSavedPhotos().single().pattern)
        assertTrue(store.deleteSavedPhoto(saved))
        store.purgeExpired(System.currentTimeMillis()+29*DAY)
        assertTrue(File(saved.filePath).isFile)
        store.purgeExpired(System.currentTimeMillis()+31*DAY)
        assertFalse(File(saved.filePath).exists())
        assertTrue(store.loadSavedPhotos(true).isEmpty())
    }

    @Test fun removesSmallDetachedObjectAndHookAndBrushCanRestore() {
        val input = FloatArray(320*320)
        for (y in 85..270) for (x in 65..255) input[y*320+x]=1f
        for (y in 36..85) for (x in 155..160) input[y*320+x]=1f
        for (y in 44..58) for (x in 42..60) input[y*320+x]=1f
        val mask = LocalCutout.refine(input)
        assertEquals(0f,mask[50*320+50],.01f)
        assertEquals(0f,mask[50*320+157],.01f)
        val center = 160*320+160
        val erase = Mark(false,.1f,listOf(Offset(.5f,.5f)))
        assertEquals(0f,paintMask(mask,listOf(erase),1f)[center],.01f)
        assertEquals(1f,paintMask(mask,listOf(erase,erase.copy(restore=true)),1f)[center],.01f)
    }

    @Test fun detectsStripesAndWarnsForRepeatedImage() {
        val img = Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        for (x in 0..127) for (y in 0..127) img.setPixel(x,y,if ((x/5)%2==0) Color.RED else Color.WHITE)
        val first = GarmentImageScanner.analyze(img,ClothingCategory.TOP,false)
        assertEquals("Vertical stripes",first.pattern)
        val a = top.copy(signature=first.signature,colorHex=first.dominantColorHex)
        assertTrue(Texture.similar(a,a.copy(id="another")))
        assertFalse(Texture.similar(a,a.copy(colorHex="#000000")))
    }

    @Test fun noDuplicateLooksVotesPersistAndOutfitsAdapt() {
        val clean = listOf(top,bottom)
        val second = top.copy(id="second",color="Red",aesthetic="sporty")
        val weather = SimulatedContextPresets.weatherScenarios[1]
        val event = SimulatedContextPresets.calendarEvents.first()
        fun looks(items: List<CapturedGarmentPhoto>,profile: StyleMemory.Preferences=StyleMemory.Preferences()) =
            WardrobeStylingEngine.generateDailyLooks(items,weather,event,StyleMood.CONFIDENT_SHARP,true,preferences=profile)
        assertEquals(1,looks(clean).size)
        val votes = StyleMemory.vote(context,listOf("pant","top"),-1)
        assertEquals(votes,StyleMemory.read(context))
        val prefs = StyleMemory.fit(clean+second,votes,emptyList())
        assertTrue("second" in looks(clean+second,prefs).first().itemIds)
        val positive = StyleMemory.vote(context,listOf("top","pant"),1)
        assertEquals(1,positive.size)
        val learned = StyleMemory.fit(clean+second,positive,emptyList())
        assertTrue("top" in looks(clean+second,learned).first().itemIds)
        assertTrue(learned.top(learned.colors).contains("Blue"))
        val recent = top.copy(wearCount=2,lastWornAtMillis=System.currentTimeMillis())
        assertFalse("top" in looks(listOf(recent,bottom,second)).first().itemIds)
        assertEquals(listOf(bottom),StyleMemory.forgotten(listOf(recent,bottom,second.copy(inLaundry=true))))
    }

    @Test fun offlineMirrorDrawsTransparentClothesOverThePortrait() {
        val background = Bitmap.createBitmap(360,640,Bitmap.Config.ARGB_8888)
        background.eraseColor(Color.YELLOW)
        val shirt = Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888)
        shirt.eraseColor(Color.BLUE)
        val mask = FloatArray(320*320) { if (it%320 in 90..230 && it/320 in 60..260) 1f else 0f }
        val output = requireNotNull(LocalCutout.render(shirt,ClothingCategory.TOP,mask,manual=true,transparent=true)).first
        assertEquals(0,Color.alpha(output.getPixel(1,1)))
        val result = Bitmap.createBitmap(360,640,Bitmap.Config.ARGB_8888)
        val piece = Layer(top,output,.5f,.32f)
        drawMirror(Canvas(result),background,listOf(piece),360f,640f)
        assertEquals(Color.YELLOW,result.getPixel(0,0))
        assertEquals(Color.BLUE,result.getPixel(180,320))
    }

    @Test fun weatherDestinationAndLaundryAffectShoesAndLayers() {
        val clean = listOf(top,bottom,top.copy(id="jacket",category=ClothingCategory.OUTERWEAR),
            top.copy(id="shoe",category=ClothingCategory.SHOES,title="Slip on"),
            top.copy(id="sneakers",category=ClothingCategory.SHOES,title="Sneakers"))
        val event = SimulatedContextPresets.calendarEvents.first().copy(venueNotes="Outdoor walking market")
        fun outfit(index: Int) = WardrobeStylingEngine.generateDailyLooks(clean,
            SimulatedContextPresets.weatherScenarios[index],event,StyleMood.CONFIDENT_SHARP,true).first().itemIds
        assertTrue("sneakers" in outfit(1))
        assertFalse("jacket" in outfit(1))
        assertTrue("jacket" in outfit(3))
    }
}
