package com.example

import android.content.Context
import android.graphics.*
import java.io.File
import com.example.camera.*
import kotlin.math.*

internal object FitMasks {
    @Synchronized fun mask(c:Context,file:File,bitmap:Bitmap):FloatArray{
        val dir=File(c.cacheDir,"matte512").apply{mkdirs()}
        val id=Adaptive.hash((file.path+"|"+file.length()+"|"+file.lastModified()+"|"+bitmap.width+"x"+bitmap.height).toByteArray())
        val f=File(dir,id)
        if(f.length()==102400L){
            val bytes=runCatching{f.readBytes()}.getOrNull()
            if(bytes?.size==102400)return FloatArray(bytes.size){(bytes[it].toInt() and 255)/255f}
        }
        val result=LocalCutout.predict(c,bitmap)
        runCatching{
            dir.listFiles()?.sortedByDescending{it.lastModified()}?.drop(47)?.forEach{it.delete()}
            f.replaceSafely{it.write(ByteArray(result.size){i->(255*result[i].coerceIn(0f,1f)).roundToInt().toByte()})}
        }
        return result
    }
}

// Keep the photograph's contours and low-frequency light while replacing visible base fabric.
internal class SignatureFit(private val base:IntArray,private val w:Int,private val h:Int,private val body:Rect,
    private val mask:FloatArray,private val labels:ByteArray?,private val pose:Pose55?){
    val protect=BooleanArray(base.size)
    private val side=sqrt((labels?.size?:0).toDouble()).toInt()
    private val tall=body.height()
    private val cx=(pose?.x?:body.exactCenterX()).toInt()
    private fun sample(x:Int,y:Int)=base[y.coerceIn(0,h-1)*w+x.coerceIn(0,w-1)]
    private fun label(x:Int,y:Int)=labels?.get((y*side/h)*side+x*side/w)?.toInt()?:-1
    private fun distance(a:Int,b:Int)=abs(Color.red(a)-Color.red(b))+abs(Color.green(a)-Color.green(b))+abs(Color.blue(a)-Color.blue(b))
    private fun light(p:Int)=(Color.red(p)*3+Color.green(p)*6+Color.blue(p))/10
    private val guard=pose?.let{PortraitGuard(it,tall.toFloat())}
    private val skin=pose?.nose?.let{sample(it.x.toInt(),it.y.toInt())}?:sample(cx,body.top+tall*12/100)
    private fun skinTone(p:Int):Boolean {
        val diff=light(p)-light(skin)
        return abs(diff)<76 && abs(Color.red(p)-Color.red(skin)-diff)+abs(Color.blue(p)-Color.blue(skin)-diff)<24
    }
    private fun foregroundArm(x:Int,y:Int,p:Int):Boolean{
        val points=pose?:return false
        if(points.limbs.size<2 || points.wrists.size<2 || !skinTone(p))return false
        for(side in 0..1){
            val elbow=points.limbs[side]
            val wrist=points.wrists[side]
            if(!elbow.x.isFinite() || !wrist.x.isFinite())continue
            val dx=wrist.x-elbow.x
            val dy=wrist.y-elbow.y
            if(abs(dx)<.055f*tall && dy>0f && label(x,y) !in 14..15)continue
            val fraction=(((x-elbow.x)*dx+(y-elbow.y)*dy)/(dx*dx+dy*dy+1)).coerceIn(0f,1.22f)
            val u=x-elbow.x-fraction*dx
            val v=y-elbow.y-fraction*dy
            if(u*u+v*v<tall*tall*.00072f)return true
        }
        return false
    }
    init{
        for(y in body.top until body.bottom)for(x in body.left until body.right){
            val i=y*w+x
            val z=label(x,y)
            val t=(y-body.top).toFloat()/tall
            val near=abs(x-cx)<tall*.085f
            protect[i]=guard?.protected(x,y)==true || (t in .2f.. .66f && foregroundArm(x,y,base[i])) || z in 1..3 || z==11 || z==16 || (t<.145f && near) ||
                (t<.235f && near && skinTone(base[i])) ||
                (z==14 || z==15) && abs(x-cx)<tall*.12f && skinTone(base[i])
        }
    }
    fun cover(out:IntArray,patch:Bitmap,type:ClothingCategory,cut:Cut51){
        val pants=type==ClothingCategory.BOTTOM
        if(!pants && type!=ClothingCategory.TOP && type!=ClothingCategory.DRESS && type!=ClothingCategory.OUTERWEAR)return
        if(!cut.cover || (type==ClothingCategory.OUTERWEAR && cut.open))return
        val center=if(pants)pose?.hips?.toInt()?:cx else cx
        val y0=body.top+(tall*(if(pants).45f else .142f)).toInt()
        val y1=body.top+(tall*(if(pants)min(.925f,.453f+.49f*cut.hem) else if(cut.tuck).477f else min(.535f,.178f+.35f*cut.hem))).toInt()
        val seeds=IntArray(9){i->sample(center+(i%3-1)*tall/27,body.top+tall*((if(pants)55 else 25)+5*(i/3))/100)}
        val mean=seeds.map{light(it)}.average().toFloat()
        val tex=IntArray(patch.width*patch.height)
        patch.getPixels(tex,0,patch.width,0,0,patch.width,patch.height)
        val half=(tall*(if(pants).145f else .19f)).toInt().coerceAtLeast(1)
        for(y in y0 until min(y1,h))for(x in max(0,center-half) until min(w,center+half)){
            val k=y*w+x
            if(protect[k] || mask[(y*320/h)*320+x*320/w]<.49f)continue
            val p=base[k]
            val z=label(x,y)
            val hit=if(pants)z==5 || z==6 else z==4 || z==7
            if(!hit && (z in 11..17 || skinTone(p) || seeds.none{distance(p,it)<48}))continue
            if(!hit && y>y1-tall/18 && seeds.none{distance(p,it)<28})continue
            val u=(x-center).toFloat()/half
            val v=(y-y0).toFloat()/(y1-y0)
            val sx=((.5f+.24f*u)*patch.width).toInt()
            val sy=((.24f+.52f*v)*patch.height).toInt()
            val t=tex[sy*patch.width+sx]
            if(Color.alpha(t)<195)continue
            val gain=(1f+.64f*(light(p)-mean)/(mean+36f)-.09f*u*u).coerceIn(.54f,1.35f)
            fun tone(a:Int)=(a*gain).roundToInt().coerceIn(0,255)
            out[k]=Color.rgb(tone(Color.red(t)),tone(Color.green(t)),tone(Color.blue(t)))
        }
    }
    fun finish(out:IntArray){
        for(i in out.indices)if(protect[i])out[i]=base[i]
    }
}

internal fun fabric512(src:IntArray,stride:Int,xf:Float,yf:Float):Int{
    val x=xf.toInt().coerceIn(0,stride-1)
    val y=yf.toInt().coerceIn(0,src.size/stride-1)
    val i=y*stride+x
    if(x==stride-1 || i+stride+1>=src.size)return src[i]
    val dx=((xf-x)*256).toInt().coerceIn(0,256)
    val dy=((yf-y)*256).toInt().coerceIn(0,256)
    fun mix(a:Int,b:Int,t:Int):Int{
        val rb=(((a and 0xff00ff)*(256-t)+(b and 0xff00ff)*t) ushr 8) and 0xff00ff
        val ga=(((a ushr 8 and 0xff00ff)*(256-t)+(b ushr 8 and 0xff00ff)*t)) and 0xff00ff00.toInt()
        return rb or ga
    }
    return mix(mix(src[i],src[i+1],dx),mix(src[i+stride],src[i+stride+1],dx),dy)
}
