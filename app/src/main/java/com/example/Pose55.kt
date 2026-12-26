package com.example

import ai.onnxruntime.*
import android.content.Context
import android.graphics.*
import java.nio.FloatBuffer
import kotlin.math.*

internal data class Pose55(val x:Float,val y:Float,val hips:Float,val waist:Float,val slope:Float,val span:Float,val left:Float,val right:Float,val wrists:List<PointF> = emptyList(),val limbs:List<PointF> = emptyList(),val nose:PointF?=null){
    companion object {
        fun detect(c:Context,image:Bitmap,b:Rect):Pose55?{
            val side=max(b.width(),b.height())*1.18f
            val x0=b.exactCenterX()-side/2
            val y0=b.exactCenterY()-side/2
            val input=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888)
            Canvas(input).apply{
                scale(256/side,256/side)
                drawBitmap(image,-x0,-y0,Paint(Paint.FILTER_BITMAP_FLAG))
            }
            val pixels=IntArray(65536)
            input.getPixels(pixels,0,256,0,0,256,256)
            input.recycle()
            val buf=FloatBuffer.allocate(3*pixels.size)
            for(p in pixels)buf.put(Color.red(p)/255f).put(Color.green(p)/255f).put(Color.blue(p)/255f)
            buf.rewind()
            val env=OrtEnvironment.getEnvironment()
            OrtSession.SessionOptions().use{opt->
                opt.setIntraOpNumThreads(2)
                env.createSession(c.assets.open("pose55.onnx").use{it.readBytes()},opt).use{s->
                    OnnxTensor.createTensor(env,buf,longArrayOf(1,256,256,3)).use{tensor->
                        s.run(mapOf(s.inputNames.first() to tensor)).use{result->
                            val arrays=(0 until result.size()).map{(result[it] as OnnxTensor).floatBuffer}
                            if(arrays.first{it.remaining()==1}[0]<.55f)return null
                            val v=arrays.first{it.remaining()==195}
                            fun x(i:Int)=x0+v[i*5]*side/256
                            fun y(i:Int)=y0+v[i*5+1]*side/256
                            val l=if(x(11)<x(12))11 else 12
                            val r=23-l
                            val chest=(x(l)+x(r))/2
                            val shoulder=(y(l)+y(r))/2
                            val waist=(y(23)+y(24))/2
                            val span=x(r)-x(l)
                            if(waist-shoulder !in b.height()*.16f..b.height()*.45f || !b.contains(chest.toInt(),shoulder.toInt()))return null
                            fun reach(i:Int)=if(v[(i+2)*5+3]>0)(x(i+2)-x(i)).coerceIn(-side*.085f,side*.085f) else 0f
                            return Pose55(chest,shoulder,(x(23)+x(24))/2,waist,((y(r)-y(l))/max(span,side*.12f)).coerceIn(-.26f,.26f),span,reach(l),reach(r),
                                listOf(l+4,r+4).map{if(v[it*5+3]>.5f)PointF(x(it),y(it)) else PointF(Float.NaN,Float.NaN)},
                                listOf(l+2,r+2,l+12,r+12,l+14,r+14,l+16,r+16).map{
                                    if(v[it*5+3]>0f && v[it*5+4]>0f)PointF(x(it),y(it)) else PointF(Float.NaN,Float.NaN)
                                },if(v[3]>0f && b.contains(x(0).toInt(),y(0).toInt()))PointF(x(0),y(0)) else null)
                        }
                    }
                }
            }
        }
    }
}
