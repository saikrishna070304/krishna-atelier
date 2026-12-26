package com.example

import android.content.Context
import android.graphics.*
import androidx.test.core.app.ApplicationProvider
import com.example.camera.*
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
class StudioAndroidTest {
 private val ctx get()=ApplicationProvider.getApplicationContext<Context>()
 @Test fun verifiedInstall(){
    val root=kotlin.io.path.createTempDirectory().toFile()
    try{
        val data="studio".toByteArray()
        val pack=StudioPack(root,"test.onnx 6 "+Adaptive.hash(data))
        fun archive(name:String,b:ByteArray):InputStream{
            val bytes=ByteArrayOutputStream()
            ZipOutputStream(bytes).use{it.putNextEntry(ZipEntry(name));it.write(b);it.closeEntry()}
            return bytes.toByteArray().inputStream()
        }
        for((name,b) in listOf("../bad" to data,"test.onnx" to ByteArray(6),"test.onnx" to ByteArray(7))){
            assertTrue(runCatching{pack.install(archive(name,b),{error("unexpected")}){}}.isFailure)
            assertFalse(pack.ready())
        }
        pack.install(archive("test.onnx",data),{error("unexpected")}){}
        assertTrue(pack.ready())
        assertArrayEquals(data,File(pack.directory,"test.onnx").readBytes())
        assertTrue(StudioPack(ctx).directory.name.startsWith("studio-models"))
    }finally{root.deleteRecursively()}
 }
 @Test fun androidPhotoPreparation(){
    val root=System.getenv("ATELIER_VTON")?.let(::File)?:return
    val source=File(root,"data/test/image/person.png")
    val orig=BitmapFactory.decodeFile(source.path)
    for((kind,name) in listOf("white","black","brown","green").withIndex()){
    val garment=File(root,"data/test/cloth/$name.png")
    val category=if(kind==2)ClothingCategory.OUTERWEAR else ClothingCategory.TOP
    val item=CapturedGarmentPhoto(name,garment.path,category,1)
    val input=StudioPhoto(ctx,source,item,if(kind==2)-1 else kind)
    assertEquals(kind,input.kind)
    if(kind==2)assertEquals(2,input.prompt)
    val poses=input.prepare()
    assertEquals(3,poses.size)
    assertEquals(768*1024,poses.first().size)
    val run=if(kind==2)7 else 6
    val raw=BitmapFactory.decodeFile(File(root,"fitted${run}raw/$name.png").path)
    val pixels=IntArray(768*1024)
    raw.getPixels(pixels,0,768,0,0,768,1024)
    assertEquals(224*224,input.torso(pixels).size)
    val result=input.finish(pixels)
    val repeat=StudioPhoto(ctx,source,item,kind)
    repeat.prepareMask()
    val replay=repeat.finish(pixels)
    assertTrue(result.sameAs(replay))
    replay.recycle()
    assertEquals(orig.getPixel(411,140),result.getPixel(411,140))
    assertEquals(orig.getPixel(318,799),result.getPixel(318,799))
    assertNotEquals(orig.getPixel(394,320),result.getPixel(394,320))
    File(root,"android27-$name.png").outputStream().use{result.compress(Bitmap.CompressFormat.PNG,100,it)}
    raw.recycle();result.recycle()
    }
    orig.recycle()
 }
}
