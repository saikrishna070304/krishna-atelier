package com.example

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import com.example.camera.*
import com.example.stylist.*
import kotlinx.coroutines.*
import org.json.*
import java.io.File
import kotlin.math.abs

internal fun renderBoard(bg:Bitmap,layers:List<Layer>,width:Int=2400):Bitmap {
    val result=Bitmap.createBitmap(width,width*4/3,Bitmap.Config.ARGB_8888)
    drawMirror(AndroidCanvas(result),bg,layers,width.toFloat(),result.height.toFloat())
    return result
}

@Composable
internal fun BoardScreen(items:List<CapturedGarmentPhoto>, startOnForm:Boolean=false, close:()->Unit) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val form=remember { Fit.read(ctx) }
    val layers=remember { mutableStateListOf<Layer>() }
    var mannequin by rememberSaveable { mutableStateOf(startOnForm) }
    var active by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    val layout=ctx.getSharedPreferences("outfit_canvas",0)
    val key="board-$mannequin-"+(if(mannequin) form.encode().hashCode() else 0)+"-"+StyleMemory.key(items.map { it.id })
    val bg=remember(mannequin) { if(mannequin) form.figure() else Bitmap.createBitmap(3,4,Bitmap.Config.ARGB_8888).apply { eraseColor(0xfff7f3eb.toInt()) } }
    val undo=remember { mutableStateListOf<List<Layer>>() }
    fun snapshot() {
        if(undo.size>24) undo.removeAt(0)
        undo.add(layers.toList())
    }
    fun save() {
        if(layers.isEmpty()) return
        val arr=JSONArray()
        for(l in layers) arr.put(JSONObject().put("id",l.piece.id).put("x",l.x).put("y",l.y)
            .put("height",l.height).put("width",l.widthFactor).put("angle",l.tilt))
        layout.edit().putString(key,arr.toString()).apply()
    }
    fun reset(saved:Boolean) {
        val order=listOf(ClothingCategory.BOTTOM,ClothingCategory.SHOES,ClothingCategory.TOP,ClothingCategory.DRESS,ClothingCategory.OUTERWEAR,ClothingCategory.ACCESSORY)
        val originals=layers.sortedBy { order.indexOf(it.piece.category) }
        val defaults=originals.mapIndexed { i,l -> arrange(l.piece,l.image,i,originals.size,form,mannequin) }
        val a=JSONArray(if(saved) layout.getString(key,"[]")!! else "[]")
        val restored=(0 until a.length()).mapNotNull { i ->
            val obj=a.getJSONObject(i)
            defaults.find { it.piece.id==obj.optString("id") }?.copy(x=obj.getDouble("x").toFloat(),
                y=obj.getDouble("y").toFloat(),height=obj.getDouble("height").toFloat(),
                widthFactor=obj.getDouble("width").toFloat(),tilt=obj.getDouble("angle").toFloat())
        }
        layers.clear()
        layers.addAll(if(restored.size==defaults.size) restored else defaults)
        active=0
    }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if(uri!=null && layers.isNotEmpty()) {
            val frozen=layers.toList()
            busy=true
            scope.launch {
                note=try {
                    withContext(Dispatchers.IO) {
                        val out=renderBoard(bg,frozen)
                        try { checkNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).use { check(out.compress(Bitmap.CompressFormat.PNG,100,it)) } }
                        finally { out.recycle() }
                    }
                    "Saved 2400 × 3200 PNG"
                } catch (_:Exception) { "Could not write the image." }
                busy=false
            }
        }
    }
    BackHandler { if(!busy) {save();close()} }
    LaunchedEffect(Unit) {
        try {
            val prepared=withContext(Dispatchers.Default) { items.map { p ->
                ensureActive()
                val src=checkNotNull(LocalCutout.decode(File(p.filePath)))
                val clear=runCatching { LocalCutout.render(src,p.category,LocalCutout.predict(ctx,src),
                    manual=true,transparent=true)?.first }.getOrNull()
                val img=clear ?: src
                if(img!==src) src.recycle()
                val side=minOf(900,maxOf(img.width,img.height))
                val tile=Bitmap.createScaledBitmap(img,(side.toFloat()*img.width/maxOf(img.width,img.height)).toInt().coerceAtLeast(1),(side.toFloat()*img.height/maxOf(img.width,img.height)).toInt().coerceAtLeast(1),true)
                if(tile!==img) img.recycle()
                Layer(p,tile,.5f,.35f)
            } }
            layers.addAll(prepared)
            reset(true)
        } catch (_:Exception) { note="One of these photos is unavailable." }
    }
    LaunchedEffect(mannequin) { if(layers.isNotEmpty()) {undo.clear();reset(true)} }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("Outfit canvas",Modifier.weight(1f),style=MaterialTheme.typography.headlineMedium)
            TextButton({save();close()},enabled=!busy) { Text("Done") }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Flat lay",Modifier.weight(1f))
            TextButton({ if(undo.isNotEmpty()) { active=0;layers.clear();layers.addAll(undo.removeAt(undo.lastIndex));save() } },
                enabled=undo.isNotEmpty()&&!busy) { Text("Undo") }
        }
        Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
            if(layers.isNotEmpty()) Canvas(Modifier.aspectRatio(.75f).clip(RoundedCornerShape(18.dp)).testTag("canvas_art")
                .pointerInput(mannequin,busy) {
                    if(busy) return@pointerInput
                    awaitEachGesture {
                        val down=awaitFirstDown()
                        val x=down.position.x/size.width
                        val y=down.position.y/size.height
                        val hit=layers.indexOfLast { l ->
                            abs(x-l.x) < l.height*l.widthFactor*.66f*l.image.width/l.image.height && abs(y-l.y)<l.height*.5f
                        }
                        if(hit>=0 && layers.none { it===layers[active] && abs(x-it.x)<.08f && abs(y-it.y)<.08f }) active=hit
                        snapshot()
                        do {
                            val event=awaitPointerEvent()
                            val pan=event.calculatePan()
                            val l=layers[active]
                            layers[active]=l.copy(x=(l.x+pan.x/size.width).coerceIn(0f,1f),
                                y=(l.y+pan.y/size.height).coerceIn(0f,1f),
                                height=(l.height*event.calculateZoom()).coerceIn(.045f,1.5f),tilt=l.tilt+event.calculateRotation())
                            event.changes.forEach { it.consume() }
                        } while(event.changes.any { it.pressed })
                        save()
                    }
                }) { drawMirror(drawContext.canvas.nativeCanvas,bg,layers,size.width,size.height) }
            else if(note.isEmpty()) CircularProgressIndicator()
        }
        Text(note.ifBlank { "Drag a piece, pinch to resize or twist to rotate." },style=MaterialTheme.typography.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            layers.forEachIndexed { i,l -> FilterChip(i==active,{active=i},{Text(l.piece.displayTitle)}) }
        }
        if(layers.isNotEmpty()) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Width",Modifier.width(74.dp))
                Slider(layers[active].widthFactor,{ layers[active]=layers[active].copy(widthFactor=it) },valueRange=.35f..2.5f,onValueChangeFinished={save()})
            }
            Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.horizontalScroll(rememberScrollState())) {
                TextButton({snapshot();layers.add(layers.removeAt(active));active=layers.lastIndex;save()}) { Text("To front") }
                TextButton({snapshot();reset(false);save()}) { Text("Reset") }
                Button({save();export.launch("Atelier-${System.currentTimeMillis()}.png")},enabled=!busy) { Text(if(busy) "Saving…" else "Export PNG") }
            }
        }
    }
}
