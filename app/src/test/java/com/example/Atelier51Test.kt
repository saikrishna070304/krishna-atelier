package com.example

import android.content.Context
import android.graphics.*
import androidx.test.core.app.ApplicationProvider
import com.example.camera.*
import kotlinx.coroutines.*
import java.io.File
import java.net.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Atelier51Test{
    val c get()=ApplicationProvider.getApplicationContext<Context>()
    val key=DeviceLink.code()
    private fun sync(items:List<CapturedGarmentPhoto>,sender:String=key)=runBlocking{
        val loop=InetAddress.getLoopbackAddress()
        ServerSocket(0,1,loop).use{server->
            val receiver=async(Dispatchers.IO){
                runCatching {server.accept().use{WardrobeWire.receive(it,DeviceLink.secret(key),"Primary",DeviceLink.folder(c))}}
            }
            val sent=runCatching{Socket(loop,server.localPort).use{WardrobeWire.send(it,DeviceLink.secret(sender),"Second",items)}}
            sent to receiver.await()
        }
    }
    @Test fun encryptedTransferReconcilesChangesAndDeletion(){
        val photo=File(c.cacheDir,"shirt.jpg")
        PrivateClosetTest().sample(photo)
        val item=CapturedGarmentPhoto("g",photo.path,ClothingCategory.TOP,1,title="Silk",wearCount=4,styleNotes="private",priceAmount=347.76)
        val (a,b)=sync(listOf(item))
        assertEquals("Primary",a.getOrThrow())
        assertEquals("Second",b.getOrThrow())
        val folder=DeviceLink.folder(c)
        val copy=WardrobeWire.snapshot(folder)!!.tiles.single()
        assertEquals(4,copy.wears)
        assertTrue(copy.image.length()>0)
        assertFalse(File(folder,"index.json").readText().contains("private"))
        val modified=copy.image.lastModified()
        sync(listOf(item.copy(wearCount=5,inLaundry=true))).second.getOrThrow()
        assertTrue(WardrobeWire.snapshot(folder)!!.tiles.single().laundry)
        assertEquals(modified,copy.image.lastModified())
        sync(emptyList()).second.getOrThrow()
        assertTrue(WardrobeWire.snapshot(folder)!!.tiles.isEmpty())
        assertFalse(copy.image.exists())
        assertTrue(photo.exists())
    }
    @Test fun wrongPairCannotReplaceCollection(){
        sync(emptyList()).second.getOrThrow()
        val result=sync(emptyList(),DeviceLink.code())
        assertTrue(result.first.isFailure && result.second.isFailure)
        assertEquals("Second",WardrobeWire.snapshot(DeviceLink.folder(c))!!.name)
    }
    @Test fun setupRequiresOwnerFileAndLocalAddress(){
        assertFalse(DeviceLink.owner(c))
        assertTrue(runCatching{DeviceLink.authorize(c,ByteArray(32))}.isFailure)
        assertFalse(DeviceLink.owner(c))
        assertTrue(DeviceLink.validAddress("192.168.1.5"))
        assertFalse(DeviceLink.validAddress("127.0.0.1"))
        assertFalse(DeviceLink.validAddress("example.net"))
        assertFalse(DeviceLink.validAddress("1.1.1.1"))
        assertTrue(runCatching{DeviceLink.secret("1234")}.isFailure)
        assertArrayEquals(DeviceLink.secret(key).encoded,DeviceLink.secret(key.chunked(4).joinToString(" ")).encoded)
    }
    @Test fun unlinkClearsOnlyTheMirror(){
        val file=File(DeviceLink.folder(c).apply{mkdirs()},"image.jpg").apply{writeText("test")}
        val local=File(c.filesDir,"original.jpg").apply{writeText("test")}
        DeviceLink.prefs(c).edit().putBoolean("owner",true).putString("wrapped","sample").apply()
        DeviceLink.forget(c)
        assertTrue(local.exists() && DeviceLink.owner(c))
        assertFalse(file.exists() || DeviceLink.linked(c))
    }
    private class Box:Mailbox{
        val files=mutableMapOf<String,ByteArray>()
        var writes=0
        override fun get(id:String)=files[id]
        override fun put(id:String,data:ByteArray){files[id]=data;writes++}
    }
    @Test fun backgroundScheduleRequiresExplicitInternetPairing(){
        val p=DeviceLink.prefs(c)
        val jobs=c.getSystemService(android.app.job.JobScheduler::class.java)
        p.edit().putString("wrapped","x").putString("host","192.168.1.5").apply()
        assertFalse(RelaySync.schedule(c))
        val link="https://relay.example.org#"+"a".repeat(32)
        assertFalse(RelaySync.valid(link.replace("https","http")))
        p.edit().putString("host",link).apply()
        assertTrue(RelaySync.schedule(c))
        val job=requireNotNull(jobs.getPendingJob(RelaySync.JOB))
        assertTrue(job.isPersisted && job.isPeriodic)
        assertEquals(900000L,job.intervalMillis)
        p.edit().putBoolean("paused",true).apply()
        assertFalse(RelaySync.schedule(c))
        assertNull(jobs.getPendingJob(RelaySync.JOB))
    }
    @Test fun relayStoresCiphertextAndResumesWithoutSimultaneousPhones(){
        val dir=DeviceLink.folder(c)
        val photo=File(c.cacheDir,"top.jpg")
        PrivateClosetTest().sample(photo)
        val items=listOf(CapturedGarmentPhoto("g",photo.path,ClothingCategory.TOP,1,title="Secret velvet",wearCount=4))
        val box=Box()
        val a=Mirror(box,DeviceLink.secret(key))
        val b=Mirror(box,DeviceLink.secret(key))
        val local=c.getSharedPreferences("a",0)
        val remote=c.getSharedPreferences("b",0)
        assertNull(b.push(remote,"Phone B",items))
        assertTrue(box.files.isEmpty())
        assertNull(a.pull(local,"Phone A",dir))
        assertNull(Mirror(box,DeviceLink.secret(DeviceLink.code())).push(remote,"Wrong",items))
        assertEquals("Phone A",b.push(remote,"Phone B",items))
        assertTrue(box.files.values.none{it.decodeToString().contains("Secret velvet")})
        val writes=box.writes
        b.push(remote,"Phone B",items)
        assertEquals(writes,box.writes)
        assertEquals("Phone B",a.pull(local,"Phone A",dir))
        assertEquals("Secret velvet",WardrobeWire.snapshot(dir)!!.tiles.single().title)
        b.push(remote,"Phone B",items)
        assertTrue(b.delivered)
        val old=box.files.toMap()
        b.push(remote,"Phone B",emptyList())
        val catalog=box.files.entries.single{old[it.key] !== it.value}.value
        val original=catalog.last()
        catalog[catalog.lastIndex]=(original.toInt() xor 1).toByte()
        assertTrue(runCatching{a.pull(local,"Phone A",dir)}.isFailure)
        assertEquals(1,WardrobeWire.snapshot(dir)!!.tiles.size)
        catalog[catalog.lastIndex]=original
        a.pull(local,"Phone A",dir)
        assertTrue(WardrobeWire.snapshot(dir)!!.tiles.isEmpty())
    }

    @Test fun pairingQrContainsOnlyLinkAndFreshCode(){
        val link="https://atelier.example.org#"+"b".repeat(32)
        assertEquals(link to key,Pair55.decode(Pair55.qr(link,key)))
        assertTrue(runCatching{Pair55.decode(Pair55.qr("http://insecure.example.org",key))}.isFailure)
    }
    @Test fun ownerCanSendAuthenticatedRevocation(){
        val box=Box()
        val a=Mirror(box,DeviceLink.secret(key))
        assertFalse(a.revoked())
        a.revoke()
        assertTrue(Mirror(box,DeviceLink.secret(key)).revoked())
        assertFalse(Mirror(box,DeviceLink.secret(DeviceLink.code())).revoked())
    }
    @Test fun matchesNamedPieceForStylist(){
        val p=CapturedGarmentPhoto("feature","a",ClothingCategory.TOP,1,title="Blue shirt")
        val shoe=CapturedGarmentPhoto("shoe","b",ClothingCategory.SHOES,2,title="Shoes")
        assertEquals(p,findFeature55("Which shoes match my blue shirt?",listOf(shoe,p)))
    }
    @Test fun protectsShiftedHeadAndWrist(){
        val p=Pose55(180f,190f,200f,340f,0f,100f,0f,0f,listOf(PointF(230f,320f)),listOf(PointF(175f,260f)),PointF(241f,112f))
        val guard=PortraitGuard(p,600f)
        assertTrue(guard.protected(242,115))
        assertTrue(guard.protected(222,311))
        assertTrue(guard.protected(248,339))
        assertFalse(guard.protected(180,215))
    }
    @Test fun poseModelLoadsAndRuns(){
        val source=File(System.getenv("ATELIER_FIXTURES"),"reference-example.png")
        val photo=BitmapFactory.decodeFile(source.path)
        val pose=Pose55.detect(c,photo,Rect(0,0,photo.width,photo.height))
        if(pose!=null)assertTrue(pose.waist>pose.y)
        photo.recycle()
    }
    @Test fun separatesGroupAndRejectsDust(){
        val mask=FloatArray(320*320)
        mask[0]=1f
        for(y in 40..180)for(x in 10..90){mask[y*320+x]=1f;mask[y*320+x+150]=1f}
        assertEquals(listOf(Rect(10,40,91,181),Rect(160,40,241,181)),regions511(mask))
        assertTrue(regions511(FloatArray(320*320)).isEmpty())
    }
    @Test fun shoppingValueRejectsInvalidInputs(){
        assertEquals(12.5,expectedCost511("250","20")!!,.01)
        for(v in listOf("NaN","-1","Infinity",""))assertNull(expectedCost511(v,"20"))
        assertNull(expectedCost511("250","0"))
    }
    @Test fun historyIsBoundedAndPurgedOnDisconnect(){
        val p=DeviceLink.prefs(c)
        repeat(18){RelaySync.history(p,"Check $it",100)}
        assertEquals(12,p.getString("history511","")!!.lines().size)
        assertEquals(1800L,p.getLong("bytes511",0))
        DeviceLink.forget(c)
        assertFalse(p.contains("history511"))
    }
    @Test fun bilingualPromptsMapToLocalIntents(){
        assertTrue("wedding" in styleWords512("शादी के लिए"))
        assertTrue("rain" in styleWords512("बारिश में"))
        assertTrue("different" in styleWords512("Something else"))
    }
    @Test fun revokedReceiverStopsOldSender(){
        val box=Box()
        val a=Mirror(box,DeviceLink.secret(key))
        val p=c.getSharedPreferences("old",0)
        a.pull(p,"Main",DeviceLink.folder(c))
        a.revoke()
        assertNull(Mirror(box,DeviceLink.secret(key)).push(c.getSharedPreferences("old2",0),"Secondary",emptyList()))
    }
    @Test fun signatureBilinearSamplingPreservesSolidAndBlendsEdges(){
        assertEquals(Color.BLUE,fabric512(IntArray(4){Color.BLUE},2,.5f,.5f))
        val mid=fabric512(intArrayOf(Color.RED,Color.BLUE,Color.RED,Color.BLUE),2,.5f,.3f)
        assertEquals(127,Color.red(mid))
        assertEquals(127,Color.blue(mid))
        assertEquals(255,Color.alpha(mid))
    }
    @Test fun signatureProtectsFaceAndHair(){
        val original=IntArray(10000){Color.GRAY}
        val labels=ByteArray(100){4}
        labels[32]=11
        labels[33]=2
        val layer=SignatureFit(original,100,100,Rect(0,0,100,100),FloatArray(320*320){1f},labels,null)
        val out=IntArray(10000){Color.BLUE}
        layer.finish(out)
        assertEquals(Color.GRAY,out[3021])
        assertEquals(Color.GRAY,out[3031])
        assertEquals(Color.BLUE,out[3050])
    }
    @Test fun paintedRestoreUsesOnlySelectedRegion(){
        val src=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.GREEN)}
        val dst=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.BLUE)}
        paintOriginal(dst,src,listOf(RestoreLine(5f,listOf(androidx.compose.ui.geometry.Offset(10f,20f),androidx.compose.ui.geometry.Offset(50f,20f)))))
        assertEquals(Color.GREEN,dst.getPixel(30,20))
        assertEquals(Color.BLUE,dst.getPixel(30,45))
        assertEquals(Color.GREEN,src.getPixel(30,45))
    }
    @Test fun taperReducesTrouserWidthBelowKnee(){
        val cloth=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.RED)}
        val src=IntArray(300*500){Color.GRAY}
        fun draw(t:Float)=src.copyOf().also{OfflineFit.project(it,src,300,500,Rect(40,0,260,500),cloth,ClothingCategory.BOTTOM,Cut51(taper=t))}
        val regular=draw(1f)
        val narrow=draw(.7f)
        assertNotEquals(Color.GRAY,regular[450*300+90])
        assertEquals(Color.GRAY,narrow[450*300+90])
        assertNotEquals(Color.GRAY,narrow[242*300+90])
    }
    @Test fun longerSleevesAndHemChangeOutline(){
        val shirt=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        val brush=Paint().apply{color=Color.RED}
        Canvas(shirt).apply{drawRect(0f,0f,100f,36f,brush);drawRect(24f,0f,76f,100f,brush)}
        val src=IntArray(300*500){Color.GRAY}
        fun draw(cut:Cut51)=src.copyOf().also{OfflineFit.project(it,src,300,500,Rect(40,0,260,500),shirt,ClothingCategory.TOP,cut)}
        val normal=draw(Cut51())
        val long=draw(Cut51(1f,1.18f,1.6f))
        assertEquals(Color.GRAY,normal[170*300+73])
        assertNotEquals(Color.GRAY,long[170*300+73])
        assertEquals(Color.GRAY,normal[275*300+150])
        assertNotEquals(Color.GRAY,long[275*300+150])
        assertEquals(Color.GRAY,long[30*300+150])
    }
    @Test fun bundledOfflineModelFitsStandingFigure()=runBlocking{
        val dir=System.getenv("ATELIER_FIXTURES")
        org.junit.Assume.assumeTrue("Synthetic figure required",dir!=null && File(dir,"synthetic-figure").isFile)
        val photos=System.getenv("ATELIER_CHECK26")
        if(photos!=null){
            val portrait=File(photos,"portrait.png")
            val src=checkNotNull(LocalCutout.decode(portrait))
            for(name in listOf("white","black","green","brown")){
                val piece=CapturedGarmentPhoto(name,File(photos,"data/test/cloth/$name.png").path,ClothingCategory.TOP,1)
                val result=PoseFabric.render(c,portrait,listOf(piece))
                val scaled=Bitmap.createScaledBitmap(src,result.width,result.height,true)
                assertFalse(result.sameAs(scaled))
                assertEquals(scaled.getPixel(result.width*56/100,result.height*14/100),result.getPixel(result.width*56/100,result.height*14/100))
                File(photos,"android-$name.png").outputStream().use{check(result.compress(Bitmap.CompressFormat.PNG,100,it))}
                if(scaled!==src)scaled.recycle()
                result.recycle()
            }
            src.recycle()
        }
        val custom=System.getenv("ATELIER_DEMO")
        if(custom!=null){
            val pose=File(custom,"portrait25.png")
            val garment=File(custom,"tee25.jpg")
            val outfit=listOf(CapturedGarmentPhoto("demo",garment.path,ClothingCategory.TOP,1))
            Adaptive.model(c,true).apply{File(dir,"model.onnx").copyTo(this,true)}
            c.privatePrefs.edit().putBoolean("full40",true).putInt("side40",512).apply()
            val fabric=Adaptive.render(c,pose.path,outfit,false)
            File(custom,"Fabric25.png").outputStream().use{check(fabric.compress(Bitmap.CompressFormat.PNG,100,it))}
            fabric.recycle()
            val fit=OfflineFit.render(c,pose,outfit,Cut51())
            File(custom,"Shape25.png").outputStream().use{check(fit.compress(Bitmap.CompressFormat.PNG,100,it))}
            fit.recycle()
            c.privatePrefs.edit().remove("full40").remove("side40").apply()
        }
        val source=File(dir,"reference-example.png")
        val shirt=File(c.cacheDir,"shirt.jpg")
        PrivateClosetTest().sample(shirt)
        val item=CapturedGarmentPhoto("tee",shirt.path,ClothingCategory.TOP,1)
        val before=BitmapFactory.decodeFile(source.path)
        val after=OfflineFit.render(c,source,listOf(item),Cut51())
        assertFalse(before.sameAs(after))
        assertEquals(before.getPixel(320,96),after.getPixel(320,96))
        assertTrue(Color.blue(after.getPixel(320,310))>Color.red(after.getPixel(320,310)))
        val quick=OfflineFit.render(c,source,listOf(item),Cut51(enhanced=false))
        assertFalse(quick.sameAs(after))
        File(dir,"quick512.png").outputStream().use{check(quick.compress(Bitmap.CompressFormat.PNG,100,it))}
        quick.recycle()
        val wide=OfflineFit.render(c,source,listOf(item),Cut51(),mapOf("tee" to Cut51(shoulder=1.14f,waist=1.1f,hem=1.06f,fabric="Silk")))
        assertFalse(wide.sameAs(after))
        File(dir,"drape.png").outputStream().use{check(wide.compress(Bitmap.CompressFormat.PNG,100,it))}
        wide.recycle()
        File(dir,"offline51.png").outputStream().use{check(after.compress(Bitmap.CompressFormat.PNG,100,it))}
    }
}
