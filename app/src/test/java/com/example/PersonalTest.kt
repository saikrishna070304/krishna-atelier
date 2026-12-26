package com.example

import android.graphics.*
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.camera.*
import com.example.ai.*
import kotlinx.coroutines.*
import com.example.packing.*
import com.example.stylist.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PersonalTest {
    private val ctx get()=ApplicationProvider.getApplicationContext<Context>()
    private val top=CapturedGarmentPhoto("tee","",ClothingCategory.TOP,1,tags=listOf("size-l","oversized"),colorHex="#FF0000")
    private val pants=top.copy(id="jeans",category=ClothingCategory.BOTTOM)
    @Test fun adaptiveGatesAndProfiles() {
        val hw=Resources40(12000,5100,3000,8,512,"GL",false,false,false,true)
        assertTrue(hw.detailed)
        assertNull(hw.block)
        assertNotNull(hw.copy(hot=true).block)
        assertNotNull(hw.copy(low=true).block)
        assertNotNull(hw.copy(disk=95).block)
        assertFalse(hw.copy(ram=2048).supported)
        assertEquals(512,Adaptive.size(901,true))
        assertEquals(256,Adaptive.size(8200,true))
        assertEquals(320,Adaptive.size(5000,false))
    }

    @Test fun fabricRespectsProtectedPixels() {
        val fabric=java.io.File(ctx.cacheDir,"green.png")
        fabric.outputStream().use {Bitmap.createBitmap(120,120,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.GREEN)}.compress(Bitmap.CompressFormat.PNG,100,it)}
        val img=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.GRAY)}
        val result=weave(img,ByteArray(1024){if(it/32 in 10..19)4 else 11},128,listOf(top.copy(filePath=fabric.path)))
        assertEquals(Color.GRAY,result.getPixel(65,20))
        assertEquals(Color.GREEN,result.getPixel(65,55))
        assertNotEquals(Adaptive.target(ctx,"a",listOf(top),256,false),Adaptive.target(ctx,"a",listOf(pants),256,false))
        assertNotEquals(Adaptive.target(ctx,"a",listOf(top),256,false),Adaptive.target(ctx,"b",listOf(top),256,false))
    }

    @Test fun localModelIntegration()=runBlocking {
        val dir=System.getenv("ATELIER_FIXTURES")
        org.junit.Assume.assumeTrue("Set ATELIER_FIXTURES for the real model test", !dir.isNullOrBlank())
        val portrait=java.io.File(dir,"reference-example.png")
        check(portrait.isFile) { "Missing reference-example.png" }
        check(listOf(false,true).any { java.io.File(dir,Adaptive.model(ctx,it).name).isFile }) { "Supply at least one ONNX model" }
        for(full in listOf(false,true)){
            val model=Adaptive.model(ctx,full)
            val weight=java.io.File(dir,model.name)
            if(!weight.exists())continue
            weight.copyTo(model,true)
            val n=if(full)512 else 384
            ctx.privatePrefs.edit().putBoolean("full40",full).putInt("side40",n).commit()
            val shirt=java.io.File(ctx.cacheDir,"shirt40.png")
            val jeans=java.io.File(ctx.cacheDir,"jeans40.png")
            fun sample(f:java.io.File,c:Int) {
                val b=Bitmap.createBitmap(280,320,Bitmap.Config.ARGB_8888)
                b.eraseColor(c)
                f.outputStream().use {b.compress(Bitmap.CompressFormat.PNG,100,it)}
            }
            sample(shirt,Color.rgb(33,109,102))
            sample(jeans,Color.rgb(183,155,117))
            val look=listOf(top.copy(filePath=shirt.path),pants.copy(filePath=jeans.path))
            val one=Adaptive.render(ctx,portrait.path,look,false)
            java.io.File(dir,"result-$n.png").outputStream().use {one.compress(Bitmap.CompressFormat.PNG,100,it)}
            if(java.io.File(dir,"synthetic-figure").exists()){
                val ref=BitmapFactory.decodeFile(portrait.path)
                for(x in listOf(144,496)) for(y in 500..565 step 5)
                    assertEquals("Hand coverage at $x,$y (input $n)",ref.getPixel(x,y),one.getPixel(x,y))
            }
            val cached=Adaptive.render(ctx,portrait.path,look,false)
            assertTrue(cached.sameAs(one))
            val two=Adaptive.render(ctx,portrait.path,listOf(top.copy(filePath=jeans.path),pants.copy(filePath=shirt.path)),false)
            assertFalse(one.sameAs(two))
            java.io.File(dir,"swap-$n.png").outputStream().use {two.compress(Bitmap.CompressFormat.PNG,100,it)}
            if(full) {
                val textile=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888)
                textile.eraseColor(Color.rgb(43,73,115))
                val paint=Paint().apply{color=Color.rgb(212,220,222)}
                val canvas=Canvas(textile)
                for(y in 0..255 step 18)canvas.drawRect(0f,y.toFloat(),256f,y+3f,paint)
                val pattern=java.io.File(ctx.cacheDir,"stripe-sample.png")
                pattern.outputStream().use {textile.compress(Bitmap.CompressFormat.PNG,100,it)}
                val striped=Adaptive.render(ctx,portrait.path,listOf(top.copy(filePath=pattern.path),pants.copy(filePath=jeans.path)),false)
                assertFalse(one.sameAs(striped))
                java.io.File(dir,"stripe-512.png").outputStream().use {striped.compress(Bitmap.CompressFormat.PNG,100,it)}
            }
            Adaptive.clear(ctx)
        }
    }
    @Test fun shareOnlyPreparedImage() {
        val source=java.io.File(ctx.cacheDir,"source.png")
        source.outputStream().use { Bitmap.createBitmap(100,150,Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG,100,it) }
        val sheet=referenceSheet(ctx,source.path,listOf(top.copy(filePath=source.path)))
        assertTrue(runCatching {shareSheet(ctx,source)}.isFailure)
        // Jetpack FileProvider assumes POSIX paths. Use a URI adapter only on Windows.
        // PrivateDialogsTest exercises the Android provider without any adapter.
        val intent=if(java.io.File.separatorChar=='/') shareSheet(ctx,sheet) else shareSheet(ctx,sheet){c,a,f->
            assertEquals(java.io.File(c.cacheDir,"outfit-share").canonicalFile,f.canonicalFile.parentFile)
            assertEquals(c.packageName+".outfit",a)
            android.net.Uri.parse("content://$a/outfit/${f.name}")
        }
        assertEquals("content",intent.clipData!!.getItemAt(0).uri.scheme)
        assertEquals(1,intent.clipData!!.itemCount)
        assertTrue(intent.clipData!!.description.hasMimeType("image/jpeg"))
        assertTrue(intent.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(0,intent.flags and android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        assertEquals(phonePrompt,intent.getStringExtra(android.content.Intent.EXTRA_TEXT))
        assertEquals(2160,BitmapFactory.decodeFile(sheet.path).width)
        sheet.delete()
    }
    @Test fun localPortraitFollowsPieces() {
        val dir=photoFolder(ctx,listOf(top,pants))
        assertEquals(dir,photoFolder(ctx,listOf(pants,top)))
        assertNotEquals(dir,photoFolder(ctx,listOf(pants)))
        val source=java.io.File(ctx.cacheDir,"shirt.png")
        source.outputStream().use { Bitmap.createBitmap(100,150,Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG,100,it) }
        val one=storeOutfitPhoto(dir,source)
        assertEquals(one,attached(dir))
        val two=storeOutfitPhoto(dir,source)
        assertFalse(one.exists())
        source.writeText("bad")
        assertTrue(runCatching {storeOutfitPhoto(dir,source)}.isFailure)
        assertEquals(two,attached(dir))
        two.delete()
        assertNull(attached(dir))
    }
    @Test fun ignoresUnknownOrContradictoryCareAdvice() {
        assertEquals(listOf("tumble_no","bleach_no"),
            readSymbols("""{"symbols":["burn","iron_no","iron_low","tumble_no","tumble_no","bleach_no"]}"""))
        assertEquals(listOf("wash_no"),readSymbols("""{"symbols":["wash_no","cycle_gentle"]}"""))
    }
    @Test fun preferenceAndColorWheel() {
        assertEquals(Color.CYAN,colorTargets("#ff0000").first().second)
        assertEquals(Color.BLACK,colorTargets("#ffffff").first().second)
        val p=StyleMemory.Preferences(cut="Relaxed",size="L",preferred=setOf("#FF0000"))
        assertEquals(17,p.bonus(top))
        assertEquals(0,p.bonus(top.copy(colorHex="#000000",tags=emptyList())))
    }
    @Test fun boardExportAndCustomForm() {
        val fit=Fit(178,92,81,100,"L","42","Fitted",2,1)
        ctx.privatePrefs.edit().putString("fit",fit.encode()).apply()
        assertEquals(fit,Fit.read(ctx))
        val img=Bitmap.createBitmap(120,120,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val layers=listOf(top,pants).mapIndexed { i,p->arrange(p,img,i,2,fit,true) }
        val result=renderBoard(fit.figure(),layers)
        assertEquals(2400,result.width)
        assertEquals(3200,result.height)
        assertEquals(Color.GREEN,result.getPixel(1200,1012))
        result.recycle()
    }
    @Test fun tripUsesForecastWindowThenFallsBackAndSkipsLaundry() {
        val weather=Forecast.parse(JSONObject("""{"time":["2026-02-03","2026-02-04"],"temperature_2m_max":[12,9],"temperature_2m_min":[5,1],"precipitation_probability_max":[5,90]}"""),"Test city")
        val s=PackingPlannerUiState(startOffset=1,tripDays=3)
        val items=listOf(top,pants,top.copy(id="other",inLaundry=true))
        val trip=Forecast.plan(s,items,weather)
        assertEquals("2026-02-04",trip.dayPlans.first().dayLabel)
        assertTrue(trip.capsuleSummary.contains("1 of 3"))
        assertTrue(trip.dayPlans.all { it.garmentIds.toSet()==setOf("tee","jeans") })
        assertTrue(Forecast.plan(s,items,emptyList()).capsuleSummary.contains("Offline"))
    }

    @Test fun featureRemainsInEachAlternative() {
        val second=top.copy(id="spare")
        val shoes=top.copy(id="shoes",category=ClothingCategory.SHOES)
        val options=WardrobeStylingEngine.generateDailyLooks(listOf(top,second,pants,shoes),
            com.example.ai.SimulatedContextPresets.weatherScenarios.first(),
            com.example.ai.SimulatedContextPresets.calendarEvents.first(),com.example.ai.StyleMood.RELAXED_EFFORTLESS,true,
            forceFeatureGarmentId="tee",preferences=StyleMemory.Preferences(votes=mapOf(StyleMemory.key(listOf("tee","jeans","shoes")) to -1)))
        assertTrue(options.isNotEmpty() && options.all { "tee" in it.itemIds })
    }
    @Test fun weeklyBackupChecksThePreviousFile() = kotlinx.coroutines.runBlocking {
        val store=ClothingPhotoStorage(ctx)
        val orig=store.createPendingCaptureFile()
        PrivateClosetTest().sample(orig)
        store.commitPendingPhoto(top.copy(filePath=orig.path))
        val copy=java.io.File.createTempFile("week-",".atelier",ctx.cacheDir)
        val uri=android.net.Uri.fromFile(copy)
        val expected=Weekly.snapshot(ctx,uri,"sample pass phrase".toCharArray(),null)
        assertEquals(expected,copy.inputStream().use { it.digest() })
        val plain=java.io.ByteArrayOutputStream()
        copy.inputStream().use { Vault.open(it,plain,"sample pass phrase".toCharArray()) }
        assertTrue(plain.size()>1000)
        copy.writeText("external edit")
        val blocked=runCatching { Weekly.snapshot(ctx,uri,"sample pass phrase".toCharArray(),expected) }
        assertTrue(blocked.isFailure)
        assertEquals("external edit",copy.readText())
    }

    @Test fun dailyShotNeedsReferenceAndCleanClothing() {
        assertNull(shotFor("day",null,listOf(top),0))
        assertNull(shotFor("day","ref",emptyList(),0))
        assertNull(shotFor("day","ref",listOf(top.copy(inLaundry=true)),0))
        val look=shotFor("day","ref",listOf(top,pants),0)!!
        assertEquals(look,shotFor("day","ref",listOf(top.copy(wearCount=3),pants),0))
        assertNotEquals(look,shotFor("day2","ref",listOf(top,pants),0))
        assertNotEquals(look,shotFor("day","new",listOf(top,pants),0))
        assertNotEquals(look,shotFor("day","ref",listOf(top,pants),1))
        assertTrue(studioInstructions(listOf(top,pants)).contains("Image 3: bottom"))
    }

    @Test fun zeroQuotaPersistsUntilRetry()=runBlocking {
        assertFalse(quotaFromResponse("limit: 100").zero)
        val session=DailyPortraits()
        val shot=shotFor("day","portrait",listOf(top),0)!!
        session.show(shot) { throw quotaFromResponse("requests, limit: 0, model: image") }
        session.show(shot.copy(revision=1)) { fail("Unexpected upload"); error("upload") }
        assertTrue(session.frame!!.problem!!.contains("zero image quota"))
        assertTrue(studioInstructions(listOf(top)).contains("Edit only the outfit"))
    }
    @Test fun dailyPortraitSkipsRepeatsAndPausesAfterQuota()=runBlocking {
        val session=DailyPortraits()
        val shot=shotFor("day","portrait",listOf(top),0)!!
        var calls=0
        val image=Bitmap.createBitmap(40,60,Bitmap.Config.ARGB_8888)
        repeat(2) {session.show(shot) { calls++;image }}
        assertEquals(1,calls)
        session.fresh()
        session.show(shot.copy(revision=session.revision)) {calls++;throw ImageQuota()}
        session.fresh()
        session.show(shot.copy(revision=session.revision)) {calls++;image}
        assertEquals(2,calls)
        assertTrue(session.frame!!.problem!!.contains("quota"))
        session.retry()
        session.show(shot.copy(revision=session.revision)) {calls++;image}
        assertEquals(3,calls)
        assertSame(image,session.frame!!.photo)
        session.clear()
        assertNull(session.frame)
    }
    @Test fun delayedPortraitCannotReplaceNewerSwipe()=runBlocking {
        val session=DailyPortraits()
        val first=shotFor("day","portrait",listOf(top),0)!!
        val second=first.copy(revision=1)
        val image=Bitmap.createBitmap(25,25,Bitmap.Config.ARGB_8888)
        val release=CompletableDeferred<Unit>()
        val work=launch(start=CoroutineStart.UNDISPATCHED) {session.show(first) {release.await();image}}
        val next=launch(start=CoroutineStart.UNDISPATCHED) {session.show(second) {image}}
        assertEquals(second,session.frame!!.shot)
        release.complete(Unit)
        joinAll(work,next)
        assertEquals(second,session.frame!!.shot)
        assertSame(image,session.frame!!.photo)
    }
}
