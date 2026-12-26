package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import com.example.camera.*
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

internal data class Cut51(val width:Float=1f,val hem:Float=1f,val sleeves:Float=1f,val view:String="Front",val tuck:Boolean=false,val enhanced:Boolean=true,val open:Boolean=false,val roll:Boolean=false,val rise:Float=0f,val shift:Float=0f,val longTop:Boolean=false,val shoulder:Float=1f,val waist:Float=1f,val taper:Float=1f,
    val opening:Float=.25f,val folds:Float=1f,val cover:Boolean=true,val fabric:String="Auto",val angle:Float=0f)

internal object OfflineFit {
    private fun box(pixels:IntArray,w:Int,h:Int):Rect{
        val bounds=Rect()
        for(i in pixels.indices)if(Color.alpha(pixels[i])>130)bounds.union(i%w,i/w,i%w+1,i/w+1)
        require(bounds.width()>12 && bounds.height()>12 && bounds.bottom<=h)
        return bounds
    }
    internal fun body(mask:FloatArray,w:Int,h:Int):Rect{
        val b=Rect()
        for(i in mask.indices)if(mask[i]>.65f)b.union(i%320,i/320,i%320+1,i/320+1)
        check(b.height()>130 && b.width()>25){"Choose a clear standing full-body photo against a plain background."}
        return Rect(b.left*w/320,b.top*h/320,b.right*w/320,b.bottom*h/320)
    }
    // Use contiguous centre runs so arms separated from the waist do not count as torso.
    private fun torso(mask:FloatArray,b:Rect,w:Int,h:Int):Float {
        val center=(b.exactCenterX()*320/w).roundToInt().coerceIn(0,319)
        val widths=(34..48).mapNotNull{percent->
            val row=((b.top+b.height()*percent/100)*320/h).coerceIn(0,319)*320
            if(mask[row+center]<.55f)return@mapNotNull null
            var l=center
            var r=center
            while(l>0 && mask[row+l-1]>.55f)l--
            while(r<319 && mask[row+r+1]>.55f)r++
            (r-l+1)*w/320f
        }.sorted()
        return (widths.getOrNull(widths.size/2)?:b.height()*.22f).coerceIn(b.height()*.17f,b.height()*.29f)
    }
    private fun Bitmap.array()=IntArray(width*height).also{getPixels(it,0,width,0,0,width,height)}

    /** Front-view projection, with a separately stretchable sleeve band on each side.
     * The original photo is never edited. Pixels outside the matte stay untouched. */
    internal fun project(out:IntArray,base:IntArray,w:Int,h:Int,body:Rect,
                         cloth:Bitmap,type:ClothingCategory,cut:Cut51,torsoWidth:Float?=null,pose:Pose55?=null){
        val src=cloth.array()
        val stride=cloth.width
        val b=box(src,stride,cloth.height)
        val H=body.height().toFloat()
        val center=body.exactCenterX()
        val arms=type==ClothingCategory.TOP || type==ClothingCategory.OUTERWEAR || type==ClothingCategory.DRESS
        val top=when(type){
            ClothingCategory.BOTTOM->.453f
            ClothingCategory.SHOES->.927f
            ClothingCategory.ACCESSORY->.425f
            else->.178f
        }
        val length=when(type){
            ClothingCategory.TOP->.35f
            ClothingCategory.OUTERWEAR->.41f
            ClothingCategory.DRESS->.685f
            ClothingCategory.BOTTOM->.49f
            ClothingCategory.SHOES->.08f
            ClothingCategory.ACCESSORY->.14f
        }
        val simple=type==ClothingCategory.SHOES || type==ClothingCategory.ACCESSORY
        val height=length*H*cut.hem*(if(cut.longTop && type==ClothingCategory.TOP)1.43f else 1f)
        val y0=when{
            pose==null || simple ->body.top+top*H
            arms -> (pose.y-.054f*H).coerceIn(body.top+.15f*H,body.top+.184f*H)
            else ->pose.waist-.055f*H
        }+H*cut.rise
        val x0=H*cut.shift+(if(pose==null || simple)center else if(arms)pose.x else pose.hips)+if(type==ClothingCategory.ACCESSORY).16f*H else 0f
        val projected=if(arms && torsoWidth!=null){
            val rows=(48..68 step 2).map {percent->
                val y=b.top+b.height()*percent/100
                (b.left until b.right).count{Color.alpha(src[y*stride+it])>128}
            }.sorted()
            val ratio=rows[rows.size/2].toFloat()/b.width()
            (torsoWidth*1.04f/ratio.coerceIn(.50f,.94f)).coerceIn(.255f*H,.465f*H)
        }else null
        val width=projected?.times(cut.width) ?: (when(type){
            ClothingCategory.SHOES->.285f*cut.width
            ClothingCategory.ACCESSORY->.135f*cut.width
            ClothingCategory.BOTTOM->.27f*cut.width
            else->(length*b.width()/b.height()).coerceIn(.29f,.49f)*cut.width
        }*H)
        val half=width*.5f*(if(arms && pose!=null && cut.view!="Side") .96f else 1f)*(if(cut.view=="Side" && !simple).73f else 1f)
        val extra=if(arms || type==ClothingCategory.BOTTOM).15f*H else .05f*H
        val x1=max(0,(x0-half-extra).toInt())
        val x2=min(w,(x0+half+extra).roundToInt())
        val endY=min(h,(y0+height*max(1f,if(arms)cut.sleeves*1.23f else 1f)+abs(cut.angle)*half*.02f).roundToInt())
        val y1=max(0,(y0-extra*.5f).roundToInt())
        val pants=type==ClothingCategory.BOTTOM
        val split=pants && (65..90 step 5).count{q->
            Color.alpha(src[(b.top+q*b.height()/100)*stride+b.centerX()])<100
        }>=3
        val legPose=if(split && cut.enhanced && cut.view!="Side")pose?.limbs?.takeIf{it.size==8 && it.drop(2).all{p->p.x.isFinite()}} else null
        val clothName=cut.fabric.lowercase()
        val stiff="denim" in clothName || "leather" in clothName || "wool" in clothName
        val sheen="silk" in clothName || "satin" in clothName || "leather" in clothName
        val strength=cut.folds*(if(stiff).57f else if("linen" in clothName)1.35f else 1f)
        val tilt=tan(cut.angle*PI.toFloat()/180f)
        val samples=(y1 until min(h,(y0+height).toInt()) step 5).flatMap{y->
            (max(0,(x0-half*.46f).toInt()) until min(w,(x0+half*.46f).toInt()) step 5).map{x->
                light(base[y*w+x])
            }
        }
        val mean=if(samples.isEmpty())128f else samples.average().toFloat()
        for(y in y1 until endY)for(x in x1 until x2){
            val depth=((y-y0)/height).coerceIn(0f,1f)
            val legShift=if(legPose!=null && depth>.13f){
                val index=if(x<x0)0 else 1
                val hip=legPose[2+index]
                val knee=legPose[4+index]
                val ankle=legPose[6+index]
                val start=if(y<knee.y)hip else knee
                val end=if(y<knee.y)knee else ankle
                val target=start.x+(end.x-start.x)*((y-start.y)/max(1f,end.y-start.y)).coerceIn(0f,1f)
                val legCenter=pose!!.hips+half*(if(index==0)-.5f else .5f)
                (target-legCenter).coerceIn(-.095f*H,.095f*H)*((depth-.13f)*3f).coerceIn(0f,1f)
            }else 0f
            val offset=if(arms && pose!=null){
                val elbow=if(x<x0)pose.left else pose.right
                val wrist=pose.wrists.getOrNull(if(x<x0)0 else 1)?.takeIf{it.x.isFinite()}
                val reach=if(wrist==null)elbow else elbow+((wrist.x-x0)-elbow-sign(x-x0)*pose.span*.5f).coerceIn(-H*.08f,H*.08f)*((depth-.38f)*2.2f).coerceIn(0f,1f)
                val side=((abs(x-x0)/half-.45f)*2).coerceIn(0f,1f)
                (pose.hips-x0)*depth*(1-side)+reach*side*min(.55f,depth*1.15f)
            }else 0f
            val waistShape=if(cut.enhanced && pose!=null && arms && type!=ClothingCategory.DRESS)
                (1f-.047f*sin(depth*3.14159f)*min(depth*2,1f)) else 1f
            val contour=when{
                arms->1+(cut.shoulder-1)*(1-depth*3).coerceIn(0f,1f)+(cut.waist-1)*(1-abs(depth-.74f)*2.7f).coerceIn(0f,1f)
                pants->1+(cut.waist-1)*(1-depth*4).coerceIn(0f,1f)
                else->1f
            }
            val rawU=(x+.5f-x0-offset-legShift+(y-y0-height*.5f)*tilt)/(half*waistShape*contour)
            val axis=if(split).5f*sign(rawU) else 0f
            val u=if(pants)axis+(rawU-axis)/(1+(cut.taper-1)*depth*depth) else rawU
            val band=if(arms)((abs(u)-.48f)/.33f).coerceIn(0f,1f) else 0f
            val armpit=if(cut.enhanced && pose!=null && arms)((.72f-depth)*3.8f).coerceIn(0f,1f) else 1f
            val ease=band*band*(3-2*band)*(if(abs(u)>.72f)1f else armpit)
            val drape=if(projected!=null && type!=ClothingCategory.DRESS){
                val wrist=pose?.wrists?.getOrNull(if(u<0)0 else 1)?.y?.takeIf{it.isFinite()}
                val cuff=wrist?:pose?.waist
                if(cuff!=null && cut.enhanced)((cuff-y0)/height).coerceIn(.78f,1.23f) else 1.23f
            } else 1f
            val v=(y+.5f-y0-tilt*(x-x0)-(if(arms && pose!=null)pose.slope*u*half*(1-depth) else 0f))/(height*(1+(cut.sleeves*drape*(if(cut.roll).68f else 1f)-1)*ease))
            if(v !in 0f..1f || abs(u)>1f)continue
            val k=y*w+x
            if(type==ClothingCategory.OUTERWEAR && cut.open && abs(u)<cut.opening*(.42f+.88f*(1f-v)*(1f-v)))continue
            if(cut.tuck && type==ClothingCategory.TOP && y>body.top+.475f*H && ease<.5f)continue
            if(pose!=null && !simple && pose.wrists.any{pt->
                val dx=x-pt.x
                val dy=y-pt.y-.022f*H
                dx*dx+dy*dy*.48f<H*H*.00086f
            }){out[k]=base[k];continue}
            val previous=base[k]
            val edge=if(cut.enhanced && pose!=null && arms)((abs(u)-.35f)*2.4f).coerceIn(0f,1f) else 0f
            val low=if(edge>0f)light(base[y*w+(x0+u*half*.45f).toInt().coerceIn(0,w-1)]) else 0
            val shade=(((light(previous)*(1-edge)+low*edge)-mean)/(mean+45f)).coerceIn(-.5f,.5f)
            val sx=(b.left+(.5f+u*.5f+shade*.009f)*b.width()).toInt().coerceIn(b.left,b.right-1)
            val sy=(b.top+(v+shade*.006f)*b.height()).toInt().coerceIn(b.top,b.bottom-1)
            val ridge=if(cut.enhanced && !simple)sin(13f*u+2.8f*v)*v*.0065f else 0f
            val tex=if(!cut.enhanced)src[sy*stride+sx] else fabric512(src,stride,
                b.left+(.5f+u*.5f+shade*.009f+ridge)*b.width(),b.top+(v+shade*.006f+ridge*.4f)*b.height())
            if(Color.alpha(tex)<10)continue
            val alpha=if(cut.enhanced && pose!=null && out[k]!=base[k] && Color.alpha(tex)<238)0f else Color.alpha(tex)/255f
            val fold=if(simple)0f else strength*(.025f+.085f*(cut.width-1f))*sin(u*(if(stiff)14f else 22f)+v*4f)*v
            val glint=if(sheen && !simple).12f*max(0f,sin(16f*u+3f*v)).let{it*it*it*it} else 0f
            val seam=if(cut.open && type==ClothingCategory.OUTERWEAR && abs(u)<.035f+cut.opening*(.42f+.88f*(1-v)*(1-v)))-.13f else 0f
            val edgeShadow=if(cut.enhanced && arms && pose!=null && ease<.2f)
                -.08f*exp(-((v-.975f)*95f).let{it*it}) else 0f
            val gain=1f+.46f*shade-.1f*u*u+fold+seam+ridge*3.5f+edgeShadow+glint
            fun channel(a:Int,b:Int)=(a*(1-alpha)+b*gain*alpha).roundToInt().coerceIn(0,255)
            out[k]=Color.rgb(channel(Color.red(out[k]),Color.red(tex)),channel(Color.green(out[k]),Color.green(tex)),channel(Color.blue(out[k]),Color.blue(tex)))
        }
    }
    private fun light(p:Int)=(Color.red(p)*3+Color.green(p)*6+Color.blue(p))/10
    private fun significant(type:ClothingCategory,items:List<CapturedGarmentPhoto>)=
        type!=ClothingCategory.OUTERWEAR || items.none{it.category==ClothingCategory.TOP || it.category==ClothingCategory.DRESS}
    private val queue=kotlinx.coroutines.sync.Mutex()
    suspend fun render(c:Context,pose:File,items:List<CapturedGarmentPhoto>,cut:Cut51,adjustments:Map<String,Cut51> = emptyMap()):Bitmap=withContext(Dispatchers.Default){
        queue.lock()
        try{fit(c,pose,items,cut,adjustments)}finally{queue.unlock()}
    }
    private suspend fun fit(c:Context,pose:File,items:List<CapturedGarmentPhoto>,cut:Cut51,adjustments:Map<String,Cut51> = emptyMap()):Bitmap=withContext(Dispatchers.Default){
        require(items.size in 1..6 && items.none{it.inLaundry})
        val raw=checkNotNull(LocalCutout.decode(pose)){"Cannot read this portrait."}
        val scale=min(1f,(if(cut.enhanced)1440f else 896f)/max(raw.width,raw.height))
        val person=Bitmap.createScaledBitmap(raw,max(1,(raw.width*scale).roundToInt()),max(1,(raw.height*scale).roundToInt()),true)
        if(raw!==person)raw.recycle()
        val w=person.width
        val h=person.height
        val bounds:Rect
        val original:IntArray
        val chest:Float
        val landmarks:Pose55?
        val signature:SignatureFit?
        try {
            val mask=FitMasks.mask(c,pose,person)
            bounds=body(mask,w,h)
            landmarks=try{Pose55.detect(c,person,bounds)}catch(e:Exception){null}
            val measured=torso(mask,bounds,w,h)
            chest=if(landmarks!=null && landmarks.span>bounds.height()*.11f)(measured*.7f+landmarks.span*.3f).coerceIn(measured*.94f,measured*1.05f) else measured
            original=person.array()
            val labels=if(!cut.enhanced)null else try{Adaptive.fitLabels(c,person,pose)}catch(e:CancellationException){throw e}catch(e:Exception){null}
            signature=if(cut.enhanced)SignatureFit(original,w,h,bounds,mask,labels,landmarks)else null
        }finally{person.recycle()}
        val out=original.copyOf()
        val order=if(cut.tuck)listOf(ClothingCategory.SHOES,ClothingCategory.TOP,ClothingCategory.BOTTOM,ClothingCategory.DRESS,ClothingCategory.OUTERWEAR,ClothingCategory.ACCESSORY) else listOf(ClothingCategory.SHOES,ClothingCategory.BOTTOM,ClothingCategory.TOP,ClothingCategory.DRESS,ClothingCategory.OUTERWEAR,ClothingCategory.ACCESSORY)
        for(piece in items.sortedBy{order.indexOf(it.category)}){
            ensureActive()
            val src=checkNotNull(LocalCutout.decode(File(piece.filePath))){"Missing garment photo."}
            val patch=try{
                checkNotNull(LocalCutout.render(src,piece.category,FitMasks.mask(c,File(piece.filePath),src),manual=true,transparent=true)?.first){"Could not separate ${piece.displayTitle}. Try a clean scan."}
            }finally{src.recycle()}
            val spec=adjustments[piece.id]?:cut
            val fitted=if(spec.fabric=="Auto")spec.copy(fabric=piece.fabric) else spec
            try{if(significant(piece.category,items))signature?.cover(out,patch,piece.category,fitted);project(out,original,w,h,bounds,patch,piece.category,fitted,chest,landmarks)}finally{patch.recycle()}
        }
        signature?.finish(out)
        Bitmap.createBitmap(out,w,h,Bitmap.Config.ARGB_8888)
    }
}

@Composable
internal fun OfflineControl(active:File?,items:List<CapturedGarmentPhoto>,style:String,busy:Boolean,
                            working:(Boolean)->Unit,note:(String)->Unit,ready:(Bitmap,Cut51?)->Unit){
    val c=LocalContext.current.applicationContext
    val scope=rememberCoroutineScope()
    var hem by remember{mutableFloatStateOf(1f)}
    var sleeve by remember{mutableFloatStateOf(1f)}
    var width by remember(style){mutableFloatStateOf(when(style){"Oversized"->1.22f;"Relaxed"->1.12f;"Tailored"->.94f;else->1f})}
    val hw=remember(busy){resources40(c)}
    val chip=remember { (if(android.os.Build.VERSION.SDK_INT>=31) android.os.Build.SOC_MODEL else android.os.Build.HARDWARE).ifBlank{"Android"} }
    var enhanced by remember{mutableStateOf(hw.available>=850 && hw.heap>=192 && !hw.hot && !hw.low)}
    var jacket by remember{mutableStateOf(false)}
    var roll by remember{mutableStateOf(false)}
    var longTop by remember{mutableStateOf(false)}
    var shift by remember{mutableFloatStateOf(0f)}
    var rise by remember{mutableFloatStateOf(0f)}
    var tuck by remember{mutableStateOf(false)}
    var edit by remember{mutableStateOf(false)}
    Label("01   /   Render on device")
    val eligible=items.isNotEmpty() && items.all { it.category in listOf(ClothingCategory.TOP,ClothingCategory.OUTERWEAR,ClothingCategory.BOTTOM,ClothingCategory.DRESS) } &&
        items.count{it.category!=ClothingCategory.BOTTOM}<=1 && items.count{it.category==ClothingCategory.BOTTOM}<=1
    if(eligible){
        Text("Sample the new colour while keeping your original cut and folds. Use solid colours and a standing pose.",style=MaterialTheme.typography.bodySmall)
        Button({
            val pose=active?:return@Button
            working(true)
            note("Matching fabric to your pose...")
            scope.launch{
                try{ready(PoseFabric.render(c,pose,items),null);note("")}
                catch(e:CancellationException){throw e}
                catch(e:Exception){note("Could not isolate the fabric. Try a clear standing pose or Quick.")}
                catch(e:OutOfMemoryError){note("Low memory. Try Quick.")}
                catch(e:LinkageError){note("Local model unavailable.")}
                finally{working(false)}
            }
        },Modifier.fillMaxWidth().testTag("poseFabric"),enabled=!busy && active!=null && items.none{it.inLaundry} && !hw.hot && !hw.low){
            Text("Colour fit · Offline")
        }
    }
    val prefs=c.privatePrefs
    val detailed=hw.detailed
    val installed=prefs.contains("ms40") && Adaptive.model(c,prefs.getBoolean("full40",false)).isFile
    val tier=if(detailed)"Detail (110 MB + possible 29 MB fallback)" else "Compact (29 MB)"
    Text("$chip / ${hw.cores} cores / ${hw.ram} MiB RAM / Android ${android.os.Build.VERSION.SDK_INT}",style=MaterialTheme.typography.bodySmall)
    if(hw.block==null){
        Text(if(installed) "Offline fabric model ready / ${prefs.getInt("side40",256)} px / ${prefs.getLong("ms40",0)} ms" else "Recommended: $tier. Speed test with Compact fallback if Detail is slow using your pose. Photos stay here.",style=MaterialTheme.typography.bodySmall)
        if(!installed || (detailed && !prefs.getBoolean("full40",false))) TextButton({
            val pose=active?:return@TextButton
            working(true)
            scope.launch{
                try {
                    if(!detailed) Adaptive.setup(c,pose.path,false)
                    else try{Adaptive.setup(c,pose.path,true)}
                    catch(e:CancellationException){throw e}
                    catch(e:IllegalStateException){
                        if(e.message?.contains("too long")!=true)throw e
                        Adaptive.setup(c,pose.path,false)
                    }
                    prefs.edit().putBoolean("fitAuto25",true).apply()
                    enhanced=true
                    note("Ready for offline fittings.")
                } catch(e:CancellationException){throw e}
                catch(e:Exception){note("Setup failed. Check internet, storage and pose. Bundled fitting remains available.")}
                catch(e:OutOfMemoryError){note("Memory is low. Try Quick.")}
                finally{working(false)}
            }
        },enabled=!busy && active!=null){Text("Set up $tier")}
        if(installed){
            Text("Fabric preview keeps the original cut and applies the selected textile. Use Signature to change shape.",style=MaterialTheme.typography.bodySmall)
            OutlinedButton({
                val pose=active?:return@OutlinedButton
                working(true)
                scope.launch{
                    try{check(resources40(c).block==null);ready(Adaptive.render(c,pose.path,items,guard=false),null);note("")}
                    catch(e:CancellationException){throw e}
                    catch(e:Exception){note("Try a matching garment and a clearer full-body photo.")}
                    catch(e:OutOfMemoryError){note("Memory is low. Try Quick.")}
                    finally{working(false)}
                }
            },enabled=!busy && active!=null && items.size in 1..6 && items.none{it.inLaundry}){Text("Preview fabric offline")}
        }
    }else Text("Bundled fitting / ${hw.block}",style=MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        FilterChip(!enhanced,{enhanced=false},{Text("Quick")},enabled=!busy)
        FilterChip(enhanced,{enhanced=true},{Text("Signature")},enabled=!busy)
    }
    Text(if(enhanced)"Shape preview with face, hand and wrist protection" else "Lower resolution for a faster preview",style=MaterialTheme.typography.bodySmall)
    var view by remember{mutableStateOf("Front")}
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        for(v in listOf("Front","Side","Back")) FilterChip(view==v,{view=v},{Text(v)},enabled=!busy)
    }
    Text("Edit individual pieces and restore details after rendering. Use a standing "+view.lowercase()+" photo and matching garment angle. Keep arms apart and wear fitted base layers. This local cutout preview can leave original clothes visible. No key or download.",style=MaterialTheme.typography.bodySmall)
    TextButton({edit=!edit}){Text(if(edit)"Hide adjustments" else "Adjust sleeves, hem and width")}
    if(items.any{it.category==ClothingCategory.TOP} && items.any{it.category==ClothingCategory.BOTTOM}){
        FilterChip(tuck,{tuck=!tuck},{Text(if(tuck)"Tucked shirt" else "Untucked shirt")},enabled=!busy)
    }
    if(edit){
        if(items.any{it.category==ClothingCategory.OUTERWEAR})FilterChip(jacket,{jacket=!jacket},{Text("Open jacket")},enabled=!busy)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            FilterChip(roll,{roll=!roll},{Text("Rolled sleeves")},enabled=!busy)
            FilterChip(longTop,{longTop=!longTop;if(longTop)tuck=false},{Text("Kurta length")},enabled=!busy)
        }
        Text("Horizontal position")
        Slider(shift,{shift=it},valueRange=-.08f.. .08f,enabled=!busy)
        Text("Vertical position")
        Slider(rise,{rise=it},valueRange=-.08f.. .08f,enabled=!busy)
        Text("Sleeve reach · ${(sleeve*100).roundToInt()}%")
        Slider(sleeve,{sleeve=it},valueRange=.60f..1.8f,enabled=!busy)
        Text("Hem length · ${(hem*100).roundToInt()}%")
        Slider(hem,{hem=it},valueRange=.72f..1.24f,enabled=!busy)
        Text("Width · ${(width*100).roundToInt()}%")
        Slider(width,{width=it},valueRange=.8f..1.25f,enabled=!busy)
        TextButton({hem=1f;sleeve=1f;width=1f;shift=0f;rise=0f;roll=false;jacket=false;longTop=false;tuck=false}){Text("Reset dimensions")}
    }
    val haptic=androidx.compose.ui.platform.LocalHapticFeedback.current
    Button({
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        val pose=active?:return@Button
        val actualTuck=tuck && items.any{it.category==ClothingCategory.BOTTOM} && items.any{it.category==ClothingCategory.TOP}
        val cut=Cut51(width,hem,sleeve,view,actualTuck,enhanced,jacket,roll,rise,shift,longTop && !actualTuck)
        working(true);note("Fitting on this phone…")
        scope.launch{
            try{ready(OfflineFit.render(c,pose,items,cut),cut);note("")}
            catch(e:CancellationException){throw e}
            catch(e:IllegalStateException){note(e.message?:"Try another pose.")}
            catch(e:Exception){note("Try a clearer photo with one garment per scan.")}
            catch(e:OutOfMemoryError){note("Low memory. Try fewer pieces.")}
            catch(e:LinkageError){note("Local AI runtime unavailable.")}
            finally{working(false)}
        }
    },Modifier.fillMaxWidth().height(54.dp).testTag("offline51"),enabled=!busy && active!=null && items.size in 1..6 && items.none{it.inLaundry}){
        Text("Try on offline")
    }
}
