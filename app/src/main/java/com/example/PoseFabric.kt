package com.example

import android.content.Context
import android.graphics.*
import com.example.camera.*
import java.io.File
import kotlin.math.*
import kotlinx.coroutines.*

/** Geometry for a single standing person. Coordinates are in this photo's pixel space. */
internal class PortraitGuard(val pose: Pose55, val height: Float) {
    private val head=pose.nose
    private val radius=max(1f,height*.034f)
    fun protected(x:Int,y:Int):Boolean {
        if(head!=null){
            val dx=(x-head.x)/(height*.078f)
            val dy=(y-head.y)/(height*.081f)
            if(dx*dx+dy*dy<1f || (y<head.y && abs(dx)<1.22f))return true
        }
        for(i in pose.wrists.indices){
            val wrist=pose.wrists[i]
            if(!wrist.x.isFinite())continue
            val elbow=pose.limbs.getOrNull(i)
            val dx=if(elbow!=null && elbow.x.isFinite())wrist.x-elbow.x else 0f
            val dy=if(elbow!=null && elbow.y.isFinite())wrist.y-elbow.y else radius*4
            val t=(((x-wrist.x)*dx+(y-wrist.y)*dy)/(dx*dx+dy*dy+1)).coerceIn(-.10f,.38f)
            val u=x-wrist.x-t*dx
            val v=y-wrist.y-t*dy
            if(u*u+v*v<radius*radius)return true
        }
        return false
    }
}

internal object PoseFabric {
    suspend fun render(c:Context,file:File,items:List<CapturedGarmentPhoto>):Bitmap=withContext(Dispatchers.Default){
        require(items.isNotEmpty() && items.none{it.inLaundry})
        val image=checkNotNull(LocalCutout.decode(file)){"Select a readable standing portrait."}
        try{
            val mask=FitMasks.mask(c,file,image)
            val w=image.width
            val h=image.height
            val b=OfflineFit.body(mask,w,h)
            val p=checkNotNull(Pose55.detect(c,image,b)){"Keep your shoulders and hips visible, or use Quick."}
            val guard=PortraitGuard(p,b.height().toFloat())
            val installed=try{Adaptive.fitLabels(c,image,file)}catch(e:CancellationException){throw e}catch(e:Exception){null}
            val size=if(installed==null)128 else sqrt(installed.size.toDouble()).toInt()
            val pixels=IntArray(w*h)
            image.getPixels(pixels,0,w,0,0,w,h)
            fun color(x:Float,y:Float)=pixels[y.toInt().coerceIn(0,h-1)*w+x.toInt().coerceIn(0,w-1)]
            val tall=b.height().toFloat()
            val span=(p.span*.28f).coerceIn(tall*.023f,tall*.07f)
            fun seeds(lower:Boolean)=IntArray(15){i->
                val t=if(lower)1.33f+i/5*.18f else .30f+i/5*.19f
                color(p.x+(p.hips-p.x)*min(t,1f)+(i%5-2)*span*.55f,p.y+t*(p.waist-p.y))
            }
            val upper=seeds(false)
            val pants=seeds(true)
            fun diff(a:Int,q:Int):Int{
                val r=Color.red(a)-Color.red(q)
                val g=Color.green(a)-Color.green(q)
                val blue=Color.blue(a)-Color.blue(q)
                return abs(r-g)+abs(blue-g)+abs(r+g+blue)/7
            }
            fun light(v:Int)=(Color.red(v)*3+Color.green(v)*6+Color.blue(v))/10
            fun material(piece:CapturedGarmentPhoto?):Int?{
                if(piece==null)return null
                val pic=checkNotNull(LocalCutout.decode(File(piece.filePath)))
                try{
                    val samples=ArrayList<Int>()
                    for(j in 24..72 step 2)for(i in 25..75 step 2){
                        val c0=pic.getPixel(i*pic.width/100,j*pic.height/100)
                        if(Color.alpha(c0)>210)samples.add(c0)
                    }
                    check(samples.isNotEmpty())
                    return samples.sortedBy{light(it)}[samples.size/2]
                }finally{pic.recycle()}
            }
            val top=material(items.firstOrNull{it.category!=ClothingCategory.BOTTOM})
            val dress=items.any{it.category==ClothingCategory.DRESS}
            val bottom=if(dress)top else material(items.firstOrNull{it.category==ClothingCategory.BOTTOM})
            val brightness=upper.map{light(it)}.sorted()[7]
            val lowerBrightness=pants.map{light(it)}.sorted()[7]
            val skin=p.nose?.let{color(it.x,it.y)}
            val out=pixels.copyOf()
            var changed=0
            for(y in b.top until b.bottom.coerceAtMost(h)){
                ensureActive()
                if(y<p.y-tall*.095f || y>b.bottom-tall*.085f)continue
                for(x in b.left until b.right.coerceAtMost(w)){
                    val i=y*w+x
                    val matte=mask[y*320/h*320+x*320/w]
                    if(matte<.08f)continue
                    val rgb=pixels[i]
                    val label=installed?.get(y*size/h*size+x*size/w)?.toInt()?:0
                    if(label in 1..3 || label==11 || label in 14..15)continue
                    var up=999
                    var low=999
                    for(k in upper.indices){
                        up=min(up,diff(rgb,upper[k]))
                        low=min(low,diff(rgb,pants[k]))
                    }
                    val upperZone=when(label){
                        4,7->true
                        5,6->false
                        else->y<p.waist+.15f*tall && (y<p.waist-.055f*tall || up<low)
                    }
                    if(!upperZone && y<p.waist-.055f*tall)continue
                    val fabric=(if(upperZone)top else bottom)?:continue
                    val dist=if(upperZone)up else low
                    val tagged=label in 4..7
                    if(!tagged && dist>122)continue
                    val hue=Color.blue(rgb)-Color.red(rgb)
                    val similar=upper.count{v->
                        val ref=Color.blue(v)-Color.red(v)
                        abs(ref)>19 && ref*hue>0 && abs(hue)>10
                    }>=8
                    val confident=upperZone && similar && (skin==null || diff(rgb,skin)>dist+15)
                    val face=p.nose
                    if(face==null && y<p.y-tall*.025f)continue
                    if(face!=null && (y<face.y || (!confident && y<face.y+tall*.067f && abs(x-face.x)<tall*.065f)))continue
                    if(!confident && guard.protected(x,y) && (dist>30 || !upperZone || y<p.y || abs(Color.red(rgb)-Color.blue(rgb))<17))continue
                    if(skin!=null && diff(rgb,skin)<dist+12 && !tagged)continue
                    val original=if(upperZone)brightness else lowerBrightness
                    val delta=(light(rgb)-original).toFloat()/(original+39)
                    val weight=(if(confident)1f else ((matte-.12f)*2.7f).coerceIn(0f,1f))*(if(tagged || confident)1f else ((86-dist)/24f).coerceIn(0f,1f))
                    fun channel(v:Int,old:Int):Int{
                        val mid=v*.84f+8f
                        val shade=mid+delta.coerceIn(-.85f,.85f)*(mid*.78f+42f)
                        return (old+weight*(shade.coerceIn(0f,255f)-old)).roundToInt()
                    }
                    out[i]=Color.rgb(channel(Color.red(fabric),Color.red(rgb)),channel(Color.green(fabric),Color.green(rgb)),channel(Color.blue(fabric),Color.blue(rgb)))
                    changed++
                }
            }
            check(changed>50)
            Bitmap.createBitmap(out,w,h,Bitmap.Config.ARGB_8888)
        }finally{image.recycle()}
    }
}
