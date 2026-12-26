package com.example

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import com.example.camera.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

private val studioLock=Mutex()
private fun fastCount(cores:Int):Int{
    val speeds=(0 until cores).mapNotNull{n->
        runCatching{File("/sys/devices/system/cpu/cpu$n/cpufreq/cpuinfo_max_freq").readText().trim().toLong()}.getOrNull()
    }
    val top=speeds.maxOrNull()?:return 0
    return if(speeds.size==cores && top>0)speeds.count{it>=top*.72} else 0
}
private fun Context.memoryInfo()=ActivityManager.MemoryInfo().also{getSystemService(ActivityManager::class.java).getMemoryInfo(it)}

@Composable
internal fun StudioControl(active:File?,items:List<CapturedGarmentPhoto>,busy:Boolean,working:(Boolean)->Unit,
                           ready:(android.graphics.Bitmap)->Unit){
    val c=LocalContext.current.applicationContext
    val view=LocalView.current
    val scope=rememberCoroutineScope()
    val pack=remember{StudioPack(c)}
    val device=remember{StudioDevice(c)}
    val repeat=remember{StudioRepeat()}
    val encodings=remember{StudioEncodings()}
    var last by remember{mutableStateOf(device.last())}
    var cached by remember{mutableStateOf(false)}
    val embedded=remember{runCatching{c.assets.list("studio_weights")?.contains("vision.onnx")==true}.getOrDefault(false)}
    var installed by remember{mutableStateOf(pack.ready())}
    val tops=items.filter{it.category==ClothingCategory.TOP || it.category==ClothingCategory.OUTERWEAR}
    var garmentId by remember(tops){mutableStateOf(tops.firstOrNull()?.id)}
    val garment=tops.firstOrNull{it.id==garmentId}
    var style by remember(garmentId){mutableIntStateOf(-1)}
    var running by remember{mutableStateOf(false)}
    var percent by remember{mutableIntStateOf(0)}
    var status by remember{mutableStateOf("")}
    val cancel=remember{AtomicBoolean()}
    val checkpoint=remember{File(c.cacheDir,"studio27.state")}
    var hasState by remember{mutableStateOf(checkpoint.exists())}
    val mem=remember{c.memoryInfo()}
    val cores=Runtime.getRuntime().availableProcessors()
    val supported=android.os.Process.is64Bit() && mem.totalMem shr 20 >= 7000 && Runtime.getRuntime().maxMemory()>=192L*1024*1024
    DisposableEffect(running){
        val awake=running
        val previous=view.keepScreenOn
        if(running)view.keepScreenOn=true
        onDispose{if(awake)view.keepScreenOn=previous}
    }
    fun start(uri:Uri?=null,install:Boolean=false){
        if(busy||running)return
        val pose=active
        val piece=garment
        val chosen=style
        running=true;working(true);cancel.set(false);percent=0;status="Preparing offline studio…"
        scope.launch{
            try{
                val started=SystemClock.elapsedRealtime()
                var reused=false
                val image=withContext(Dispatchers.Default){
                    val task=coroutineContext
                    fun checkStop(){
                        task.ensureActive()
                        if(cancel.get())throw CancellationException("Stopped")
                    }
                    studioLock.withLock{
                        checkStop()
                        if(!pack.ready()){
                            fun unpack(stream:java.io.InputStream?){
                                pack.install(stream,{c.assets.open("studio_weights/"+it)}){p->
                                    checkStop();status="Verifying offline models · $p%";percent=p
                                }
                            }
                            if(uri!=null)checkNotNull(c.contentResolver.openInputStream(uri)).use{unpack(it)}
                            else unpack(null)
                        }
                        if(install)return@withLock null
                        check(pose!=null && piece!=null){"Select a portrait and one top first."}
                        val key=repeat.key(pose,File(piece.filePath),chosen,piece.category.name,piece.displayTitle)
                        fun cacheSlots():Int{
                            val runtime=Runtime.getRuntime()
                            val headroom=runtime.maxMemory()-runtime.totalMemory()+runtime.freeMemory()
                            val memory=c.memoryInfo()
                            return if(memory.lowMemory)0 else StudioRepeat.slots(runtime.maxMemory() shr 20,headroom shr 20,memory.availMem shr 20)
                        }
                        repeat.trim(cacheSlots())
                        val previous=repeat.find(key)
                        if(previous!=null){
                            val photo=StudioPhoto(c,pose,piece,chosen)
                            photo.prepareMask()
                            checkStop()
                            reused=true
                            return@withLock photo.finish(previous)
                        }
                        val info=c.memoryInfo()
                        check(!info.lowMemory && info.availMem shr 20>=5200){"Close other apps to make 5.2 GB of memory available."}
                        val profile=StudioPlan.choose(cores,info.totalMem shr 20,info.availMem shr 20,fastCount(cores))
                        val power=c.getSystemService(PowerManager::class.java)
                        var startN=-1
                        var began=0L
                        fun update(text:String,n:Int){
                            checkStop()
                            while(Build.VERSION.SDK_INT>=29 && power.currentThermalStatus>=PowerManager.THERMAL_STATUS_SEVERE){
                                status="Cooling down · generation will resume automatically"
                                Thread.sleep(2500);checkStop()
                            }
                            val live=c.memoryInfo()
                            check(!live.lowMemory && live.availMem>live.threshold){"Android is low on memory. Close other apps before trying again."}
                            percent=n*100/168
                            if(startN<0 && text.startsWith("Reading fabric")){startN=n;began=SystemClock.elapsedRealtime()}
                            val eta=if(startN>=0 && n-startN>=6 && n<168){
                                val remaining=(SystemClock.elapsedRealtime()-began)*(168-n)/(n-startN)/60000
                                " · about "+maxOf(1L,remaining)+" min left"
                            }else ""
                            status=text+" · "+device.backend(profile)+" · "+profile.threads+" threads"+eta
                        }
                        update("Locating shoulders and wrists",0)
                        val input=StudioPhoto(c,pose,piece,chosen)
                        val tuning=device.tuning(profile){label->checkStop();status=label;startN=-1}
                        val engine=StudioEngine(pack.directory,{c.assets.open("vton/"+it).use{f->f.readBytes()}},profile,tuning,encodings,::update)
                        val resumed=checkpoint.isFile
                        val shots=engine.generate(input.prepare(),input.product,input.thumb,input.prompt,checkpoint=checkpoint)
                        update("Comparing three fittings",168)
                        val match=engine.similarity(input.thumb,shots.map{input.torso(it)})
                        checkStop()
                        val selected=shots[input.choose(shots,match)]
                        input.finish(selected).also{
                            checkpoint.delete()
                            repeat.remember(key,selected,cacheSlots())
                            cached=true
                            if(!resumed)last=device.record((SystemClock.elapsedRealtime()-started)/1000,profile)
                        }
                    }
                }
                val duration=StudioDevice.duration((SystemClock.elapsedRealtime()-started)/1000)
                status=when{
                    image==null->"Offline models verified and ready."
                    reused->"Reused the identical fitting on this phone · "+duration
                    else->"Generated on this phone · "+duration
                }
                if(image!=null)ready(image)
            }catch(e:CancellationException){
                status="Stopped. No portrait was saved."
                if(!isActive)throw e
            }catch(e:java.io.IOException){status="Could not read the files. Check storage and access."}
            catch(e:OutOfMemoryError){status="Memory exhausted. Use the lighter offline preview below."}
            catch(e:IllegalStateException){status=e.message?:"Could not prepare this portrait."}
            catch(e:LinkageError){status="The AI runtime is unavailable on this device."}
            catch(e:Exception){status="Generation failed on this device. Try a clear front-facing photo or use the lighter preview."}
            finally{hasState=checkpoint.exists();installed=pack.ready();running=false;working(false)}
        }
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){if(it!=null)start(it,true)}
    HorizontalDivider()
    Label("Studio   /   Offline AI")
    Text("Accelerated Studio",style=MaterialTheme.typography.titleLarge)
    Text("5.13 · Build 29 · Try-on runs on this phone",style=MaterialTheme.typography.bodySmall)
    Text(device.chip+" · "+cores+" cores · "+(mem.totalMem shr 20)+" MiB RAM",style=MaterialTheme.typography.bodyMedium)
    Text("One top or jacket · 3 fittings · 28 steps each. Keep this screen open. The first fitting may test hardware acceleration. Rendering can still take hours. Each completed step is saved privately until finished.",style=MaterialTheme.typography.bodySmall)
    if(last.isNotBlank())Text(last,style=MaterialTheme.typography.bodySmall)
    if(!supported)Text("Requires a 64-bit device, about 8 GB RAM and a 192 MB app heap. The lighter offline preview is available below.",style=MaterialTheme.typography.bodySmall)
    else if(!installed){
        Text("One-time setup uses about 1.63 GB of private storage. Keep 2 GB free for setup.",style=MaterialTheme.typography.bodySmall)
        Button({if(embedded)start(install=true) else picker.launch(arrayOf("*/*"))},Modifier.fillMaxWidth(),enabled=!busy){
            Text(if(embedded)"Set up offline AI" else "Import Mobile-VTON-Accelerated29.zip")
        }
    }else if(garment==null)Text("Choose a top or jacket on Home or Studio.")
    else{
        if(tops.size>1)Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            tops.forEach{item->FilterChip(item==garment,{garmentId=item.id},{Text(item.displayTitle)},enabled=!busy)}
        }
        Text(garment.displayTitle+" · only this piece will change",style=MaterialTheme.typography.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            listOf("Auto","T-shirt","Shirt","Jacket","Polo").forEachIndexed{i,title->
                FilterChip(style==i-1,{style=i-1},{Text(title)},enabled=!busy)
            }
        }
        Button({start()},Modifier.fillMaxWidth().testTag("studio_generate"),enabled=!busy && active!=null && !garment.inLaundry){
            Text("Generate offline")
        }
    }
    if(hasState && !busy){
        Text("An interrupted fitting is cached on this phone. Generate with the same pose, garment and style to resume.",style=MaterialTheme.typography.bodySmall)
        TextButton({checkpoint.delete();encodings.clear();hasState=checkpoint.exists()}){Text("Discard progress")}
    }
    if((cached || hasState) && !busy)TextButton({repeat.clear();encodings.clear();cached=false;status="Fittings cleared from memory."}){Text("Clear fittings from memory")}
    if(installed && !busy && last.isNotBlank())TextButton({device.reset();last="";repeat.clear();encodings.clear();cached=false;status="Performance profile reset."}){Text("Reset performance profile")}
    if(running){
        LinearProgressIndicator(progress={percent/100f},modifier=Modifier.fillMaxWidth())
        TextButton({cancel.set(true);status="Stopping after the current operation…"}){Text("Stop")}
    }
    if(status.isNotBlank())Text(status,style=MaterialTheme.typography.bodySmall)
    Text("Mobile-VTON · Wan et al. · CC BY-NC-SA 4.0 · noncommercial use",style=MaterialTheme.typography.labelSmall)
    HorizontalDivider()
}




