package com.example

import android.content.Context
import android.graphics.*
import com.example.camera.*
import com.example.stylist.Layer
import org.json.JSONObject

internal data class Fit(val height:Int=170, val chest:Int=94, val waist:Int=78, val hip:Int=99,
    val size:String="", val shoe:String="", val fit:String="Regular", val finish:Int=1, val hair:Int=0) {
    fun encode()=JSONObject().put("height",height).put("chest",chest).put("waist",waist).put("hip",hip)
        .put("size",size).put("shoe",shoe).put("fit",fit).put("finish",finish).put("hair",hair).toString()
    companion object {
        fun read(ctx:Context):Fit {
            val a=JSONObject(ctx.privatePrefs.getString("fit","{}")!!)
            return Fit(a.optInt("height",170),a.optInt("chest",94),a.optInt("waist",78),a.optInt("hip",99),
                a.optString("size"),a.optString("shoe"),a.optString("fit","Regular"),a.optInt("finish",1),a.optInt("hair",0))
        }
    }
    fun ratio(n:Int)=(1.7f*n/height).coerceIn(.55f,1.55f)
    fun figure():Bitmap {
        val bmp=Bitmap.createBitmap(900,1200,Bitmap.Config.ARGB_8888)
        val c=Canvas(bmp)
        c.drawColor(Color.rgb(247,243,235))
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        p.color=0x19000000
        c.drawOval(248f,1116f,652f,1160f,p)
        p.color=listOf(0xffe2b897,0xffbf8860,0xff79513e,0xff4a342d)[finish].toInt()
        c.drawOval(388f,62f,512f,219f,p)
        c.drawRoundRect(417f,180f,483f,268f,23f,23f,p)
        val skin=p.color
        if(hair>0) {
            p.color=if(hair==1) 0xff231e1c.toInt() else 0xff614030.toInt()
            c.drawArc(383f,54f,517f,184f,165f,210f,true,p)
        }
        val bust=117f*ratio(chest)
        val mid=116f*ratio(waist)
        val hips=122f*ratio(hip)
        val shoulder=bust*1.15f
        val charcoal=Color.rgb(71,68,65)
        p.strokeCap=Paint.Cap.ROUND
        for(side in listOf(-1f,1f)) {
            p.color=skin
            p.strokeWidth=36f
            c.drawLine(450+side*(shoulder+48),570f,450+side*(shoulder+66),683f,p)
            p.color=charcoal
            p.strokeWidth=56f
            c.drawLine(450+side*shoulder,278f,450+side*(shoulder+48),582f,p)
            p.strokeWidth=hips*.80f
            c.drawLine(450+side*hips*.52f,598f,450+side*58,805f,p)
            p.strokeWidth=62f
            c.drawLine(450+side*58,805f,450+side*64,1094f,p)
            p.strokeWidth=40f
            c.drawLine(450+side*64,1111f,450+side*90,1115f,p)
        }
        val body=Path().apply {
            moveTo(410f,223f)
            quadTo(450f,278f,490f,223f)
            for (side in listOf(1,-1)) {
                if(side>0) {
                    lineTo(450+shoulder,251f); quadTo(450+bust,382f,450+mid,467f)
                    quadTo(450+hips,541f,450+hips,627f)
                } else {
                    lineTo(450-hips,627f); quadTo(450-hips,541f,450-mid,467f)
                    quadTo(450-bust,382f,450-shoulder,251f)
                }
            }
            close()
        }
        p.color=charcoal
        c.drawPath(body,p)
        return bmp
    }
}

internal fun arrange(p:CapturedGarmentPhoto,img:Bitmap,index:Int,count:Int,form:Fit,mannequin:Boolean):Layer {
    if (!mannequin) {
        val cols=if(count==1) 1 else 2
        val rows=(count+cols-1)/cols
        return Layer(p,img, (index/cols+.5f)/rows, minOf(.68f/cols,.91f/rows), (index%cols+.5f)/cols)
    }
    val (y,h)=when(p.category) {
        ClothingCategory.TOP -> .316f to .36f
        ClothingCategory.BOTTOM -> .658f to .54f
        ClothingCategory.DRESS -> .504f to .73f
        ClothingCategory.OUTERWEAR -> .335f to .41f
        ClothingCategory.ACCESSORY -> .46f to .16f
        ClothingCategory.SHOES -> .908f to .19f
    }
    val wide=when(p.category) {
        ClothingCategory.TOP,ClothingCategory.OUTERWEAR -> form.ratio(form.chest)*1.02f
        ClothingCategory.DRESS,ClothingCategory.BOTTOM -> form.ratio(form.hip)
        else -> 1f
    }
    return Layer(p,img,y,h,if(p.category==ClothingCategory.ACCESSORY) .76f else .5f,wide)
}
