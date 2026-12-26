package com.example

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtProvider
import android.content.Context
import android.os.Build
import java.io.File
import java.security.MessageDigest

/** Cache the selected model pixels in RAM only. Always composite over the original file again. */
internal class StudioRepeat {
    // Each selected frame is 3 MiB. Reuse only while the fitting room is open.
    private val cached=ArrayList<Pair<ByteArray,IntArray>>(4)
    fun key(pose:File,product:File,style:Int,category:String,title:String):ByteArray{
        val h=MessageDigest.getInstance("SHA-256")
        val buf=ByteArray(65536)
        for(f in listOf(pose,product)){
            h.update(("/"+f.length()+"/").toByteArray())
            f.inputStream().use{src->
                while(true){
                    val n=src.read(buf)
                    if(n<0)break
                    h.update(buf,0,n)
                }
            }
        }
        h.update("/$style/$category/$title".toByteArray())
        return h.digest()
    }
    fun find(key:ByteArray):IntArray?{
        val i=cached.indexOfFirst{it.first.contentEquals(key)}
        if(i<0)return null
        val hit=cached.removeAt(i)
        cached.add(hit)
        return hit.second
    }
    fun trim(limit:Int){
        while(cached.size>limit.coerceIn(0,4))cached.removeAt(0)
    }
    fun remember(key:ByteArray,shot:IntArray,limit:Int=1){
        if(limit<=0){clear();return}
        cached.removeAll{it.first.contentEquals(key)}
        trim(limit.coerceAtMost(4)-1)
        cached.add(key.copyOf() to shot)
    }
    fun clear(){cached.clear()}
    companion object{
        fun slots(heapMiB:Long,freeHeapMiB:Long,freeRamMiB:Long)=when{
            freeHeapMiB<64 || freeRamMiB<1200->0
            heapMiB>=384 && freeHeapMiB>=192 && freeRamMiB>=5500->4
            heapMiB>=256 && freeHeapMiB>=112 && freeRamMiB>=3500->2
            else->1
        }
    }
}

internal class StudioDevice(c:Context){
    private val preferences=c.getSharedPreferences("studio513-performance",Context.MODE_PRIVATE)
    val chip=if(Build.VERSION.SDK_INT>=31 && Build.SOC_MODEL.isNotBlank() && Build.SOC_MODEL!=Build.UNKNOWN)
        listOf(Build.SOC_MANUFACTURER,Build.SOC_MODEL).filter{it.isNotBlank() && it!=Build.UNKNOWN}.joinToString(" ")
        else Build.HARDWARE.ifBlank{Build.BOARD}
    private val revision=Adaptive.hash((Build.FINGERPRINT+"/29.1").toByteArray()).take(16)
    private fun key(name:String,profile:StudioPlan)="$revision-$name-${profile.threads}-${profile.conserve}"
    fun tuning(profile:StudioPlan,report:(String)->Unit):StudioTuning?{
        // Android's NNAPI driver is optional. The FP16 graphs can fall back to CPU by partition.
        if(Build.VERSION.SDK_INT<29 || profile.conserve)return null
        val provider=runCatching{OrtProvider.NNAPI in OrtEnvironment.getAvailableProviders()}.getOrDefault(false)
        if(!provider)return null
        return StudioTuning({name->preferences.getString(key(name,profile),null)},
            {name,value->preferences.edit().putString(key(name,profile),value).commit()},report)
    }
    fun backend(profile:StudioPlan):String{
        val names=listOf("garment16","tryon16")
        return when(names.count{preferences.getString(key(it,profile),null)=="driver"}){
            2->"NNAPI enabled"
            1->"Mixed NNAPI / CPU"
            else->"CPU"
        }
    }
    fun last()=preferences.getString("last-$revision","").orEmpty()
    fun record(seconds:Long,profile:StudioPlan):String{
        val result="Last full fitting · "+duration(seconds)+" · "+backend(profile)+" · "+profile.threads+" threads"
        preferences.edit().putString("last-$revision",result).apply()
        return result
    }
    fun reset(){preferences.edit().clear().apply()}
    companion object{
        fun duration(seconds:Long):String=if(seconds<60)"${seconds}s" else "${seconds/60}m ${seconds%60}s"
    }
}
