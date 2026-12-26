package com.example

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import com.example.camera.*
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

internal data class RestoreLine(val radius:Float,val points:List<Offset>)

internal fun paintOriginal(target:Bitmap,original:Bitmap,strokes:List<RestoreLine>){
    require(target.width==original.width && target.height==original.height)
    val canvas=android.graphics.Canvas(target)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        shader=BitmapShader(original,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP)
        strokeCap=Paint.Cap.ROUND
    }
    for(line in strokes){
        paint.strokeWidth=line.radius*2
        line.points.firstOrNull()?.let{canvas.drawCircle(it.x,it.y,line.radius,paint)}
        for(i in 1 until line.points.size){
            val p=line.points[i-1]
            val q=line.points[i]
            canvas.drawLine(p.x,p.y,q.x,q.y,paint)
        }
    }
}

@Composable internal fun FitEditor(initial:Bitmap,pose:File,pieces:List<CapturedGarmentPhoto>,base:Cut51,close:()->Unit,save:(Bitmap)->Unit){
    val c=LocalContext.current.applicationContext
    val scope=rememberCoroutineScope()
    var rendered by remember{mutableStateOf(initial)}
    var display by remember{mutableStateOf(initial)}
    var source by remember{mutableStateOf<Bitmap?>(null)}
    var selected by remember{mutableIntStateOf(0)}
    var cuts by remember{mutableStateOf(mapOf<String,Cut51>())}
    var applied by remember{mutableStateOf(cuts)}
    var tool by remember{mutableStateOf("Compare")}
    var amount by remember{mutableFloatStateOf(0f)}
    var busy by remember{mutableStateOf(false)}
    var note by remember{mutableStateOf("")}
    var radius by remember{mutableFloatStateOf(.023f)}
    var strokes by remember{mutableStateOf(listOf<RestoreLine>())}
    var saved by remember{mutableStateOf(false)}
    val piece=pieces[selected]
    val spec=cuts[piece.id]?:base
    fun set(next:Cut51){cuts=cuts+(piece.id to next)}
    LaunchedEffect(pose){
        try{
            source=withContext(Dispatchers.IO){
                val raw=checkNotNull(LocalCutout.decode(pose))
                Bitmap.createScaledBitmap(raw,initial.width,initial.height,true).also{if(it!==raw)raw.recycle()}
            }
        }catch(e:Exception){note="Original unavailable for comparison."}
        catch(e:OutOfMemoryError){note="Use Quick mode for a smaller preview."}
    }
    fun retouch(){
        val original=source?:return
        display=if(strokes.isEmpty())rendered else rendered.copy(Bitmap.Config.ARGB_8888,true).also{paintOriginal(it,original,strokes)}
        saved=false
    }
    val lower=piece.category==ClothingCategory.BOTTOM
    val upper=piece.category in listOf(ClothingCategory.TOP,ClothingCategory.DRESS,ClothingCategory.OUTERWEAR)
    val tools=listOf("Compare","Restore","Move X","Move Y","Angle","Length","Width")+
        (if(upper)listOf("Shoulders","Sleeves","Waist") else if(lower)listOf("Waist","Taper") else emptyList())+
        (if(piece.category==ClothingCategory.OUTERWEAR)listOf("Opening") else emptyList())+listOf("Material","Folds","Edges")
    fun reFit(){
        if(busy || cuts==applied)return
        busy=true
        val snapshot=cuts
        scope.launch{
            try{
                rendered=OfflineFit.render(c,pose,pieces,base,snapshot)
                applied=snapshot;display=rendered;saved=false;note=""
                retouch()
            }catch(e:CancellationException){throw e}
            catch(e:Exception){note="Could not render. Reset the piece or try Quick mode."}
            catch(e:OutOfMemoryError){note="Close this preview and try Quick mode."}
            finally{busy=false}
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=12.dp,vertical=6.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            TextButton(close,enabled=!busy){Text("Close")}
            Text("Signature",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
            Button({
                busy=true
                scope.launch{
                    try{withContext(Dispatchers.IO){savePrint(c,display)};saved=true;save(display);note="Saved to gallery"}
                    catch(e:Exception){note="Check free storage and the 60-photo gallery limit."}
                    finally{busy=false}
                }
            },enabled=!busy && !saved && applied==cuts){Text(if(saved)"Saved" else "Save look")}
        }
        val original=source
        Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){
            val live=remember{mutableStateListOf<Offset>()}
            Canvas(Modifier.fillMaxSize().pointerInput(tool,radius,original,busy,selected){
                if(tool!="Restore" || original==null || busy)return@pointerInput
                val scale=min(size.width.toFloat()/original.width,size.height.toFloat()/original.height)
                fun point(p:Offset)=Offset((p.x-size.width*.5f)/scale+original.width*.5f,(p.y-size.height*.5f)/scale+original.height*.5f)
                detectDragGestures(onDragStart={live.clear();live.add(point(it))},onDragCancel={live.clear()},onDragEnd={
                    if(live.isNotEmpty() && strokes.size<150){
                        strokes=strokes+RestoreLine(radius*original.width,live.toList())
                        try{retouch()}catch(e:OutOfMemoryError){strokes=strokes.dropLast(1);note="Not enough memory for retouching."}
                    }
                    live.clear()
                }){event,_->event.consume();live.add(point(event.position))}
            }){
                val scale=min(size.width/display.width,size.height/display.height)
                val left=(size.width-display.width*scale)/2
                val top=(size.height-display.height*scale)/2
                val canvas=drawContext.canvas.nativeCanvas
                val paint=Paint(Paint.FILTER_BITMAP_FLAG)
                canvas.save()
                canvas.translate(left,top);canvas.scale(scale,scale)
                canvas.drawBitmap(display,0f,0f,paint)
                if(original!=null && tool=="Compare" && amount>0){
                    canvas.save()
                    val edge=amount*display.width
                    canvas.clipRect(0f,0f,edge,display.height.toFloat())
                    canvas.drawBitmap(original,0f,0f,paint)
                    canvas.restore()
                    paint.color=android.graphics.Color.WHITE;paint.strokeWidth=2f/scale
                    canvas.drawLine(edge,0f,edge,display.height.toFloat(),paint)
                }
                if(tool=="Restore" && live.isNotEmpty()){
                    paint.color=0x77ffe1a9
                    paint.strokeCap=Paint.Cap.ROUND
                    paint.strokeWidth=2*radius*display.width
                    for(i in 1 until live.size)canvas.drawLine(live[i-1].x,live[i-1].y,live[i].x,live[i].y,paint)
                }
                canvas.restore()
            }
            if(busy)CircularProgressIndicator()
        }
        if(note.isNotBlank())Text(note,style=MaterialTheme.typography.bodySmall)
        if(tool=="Compare"){
            Text("Slide to reveal your original photo",style=MaterialTheme.typography.labelMedium)
            Slider(amount,{amount=it},enabled=original!=null)
        }else if(tool=="Restore"){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text("Brush",style=MaterialTheme.typography.labelMedium)
                Slider(radius,{radius=it},Modifier.weight(1f),valueRange=.005f.. .08f)
                TextButton({strokes=strokes.dropLast(1);retouch()},enabled=strokes.isNotEmpty()&&!busy){Text("Undo")}
                TextButton({strokes=emptyList();retouch()},enabled=!busy){Text("Clear")}
            }
            Text("Drag over the photo to restore the original pixels.",style=MaterialTheme.typography.bodySmall)
        }else if(tool=="Material"){
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("Auto","Cotton","Linen","Silk","Denim","Leather","Wool","Satin").forEach{m->
                    FilterChip(spec.fabric==m,{set(spec.copy(fabric=m));reFit()},{Text(m)},enabled=!busy)
                }
            }
        }else if(tool=="Edges"){
            FilterChip(spec.cover,{set(spec.copy(cover=!spec.cover));reFit()},{Text("Blend exposed original clothing")},enabled=!busy && base.enhanced)
        }else{
            val value=when(tool){
                "Move X"->spec.shift;"Move Y"->spec.rise;"Angle"->spec.angle;"Length"->spec.hem;"Shoulders"->spec.shoulder
                "Sleeves"->spec.sleeves;"Waist"->spec.waist;"Taper"->spec.taper;"Opening"->if(spec.open)spec.opening else 0f
                "Folds"->spec.folds;else->spec.width
            }
            val range=when(tool){
                "Angle"->-16f..16f;"Move X","Move Y"->-.16f.. .16f;"Sleeves"->.5f..1.9f;"Opening"->0f.. .65f
                "Folds"->0f..2f;else->.68f..1.34f
            }
            Text(tool+"   ·   "+if(tool=="Angle")"%.1f°".format(value) else "${(value*100).roundToInt()}%",style=MaterialTheme.typography.labelMedium)
            Slider(value,{v->set(when(tool){
                "Move X"->spec.copy(shift=v);"Move Y"->spec.copy(rise=v);"Angle"->spec.copy(angle=v);"Length"->spec.copy(hem=v)
                "Shoulders"->spec.copy(shoulder=v);"Sleeves"->spec.copy(sleeves=v);"Waist"->spec.copy(waist=v);"Taper"->spec.copy(taper=v)
                "Opening"->spec.copy(open=v>.01f,opening=v);"Folds"->spec.copy(folds=v);else->spec.copy(width=v)
            })},valueRange=range,enabled=!busy,onValueChangeFinished={reFit()})
        }
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            tools.forEach{t->FilterChip(tool==t,{tool=t;note=""},{Text(t)},enabled=!busy)}
        }
        Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            TextButton({cuts=cuts-piece.id;reFit()},enabled=!busy && cuts.containsKey(piece.id)){Text("Reset piece")}
            pieces.forEachIndexed{i,p->FilterChip(i==selected,{selected=i;tool="Width"},{Text(p.displayTitle.take(22))},enabled=!busy)}
        }
    }
}
