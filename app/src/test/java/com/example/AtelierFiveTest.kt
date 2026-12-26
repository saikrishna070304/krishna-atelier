package com.example

import android.graphics.*
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.camera.*
import com.example.stylist.*
import java.io.*
import java.util.zip.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AtelierFiveTest {
    private val ctx get()=ApplicationProvider.getApplicationContext<Context>()
    private val shirt=CapturedGarmentPhoto("shirt","",ClothingCategory.TOP,1)
    private val jeans=shirt.copy(id="jeans",category=ClothingCategory.BOTTOM)
    private fun pattern():Bitmap=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888).apply {
        eraseColor(Color.rgb(246,244,239))
        val paint=Paint()
        Canvas(this).apply {
            drawRect(80f,50f,432f,450f,paint.apply{color=Color.BLUE})
            drawRect(90f,180f,167f,300f,paint.apply{color=Color.RED})
        }
    }

    @Test fun cloudRequestAndResponseContract(){
        val client=com.example.ai.GeminiClient(com.example.ai.GeminiSettingsStore(ctx))
        val source=pattern()
        val conf=client.imagePayload(listOf(source),"Studio","gemini-3-pro-image",true,true).getJSONObject("generationConfig").getJSONObject("imageConfig")
        assertEquals("4K",conf.getString("imageSize"))
        assertEquals("3:4",conf.getString("aspectRatio"))
        val payload=client.imagePayload(listOf(source,source),"Test","gemini-3-pro-image",true)
        assertEquals("2K",payload.getJSONObject("generationConfig").getJSONObject("imageConfig").getString("imageSize"))
        val parts=payload.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals(3,parts.length())
        assertEquals("Test",parts.getJSONObject(2).getString("text"))
        parts.getJSONObject(0).put("thought",true).getJSONObject("inlineData").put("data","invalid")
        val fixture=org.json.JSONObject().put("candidates",org.json.JSONArray().put(
            org.json.JSONObject().put("content",org.json.JSONObject().put("parts",parts))))
        assertEquals(512,client.decodeImageResponse(fixture.toString()).width)
        assertTrue(runCatching{client.decodeImageResponse("{}")}.isFailure)
    }
    @Test fun imageOrderAndSecondaryPose(){
        val studio=fittingPrompt(listOf(shirt,jeans),true,"Natural",true)
        assertTrue(studio.contains("warm grey") && studio.contains("pocket edge"))
        assertFalse(studio.contains("original background") || studio.contains("Retain its background"))
        val prompt=fittingPrompt(listOf(shirt,jeans),true,"Tailored")
        assertTrue(prompt.contains("Image 2: top"))
        assertTrue(prompt.contains("Image 3: bottom"))
        assertTrue(prompt.contains("image 4"))
        assertTrue(prompt.contains("Tailored"))
        assertFalse(fittingPrompt(listOf(shirt),false,"Natural").contains("SECOND VIEW"))
    }
    @Test fun printRetainsOffCenterDesignAndHand(){
        val texture=File(ctx.cacheDir,"pattern.png")
        texture.outputStream().use{pattern().compress(Bitmap.CompressFormat.PNG,100,it)}
        val portrait=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.GRAY)}
        val mask=ByteArray(64*64){i-> when{
            i%64 in 28..32 && i/64 in 18..35->14
            i%64 in 8..55 && i/64 in 10..52->4
            else->0
        }}
        val output=weave(portrait,mask,256,listOf(shirt.copy(filePath=texture.path)))
        assertEquals(Color.GRAY,output.getPixel(120,110))
        assertEquals(Color.GRAY,output.getPixel(20,20))
        assertEquals(Color.RED,output.getPixel(55,120))
        assertEquals(Color.BLUE,output.getPixel(170,120))
    }
    @Test fun encryptedStudioRoundTripWithoutSecrets(){
        val pose=savePrint(ctx,pattern(),true)
        val print=savePrint(ctx,pattern())
        ctx.privatePrefs.edit().putString("fit","sample").putString("linked","private-location").apply()
        StyleMemory.vote(ctx,listOf("shirt","jeans"),1)
        val plain=ByteArrayOutputStream().also{PortraitArchive.write(ctx,it)}.toByteArray()
        val encrypted=ByteArrayOutputStream()
        val pass="unit-test-password".toCharArray()
        Vault.seal(plain.inputStream(),encrypted,pass)
        assertTrue(pose.delete() && print.delete())
        ctx.privatePrefs.edit().clear().apply()
        StyleMemory.vote(ctx,listOf("shirt","jeans"),0)
        val opened=ByteArrayOutputStream()
        Vault.open(encrypted.toByteArray().inputStream(),opened,pass)
        PortraitArchive.restore(ctx,opened.toByteArray().inputStream())
        assertTrue(pose.exists()&&print.exists())
        assertEquals("sample",ctx.privatePrefs.getString("fit",null))
        assertNull(ctx.privatePrefs.getString("linked",null))
        assertEquals(1,StyleMemory.read(ctx)["jeans|shirt"])
        PortraitArchive.restore(ctx,plain.inputStream())
        assertEquals(1,entries(album(ctx)).size)
    }
    @Test fun unknownAlbumEntriesRejected(){
        val buffer=ByteArrayOutputStream()
        ZipOutputStream(buffer).use {it.putNextEntry(ZipEntry("unrecognized.txt"));it.write(1)}
        assertTrue(runCatching{PortraitArchive.restore(ctx,buffer.toByteArray().inputStream())}.isFailure)
        assertTrue(entries(album(ctx)).isEmpty())
    }
    @Test fun coordinatedPiecesInformPartialLooks(){
        val p=StyleMemory.fit(listOf(shirt,jeans),mapOf("jeans|shirt|watch" to 1,"blazer|jeans" to -1),emptyList())
        assertTrue(p.pairing(listOf("shirt","jeans"))>0)
        assertTrue(p.pairing(listOf("blazer","jeans"))<0)
        assertEquals(0,p.pairing(listOf("shoes","jeans")))
    }
    @Test fun missingTopHasAccuratePairCount(){
        val gap=WardrobeStylingEngine.analyzeWardrobeGaps(listOf(jeans)).first()
        assertEquals("Top",gap.categoryLabel)
        assertEquals(1,gap.unlockedPairsCount)
    }
    @Test fun connectedHandSurvivesWrongSleeveLabel(){
        val labels=ByteArray(64*64){4}
        val colors=IntArray(64*64){Color.DKGRAY}
        for(y in 10..32)for(x in 6..9){
            val i=y*64+x
            if(y<=20)labels[i]=14
            colors[i]=Color.rgb(191,132,95)
        }
        colors[35*64+7]=colors[30*64+7]
        val guide=handRegions(colors,labels,64,FloatArray(64*64){1f})
        assertTrue(guide[32*64+7]>=0)
        assertEquals(-1,guide[35*64+7])
        assertEquals(-1,guide[30*64+10])
    }
    @Test fun edgeRefinementKeepsHardInteriors(){
        val mask=FloatArray(320*320){if(it%320<160) 1f else 0f}
        val rgb=IntArray(mask.size){if(mask[it]==1f)Color.BLACK else Color.WHITE}
        mask[16160]=.48f
        mask[16159]=.52f
        val refined=LocalCutout.refineEdges(mask,rgb)
        assertTrue(refined[16159]>.52f && refined[16160]<.48f)
        assertEquals(1f,refined[16100],0f)
        assertEquals(0f,refined[16200],0f)
    }
}
