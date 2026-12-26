package com.example

import android.content.Context
import android.net.*
import android.os.Build
import android.security.keystore.*
import android.util.Base64
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.camera.ClothingPhotoStorage
import java.io.File
import java.net.*
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.*
import kotlinx.coroutines.*

internal object DeviceLink {
    const val PORT=43851
    val OWNER=BuildConfig.OWNER_DIGEST
    private const val ALIAS="atelier.pair.51"
    var changes by mutableIntStateOf(0)
    var revision by mutableIntStateOf(0)
    var status by mutableStateOf("")
    private var current:Socket?=null
    private var listener:ServerSocket?=null
    fun prefs(c:Context)=c.getSharedPreferences("atelier51_link",Context.MODE_PRIVATE)
    fun owner(c:Context):Boolean{
        val p=prefs(c)
        if(!p.getBoolean("owner",false))return false
        val binding=p.getString("ownerDevice512",null)?:return true
        return binding==installId(c)
    }
    private fun installId(c:Context)=Adaptive.hash(("Atelier512/"+android.provider.Settings.Secure.getString(c.contentResolver,android.provider.Settings.Secure.ANDROID_ID)).toByteArray())
    fun bindOwner(c:Context){
        if(owner(c) && !prefs(c).contains("ownerDevice512"))prefs(c).edit().putString("ownerDevice512",installId(c)).apply()
    }
    fun linked(c:Context)=prefs(c).contains("wrapped")
    fun paused(c:Context)=prefs(c).getBoolean("paused",false)
    fun folder(c:Context)=File(c.noBackupFilesDir,"other-wardrobe")
    fun localName(c:Context)=prefs(c).getString("name",null)?:Build.MODEL.take(48).ifBlank{"Android"}
    fun code()=WardrobeWire.randomBytes(16).joinToString(""){"%02x".format(it)}.uppercase()
    fun secret(code:String):SecretKey{
        val clean=code.filterNot{it=='-' || it.isWhitespace()}
        require(clean.matches(Regex("[a-fA-F0-9]{32}")))
        return SecretKeySpec(clean.chunked(2).map{it.toInt(16).toByte()}.toByteArray(),"AES")
    }
    fun authorize(c:Context,bytes:ByteArray){
        check(!linked(c) && !owner(c) && bytes.size==32 && Adaptive.hash(bytes)==OWNER)
        check(prefs(c).edit().putBoolean("owner",true).putString("ownerDevice512",installId(c)).commit())
        restart()
    }
    private fun wrappingKey():SecretKey{
        val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        (store.getKey(ALIAS,null) as? SecretKey)?.let{return it}
        val spec=KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{init(spec)}.generateKey()
    }
    fun pair(c:Context,code:String,host:String){
        check(!linked(c))
        if(!owner(c))check(validAddress(host) || RelaySync.valid(host))
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,wrappingKey())
        val sealed=cipher.iv+cipher.doFinal(secret(code).encoded)
        check(prefs(c).edit().putString("wrapped",Base64.encodeToString(sealed,Base64.NO_WRAP))
            .putString("host",host).putBoolean("paused",false).commit())
        restart()
    }
    fun key(c:Context):SecretKey{
        val data=Base64.decode(prefs(c).getString("wrapped",""),Base64.NO_WRAP)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,wrappingKey(),GCMParameterSpec(128,data,0,12))
        return SecretKeySpec(cipher.doFinal(data,12,data.size-12),"AES")
    }
    fun restart(){
        synchronized(WardrobeWire){
            changes++
            status=""
            runCatching{current?.close()}
            runCatching{listener?.close()}
        }
    }
    fun forget(c:Context){
        synchronized(WardrobeWire){
            restart()
            RelaySync.cancel(c)
            prefs(c).edit().remove("retired511").remove("history511").remove("bytes511").remove("wrapped").remove("host").remove("remote").remove("diagnostic").remove("ack55").remove("last").remove("paused").commit()
            runCatching{KeyStore.getInstance("AndroidKeyStore").apply{load(null)}.deleteEntry(ALIAS)}
            folder(c).deleteRecursively()
            revision++
        }
    }
    fun validAddress(ip:String):Boolean{
        val parts=ip.split(".")
        if(parts.size!=4 || parts.any{(it.toIntOrNull()?:-1) !in 0..255 || it.toInt().toString()!=it})return false
        return InetAddress.getByName(ip).isSiteLocalAddress
    }
    private fun wifi(c:Context):Pair<Network,Inet4Address>?{
        val cm=c.getSystemService(ConnectivityManager::class.java)
        val net=cm.activeNetwork?:return null
        if(cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)!=true)return null
        val ip=cm.getLinkProperties(net)?.linkAddresses?.map{it.address}?.filterIsInstance<Inet4Address>()?.firstOrNull{it.isSiteLocalAddress}?:return null
        return net to ip
    }
    fun ip(c:Context)=runCatching{wifi(c)?.second?.hostAddress}.getOrNull()
    suspend fun loop(c:Context,generation:Int)=withContext(Dispatchers.IO) {
        val job=currentCoroutineContext().job
        val active={job.isActive && changes==generation && linked(c) && !paused(c)}
        val primary=owner(c)
        if(!active())return@withContext
        if(RelaySync.enabled(c)){
            RelaySync.schedule(c)
            while(active()){
                RelaySync.runOnce(c)
                delay(if(prefs(c).contains("remote")) 120000 else 30000)
            }
            return@withContext
        }
        val secret=try{key(c)}catch(e:Exception){status="Unlock this phone or disconnect and pair again.";return@withContext}
        val p=prefs(c)
        while(active()){
            val network=runCatching{wifi(c)}.getOrNull()
            if(network==null){status="Waiting for Wi-Fi";delay(4000);continue}
            try {
                val name=localName(c)
                val peer=if(primary){
                    val server=ServerSocket()
                    server.use {
                        synchronized(WardrobeWire){check(active());listener=server}
                        server.reuseAddress=true
                        server.bind(InetSocketAddress(network.second,PORT),1)
                        server.soTimeout=3000
                        status="Listening on ${network.second.hostAddress}"
                        val client=try{server.accept()}catch(e:SocketTimeoutException){null}
                        client?.use{
                            synchronized(WardrobeWire){check(active());current=client}
                            check(client.inetAddress.isSiteLocalAddress)
                            WardrobeWire.receive(client,secret,name,folder(c),active)
                        }
                    }
                }else{
                    val host=p.getString("host",null)!!
                    check(validAddress(host))
                    val items=ClothingPhotoStorage(c).loadSavedPhotos()
                    Socket().use{socket->
                        synchronized(WardrobeWire){check(active());current=socket}
                        network.first.bindSocket(socket)
                        socket.connect(InetSocketAddress(host,PORT),3500)
                        WardrobeWire.send(socket,secret,name,items,active)
                    }
                }
                if(peer!=null){
                    synchronized(WardrobeWire){
                        check(active())
                        p.edit().putLong("last",System.currentTimeMillis()).putString("remote",peer).apply()
                        status="Up to date"
                        revision++
                    }
                    if(!primary)delay(20000)
                }
            }catch(e:CancellationException){throw e}
            catch(e:Exception){
                if(active())status="Waiting for the other phone. Check Wi-Fi, address and pairing code."
                delay(if(primary)1200 else 5000)
            }
        }
    }
}

@Composable
internal fun SyncWhileOpen(){
    val c=LocalContext.current.applicationContext
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val generation=DeviceLink.changes
    LaunchedEffect(generation,lifecycle){
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
            DeviceLink.loop(c,generation)
        }
    }
}
