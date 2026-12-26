package com.example

import android.app.job.*
import android.content.*
import android.os.PersistableBundle
import com.example.camera.*
import kotlinx.coroutines.*
import org.json.*

class WarmLooks: JobService() {
    companion object {
        private const val id=40149
        fun cancel(c:Context) { c.getSystemService(JobScheduler::class.java).cancel(id) }
        internal fun queue(c:Context,source:String,looks:List<List<CapturedGarmentPhoto>>) {
            if(!c.privatePrefs.getBoolean("prepare40",true)||!c.privatePrefs.getBoolean("local40",false)||looks.isEmpty())return
            val data=JSONArray()
            looks.take(2).forEach { items->
                val row=JSONArray()
                items.forEach {row.put(JSONArray(listOf(it.id,it.filePath,it.category.key,it.colorHex)))}
                data.put(row)
            }
            val payload=PersistableBundle().apply { putString("source",source);putString("looks",data.toString()) }
            runCatching {
                c.getSystemService(JobScheduler::class.java).schedule(JobInfo.Builder(id,ComponentName(c,WarmLooks::class.java))
                    .setRequiresCharging(true).setMinimumLatency(12000).setExtras(payload).build())
            }
        }
    }
    private var work:Job?=null
    override fun onStartJob(params:JobParameters):Boolean {
        work=CoroutineScope(Dispatchers.Main).launch {
            try {
                val path=params.extras.getString("source")?:return@launch
                val list=JSONArray(params.extras.getString("looks")?:"[]")
                for(i in 0 until list.length()) {
                    if(!resources40(this@WarmLooks).charging || !privatePrefs.getBoolean("prepare40",true))break
                    val row=list.getJSONArray(i)
                    val clothes=List(row.length()){idx->
                        val a=row.getJSONArray(idx)
                        CapturedGarmentPhoto(a.getString(0),a.getString(1),ClothingCategory.fromKey(a.getString(2)),0,colorHex=a.getString(3))
                    }
                    Adaptive.render(this@WarmLooks,path,clothes).recycle()
                }
            } catch(e:CancellationException){throw e}
            catch(_:Exception){} catch(_:OutOfMemoryError){}
            finally {if(isActive)jobFinished(params,false)}
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean {work?.cancel();return false}
}
