package com.example

import android.graphics.Color
import android.graphics.Rect
import kotlin.math.*

/** Bounded four-connected expansion, anchored to the actual arm rather than
 * a fixed skin palette. No crossing background, high contrast cuffs or gaps. */
internal fun handRegions(colors:IntArray,labels:ByteArray,side:Int,confidence:FloatArray):IntArray {
    val guide=IntArray(labels.size){-1}
    val queue=IntArray(labels.size)
    var head=0
    var tail=0
    fun near(a:Int,b:Int,limit:Int):Boolean {
        val r=Color.red(a)-Color.red(b)
        val g=Color.green(a)-Color.green(b)
        val d=Color.blue(a)-Color.blue(b)
        return r*r+g*g+d*d<=limit
    }
    for(i in labels.indices){
        if(labels[i].toInt() in 14..15 && confidence[i]>=.18f) {
            guide[i]=i
            queue[tail++]=i
        }
    }
    while(head<tail){
        val i=queue[head++]
        val anchor=guide[i]
        fun extend(k:Int){
            if(k !in guide.indices || guide[k]>=0) return
            val label=labels[k].toInt()
            if(label !in 4..7 && label !in 14..15)return
            val dx=k%side-anchor%side
            val dy=k/side-anchor/side
            if(dx*dx+dy*dy>side*side/16)return
            if(!near(colors[i],colors[k],650) || !near(colors[anchor],colors[k],1250))return
            guide[k]=anchor
            queue[tail++]=k
        }
        if(i%side>0)extend(i-1)
        if(i%side+1<side)extend(i+1)
        extend(i-side)
        extend(i+side)
    }
    // Reject a flood covering most of a garment. This happens when the
    // clothing has the same colour as the person's skin. Keep direct arm labels.
    val extent=IntArray(18)
    val covered=IntArray(18)
    for(i in labels.indices){
        val label=labels[i].toInt()
        if(label in 4..7){
            extent[label]++
            if(guide[i]>=0)covered[label]++
        }
    }
    for(i in labels.indices){
        val label=labels[i].toInt()
        if(label in 4..7 && covered[label]*3>extent[label])guide[i]=-1
    }
    return guide
}

/** Fit each horizontal band of the scanned garment to the corresponding band of
 * the portrait. Interior gaps (hands or a trouser divide) never split the print. */
internal class GarmentMap(private val pixels:IntArray,zones:IntArray,label:Int,stride:Int,private val bounds:Rect) {
    private val left=FloatArray(bounds.height())
    private val width=FloatArray(bounds.height())
    private val start=FloatArray(bounds.height())
    private val span=FloatArray(bounds.height())
    private val row=IntArray(bounds.height())
    private val outside=BooleanArray(512*512)

    init {
        val l=IntArray(512){512}
        val r=IntArray(512){-1}
        fun matte(p:Int)= Color.alpha(p)<110 || minOf(Color.red(p),Color.green(p),Color.blue(p))>=239 ||
            (abs(Color.red(p)-246)+abs(Color.green(p)-244)+abs(Color.blue(p)-239)<23)
        val hasMatte=listOf(0,511,512*511,512*512-1).count{matte(pixels[it])}>=3
        // Only suppress border-connected studio backdrop. Keep enclosed white prints.
        if(hasMatte){
            val q=IntArray(outside.size)
            var head=0
            var tail=0
            fun visit(i:Int){
                if(!outside[i] && matte(pixels[i])){outside[i]=true;q[tail++]=i}
            }
            for(i in 0..511){visit(i);visit(511*512+i);visit(i*512);visit(i*512+511)}
            while(head<tail){
                val i=q[head++]
                if(i%512>0)visit(i-1)
                if(i%512<511)visit(i+1)
                if(i>=512)visit(i-512)
                if(i<511*512)visit(i+512)
            }
            if(tail>outside.size*.88f)outside.fill(false)
        }
        for(y in 0..511)for(x in 0..511){
            if(!outside[512*y+x]){
                l[y]=min(l[y],x)
                r[y]=max(r[y],x)
            }
        }
        var top=(0..511).firstOrNull{r[it]-l[it]>16}?:0
        var bottom=(511 downTo 0).firstOrNull{r[it]-l[it]>16}?:511
        if(bottom-top<40){top=0;bottom=511}
        val h=bounds.height()
        val a=IntArray(h){bounds.right}
        val b=IntArray(h){bounds.left-1}
        for(y in 0 until h) for(x in bounds.left until bounds.right) {
            if(zones[(y+bounds.top)*stride+x]==label){a[y]=min(a[y],x);b[y]=max(b[y],x)}
        }
        val radius=max(2,h/42)
        for(y in 0 until h){
            var low=0f;var high=0f;var total=0f
            for(k in max(0,y-radius)..min(h-1,y+radius)){
                if(b[k]<=a[k]) continue
                val weight=(radius+1-abs(k-y)).toFloat()
                low+=a[k]*weight;high+=b[k]*weight;total+=weight
            }
            left[y]=low/total.coerceAtLeast(1f)
            width[y]=((high-low)/total.coerceAtLeast(1f)).coerceAtLeast(1f)
            val v=(top+(.025f+.95f*y/max(1,h-1))*(bottom-top)).roundToInt()
            row[y]=v
            var sx=0;var ex=0;var n=0
            for(q in max(0,v-5)..min(511,v+5)) if(r[q]-l[q]>16){
                sx+=l[q];ex+=r[q];n++
            }
            start[y]=if(n==0)0f else sx.toFloat()/n
            span[y]=if(n==0)511f else (ex-sx).toFloat()/n
        }
    }
    fun sample(x:Int,y:Int,fold:Float):Int{
        val k=y-bounds.top
        val fraction=((x-left[k])/width[k]).coerceIn(0f,1f)
        val u=(start[k]+span[k]*(.035f+.93f*fraction)+fold*6f).roundToInt().coerceIn(0,511)
        val v=(row[k]+fold*4f).roundToInt().coerceIn(0,511)
        val i=512*v+u
        if(outside[i]){
            val step=if(u<256)1 else -1
            var a=u
            while(a!=256 && outside[512*v+a])a+=step
            if(!outside[512*v+a])return pixels[512*v+(a+step*5).coerceIn(0,511)]
            return pixels[256*512+256]
        }
        return pixels[i]
    }
}
