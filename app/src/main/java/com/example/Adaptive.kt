package com.example

import ai.onnxruntime.*
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.*
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.camera.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.*
import java.net.URL
import java.nio.FloatBuffer
import java.security.MessageDigest
import kotlin.math.*

internal data class Resources40(val ram:Long,val available:Long,val disk:Long,val cores:Int,val heap:Int,val gpu:String,val hot:Boolean,val low:Boolean,val charging:Boolean,val compatible:Boolean) {
    val supported get()=compatible && ram>=3600 && heap>=192 && cores>=4
    val detailed get()=ram>=10500 && heap>=384 && cores>=8 && available>=3500 && disk>=1000
    val block get()=when {
        !supported -> "Use manual photos on this phone."
        hot -> "Cooling down. Try again when your phone cools."
        low -> "Plug in or turn off battery saver to continue."
        available<850 -> "Memory is low. Close other apps and retry."
        disk<250 -> "Free up some storage, then retry."
        else -> null
    }
}
internal fun resources40(c:Context):Resources40 {
    val a=c.getSystemService(ActivityManager::class.java)
    val m=ActivityManager.MemoryInfo().also{a.getMemoryInfo(it)}
    val p=c.getSystemService(PowerManager::class.java)
    val b=c.getSystemService(BatteryManager::class.java)
    val charge=b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    val gpu=(if(c.packageManager.hasSystemFeature("android.hardware.vulkan.level")) "Vulkan" else "GL "+a.deviceConfigurationInfo.glEsVersion) + if(Build.VERSION.SDK_INT>=29 && runCatching { OrtEnvironment.getAvailableProviders().any{it.name=="NNAPI"} }.getOrDefault(false)) " · NNAPI available" else " · CPU"
    return Resources40(m.totalMem shr 20,if(m.lowMemory) 0 else m.availMem shr 20,c.filesDir.usableSpace shr 20,
        Runtime.getRuntime().availableProcessors(),a.memoryClass,gpu,
        Build.VERSION.SDK_INT>=29 && p.currentThermalStatus>=PowerManager.THERMAL_STATUS_MODERATE,
        p.isPowerSaveMode || (!b.isCharging && charge in 0..15), b.isCharging, android.os.Process.is64Bit() && !a.isLowRamDevice)
}

internal object Adaptive {
    private val lock=Mutex()
    private const val base="https://huggingface.co/Xenova/segformer_b2_clothes/resolve/cb6ac44e641faa309f29561c1afe08d87ef52631/onnx/"
    fun model(c:Context,full:Boolean)=File(c.noBackupFilesDir,if(full)"model.onnx" else "model_quantized.onnx")
    fun cache(c:Context)=File(c.cacheDir,"fabrics").apply{mkdirs()}
    fun size(ms:Long,full:Boolean)=when {ms>7000->256;ms>2400->320;full->512;else->384}
    fun hash(b:ByteArray)=MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){"%02x".format(it)}
    private fun install(c:Context,full:Boolean) {
        val f=model(c,full)
        if(f.isFile)return
        val expected=if(full) "12aee5578c95cd43706062d9a37e7359b320c147c92c437681c730a580716ef4" else "2b18fbdd196a7ee12702c2fceaa6f812fe70d1154573a43bd62667b9157ee48d"
        val digest=MessageDigest.getInstance("SHA-256")
        f.replaceSafely { out->
            val conn=URL(base+f.name).openConnection().apply {connectTimeout=20000;readTimeout=60000}
            conn.getInputStream().use { stream->
                val buf=ByteArray(65536)
                var count=0
                while(true) {
                    val n=stream.read(buf)
                    if(n<0)break
                    count+=n
                    require(count<=110039291)
                    digest.update(buf,0,n)
                    out.write(buf,0,n)
                }
            }
            check(digest.digest().joinToString(""){"%02x".format(it)}==expected) {"Model verification failed. Please retry."}
        }
    }
    suspend fun setup(c:Context,portrait:String,full:Boolean)=withContext(Dispatchers.IO) {
        lock.withLock {
            resources40(c).block?.let{error(it)}
            install(c,full)
            currentCoroutineContext().ensureActive()
            resources40(c).block?.let{error(it)}
            val img=checkNotNull(LocalCutout.decode(File(portrait))){"Choose a readable portrait."}
            try {
                val start=SystemClock.elapsedRealtime()
                val labels=infer(c,img,full,256)
                val elapsed=SystemClock.elapsedRealtime()-start
                check(labels.count{it.toInt() in 4..7}>24){"Try a clear full-body photo in a plain shirt and trousers."}
                check(elapsed<22000){"This phone took too long. Try Compact or use manual photos."}
                val side=minOf(size(elapsed,full),if(resources40(c).available<1800) 320 else 512)
                if(side==256)maskFile(c,portrait,side,full).replaceSafely{it.write(labels)}
                c.privatePrefs.edit().putInt("side40",side).putLong("ms40",elapsed).putBoolean("full40",full).apply()
            } finally {img.recycle()}
        }
    }
    // One portrait is parsed once per model and resolution. The mask stays in private cache.
    suspend fun fitLabels(c:Context,img:Bitmap,file:File):ByteArray?=lock.withLock {
        val p=c.privatePrefs
        val full=p.getBoolean("full40",false)
        if((!p.getBoolean("local40",false) && !p.getBoolean("fitAuto25",false)) || !model(c,full).isFile || resources40(c).block!=null)return@withLock null
        val n=p.getInt("side40",256)
        val cache=maskFile(c,file.path,n,full)
        if(cache.length()==n*n/16L)return@withLock cache.readBytes()
        val result=infer(c,img,full,n)
        cache.replaceSafely{it.write(result)}
        result
    }
    private fun infer(c:Context,img:Bitmap,full:Boolean,n:Int):ByteArray {
        val prefs=c.privatePrefs
        if(Build.VERSION.SDK_INT>=29 && prefs.getBoolean("accelerate5",false)) {
            try {
                val result=segment(img,model(c,full),n,true)
                check(result.count{it.toInt() in 4..7}>24)
                prefs.edit().putString("provider5","NNAPI requested · hardware varies").apply()
                return result
            } catch(e:Exception) {
                prefs.edit().putBoolean("accelerate5",false).putString("provider5","CPU fallback").apply()
            }
        }
        return segment(img,model(c,full),n)
    }
    internal fun segment(img:Bitmap,file:File,n:Int,accelerate:Boolean=false):ByteArray {
        val scaled=Bitmap.createScaledBitmap(img,n,n,true)
        val a=n*n
        val px=IntArray(a)
        scaled.getPixels(px,0,n,0,0,n,n)
        if(scaled!==img)scaled.recycle()
        val input=FloatArray(a*3)
        for(i in px.indices) {
            input[i]=(Color.red(px[i])/255f-.485f)/.229f
            input[a+i]=(Color.green(px[i])/255f-.456f)/.224f
            input[2*a+i]=(Color.blue(px[i])/255f-.406f)/.225f
        }
        val env=OrtEnvironment.getEnvironment()
        OrtSession.SessionOptions().use { opts->
            if(accelerate) opts.addNnapi()
            opts.setIntraOpNumThreads(2)
            opts.addConfigEntry("session.intra_op.allow_spinning","0")
            env.createSession(file.path,opts).use { session->
                OnnxTensor.createTensor(env,FloatBuffer.wrap(input),longArrayOf(1,3,n.toLong(),n.toLong())).use { tensor->
                    session.run(mapOf("pixel_values" to tensor)).use { result->
                        val data=(result.get(0) as OnnxTensor).floatBuffer
                        val k=a/16
                        check(data.remaining()==18*k)
                        return ByteArray(k){ i->
                            var best=0
                            for(t in 1..17)if(data[t*k+i]>data[best*k+i])best=t
                            best.toByte()
                        }
                    }
                }
            }
        }
    }
    private fun maskFile(c:Context,path:String,n:Int,full:Boolean)=File(cache(c),hash("5.1:$path:${File(path).lastModified()}:$n:$full".toByteArray())+".mask")
    fun target(c:Context,source:String,items:List<CapturedGarmentPhoto>,n:Int,full:Boolean):File {
        val id=items.map{"${it.id}:${it.category}:${it.filePath}:${File(it.filePath).lastModified()}"}.sorted()
        return File(cache(c),hash((maskFile(c,source,n,full).name+"fabric25"+id).toByteArray())+".png")
    }
    suspend fun render(c:Context,source:String,items:List<CapturedGarmentPhoto>,guard:Boolean=true):Bitmap=withContext(Dispatchers.Default) {
        lock.withLock {
            val p=c.privatePrefs
            val full=p.getBoolean("full40",false)
            val n=p.getInt("side40",256)
            if(guard) check(p.getBoolean("local40",false)){"Local previews paused."}
            val file=target(c,source,items,n,full)
            if(file.isFile) BitmapFactory.decodeFile(file.path)?.let {return@withLock it}
            if(guard)resources40(c).block?.let{error(it)}
            val original=checkNotNull(LocalCutout.decode(File(source))){"Choose a new photo."}
            try {
                val mask=maskFile(c,source,n,full)
                val labels=if(mask.length()==n*n/16L)mask.readBytes() else {
                    val result=try {infer(c,original,full,n)}
                    catch(e:OrtException) {
                        if(n==256)throw e
                        p.edit().putInt("side40",256).apply()
                        return@withLock renderCompact(c,original,source,full,items)
                    }
                    mask.replaceSafely{it.write(result)}
                    result
                }
                currentCoroutineContext().ensureActive()
                if(guard)resources40(c).block?.let{error(it)}
                val image=weave(original,labels,n,items)
                currentCoroutineContext().ensureActive()
                runCatching {
                    file.replaceSafely{check(image.compress(Bitmap.CompressFormat.PNG,100,it))}
                    cache(c).listFiles()?.sortedByDescending{it.lastModified()}?.drop(18)?.forEach{it.delete()}
                }
                image
            } finally {original.recycle()}
        }
    }
    private fun renderCompact(c:Context,image:Bitmap,source:String,full:Boolean,items:List<CapturedGarmentPhoto>):Bitmap {
        val mask=infer(c,image,full,256)
        maskFile(c,source,256,full).replaceSafely{it.write(mask)}
        return weave(image,mask,256,items)
    }
    suspend fun clear(c:Context)=withContext(Dispatchers.IO){lock.withLock {
        cache(c).listFiles()?.forEach{it.delete()}
        model(c,false).delete()
        model(c,true).delete()
        c.privatePrefs.edit().remove("fitAuto25").remove("ms40").remove("side40").apply()
    }}
}

// Use the garment's inner textile sample and preserve luminance variations on the person's clothing.
internal fun weave(original:Bitmap,labels:ByteArray,n:Int,items:List<CapturedGarmentPhoto>):Bitmap {
    val side=n/4
    val scale=min(1f,n*3f/max(original.width,original.height))
    val w=max(1,(original.width*scale).roundToInt())
    val h=max(1,(original.height*scale).roundToInt())
    val resized=Bitmap.createScaledBitmap(original,w,h,true)
    val px=IntArray(w*h)
    resized.getPixels(px,0,w,0,0,w,h)
    if(resized!==original)resized.recycle()
    // Lift low-resolution labels with local colour guidance. Prefer interior
    // samples over unreliable edge cells and preserve fine foreground detail.
    val seeds=IntArray(side*side)
    val confidence=FloatArray(seeds.size)
    for(k in seeds.indices) {
        val u=k%side
        val v=k/side
        seeds[k]=px[((v*2+1)*h/(2*side))*w+(u*2+1)*w/(2*side)]
        var same=0
        for(b in max(0,v-1)..min(side-1,v+1))for(a in max(0,u-1)..min(side-1,u+1))
            if(labels[b*side+a]==labels[k])same++
        confidence[k]=when(same){9->1f;8->.55f;7->.18f;else->.025f}
    }
    // Recover hands at pockets. Learn colours from the person's own arm
    // labels, comparing against garment samples well away from those arms.
    val span=max(4,side/13)
    val arms=Array(seeds.size){mutableListOf<Int>()}
    val cloth=Array(18){mutableListOf<Int>()}
    fun distance(c:Int,q:Int):Int {
        val dr=((c shr 16) and 255)-((q shr 16) and 255)
        val dg=((c shr 8) and 255)-((q shr 8) and 255)
        val db=(c and 255)-(q and 255)
        return dr*dr+dg*dg+db*db
    }
    for(k in seeds.indices) if(labels[k].toInt() in 14..15 && confidence[k]>=.18f) {
        val x=k%side
        val y=k/side
        for(b in max(0,y-span)..min(side-1,y+span))for(a in max(0,x-span)..min(side-1,x+span)) {
            if((x-a)*(x-a)+(y-b)*(y-b)<=span*span)arms[b*side+a].add(seeds[k])
        }
    }
    for(k in seeds.indices) {
        val label=labels[k].toInt()
        if(label in 4..7 && confidence[k]==1f && arms[k].size<4)cloth[label].add(seeds[k])
    }
    fun likelyArm(c:Int,cell:Int,label:Int):Boolean {
        if(label !in 4..7 || arms[cell].size<3 || cloth[label].size<5)return false
        var best=1200
        var second=1200
        for(q in arms[cell]) {
            val dist=distance(c,q)
            if(dist<best){second=best;best=dist}else if(dist<second)second=dist
        }
        if(second>=1200)return false
        val threshold=best*2+second+140
        for(q in cloth[label])if(distance(c,q)<threshold)return false
        return true
    }
    // Carry reliable arm samples along contiguous skin. A hand can be classified as
    // an entire detached sleeve, beyond the reach of a local label vote.
    val handGuide=handRegions(seeds,labels,side,confidence)
    val mixMap=FloatArray(px.size){1f}
    val votes=FloatArray(18)
    fun refined(i:Int,x:Int,y:Int):Int {
        val u=x*side/w
        val v=y*side/h
        val center=v*side+u
        val current=labels[center].toInt()
        // A majority of cloth must never overwrite a predicted face, arm, leg or hair cell.
        if(current in 11..15 || current in 1..3 || confidence[center]==1f)return current
        val c=px[i]
        val xf=(x+.5f)*side/w-.5f
        val yf=(y+.5f)*side/h-.5f
        votes.fill(0f)
        var total=0f
        for(b in max(0,v-3)..min(side-1,v+3))for(a in max(0,u-3)..min(side-1,u+3)) {
            val k=b*side+a
            val q=seeds[k]
            val dr=((c shr 16) and 255)-((q shr 16) and 255)
            val dg=((c shr 8) and 255)-((q shr 8) and 255)
            val db=(c and 255)-(q and 255)
            val distance=220f+dr*dr+dg*dg+db*db
            val space=1.5f+(xf-a)*(xf-a)+(yf-b)*(yf-b)
            val weight=confidence[k]/(distance*distance*space)
            votes[labels[k].toInt()]+=weight
            total+=weight
        }
        var best=0
        for(t in 1..17)if(votes[t]>votes[best])best=t
        mixMap[i]=((votes[best]/total-.36f)*1.9f).coerceIn(0f,1f)
        return best
    }
    val zones=IntArray(px.size)
    val areas=Array(18){android.graphics.Rect()}
    val sums=LongArray(18)
    val counts=IntArray(18)
    fun light(c:Int)=(Color.red(c)*54+Color.green(c)*183+Color.blue(c)*19) shr 8
    for(i in px.indices) {
        val x=i%w
        val y=i/w
        val j=refined(i,x,y)
        if(j !in 4..10 && j!=16 && j!=17)continue
        val cell=y*side/h*side+x*side/w
        val guide=handGuide[cell]
        if(j in 4..7 && guide>=0 && distance(px[i],seeds[guide])<1500)continue
        if(likelyArm(px[i],cell,j))continue
        zones[i]=j
        areas[j].union(x,y,x+1,y+1)
        sums[j]+=light(px[i])
        counts[j]++
    }
    var changed=0
    val wardrobe=items.associateBy{it.category.key}
    for(j in areas.indices) {
        if(counts[j]<50) continue
        val piece=when(j){
            4->wardrobe["outerwear"]?:wardrobe["top"]?:wardrobe["dress"]
            5,6->wardrobe["bottom"]?:wardrobe["dress"]
            7->wardrobe["dress"]?:wardrobe["top"]?:wardrobe["outerwear"]
            9,10->wardrobe["shoes"]
            else->wardrobe["accessory"]
        }?:continue
        val fabric=checkNotNull(LocalCutout.decode(File(piece.filePath))){"A garment image is missing. Try another outfit."}
        val texture=Bitmap.createScaledBitmap(fabric,512,512,true)
        if(fabric!==texture)fabric.recycle()
        val colors=IntArray(512*512)
        texture.getPixels(colors,0,512,0,0,512,512)
        texture.recycle()
        val r=areas[j]
        val mean=sums[j].toFloat()/counts[j]
        val uv=GarmentMap(colors,zones,j,w,r)
        val fallback=runCatching{Color.parseColor(piece.colorHex)}.getOrDefault(Color.GRAY)
        val edge=1
        for(y in r.top until r.bottom)for(x in r.left until r.right) {
            val i=y*w+x
            if(zones[i]!=j)continue
            val old=px[i]
            val delta=(light(old)-mean)/(mean+32)
            val swatch=uv.sample(x,y,delta)
            val color=if(Color.alpha(swatch)<150)fallback else swatch
            val gain=(1+delta*.92f).coerceIn(.36f,1.7f)
            val alpha=mixMap[i]*if(x<edge||x>=w-edge||y<edge||y>=h-edge||zones[i-edge]!=j||zones[i+edge]!=j||zones[i-w*edge]!=j||zones[i+w*edge]!=j) .60f else 1f
            fun mix(a:Int,b:Int)=(a*(1-alpha)+alpha*(b*gain+delta*14)).toInt().coerceIn(0,255)
            px[i]=Color.rgb(mix(Color.red(old),Color.red(color)),mix(Color.green(old),Color.green(color)),mix(Color.blue(old),Color.blue(color)))
            changed++
        }
    }
    check(changed>50){"No matching clothing region. Use a portrait with a similar outfit shape or import a photo."}
    return Bitmap.createBitmap(px,w,h,Bitmap.Config.ARGB_8888)
}

@Composable
internal fun AdaptivePanel(photo:String?,active:Boolean,change:(Boolean)->Unit,fixture:Resources40?=null) {
    val c=LocalContext.current
    val p=c.privatePrefs
    val hw=remember{fixture?:resources40(c)}
    val scope=rememberCoroutineScope()
    var accelerate by remember{mutableStateOf(p.getBoolean("accelerate5",false))}
    var full by remember{mutableStateOf(p.getBoolean("full40",hw.detailed))}
    var note by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var queued by remember{mutableStateOf(p.getBoolean("prepare40",true))}
    val ms=p.getLong("ms40",-1)
    val installed=Adaptive.model(c,full).isFile
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Adaptive  /  On this phone",style=MaterialTheme.typography.titleMedium)
            if(hw.ram>0) Text("${hw.cores} cores · ${hw.ram} MiB RAM · ${hw.gpu}\n${hw.available} MiB available · ${hw.disk} MiB storage free",style=MaterialTheme.typography.bodySmall)
            Text("Preview colors and fabric patterns on your existing clothes. Shape and pose stay the same. Use a full-body photo in plain separates. No key or photo upload.",style=MaterialTheme.typography.bodySmall)
            if(hw.supported) {
                if(ms>=0 && installed && full==p.getBoolean("full40",false)) Text("Test · $ms ms  /  ${p.getInt("side40",256)} px mask input")
                Text(if(full)"Detail · 110 MB" else "Compact · 29 MB")
                if(!active && hw.gpu.contains("NNAPI available")) Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                    Checkbox(accelerate,{accelerate=it;p.edit().putBoolean("accelerate5",it).remove("provider5").apply()},enabled=!busy)
                    Text("Try NNAPI hardware acceleration. Falls back to CPU on errors.",style=MaterialTheme.typography.bodySmall)
                }
                if(active) Text(p.getString("provider5","CPU · 2 threads").orEmpty(),style=MaterialTheme.typography.bodySmall)
                if(hw.detailed && !active) TextButton({full=!full},enabled=!busy){Text(if(full)"Switch to Compact" else "Switch to Detail")}
                if(!installed) Text("One-time SegFormer download from Hugging Face. Wi-Fi recommended.",style=MaterialTheme.typography.bodySmall)
                if(active) Button({change(false)},enabled=!busy){Text("Pause local previews")}
                else Button({
                    busy=true
                    note=if(installed)"Testing your portrait…" else "Downloading and testing…"
                    scope.launch {
                        try {
                            Adaptive.setup(c,checkNotNull(photo),full)
                            ensureActive()
                            note=""
                            accelerate=p.getBoolean("accelerate5",false)
                            change(true)
                        } catch(e:CancellationException){throw e}
                        catch(e:IllegalStateException){note=e.message?:"Test failed. Try manual mode."}
                        catch(e:Exception){note="Check your connection and storage. Retry or use manual photos."}
                        catch(e:OutOfMemoryError){note="Insufficient memory. Use manual photos."}
                        finally {busy=false}
                    }
                },Modifier.fillMaxWidth().testTag("enable40"),enabled=!busy && photo!=null) { Text(if(photo==null)"Choose a photo first" else if(installed)"Test and enable" else "Download, test and enable") }
                if(busy) LinearProgressIndicator()
                if(note.isNotBlank()) Text(note)
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(queued,{queued=it;p.edit().putBoolean("prepare40",it).apply();if(!it)WarmLooks.cancel(c)})
                    Text("Prepare next looks while charging",style=MaterialTheme.typography.bodySmall)
                }
            } else Text("Manual mode recommended. Local previews need 64-bit Android and more memory or CPU capacity.")
            if(installed || ms>=0) TextButton({
                change(false)
                busy=true
                scope.launch {try {Adaptive.clear(c);note="Local models and previews removed."}finally{busy=false}}
            },enabled=!busy){Text("Remove models and previews")}
        }
    }
}
