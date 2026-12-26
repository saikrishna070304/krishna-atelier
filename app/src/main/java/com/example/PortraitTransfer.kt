package com.example

import android.content.Context
import android.net.Uri
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.*
import java.io.*
import java.util.UUID
import java.util.zip.*

/** A separate opt-in archive. Never copy raw preferences, provider access, or cloud consent. */
internal object PortraitArchive {
    private const val MAX=512L*1024*1024
    private val uuid="[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
    private val image=Regex("(poses5|prints5|outfit-photos/$uuid)/$uuid[.]jpg")
    fun write(c:Context,out:OutputStream){
        val p=c.privatePrefs
        val profile=JSONObject().put("version",5)
            .put("fit",p.getString("fit",""))
            .put("palette",JSONArray(p.getStringSet("palette",emptySet()).orEmpty().toList()))
            .put("theme",p.getString("paletteMode","Gold"))
            .put("votes",JSONObject(c.getSharedPreferences("look_feedback",0).all))
        ZipOutputStream(out).use {z->
            z.setLevel(0)
            z.putNextEntry(ZipEntry("studio.json"))
            val data=profile.toString().toByteArray()
            require(data.size<=1024*1024)
            z.write(data)
            z.closeEntry()
            var total=0L
            var count=0
            fun add(file:File,path:String){
                total+=file.length()
                require(++count<=1000 && total<=MAX && file.length() in 1..50331648L)
                z.putNextEntry(ZipEntry(path).apply{time=file.lastModified()})
                file.inputStream().use{it.copyTo(z)}
                z.closeEntry()
            }
            File(c.filesDir,"user_profile").listFiles()?.filter{it.extension in listOf("jpg","jpeg","png")}
                ?.maxByOrNull{it.lastModified()}?.let{add(it,"reference.jpg")}
            for(folder in listOf("poses5","prints5","outfit-photos")) {
                File(c.noBackupFilesDir,folder).walkTopDown().filter{it.isFile}.forEach{file->
                    val name=file.relativeTo(c.noBackupFilesDir).invariantSeparatorsPath
                    if(image.matches(name))add(file,name)
                }
            }
        }
    }
    fun restore(c:Context,input:InputStream){
        val temp=File(c.cacheDir,"restore-${UUID.randomUUID()}").apply{check(mkdir())}
        try {
            val staged=linkedMapOf<String,File>()
            var total=0L
            ZipInputStream(input).use {z->
                while(true){
                    val entry=z.nextEntry?:break
                    val name=entry.name
                    require(name=="studio.json" || name=="reference.jpg" || image.matches(name))
                    require(name !in staged && staged.size<1001)
                    val tmp=File(temp,staged.size.toString())
                    val cap=if(name=="studio.json") 1048576 else 50331648
                    tmp.outputStream().use {out->
                        val buffer=ByteArray(65536)
                        var size=0
                        while(true){
                            val n=z.read(buffer)
                            if(n<0)break
                            size+=n
                            total+=n
                            require(size<=cap && total<=MAX+1048576)
                            out.write(buffer,0,n)
                        }
                    }
                    if(name!="studio.json"){
                        val opt=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                        tmp.inputStream().buffered().use{BitmapFactory.decodeStream(it,null,opt)}
                        require(opt.outWidth>0 && opt.outHeight>0)
                    }
                    if(entry.time>0)tmp.setLastModified(entry.time)
                    staged[name]=tmp
                }
            }
            val profile=JSONObject(staged.remove("studio.json")!!.readText())
            require(profile.getInt("version")==5)
            val palette=profile.getJSONArray("palette")
            val colors=(0 until palette.length()).map{palette.getString(it)}.toSet()
            val votes=profile.getJSONObject("votes")
            val feedback=c.getSharedPreferences("look_feedback",0).edit()
            for(key in votes.keys()) feedback.putInt(key,votes.getInt(key).also{require(it in -1..1)})
            val fit=profile.getString("fit")
            val theme=profile.getString("theme")
            val destinations=mutableListOf<Pair<File,File>>()
            for((name,file) in staged){
                val dst=if(name=="reference.jpg"){
                    val dir=File(c.filesDir,"user_profile")
                    if(!dir.listFiles().isNullOrEmpty())continue
                    File(dir,"user_portrait_${System.currentTimeMillis()}.jpg")
                } else File(c.noBackupFilesDir,name)
                if(dst.exists() || name.startsWith("outfit-photos/") && attached(dst.parentFile!!)!=null)continue
                destinations.add(file to dst)
            }
            for(poses in listOf(true,false)){
                val dir=album(c,poses)
                require(entries(dir).size+destinations.count{it.second.parentFile==dir} <= if(poses)6 else 60)
            }
            val committed=mutableListOf<File>()
            try {
                for((src,dst) in destinations) {
                    dst.parentFile!!.mkdirs()
                    check(src.renameTo(dst))
                    committed.add(dst)
                }
            } catch(e:Exception){committed.forEach{it.delete()};throw e}
            c.privatePrefs.edit().putStringSet("palette",colors).putString("paletteMode",theme)
                .apply{if(fit.isNotBlank()) putString("fit",fit)}.apply()
            feedback.apply()
        } finally {temp.deleteRecursively()}
    }
    suspend fun transfer(c:Context,uri:Uri,write:Boolean,pass:CharArray)=withContext(Dispatchers.IO){
        val tmp=File.createTempFile("studio-",".tmp",c.cacheDir)
        val enc=File.createTempFile("sealed-",".tmp",c.cacheDir)
        val r=c.contentResolver
        try {
            if(write){
                tmp.outputStream().buffered().use{PortraitArchive.write(c,it)}
                enc.outputStream().buffered().use{out->tmp.inputStream().use{Vault.seal(it,out,pass)}}
                checkNotNull(r.openOutputStream(uri,"wt")).use{out->enc.inputStream().use{it.copyTo(out)}}
                check(checkNotNull(r.openInputStream(uri)).use{it.digest()}==enc.inputStream().use{it.digest()})
            }else{
                tmp.outputStream().use{out->checkNotNull(r.openInputStream(uri)).buffered().use{Vault.open(it,out,pass)}}
                tmp.inputStream().buffered().use{restore(c,it)}
            }
        } finally {tmp.delete();enc.delete();pass.fill(' ')}
    }
}

@Composable
internal fun PortraitTransfer(done:()->Unit){
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    var target by remember{mutableStateOf<Uri?>(null)}
    var writing by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var note by remember{mutableStateOf("")}
    val create=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")){writing=true;target=it}
    val read=rememberLauncherForActivityResult(OpenDocument()){writing=false;target=it}
    Text("Separate encrypted backup for photos, gallery, poses, measurements, theme, color choices and votes. Wardrobe and API keys excluded.",style=MaterialTheme.typography.bodySmall)
    Row {
        TextButton({create.launch("Atelier-Studio-${System.currentTimeMillis()}.studio")},enabled=!busy){Text("Back up studio")}
        TextButton({read.launch(arrayOf("*/*"))},enabled=!busy){Text("Restore")}
    }
    if(busy) LinearProgressIndicator()
    if(note.isNotEmpty()) Text(note)
    target?.let{uri->
        var pass by remember{mutableStateOf("")}
        var again by remember{mutableStateOf("")}
        AlertDialog(onDismissRequest={target=null},title={Text(if(writing)"Encrypt studio" else "Restore studio")},
            text={Column(Modifier.verticalScroll(rememberScrollState())){
                Text(if(writing)"Use at least 10 characters. There is no password recovery." else "Use a trusted file. Existing photos stay. Profile settings and matching votes may change. Restart after restore.")
                OutlinedTextField(pass,{pass=it},label={Text("Password")},singleLine=true,visualTransformation=PasswordVisualTransformation())
                if(writing)OutlinedTextField(again,{again=it},label={Text("Repeat password")},singleLine=true,visualTransformation=PasswordVisualTransformation())
            }},confirmButton={ TextButton({
                val secret=pass.toCharArray()
                target=null
                busy=true
                scope.launch{
                    try{
                        PortraitArchive.transfer(c,uri,writing,secret)
                        note=if(writing)"Studio backup verified." else "Restored. Restart Atelier to refresh your profile and references."
                        done()
                    }catch(e:Exception){note="Could not complete transfer. Check password, file, album limits and free space."}
                    finally{secret.fill(' ');busy=false}
                }
            },enabled=pass.length>=10 && (!writing||pass==again)){Text(if(writing)"Save" else "Restore")} },
            dismissButton={TextButton({target=null}){Text("Cancel")}})
    }
}

