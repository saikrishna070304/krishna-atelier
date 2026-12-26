package com.example

import android.app.job.*
import android.content.*
import android.graphics.BitmapFactory
import com.example.camera.*
import java.io.*
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import javax.crypto.*
import javax.crypto.spec.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex

internal interface Mailbox {
    fun get(id:String):ByteArray?
    fun put(id:String,data:ByteArray)
}

internal class HttpsBox(private val endpoint:String):Mailbox {
    init { require(RelaySync.valid(endpoint)) }
    var payload=0L
        private set
    override fun get(id:String)=request(id,null)
    override fun put(id:String,data:ByteArray){checkNotNull(request(id,data))}
    private fun request(id:String,data:ByteArray?):ByteArray? {
        require(id.matches(Regex("[a-f0-9]{64}")))
        val conn=URL(endpoint.substringBefore('#')+"/"+id).openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects=false
            conn.useCaches=false
            conn.connectTimeout=12000
            conn.readTimeout=25000
            conn.setRequestProperty("Authorization","Bearer "+endpoint.substringAfter('#'))
            if(data!=null){
                conn.requestMethod="PUT"
                conn.doOutput=true
                conn.setFixedLengthStreamingMode(data.size)
                conn.outputStream.use{it.write(data)}
                payload+=data.size
            }
            val status=conn.responseCode
            if(status==404 && data==null)return null
            check(status==if(data==null)200 else 204)
            if(data!=null)return byteArrayOf()
            return conn.inputStream.use{stream->
                val out=ByteArrayOutputStream()
                val buf=ByteArray(16384)
                while(true){
                    val n=stream.read(buf)
                    if(n<0)break
                    require(out.size()+n<=3200000)
                    out.write(buf,0,n)
                    payload+=n
                }
                out.toByteArray()
            }
        }finally{conn.disconnect()}
    }
}

// Independent keys for the mailbox address and authenticated contents.
internal class Mirror(private val box:Mailbox,private val secret:SecretKey,private val active:()->Boolean={true}){
    private fun derive(label:String)=Mac.getInstance("HmacSHA256").run{
        init(SecretKeySpec(secret.encoded,"HmacSHA256"))
        doFinal("Atelier52/$label".toByteArray())
    }
    private val content=SecretKeySpec(derive("content"),"AES")
    private fun id(path:String)=Adaptive.hash(derive("slot/$path"))
    private fun cipher(mode:Int,path:String,iv:ByteArray)=Cipher.getInstance("AES/GCM/NoPadding").apply{
        init(mode,content,GCMParameterSpec(128,iv))
        updateAAD(path.toByteArray())
    }
    private fun read(path:String):ByteArray? {
        check(active())
        val bytes=box.get(id(path))?:return null
        require(bytes.size in 28..3200000)
        return cipher(Cipher.DECRYPT_MODE,path,bytes.copyOf(12)).doFinal(bytes,12,bytes.size-12)
    }
    private fun write(path:String,bytes:ByteArray){
        val iv=WardrobeWire.randomBytes(12)
        val sealed=iv+cipher(Cipher.ENCRYPT_MODE,path,iv).doFinal(bytes)
        check(active())
        box.put(id(path),sealed)
    }
    // Seven-day server expiry. Refresh unchanged records after three days.
    private fun publish(p:SharedPreferences,path:String,data:()->ByteArray){
        check(active())
        val now=System.currentTimeMillis()
        val label="sent."+id(path)
        if(now-p.getLong(label,0) in 0L..259200000L)return
        write(path,data())
        synchronized(WardrobeWire){check(active());p.edit().putLong(label,now).apply()}
    }
    var delivered=false
        private set
    fun revoke(){
        write("revoked",byteArrayOf(1))
        // Withdraw the receiving endpoint as well. Older senders stop when the name disappears.
        write("owner",byteArrayOf())
    }
    fun revoked()=read("revoked")!=null
    fun push(p:SharedPreferences,name:String,items:List<CapturedGarmentPhoto>):String?{
        val owner=read("owner")?.decodeToString()?:return null
        if(owner.isEmpty())return null
        require(owner.length in 1..48)
        val data=WardrobeWire.catalog(name,items)
        val digest=Adaptive.hash(data)
        val tiles=WardrobeWire.parse(data,File(".")).tiles
        val checkpoint="bulk."+id("catalog")
        val now=System.currentTimeMillis()
        if(p.getString(checkpoint,null)==digest && now-p.getLong(checkpoint+".time",0) in 0L..86400000L){
            delivered=read("receipt")?.decodeToString()==digest
            return owner
        }
        tiles.forEachIndexed{i,t->publish(p,t.image.name){WardrobeWire.thumbnail(File(items[i].filePath))}}
        update(p,"catalog",digest,data)
        synchronized(WardrobeWire){check(active());p.edit().putString(checkpoint,digest).putLong(checkpoint+".time",now).apply()}
        delivered=read("receipt")?.decodeToString()==digest
        return owner
    }
    private fun update(p:SharedPreferences,path:String,digest:String,bytes:ByteArray){
        val label="latest."+id(path)
        val previous=p.getString(label,null)
        if(previous!=digest)p.edit().remove("sent."+id(path)).apply()
        publish(p,path){bytes}
        synchronized(WardrobeWire){check(active());p.edit().putString(label,digest).apply()}
    }
    fun pull(p:SharedPreferences,name:String,folder:File):String?{
        update(p,"owner",name,name.toByteArray())
        val data=read("catalog")?:return null
        val book=WardrobeWire.parse(data,folder)
        require(book.name.isNotBlank())
        var left=512L*1024*1024
        for(tile in book.tiles){
            check(active())
            if(!tile.image.isFile){
                val image=checkNotNull(read(tile.image.name))
                require(image.size<=1024*1024)
                val opt=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                BitmapFactory.decodeByteArray(image,0,image.size,opt)
                require(opt.outMimeType=="image/jpeg" && opt.outWidth in 1..800 && opt.outHeight in 1..800)
                synchronized(WardrobeWire){
                    check(active())
                    folder.mkdirs()
                    tile.image.replaceSafely{it.write(image)}
                }
            }
            left-=tile.image.length()
            require(left>=0)
        }
        synchronized(WardrobeWire){
            check(active())
            folder.mkdirs()
            val index=File(folder,"index.json")
            if(!index.isFile || !index.readBytes().contentEquals(data))index.replaceSafely{it.write(data)}
            val keep=book.tiles.map{it.image.name}.toSet()
            folder.listFiles()?.filter{it.extension=="jpg" && it.name !in keep}?.forEach{it.delete()}
        }
        val digest=Adaptive.hash(data)
        update(p,"receipt",digest,digest.toByteArray())
        return book.name
    }
}

internal object RelaySync {
    fun history(p:android.content.SharedPreferences,status:String,payload:Long){
        val log=p.getString("history511","").orEmpty().lines().filter{it.isNotEmpty()}.take(11)
        val line=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(java.util.Date())+" · "+status+" · "+payload+" B"
        p.edit().putString("history511",(listOf(line)+log).joinToString("\n")).putLong("bytes511",p.getLong("bytes511",0)+payload).apply()
    }
    const val JOB=752
    private val busy=Mutex()
    fun valid(url:String)=url.matches(Regex("https://[a-z0-9-]+(?:\\.[a-z0-9-]+)+#[a-f0-9]{32}"))
    fun enabled(c:Context)=!DeviceLink.prefs(c).getBoolean("retired511",false) && DeviceLink.linked(c) && !DeviceLink.paused(c) &&
        valid(DeviceLink.prefs(c).getString("host","").orEmpty())
    fun cancel(c:Context){
        c.getSystemService(JobScheduler::class.java).cancel(JOB)
        c.getSharedPreferences("relay52",0).edit().clear().apply()
    }
    fun schedule(c:Context):Boolean{
        val js=c.getSystemService(JobScheduler::class.java)
        if(!enabled(c)){js.cancel(JOB);return false}
        val type=if(DeviceLink.prefs(c).getBoolean("wifiOnly",false))JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY
        if(js.getPendingJob(JOB)?.networkType==type)return true
        return runCatching{js.schedule(JobInfo.Builder(JOB,ComponentName(c,RelayJob::class.java))
            .setRequiredNetworkType(type).setPersisted(true)
            .setPeriodic(15*60*1000L).build())==JobScheduler.RESULT_SUCCESS}.getOrDefault(false)
    }
    suspend fun revoke(c:Context):Boolean=withContext(Dispatchers.IO){
        if(!DeviceLink.owner(c)||!enabled(c)|| !busy.tryLock())return@withContext false
        try{
            Mirror(HttpsBox(DeviceLink.prefs(c).getString("host","")!!),DeviceLink.key(c)).revoke()
            DeviceLink.forget(c)
            true
        }catch(e:Exception){false}finally{busy.unlock()}
    }
    suspend fun runOnce(c:Context):Boolean=withContext(Dispatchers.IO){
        if(!busy.tryLock())return@withContext true
        val epoch=DeviceLink.changes
        val job=currentCoroutineContext().job
        val active={job.isActive && epoch==DeviceLink.changes && enabled(c)}
        try{
            if(!active())return@withContext true
            val p=DeviceLink.prefs(c)
            if(p.getBoolean("wifiOnly",false)){
                val cm=c.getSystemService(android.net.ConnectivityManager::class.java)
                if(cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)!=true || cm.isActiveNetworkMetered){
                    DeviceLink.status="Waiting for unmetered Wi-Fi"
                    return@withContext true
                }
            }
            val cache=c.getSharedPreferences("relay52",0)
            val box=HttpsBox(p.getString("host","")!!)
            val mirror=Mirror(box,DeviceLink.key(c),active)
            DeviceLink.status="Checking encrypted relay…"
            val name=DeviceLink.localName(c)
            val owner=DeviceLink.owner(c)
            if(!owner && mirror.revoked()){
                synchronized(WardrobeWire){
                    if(active()){
                        p.edit().putBoolean("paused",true).putBoolean("retired511",true).putString("diagnostic","Pairing revoked. Disconnect before pairing again.").apply()
                        DeviceLink.restart()
                        schedule(c)
                    }
                }
                return@withContext true
            }
            val peer=if(owner)mirror.pull(cache,name,DeviceLink.folder(c))
                else mirror.push(cache,name,ClothingPhotoStorage(c).loadSavedPhotos())
            synchronized(WardrobeWire){
                if(active()){
                    DeviceLink.status=when{
                        peer==null->"Relay connected · waiting for the paired phone"
                        owner->"Wardrobe received"
                        mirror.delivered->"Delivery confirmed by primary"
                        else->"Relay updated · delivery depends on the other phone"
                    }
                    history(p,DeviceLink.status,box.payload)
                    p.edit().putString("diagnostic",DeviceLink.status).apply()
                    DeviceLink.revision++
                    if(peer!=null){
                        p.edit().putLong("last",System.currentTimeMillis()).putString("remote",peer).apply()
                        if(owner || mirror.delivered)p.edit().putLong("ack55",System.currentTimeMillis()).apply()
                    }
                }
            }
            true
        }catch(e:CancellationException){throw e}
        catch(e:Exception){
            if(active()){
                history(DeviceLink.prefs(c),"Failed · "+e.javaClass.simpleName,0)
                DeviceLink.prefs(c).edit().putString("diagnostic","Last failure · "+e.javaClass.simpleName).apply()
                DeviceLink.revision++
            }
            if(active())DeviceLink.status="Sync incomplete · check internet, relay link and code. Will retry."
            false
        }finally{busy.unlock()}
    }
}

class RelayJob:JobService(){
    private var work:Job?=null
    override fun onStartJob(params:JobParameters):Boolean{
        if(!RelaySync.enabled(this))return false
        work=CoroutineScope(Dispatchers.Main).launch{
            val ok=RelaySync.runOnce(applicationContext)
            if(isActive)jobFinished(params,!ok)
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean{
        work?.cancel()
        return RelaySync.enabled(this)
    }
}
