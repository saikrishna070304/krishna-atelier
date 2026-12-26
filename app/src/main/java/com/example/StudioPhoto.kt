package com.example

import android.content.Context
import android.graphics.*
import com.example.camera.*
import java.io.File
import kotlin.math.*

/** Coordinates are in the padded 768 x 1024 portrait, including when the source is landscape. */
internal class StudioPhoto(c:Context,private val file:File,piece:CapturedGarmentPhoto,overrideType:Int){
    private val W=768
    private val H=1024
    private val paint=Paint(Paint.FILTER_BITMAP_FLAG)
    private fun Int.unit()=coerceIn(0,255)
    private fun Float.unit()=coerceIn(0f,1f)
    private fun lum(p:Int)=(Color.red(p)+Color.green(p)+Color.blue(p))/3
    private fun warm(p:Int)=Color.red(p)-Color.green(p)>15 && Color.red(p)-Color.blue(p)>34
    private fun gray(x:Int)=Color.rgb(x.unit(),x.unit(),x.unit())
    private fun shift(p:Int,x:Int)=Color.rgb((Color.red(p)+x).unit(),(Color.green(p)+x).unit(),(Color.blue(p)+x).unit())
    private fun mix(a:Int,b:Int,t:Float):Int{
        if(t<=0)return a
        if(t>=1)return b
        return Color.rgb((Color.red(a)*(1-t)+Color.red(b)*t).roundToInt(),(Color.green(a)*(1-t)+Color.green(b)*t).roundToInt(),(Color.blue(a)*(1-t)+Color.blue(b)*t).roundToInt())
    }
    private fun pixels(b:Bitmap)=IntArray(b.width*b.height).also{b.getPixels(it,0,b.width,0,0,b.width,b.height)}
    private fun bitmap(a:IntArray)=Bitmap.createBitmap(a,W,H,Bitmap.Config.ARGB_8888)
    private fun bounds(b:Bitmap):RectF{
        val k=min(W.toFloat()/b.width,H.toFloat()/b.height)
        val x=(W-b.width*k)/2;val y=(H-b.height*k)/2
        return RectF(x,y,W-x,H-y)
    }
    private fun frame(b:Bitmap,bg:Int):Bitmap{
        val out=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888)
        Canvas(out).apply{drawColor(bg);drawBitmap(b,null,bounds(b),paint)}
        return out
    }
    private val original=checkNotNull(LocalCutout.decode(file)){"Cannot read pose."}
    private val padded=frame(original,original.getPixel(0,0))
    private val source=pixels(padded)
    private val pose=checkNotNull(Pose55.detect(c,padded,Rect(0,0,W,H))){"Use one standing person with visible head and hips."}
    private val nose=checkNotNull(pose.nose){"Choose a pose with a clear face."}
    private val length=hypot(pose.x-pose.hips,pose.y-pose.waist)
    private val mask=LocalCutout.predict(c,padded)
    private val baseRect=bounds(original)
    private val crop:Rect
    val product:IntArray
    val thumb:IntArray
    val kind:Int
    val prompt:Int
    private val reference:Int
    init{
        val top=checkNotNull(LocalCutout.decode(File(piece.filePath))){"Cannot read this garment."}
        val cloth=frame(top,if(top.hasAlpha())Color.WHITE else top.getPixel(0,0))
        product=pixels(cloth)
        val small=Bitmap.createScaledBitmap(cloth,256,341,true)
        thumb=IntArray(224*224).also{small.getPixels(it,0,224,16,58,224,224)}
        small.recycle();cloth.recycle();top.recycle()
        val sample=ArrayList<Int>()
        for(y in 340..656 step 8)for(x in 300..468 step 8)sample+=product[y*W+x]
        reference=sample.sortedBy{lum(it)}[sample.size/2]
        val r=Color.red(reference);val g=Color.green(reference);val b=Color.blue(reference)
        val title=piece.displayTitle.lowercase()
        // Infer sleeve coverage from the outer columns below the chest.
        val bg=product[0]
        fun different(p:Int)=abs(Color.red(p)-Color.red(bg))+abs(Color.green(p)-Color.green(bg))+abs(Color.blue(p)-Color.blue(bg))>44
        var widest=0;var lower=0
        for(y in 112..914 step 8){
            val span=(0 until W step 8).filter{different(product[y*W+it])}
            if(span.isNotEmpty()){
                val width=span.last()-span.first()
                widest=max(widest,width)
                if(y>590)lower=max(lower,width)
            }
        }
        val neck=(236..342 step 4).map{y->(362..402 step 3).maxOf{x->abs(lum(product[y*W+x])-lum(product[y*W+x+5]))}}.average()
        kind=when{
            overrideType in 0..3->overrideType
            piece.category==ClothingCategory.OUTERWEAR || title.contains("jacket")->2
            title.contains("polo")->3
            title.contains("t-shirt") || title.contains("tee")->0
            lower>.8*widest->1
            neck>13->3
            else->0
        }
        prompt=when(kind){
            0->if(minOf(r,g,b)>203)0 else 4
            1->if(maxOf(r,g,b)<66)1 else 6
            2->if(r>g+9 && g>b && r<160)2 else 10
            else->if(g>max(r,b)+5 && g<130)3 else 5
        }
        val width=(3*((min(W.toFloat(),1.95f*length)+W)/6).roundToInt()).coerceIn(384,W)
        val height=width*4/3
        val left=((pose.x+pose.hips-width)/2).roundToInt().coerceIn(0,W-width)
        val y=((pose.y-.89f*length)/2).roundToInt().coerceIn(0,H-height)
        crop=Rect(left,y,left+width,y+height)
    }
    private fun person(i:Int)=mask[(i/W*320/H)*320+(i%W)*320/W]>.48f
    private fun u(x:Int,y:Int)=(x-pose.x-(y-pose.y)/length*(pose.hips-pose.x))/length
    private fun nearArm(x:Int,y:Int):Boolean{
        for(i in 0..1){
            val a=pose.limbs[i];val b=pose.wrists[i]
            if(!a.x.isFinite() || !b.x.isFinite())continue
            val dx=b.x-a.x;val dy=b.y-a.y
            val d=max(1f,hypot(dx,dy))
            val along=((x-b.x)*dx+(y-b.y)*dy)/d
            val cross=abs((y-b.y)*dx-(x-b.x)*dy)/d
            if(cross<.20f*length && along<.16f*length && along>-.85f*d)return true
        }
        return false
    }
    // Feather the cuff along the detected forearm. Keep the inner wrist and its jewellery intact.
    private fun wristWeight(x:Float,y:Float):Float{
        var weight=0f
        for(i in 0..1){
            val a=pose.limbs[i];val b=pose.wrists[i]
            if(!a.x.isFinite() || !b.x.isFinite())continue
            val dx=b.x-a.x;val dy=b.y-a.y
            val d=max(1f,hypot(dx,dy))*length
            val along=((x-b.x)*dx+(y-b.y)*dy)/d
            val cross=abs((y-b.y)*dx-(x-b.x)*dy)/d
            val t=minOf((along-.028f)/.026f,(.19f-along)/.03f,(.13f-cross)/.024f).unit()
            weight=max(weight,t*t*(3f-2f*t))
        }
        return weight
    }
    private val cloth=BooleanArray(W*H)
    fun prepareMask():Int{
        val midX=pose.x.roundToInt()
        val midY=(pose.y+length*.23f).roundToInt().coerceIn(0,H-1)
        val ref=source[midY*W+midX.coerceIn(0,W-1)]
        val refL=lum(ref)
        val refChroma=Color.red(ref)-Color.blue(ref)
        for(i in source.indices){
            val x=i%W;val y=i/W
            val v=(y-pose.y)/length;val side=abs(u(x,y))
            if(v !in -.33f..1.29f || side>.65 || !person(i))continue
            val p=source[i]
            val skin=warm(p) && (v<.06 || nearArm(x,y))
            if(skin || y<nose.y+.15f*length && abs(x-nose.x)<.185*length)continue
            if(v>.81 && (abs(lum(p)-refL)>83 || (abs(refChroma)>14 && (Color.red(p)-Color.blue(p))*refChroma<.12*refChroma*refChroma)))continue
            cloth[i]=true
        }
        return refL
    }
    fun prepare():List<IntArray>{
        val refL=prepareMask()
        val neutral=source.copyOf()
        val relaxed=source.copyOf()
        // Integral images preserve broad lighting while suppressing buttons and old seams.
        val sum=IntArray((W+1)*(H+1));val count=IntArray(sum.size)
        val stride=W+1
        for(y in 0 until H){
            var s=0;var n=0
            for(x in 0 until W){
                val p=y*W+x
                if(cloth[p]){s+=lum(source[p]);n++}
                val q=(y+1)*stride+x+1
                sum[q]=sum[q-stride]+s;count[q]=count[q-stride]+n
            }
        }
        val radius=(length*.075f).roundToInt()
        for(i in source.indices)if(cloth[i]){
            val x=i%W;val y=i/W
            val l=max(0,x-radius);val r=min(W,x+radius+1)
            val top=max(0,y-radius)*stride;val bottom=min(H,y+radius+1)*stride
            fun area(a:IntArray)=a[bottom+r]-a[top+r]-a[bottom+l]+a[top+l]
            val shade=gray(186+((area(sum)/max(1,area(count))-refL)*.46f).roundToInt())
            val v=(y-pose.waist)/length
            val offset=(x-pose.hips)/length
            val lift=((v+.055f-.036f*cos(7*offset))*22).unit()
            val below=(pose.waist+length*(.225f+.45f*v)).roundToInt().coerceIn(0,H-1)*W+
                    (pose.hips+length*offset.coerceIn(-.257f,.257f)).roundToInt().coerceIn(0,W-1)
            neutral[i]=mix(shade,source[below],lift)
            val edge=abs(x-nose.x)/length
            relaxed[i]=if(edge in .16f.. .45f && y<nose.y+(.47f*edge+.025f)*length)
                source[y*W+(nose.x+sign(x-nose.x)*.56f*length).roundToInt().coerceIn(0,W-1)] else neutral[i]
        }
        fun cropPixels(a:IntArray):IntArray{
            val src=bitmap(a)
            val dst=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888)
            Canvas(dst).drawBitmap(src,crop,Rect(0,0,W,H),paint)
            src.recycle()
            return pixels(dst).also{dst.recycle()}
        }
        val second=cropPixels(relaxed)
        return listOf(cropPixels(neutral),second,second)
    }
    fun torso(a:IntArray):IntArray{
        val src=bitmap(a)
        val dst=Bitmap.createBitmap(224,224,Bitmap.Config.ARGB_8888)
        val cx=(pose.x+pose.hips)*.5f
        val scale=W.toFloat()/crop.width()
        fun xx(v:Float)=((v-crop.left)*scale).roundToInt().coerceIn(0,W)
        fun yy(v:Float)=((v-crop.top)*scale).roundToInt().coerceIn(0,H)
        Canvas(dst).drawBitmap(src,Rect(xx(cx-.53f*length),yy(pose.y-.28f*length),xx(cx+.53f*length),yy(pose.waist+.16f*length)),Rect(0,0,224,224),paint)
        src.recycle()
        return pixels(dst).also{dst.recycle()}
    }
    fun choose(shots:List<IntArray>,similarity:FloatArray):Int{
        fun loss(n:Int):Float{
            var brightness=0f;var count=0;var wrong=0;var spill=0;var neck=0
            val target=lum(reference)
            for(y in crop.top until crop.bottom step 3)for(x in crop.left until crop.right step 3){
                val v=(y-pose.y)/length; val side=abs(u(x,y))
                if(v !in -.15f..1.06f || side>.36)continue
                val p=shots[n][(y-crop.top)*H/crop.height()*W+(x-crop.left)*W/crop.width()]
                val value=lum(p)
                if(v in .05f.. .62f && side<.13f){
                    brightness+=value;count++
                    if(abs(value-target)>90)wrong++
                }
                if(v<.08 && abs(x-nose.x)<length*.12f && (if(kind==0)value<target*.5 else target<140 && value>146 && !warm(p)))neck++
                if(kind==2 && target<135 && v>.3f && side<.265f && value>157)spill++
                if(kind==3 && v>.74f && side<.18f && !warm(p) && value>target+43)spill++
            }
            val total=max(count,1)
            return abs(brightness/total-target)/120f+(3f*wrong+7f*spill+5f*neck)/total-similarity[n]+if(kind==0 && n==0).85f else 0f
        }
        return shots.indices.minByOrNull(::loss)?:0
    }
    // The old cuff can cast a dark line on skin that becomes exposed with a shorter sleeve.
    // Restore detail only inside overlapping skin and fade inward from both silhouettes.
    private fun armBlend(shot:IntArray):FloatArray {
        val weights=FloatArray(W*H)
        if(kind==2)return weights
        for(y in max(1,crop.top) until min(H-1,crop.bottom)){
            val sy=(y-crop.top)*H/crop.height()
            for(x in max(1,crop.left) until min(W-1,crop.right)){
                val i=y*W+x
                if(cloth[i] || !warm(source[i]) || !nearArm(x,y))continue
                val p=shot[sy*W+(x-crop.left)*W/crop.width()]
                if(!warm(p))continue
                weights[i]=1f+minOf(weights[i-W],weights[i-1])
            }
        }
        for(i in weights.lastIndex-W-1 downTo W+1)if(weights[i]>0f)
            weights[i]=min(weights[i],1f+min(weights[i+W],weights[i+1]))
        for(i in weights.indices)if(weights[i]>0f){
            val t=((weights[i]-1f)/max(3f,.045f*length)).unit()
            weights[i]=t*t*(3f-2f*t)
        }
        return weights
    }
    fun finish(shot:IntArray):Bitmap{
        val raw=bitmap(shot)
        val arms=armBlend(shot)
        // Decode the full source only after releasing the denoising sessions.
        val full=LocalCutout.decodeBounded(file,4096)?:original
        val output=if(full.isMutable)full else full.copy(Bitmap.Config.ARGB_8888,true)
        if(full!==output && full!==original)full.recycle()
        val scale=output.width/baseRect.width()
        val w=output.width
        val tileHeight=96
        val layer=Bitmap.createBitmap(w,tileHeight,Bitmap.Config.ARGB_8888)
        val row=IntArray(w);val generated=IntArray(w)
        for(iy in 0 until output.height){
            if(iy%tileHeight==0){
                layer.eraseColor(Color.TRANSPARENT)
                Canvas(layer).apply{
                    translate(0f,-iy.toFloat())
                    scale(scale,scale)
                    translate(-baseRect.left,-baseRect.top)
                    drawBitmap(raw,null,crop,paint)
                }
            }
            val y=(baseRect.top+iy/scale).toInt().coerceIn(0,H-1)
            if(y<crop.top || y>=crop.bottom || y>pose.waist+.29*length || y<nose.y-.125*length)continue
            output.getPixels(row,0,w,0,iy,w,1)
            layer.getPixels(generated,0,w,0,iy%tileHeight,w,1)
            for(ix in row.indices){
                val x=(baseRect.left+ix/scale).toInt().coerceIn(0,W-1)
                if(x !in crop.left until crop.right)continue
                val i=y*W+x;val a=row[ix];var b=generated[ix]
                val v=(y-pose.waist)/length
                val dx=(x-nose.x)/length;val dy=(y-nose.y)/length
                val head=(dx+.035f)*(dx+.035f)/.0524f+(dy+.18f)*(dy+.18f)/.125f<1
                if(head && !cloth[i])continue
                val throat=if(abs(dx)<.15f && dy<.28f && warm(a) && warm(b))
                    min((.28f-dy)/.12f,(.15f-abs(dx))/.04f).unit() else 0f
                val wrist=if(!cloth[i] && (warm(a)||lum(a)>110))
                    wristWeight(baseRect.left+ix/scale,baseRect.top+iy/scale) else 0f
                if(wrist>=1f)continue
                val preserve=maxOf(throat,wrist,arms[i])
                if(preserve>=1f)continue
                val alpha=((dy+.125f)/.075f).unit()*((.285f-v)/.10f).unit()*((.75f-abs(x-pose.x)/length)/.16f).unit()
                if(cloth[i] && !warm(b) && ix>3 && ix+3<w){
                    val brightness=lum(b)
                    val contrast=brightness-(lum(generated[ix-3])+lum(generated[ix+3]))/2
                    val detail=(contrast*.45f).roundToInt().coerceIn(-5,5)
                    if(kind==3 && v>-.16 && abs(x-pose.hips)>.18*length && brightness>lum(reference)+24 && brightness<150)
                        b=shift(b,-minOf(25,(brightness-lum(reference))/2))
                    b=shift(b,detail)
                }
                row[ix]=mix(a,b,alpha*(1f-preserve))
            }
            output.setPixels(row,0,w,0,iy,w,1)
        }
        raw.recycle();layer.recycle();padded.recycle();if(output!==original)original.recycle()
        return output
    }
}


