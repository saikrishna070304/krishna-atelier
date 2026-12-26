package com.example

import ai.onnxruntime.*
import java.io.Closeable
import java.nio.ByteBuffer
import java.security.MessageDigest

internal const val LOCAL_AI_ONLY=true

/** Keep the two decisions separate. A driver may accelerate one graph but slow down the other. */
internal class StudioTuning(
    val read:(String)->String?, val save:(String,String)->Unit, val report:(String)->Unit
){
    companion object {
        fun useful(cpuNs:Long, driverNs:Long, same:Boolean)=
            same && driverNs>0 && cpuNs>0 && driverNs<cpuNs*.90
    }
}

/** One resident copy of each model, even during calibration. Inputs and outputs are caller-owned. */
internal class StudioBackend(
    private val name:String,private val tuning:StudioTuning?,
    private val open:(Boolean)->OrtSession
):Closeable {
    private val prior=tuning?.read?.invoke(name)
    private var probe=tuning!=null && prior==null
    private var driver=prior=="driver"
    private var session:OrtSession?=null
    private val label=if(name=="tryon16")"fit" else "fabric"
    val outputName get()=checkNotNull(session).outputNames.single()
    init {
        if(driver) {
            // A failed or interrupted driver launch must restart on the CPU next time.
            tuning?.save?.invoke(name,"cpu")
            try{ session=open(true) }catch(_:Exception){driver=false}catch(_:LinkageError){driver=false}
            if(driver)tuning?.save?.invoke(name,"driver")
        }
        if(session==null)session=open(false)
        if(driver)tuning?.report?.invoke(label+" · NNAPI enabled")
    }
    private fun cpu(){
        driver=false
        tuning?.save?.invoke(name,"cpu")
        close()
        session=open(false)
        tuning?.report?.invoke(label+" · CPU")
    }
    fun predict(input:Map<String,OnnxTensor>,out:Map<String,OnnxTensor>,buffers:Collection<ByteBuffer>){
        fun run():Long{
            val start=System.nanoTime()
            checkNotNull(session).run(input,out).close()
            return System.nanoTime()-start
        }
        fun digest():ByteArray{
            val md=MessageDigest.getInstance("SHA-256")
            buffers.forEach{md.update(it.duplicate())}
            return md.digest()
        }
        if(!probe){
            if(!driver){ run();return }
            try{run();return}catch(_:Exception){cpu()}catch(_:LinkageError){cpu()}
            run()
            return
        }
        probe=false
        val tune=checkNotNull(tuning)
        tune.save(name,"cpu")
        tune.report("Testing $label · CPU")
        val reference=run()
        val fingerprint=digest()
        tune.report("Testing $label · Android accelerator")
        close()
        var same=false
        var elapsed=0L
        try{
            session=open(true)
            elapsed=run()
            same=digest().contentEquals(fingerprint)
        }catch(_:Exception){same=false}catch(_:LinkageError){same=false}
        if(StudioTuning.useful(reference,elapsed,same)){
            driver=true
            tune.save(name,"driver")
            tune.report(label+" · NNAPI enabled")
        }else{
            cpu()
            if(!same)run()
        }
    }
    override fun close(){session?.close();session=null}
}
