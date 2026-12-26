package com.example

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.camera.ClothingPhotoStorage
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.*

@Composable
@Suppress("DEPRECATION")
internal fun DeviceSettings(privacy:Boolean=false){
    val isPrimary=DeviceLink.owner(LocalContext.current)
    if(privacy==isPrimary)return
    val c=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val epoch=DeviceLink.changes
    val primary=remember(epoch){DeviceLink.owner(c)}
    val linked=remember(epoch){DeviceLink.linked(c)}
    var open by remember{mutableStateOf(false)}
    var warning by remember{mutableStateOf("")}
    var loading by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val load=rememberLauncherForActivityResult(OpenDocument()){uri->
        if(uri!=null)scope.launch{
            loading=true
            try{
                val bytes=withContext(Dispatchers.IO){
                    c.contentResolver.openInputStream(uri)!!.use{stream->
                        val bytes=ByteArray(32)
                        java.io.DataInputStream(stream).readFully(bytes)
                        require(stream.read()==-1)
                        bytes
                    }
                }
                DeviceLink.authorize(c,bytes)
                warning="Primary device enabled. Open Dev Mode to pair."
            }catch(e:Exception){warning="Choose your private Atelier owner file."}
            finally{loading=false}
        }
    }
    var activating by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
    val auth=rememberLauncherForActivityResult(StartActivityForResult()){res->
        if(res.resultCode==Activity.RESULT_OK){
            if(activating)load.launch(arrayOf("*/*")) else if(DeviceLink.owner(c)){DeviceLink.bindOwner(c);open=true}
        }else warning="Authentication canceled."
    }
    fun verify(setup:Boolean){
        activating=setup
        val manager=c.getSystemService(KeyguardManager::class.java)
        val intent=if(manager.isDeviceSecure)manager.createConfirmDeviceCredentialIntent("Krishna Atelier","Confirm your screen lock to manage devices") else null
        if(intent==null)warning="Set a PIN, pattern or password in Android settings first."
        else runCatching{auth.launch(intent)}.onFailure{warning="Screen lock verification unavailable."}
    }
    DisposableEffect(lifecycle){
        val watch=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP && DeviceLink.owner(c)) open=false}
        lifecycle.addObserver(watch)
        onDispose{lifecycle.removeObserver(watch)}
    }
    OutlinedButton({warning="";if(primary)verify(false) else open=true},Modifier.fillMaxWidth().testTag("device_settings")){
        Text(if(primary)"Dev Mode" else "Connected Devices")
    }
    if(!primary && !linked && DeviceLink.OWNER.isNotBlank()) TextButton({verify(true)},enabled=!loading){Text("Import private owner file")}
    if(warning.isNotBlank())Text(warning,style=MaterialTheme.typography.bodySmall)
    if(open) DevicePanel(primary){open=false}
}

@Composable
internal fun DevicePanel(primary:Boolean,close:()->Unit){
    val c=LocalContext.current
    val p=DeviceLink.prefs(c)
    val tick=DeviceLink.changes
    val rev=DeviceLink.revision
    val linked=remember(tick){DeviceLink.linked(c)}
    val paused=remember(tick){DeviceLink.paused(c)}
    val other=remember(tick,rev){p.getString("remote",null)}
    var name by remember{mutableStateOf(DeviceLink.localName(c))}
    var host by remember{mutableStateOf(p.getString("host","").orEmpty())}
    var online by remember{mutableStateOf(RelaySync.valid(host))}
    var code by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    var query by remember{mutableStateOf("")}
    var log by remember{mutableStateOf(false)}
    var both by remember{mutableStateOf<List<WardrobeTile>>(emptyList())}
    var latest by remember{mutableStateOf(false)}
    var remote by remember{mutableStateOf(false)}
    var details by remember{mutableStateOf(true)}
    val scope=rememberCoroutineScope()
    var revoking by remember{mutableStateOf(false)}
    var removing by remember{mutableStateOf(false)}
    var zoom by remember{mutableStateOf<WardrobeTile?>(null)}
    var collection by remember{mutableStateOf<DeviceCloset?>(null)}
    var address by remember{mutableStateOf<String?>(null)}
    LaunchedEffect(primary){
        while(primary){address=DeviceLink.ip(c);delay(3000)}
    }
    LaunchedEffect(remote,rev,tick){
        if(primary && DeviceLink.owner(c)){
            if(other!=null)code=""
            val pair=withContext(Dispatchers.IO){
                val second=WardrobeWire.snapshot(DeviceLink.folder(c))
                val first=DeviceCloset(DeviceLink.localName(c),ClothingPhotoStorage(c).loadSavedPhotos().map{
                        WardrobeTile(it.displayTitle,it.category.key,it.wearCount,it.inLaundry,File(it.filePath))
                    })
                first to second
            }
            collection=if(remote)pair.second else pair.first
            both=pair.first.tiles.map{it.copy(title="This phone · "+it.title)}+pair.second?.tiles.orEmpty().map{it.copy(title="Second · "+it.title)}
        }
    }
    val secure=DialogProperties(usePlatformDefaultWidth=false,securePolicy=SecureFlagPolicy.SecureOn)
    Dialog(onDismissRequest=close,properties=secure){
        Surface(Modifier.fillMaxSize()){
            Column(Modifier.safeDrawingPadding().padding(horizontal=18.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(if(primary)"Dev Mode" else "Connected Devices",Modifier.weight(1f),style=MaterialTheme.typography.headlineMedium)
                    TextButton(close,Modifier.testTag("done_devices")){Text("Done")}
                }
                LazyVerticalGrid(columns=GridCells.Fixed(2),verticalArrangement=Arrangement.spacedBy(12.dp),
                    horizontalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(vertical=14.dp)){
                    item(span={GridItemSpan(2)}){
                        OutlinedCard(Modifier.fillMaxWidth()){
                            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                                Text(other?.let{"Linked with $it"}?:if(linked)"Connecting" else "Pair two phones",style=MaterialTheme.typography.titleLarge)
                                if(linked) {
                                    Text(if(paused)"Sync paused" else DeviceLink.status.ifBlank{if(RelaySync.enabled(c))"Internet sync scheduled" else "Waiting for Wi-Fi"})
                                    if(other!=null)Text("Last check · "+DateFormat.getDateTimeInstance().format(Date(p.getLong("last",0))),style=MaterialTheme.typography.bodySmall)
                                }
                                if(online && linked && p.contains("ack55"))Text("Last confirmed sync · "+DateFormat.getDateTimeInstance().format(Date(p.getLong("ack55",0))),style=MaterialTheme.typography.bodySmall)
                                if(primary){
                                    val backup=c.privatePrefs.getLong("verified512",0)
                                    Text(if(backup>0)"Manual backup · "+DateFormat.getDateTimeInstance().format(Date(backup)) else "Back up this wardrobe under Home → Privacy",style=MaterialTheme.typography.bodySmall)
                                }
                                if(primary && !online) Text("This phone · "+(address?:"Connect to Wi-Fi"))
                                if(linked && other!=null) TextButton({details=!details}){Text(if(details)"Hide controls" else "Manage connection")}
                                if(details || other==null){
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        FilterChip(!online,{online=false;host=""},{Text("Wi-Fi")})
                                        FilterChip(online,{online=true;host=""},{Text("Internet")})
                                    }
                                    Text(if(online) (if(primary)"Receive the second phone’s wardrobe" else "Send garment photos, titles, categories, wear counts and laundry status to the paired primary phone") +
                                        " automatically, even when Atelier is closed. Uses mobile data or Wi-Fi. The relay retains encrypted copies for up to 7 days after each upload. Pause or disconnect here."
                                        else if(primary)"The second phone sends its current wardrobe to this phone. Open Atelier on both devices on the same Wi-Fi."
                                        else "Pairing automatically copies your garment photos, names, categories, wear counts and laundry status to the primary phone while both apps are open on the same Wi-Fi. Portraits and keys stay here.",
                                        style=MaterialTheme.typography.bodySmall)
                                    OutlinedTextField(name,{name=it.take(48)},Modifier.fillMaxWidth(),label={Text("This device’s name")},singleLine=true)
                                    if(online) OutlinedTextField(host,{host=it.trim().take(350)},Modifier.fillMaxWidth(),label={Text("Private relay link")},singleLine=true,
                                        visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                        supportingText={Text("Paste the complete HTTPS link from the relay setup file on both phones.")})
                                    else if(!primary) OutlinedTextField(host,{host=it.trim().take(15)},Modifier.fillMaxWidth(),label={Text("Primary Wi-Fi address")},singleLine=true)
                                    if(!linked && !primary) ReadPair55{url,key->host=url;online=RelaySync.valid(url);code=key}
                                    if(primary && linked && other==null && code.isNotBlank()) ShowPair55(p.getString("host","").orEmpty().ifBlank{address.orEmpty()},code)
                                    if(!linked && !primary) OutlinedTextField(code,{code=it.take(48)},Modifier.fillMaxWidth(),label={Text("Private pairing code")},singleLine=true)
                                    if(primary && linked && other==null)Text(if(code.isBlank())"Disconnect to create a fresh pairing code." else "Enter on your second phone\n"+code.chunked(4).joinToString(" "),style=MaterialTheme.typography.titleMedium)
                                    Button({
                                        try{
                                            error=""
                                            if(online)require(RelaySync.valid(host)) else if(!primary)require(DeviceLink.validAddress(host))
                                            if(!linked){
                                                if(primary)code=DeviceLink.code()
                                                DeviceLink.pair(c,code,host)
                                                if(!primary)code=""
                                            }
                                            if(host!=p.getString("host","")) RelaySync.cancel(c)
                                            p.edit().putString("name",name.trim()).putString("host",host).apply()
                                            if(!RelaySync.schedule(c) && online && !paused)error="Background scheduling unavailable. Try reconnecting."
                                            DeviceLink.restart()
                                        }catch(e:Exception){error="Check relay link or Wi-Fi address, pairing code and device security."}
                                    },Modifier.fillMaxWidth(),enabled=name.isNotBlank() && (if(online) RelaySync.valid(host) else if(primary) address!=null else host.isNotBlank()) && (primary || linked || code.isNotBlank())){
                                        Text(if(linked)"Save & reconnect" else if(primary)"Create pairing code" else "Pair & sync wardrobe")
                                    }
                                    if(linked) {
                                        if(online){
                                            var meter by remember{mutableStateOf(p.getBoolean("wifiOnly",false))}
                                            Row(verticalAlignment=Alignment.CenterVertically){
                                                Text("Use Wi-Fi only",Modifier.weight(1f))
                                                Switch(meter,{meter=it;p.edit().putBoolean("wifiOnly",it).apply();DeviceLink.restart();RelaySync.schedule(c)})
                                            }
                                            if(primary && remote) collection?.let{book->
                                                val bytes=book.tiles.sumOf{it.image.length()+28}+File(DeviceLink.folder(c),"index.json").length()+28
                                                Text("Active relay estimate · %.2f MB of 1 GB".format(bytes/1000000.0))
                                                LinearProgressIndicator(progress={(bytes/1000000000f).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
                                                Text("Excludes expired pairs, old previews and other account storage.",style=MaterialTheme.typography.bodySmall)
                                            }
                                            Text(p.getString("diagnostic","No completed relay check yet").orEmpty(),style=MaterialTheme.typography.bodySmall)
                                            if(primary && RelaySync.enabled(c)) TextButton({
                                                revoking=true
                                            }){Text("Revoke remote pairing")}
                                        }
                                        if(!paused && RelaySync.enabled(c)) TextButton({DeviceLink.restart()}){Text("Sync now")}
                                        Row{
                                            if(!p.getBoolean("retired511",false))TextButton({p.edit().putBoolean("paused",!paused).apply();DeviceLink.restart();RelaySync.schedule(c)}){Text(if(paused)"Resume" else "Pause")}
                                            TextButton({removing=true}){Text("Disconnect")}
                                        }
                                    }
                                    if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                    if(primary){
                        item(span={GridItemSpan(2)}){
                            Column{
                                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                    FilterChip(!remote,{remote=false},{Text("This wardrobe")})
                                    FilterChip(remote,{remote=true},{Text("Second phone")},enabled=linked)
                                }
                                OutlinedTextField(query,{query=it.take(80)},Modifier.fillMaxWidth(),label={Text("Search both wardrobes")},singleLine=true)
                                if(linked){
                                    val local=both.count{it.title.startsWith("This phone ·")}
                                    Text("This phone  $local   /   Second  "+(both.size-local))
                                    if(online){
                                        TextButton({log=!log}){Text(if(log)"Hide sync history" else "Sync history")}
                                        if(log){
                                            Text("Successful checks · %.2f MB transferred".format(p.getLong("bytes511",0)/1000000.0))
                                            Text(p.getString("history511","No recent checks").orEmpty(),style=MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                                collection?.let{book->
                                    FilterChip(latest,{latest=!latest},{Text("Newest 6")})
                                    Text(book.name,style=MaterialTheme.typography.headlineSmall)
                                    Text("${book.tiles.size} pieces · ${book.tiles.sumOf{it.wears.toLong()}} wears · ${book.tiles.count{it.laundry}} in laundry")
                                    Text(book.tiles.groupingBy{it.category}.eachCount().entries.joinToString("   "){ "${it.key} ${it.value}" },style=MaterialTheme.typography.bodySmall)
                                }?:Text("No synchronized collection yet.")
                            }
                        }
                        items((if(query.isBlank())collection?.tiles.orEmpty() else both.filter{it.title.contains(query,true)||it.category.contains(query,true)}).let{if(latest)it.take(6) else it}){row->
                            Column(Modifier.clickable{zoom=row}){
                                AsyncImage(row.image,row.title,Modifier.fillMaxWidth().aspectRatio(.85f).clip(RoundedCornerShape(14.dp)),contentScale=ContentScale.Fit)
                                Text(row.title,maxLines=2,style=MaterialTheme.typography.titleSmall)
                                Text("${row.category} · ${row.wears} wears"+if(row.laundry)" · Laundry" else "",style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
    zoom?.let { tile->Dialog({zoom=null},properties=secure){
        Surface(Modifier.fillMaxSize()){Column(Modifier.safeDrawingPadding().padding(20.dp)){
            Text(tile.title,style=MaterialTheme.typography.titleLarge)
            AsyncImage(tile.image,tile.title,Modifier.weight(1f).fillMaxWidth())
            OutlinedButton({zoom=null},Modifier.fillMaxWidth()){Text("Close")}
        }}
    }}
    if(revoking)AlertDialog(onDismissRequest={revoking=false},title={Text("Revoke pairing?")},
        text={Text("This clears the mirror and asks the second phone to stop uploads on its next check. Keep both phones online. Originals stay on their devices.")},
        confirmButton={TextButton({revoking=false;scope.launch{error=if(RelaySync.revoke(c))"Revocation sent." else "Connection busy or offline. Retry shortly."}}){Text("Revoke")}},
        dismissButton={TextButton({revoking=false}){Text("Cancel")}})
    if(removing)AlertDialog(onDismissRequest={removing=false},title={Text("Disconnect phones?")},
        text={Text(if(primary)"Stop sync and remove the second wardrobe from this phone. The other phone’s originals stay intact." else "Stop sending changes from this phone. Disconnect on the primary phone as well to erase its existing copy.")},
        confirmButton={TextButton({DeviceLink.forget(c);remote=false;removing=false;code="";collection=null}){Text("Disconnect")}},
        dismissButton={TextButton({removing=false}){Text("Cancel")}})
}
