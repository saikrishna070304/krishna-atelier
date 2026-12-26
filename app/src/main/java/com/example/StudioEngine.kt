package com.example

import ai.onnxruntime.*
import java.io.*
import java.nio.*
import kotlin.math.*

/** Three bounded in-memory entries. The deterministic encoder output precedes noise sampling. */
internal class StudioEncodings {
    private data class Entry(val plan:StudioPlan,val key:ByteArray,val data:ByteBuffer)
    private val entries=arrayOfNulls<Entry>(3)
    fun clear(){entries.fill(null)}
    fun encode(slot:Int,plan:StudioPlan,pixels:IntArray,compute:()->ByteBuffer):ByteBuffer{
        val digest=java.security.MessageDigest.getInstance("SHA-256")
        val tmp=ByteBuffer.allocate(65536).order(ByteOrder.LITTLE_ENDIAN)
        var offset=0
        while(offset<pixels.size){
            val count=min(16384,pixels.size-offset)
            tmp.asIntBuffer().put(pixels,offset,count)
            digest.update(tmp.array(),0,count*4)
            offset+=count
        }
        val key=digest.digest()
        val old=entries[slot]
        if(old!=null && old.plan==plan && old.key.contentEquals(key))return old.data
        val data=compute()
        entries[slot]=Entry(plan,key,data)
        return data
    }
}

/** ONNX path shared by Android and the desktop smoke test. No network or photo storage. */
internal class StudioEngine(
    private val models:File, private val asset:(String)->ByteArray,
    private val plan:StudioPlan, private val tuning:StudioTuning?=null,
    private val encodings:StudioEncodings=StudioEncodings(), private val progress:(String,Int)->Unit
){
    private val env=OrtEnvironment.getEnvironment()
    private val half=OnnxJavaType.FLOAT16
    private val latent=16*128*96
    private val shape=longArrayOf(1,16,128,96)
    private val names=asset("route.txt").decodeToString().lines().filter{it.isNotBlank()}
    private fun bytes(n:Int)=ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())
    private fun floats(name:String)=ByteBuffer.wrap(asset(name+".bin")).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
    private val sigma=floats("schedule")
    private val high=ShortArray(65536){i->
        val sign=(i ushr 15) shl 15
        val exponent=(i ushr 7 and 255)-127
        (sign or when {
            exponent>15 -> 31744
            exponent>=-14 -> (exponent+15) shl 10
            else -> 0
        }).toShort()
    }
    private val decode=FloatArray(65536){i->
        val e=(i shr 10) and 31
        val m=i and 1023
        val f=when(e){
            0 -> m/16777216f
            31 -> if(m==0)Float.POSITIVE_INFINITY else Float.NaN
            else -> Float.fromBits(((e+112) shl 23) or (m shl 13))
        }
        if(i>=32768)-f else f
    }
    private fun pack(f:Float):Short {
        val bits=f.toRawBits()
        val b=bits ushr 16
        val e=(b ushr 7) and 255
        val m=bits and 0x7fffff
        val base=high[b].toInt()
        if(e>=143)return base.toShort()
        if(e>=113)return (base+((m+4095+((m shr 13) and 1)) shr 13)).toShort()
        if(e<102)return base.toShort()
        val shift=126-e
        val sub=m or 0x800000
        return (base+((sub+(1 shl (shift-1))-1+((sub shr shift) and 1)) shr shift)).toShort()
    }
    private fun raw(t:OnnxTensor)=t.byteBuffer.order(ByteOrder.nativeOrder())
    private fun model(name:String,driver:Boolean=false)=OrtSession.SessionOptions().use{opt->
        opt.setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR)
        opt.setIntraOpNumThreads(plan.threads)
        opt.setInterOpNumThreads(1)
        opt.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
        opt.setCPUArenaAllocator(false)
        opt.setMemoryPatternOptimization(false)
        opt.addConfigEntry("session.intra_op.allow_spinning","0")
        if(plan.conserve)opt.addConfigEntry("session.disable_prepacking","1")
        if(driver)opt.addNnapi(java.util.EnumSet.of(ai.onnxruntime.providers.NNAPIFlags.CPU_DISABLED))
        env.createSession(File(models,name+".onnx").absolutePath,opt)
    }
    private fun backend(name:String)=StudioBackend(name,tuning){driver->model(name,driver)}
    private fun fp(buf:ByteBuffer,dims:LongArray)=OnnxTensor.createTensor(env,buf.asShortBuffer(),dims,half)
    private fun forward(s:OrtSession,buf:ByteBuffer,dims:LongArray):ByteBuffer=
        fp(buf,dims).use{t->s.run(mapOf("x" to t)).use{raw(it[0] as OnnxTensor)}}
    private fun pixels(rgb:IntArray,n:Int,vision:Boolean):ByteBuffer{
        val data=bytes(n*n*3*2)
        val out=data.asShortBuffer()
        val mean=floatArrayOf(.485f,.456f,.406f)
        val std=floatArrayOf(.229f,.224f,.225f)
        for(channel in 0..2)for(v in rgb){
            val p=v ushr (16-channel*8) and 255
            out.put(pack(if(vision)(p/255f-mean[channel])/std[channel] else p/127.5f-1f))
        }
        return data
    }
    private fun imageBuf(rgb:IntArray):ByteBuffer{
        require(rgb.size==768*1024)
        val data=bytes(rgb.size*6)
        val out=data.asShortBuffer()
        for(c in 0..2)for(p in rgb)out.put(pack((p ushr (16-c*8) and 255)/127.5f-1f))
        return data
    }
    private fun encode(b:ByteBuffer,r:FloatBuffer):ShortArray{
        val a=b.asShortBuffer()
        return ShortArray(latent){i->
            val mean=decode[a[i].toInt() and 65535]
            val lv=decode[a[i+latent].toInt() and 65535].coerceIn(-30f,20f)
            pack(((mean+exp(lv*.5f)*r.get())-.0609f)*1.5305f)
        }
    }
    private fun caption(name:String):OnnxTensor{
        val b=bytes(333*4096*2)
        val source=asset(name+".bin")
        check(source.size==77*2048*2)
        for(row in 0 until 77){
            b.position(row*8192)
            b.put(source,row*4096,4096)
        }
        b.rewind()
        return fp(b,longArrayOf(1,333,4096))
    }
    private class Owned:Closeable{
        val list=mutableListOf<OnnxTensor>()
        fun own(t:OnnxTensor)=t.also{list.add(it)}
        override fun close(){list.asReversed().forEach{it.close()}}
    }
    private class Look(val id:Int,val person:IntArray,val prompt:Int){
        lateinit var z:FloatArray
        lateinit var condition:ShortArray
        lateinit var cloth:ShortArray
    }
    private fun openPrompts(owned:Owned,look:Look):List<OnnxTensor>{
        val bank=if(look.id==2)"detailbank" else "fitbank"
        val key=if(look.prompt>3)"presets" else bank
        return listOf(bank+"0",key+(2*look.prompt+1),key+(2*look.prompt+2)).map{owned.own(caption(it))}
    }
    private fun diffuse(looks:List<Look>,emb:List<ByteBuffer>,steps:Int,state:StudioState?){
        val latents=looks.map{it.z}
        val start=state?.restore(latents,steps)?:0
        if(start==steps)return
        val timestep=bytes(4).asFloatBuffer()
        val sample=bytes(latent*8).asShortBuffer()
        val dims=longArrayOf(1,1536,896)
        val block=768*896*2
        val free=Owned()
        free.use{
            val time=free.own(OnnxTensor.createTensor(env,timestep,longArrayOf(1)))
            val x=free.own(OnnxTensor.createTensor(env,sample,longArrayOf(1,32,256,96),half))
            val images=emb.map{free.own(fp(it,longArrayOf(1,16,4096)))}
            val blank=free.own(fp(bytes(2*block),dims))
            val clothBuf=bytes(latent*2).asShortBuffer()
            val cloth=free.own(OnnxTensor.createTensor(env,clothBuf,shape,half))
            val first=linkedMapOf<String,OnnxTensor>()
            val double=linkedMapOf<String,OnnxTensor>()
            val slots=names.distinct().associateWith{name->
                val mem=bytes(2*block)
                double[name]=free.own(fp(mem,dims))
                val part=mem.duplicate()
                part.limit(block)
                first[name]=free.own(fp(part.slice().order(ByteOrder.nativeOrder()),longArrayOf(1,768,896)))
                mem
            }
            check(names.size==24 && slots.size==20)
            val calls=List(2){branch->
                mutableMapOf("sample" to x,"time" to time,"image" to images[branch]).apply{
                    names.forEachIndexed{i,n->put("feat"+i,if(branch==0)blank else double.getValue(n))}
                }
            }
            val pred=bytes(latent*4)
            val out=free.own(fp(pred,longArrayOf(1,16,256,96)))
            val values=pred.asShortBuffer()
            val uncond=FloatArray(latent*2)
            val groups=looks.groupBy{it.id==2}.values
            val words=groups.map{openPrompts(free,it.first())}
            progress("Loading garment model",0)
            backend("garment16").use{garment->
                progress("Loading fitting model",0)
                backend("tryon16").use{net->
                    val outputs=mapOf(net.outputName to out)
                    val resultBuffers=listOf(pred)
                    var count=start*2*looks.size
                    for(i in start until steps){
                        timestep.put(0,1000f*sigma[i])
                        val dt=sigma[i+1]-sigma[i]
                        for((g,batch) in groups.withIndex()){
                            progress("Reading fabric · step "+(i+1),count)
                            clothBuf.rewind()
                            clothBuf.put(batch.first().cloth)
                            garment.predict(mapOf("cloth" to cloth,"time" to time,"caption" to words[g][2]),first,slots.values)
                            // Identical features are routed to multiple layers. Duplicate tokens only once.
                            for(mem in slots.values){
                                val part=mem.duplicate()
                                part.limit(block)
                                val tail=mem.duplicate()
                                tail.position(block)
                                tail.put(part)
                            }
                            for(look in batch){
                                sample.rewind()
                                for(v in look.z)sample.put(pack(v))
                                sample.put(look.condition)
                                for(branch in 0..1){
                                    progress("Fitting "+(look.id+1)+" of "+looks.size+" · step "+(i+1),count)
                                    calls[branch]["caption"]=words[g][branch]
                                    net.predict(calls[branch],outputs,resultBuffers)
                                    for(k in uncond.indices){
                                        val v=decode[values[k].toInt() and 65535]
                                        if(branch==0)uncond[k]=v else look.z[k]+=dt*(uncond[k]+3.2f*(v-uncond[k]))
                                    }
                                    count++
                                }
                                check(look.z.all{it.isFinite()}){"This device produced invalid model values."}
                            }
                        }
                        state?.store(i+1,latents)
                    }
                }
            }
        }
    }
    fun similarity(product:IntArray,regions:List<IntArray>):FloatArray{
        fun dot(a:FloatArray,b:FloatArray):Float{
            var v=0f
            for(i in a.indices)v+=a[i]*b[i]
            return v
        }
        return model("vision").use{s->
            fun features(pic:IntArray):Array<FloatArray>{
                val data=forward(s,pixels(pic,224,true),longArrayOf(1,3,224,224)).asShortBuffer()
                return Array(81){id->
                    val base=if(id==0)0 else (1+(3+(id-1)/8)*16+4+(id-1)%8)*768
                    val v=FloatArray(768){decode[data[base+it].toInt() and 65535]}
                    val length=sqrt(dot(v,v)).coerceAtLeast(1e-6f)
                    for(j in v.indices)v[j]/=length
                    v
                }
            }
            val a=features(product)
            FloatArray(regions.size){n->
                val b=features(regions[n])
                val rows=FloatArray(80){-1f}
                val cols=FloatArray(80){-1f}
                for(i in 1..80)for(j in 1..80){
                    val value=dot(a[i],b[j])
                    rows[i-1]=max(rows[i-1],value)
                    cols[j-1]=max(cols[j-1],value)
                }
                6*dot(a[0],b[0])+8*(rows.sum()+cols.sum())/160f
            }
        }
    }

    fun generate(poses:List<IntArray>,product:IntArray,thumbnail:IntArray,prompt:Int,
                 steps:Int=28,checkpoint:File?=null):List<IntArray>{
        require(poses.size in 1..3 && steps in 1..28 && thumbnail.size==224*224)
        val looks=poses.mapIndexed{i,arr->Look(i,arr,prompt)}
        progress("Reading the product",0)
        val tokens=model("vision").use{s->
            listOf(bytes(224*224*6),pixels(thumbnail,224,true)).map{forward(s,it,longArrayOf(1,3,224,224))}
        }
        val emb=model("proj").use{s->tokens.map{forward(s,it,longArrayOf(1,257,768))}}
        progress("Encoding poses",0)
        val vae=lazy(LazyThreadSafetyMode.NONE){model("vae")}
        try{
            fun compress(p:IntArray,slot:Int)=encodings.encode(slot,plan,p){
                forward(vae.value,imageBuf(p),longArrayOf(1,3,1024,768))
            }
            val cloth=compress(product,0)
            val unique=java.util.IdentityHashMap<IntArray,ByteBuffer>()
            for(look in looks){
                progress("Preparing pose "+(look.id+1),0)
                val noise=floats("z"+look.id)
                look.z=FloatArray(latent*2){noise[(it/24576)*12288+it%12288]}
                val r=floats(if(look.id==2)"vae2" else "vae0")
                val body=encode(unique.getOrPut(look.person){compress(look.person,min(2,look.id+1))},r)
                look.cloth=encode(cloth,r)
                look.condition=ShortArray(latent*2){i->
                    val offset=(i/24576)*12288+i%12288
                    if(i%24576<12288)body[offset] else look.cloth[offset]
                }

                
            }
        }finally{if(vae.isInitialized())vae.value.close()}
        val state=checkpoint?.let{StudioState(it,poses+listOf(product,thumbnail),prompt,steps)}
        diffuse(looks,emb,steps,state)
        progress("Developing portraits",steps*2*poses.size)
        return model("decoder").use{s->looks.map{look->
            val input=bytes(latent*4).asFloatBuffer()
            for(i in 0 until latent)input.put(i,look.z[(i/12288)*24576+i%12288]/1.5305f+.0609f)
            OnnxTensor.createTensor(env,input,shape).use{t->
                s.run(mapOf("latent" to t)).use{res->
                    val rgb=(res[0] as OnnxTensor).floatBuffer
                    val size=768*1024
                    fun channel(i:Int)=((rgb[i]+1)*127.5f).roundToInt().coerceIn(0,255)
                    IntArray(size){i->(255 shl 24) or (channel(i) shl 16) or (channel(i+size) shl 8) or channel(i+size*2)}
                }
            }
        }}
    }
}
internal data class StudioPlan(val threads:Int,val conserve:Boolean){
    companion object{
        fun choose(cores:Int,ram:Long,available:Long,fastCores:Int=0):StudioPlan{
            val limited=available<5500 || ram<10500
            val target=if(fastCores>0)fastCores else (cores+1)/2
            return StudioPlan(target.coerceIn(1,min(cores.coerceAtLeast(1),if(limited)4 else 6)),limited)
        }
    }
}



