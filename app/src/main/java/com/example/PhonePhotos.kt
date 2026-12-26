package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.camera.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

internal fun photoFolder(ctx:Context, items:List<CapturedGarmentPhoto>):File {
    require(items.isNotEmpty())
    val ids=items.map{it.id}.distinct().sorted().joinToString(""){"${it.length}:$it"}
    return File(ctx.noBackupFilesDir,"outfit-photos/"+UUID.nameUUIDFromBytes(ids.toByteArray()))
}
internal fun attached(dir:File)=dir.listFiles()?.filter{it.extension=="jpg"}?.maxByOrNull{it.lastModified()}
internal fun storeOutfitPhoto(folder:File, input:File):File {
    val bitmap=checkNotNull(LocalCutout.decode(input))
    try {
        folder.mkdirs()
        val old=attached(folder)
        val dest=File(folder,"${UUID.randomUUID()}.jpg")
        dest.replaceSafely { check(bitmap.compress(Bitmap.CompressFormat.JPEG,94,it)) }
        old?.delete()
        return dest
    } finally {bitmap.recycle()}
}

@Composable
internal fun PhoneLook(items:List<CapturedGarmentPhoto>,portrait:String?,setup:()->Unit,content:@Composable (String?)->Unit) {
    val ctx=LocalContext.current
    val folder=photoFolder(ctx,items)
    val scope=rememberCoroutineScope()
    var photo by remember(folder){mutableStateOf(attached(folder))}
    var open by remember(folder){mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)}
    var error by remember(folder){mutableStateOf("")}
    var pending by androidx.compose.runtime.saveable.rememberSaveable {mutableStateOf("")}
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri->
        if(uri!=null && pending==folder.name) scope.launch {
            busy=true
            try {
                val tmp=ClothingPhotoStorage(ctx.applicationContext).importFromUri(uri)
                try {
                    photo=withContext(Dispatchers.IO){storeOutfitPhoto(folder,tmp)}
                    open=false
                } finally {tmp.delete()}
            } catch (e:Exception) {
                if(e is CancellationException) throw e
                error="Could not save this image. Try a different photo."
            } finally {busy=false}
        }
    }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        if(uri!=null && portrait!=null && pending==folder.name) scope.launch {
            busy=true
            try {
                withContext(Dispatchers.IO) {
                    val file=referenceSheet(ctx,portrait,items)
                    try { checkNotNull(ctx.contentResolver.openOutputStream(uri)).use { out->file.inputStream().use {it.copyTo(out)} } }
                    finally { file.delete() }
                }
                android.widget.Toast.makeText(ctx,"Attach the saved image in ChatGPT",android.widget.Toast.LENGTH_LONG).show()
            } catch(e:Exception) { error="Unable to export. Check your photos and storage." }
            finally {busy=false}
        }
    }
    content(photo?.path)
    OutlinedButton({error="";open=true},Modifier.fillMaxWidth().testTag("phone_look")) {
        Text(if(photo==null) "ChatGPT or outfit photo" else "Manage photo or use ChatGPT")
    }
    if(open) AlertDialog(onDismissRequest={if(!busy)open=false},title={Text("Your outfit photo")},
        text={ Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("Choose a photo of yourself wearing this look. It appears each time these pieces return. Included in encrypted studio backups, separate from the wardrobe backup.")
            Button({pending=folder.name;pick.launch("image/*")},Modifier.fillMaxWidth().testTag("phone_pick"),enabled=!busy) {
                Text(if(photo==null) "Import photo" else "Replace photo")
            }
            if(photo!=null) TextButton({
                if(photo?.delete()==true) {photo=null;open=false} else error="Could not remove photo."
            },enabled=!busy){Text("Remove from Atelier")}
            HorizontalDivider()
            Text("Try on with ChatGPT",style=MaterialTheme.typography.titleMedium)
            Text("Copy the prompt, then share one image with your portrait and these clothes to ChatGPT. Paste the prompt if missing and send. Save the result, then import it above. Internet and free limits apply. No API key.")
            if(portrait==null) OutlinedButton({open=false;setup()},Modifier.fillMaxWidth()) {Text("Choose reference photo")}
            else {
                TextButton({
                    ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Atelier",phonePrompt))
                    android.widget.Toast.makeText(ctx,"Prompt copied",android.widget.Toast.LENGTH_SHORT).show()
                }) { Text("1. Copy prompt") }
                Button({
                    scope.launch {
                        busy=true
                        try {
                            val ref=withContext(Dispatchers.IO){referenceSheet(ctx,portrait,items)}
                            ctx.startActivity(android.content.Intent.createChooser(shareSheet(ctx,ref),"Choose ChatGPT"))
                        } catch(e:Exception) {error="Could not share. Check your reference and try saving instead."}
                        finally {busy=false}
                    }
                },Modifier.fillMaxWidth(),enabled=!busy){Text("2. Share to ChatGPT")}
                TextButton({pending=folder.name;export.launch("Atelier-reference.jpg")},enabled=!busy){Text("Save reference for manual upload")}
            }
            if(busy) LinearProgressIndicator()
            if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
        }},confirmButton={TextButton({open=false},Modifier.testTag("phone_close"),enabled=!busy){Text("Close")}})
}

internal const val phonePrompt="Generate one photorealistic vertical 3:4 full-body studio photo. The person on the left is my identity and pose reference. Replace only my outfit with all the clothing shown on the right. Preserve my face, hair, proportions and skin texture. Match each garment's cut, color, fabric, print and layering with natural folds. Keep the studio framing and light, or use soft lighting and a warm gray seamless background for a casual reference. Include head and shoes. Return one photograph, no grid, text, border or extra people."

internal fun referenceSheet(ctx:Context,portrait:String,items:List<CapturedGarmentPhoto>):File {
    require(items.size in 1..12)
    val dir=File(ctx.cacheDir,"outfit-share").apply {mkdirs()}
    dir.listFiles()?.filter {System.currentTimeMillis()-it.lastModified()>3600000}?.forEach {it.delete()}
    val sheet=Bitmap.createBitmap(2160,1440,Bitmap.Config.ARGB_8888)
    try {
        val canvas=android.graphics.Canvas(sheet)
        canvas.drawColor(android.graphics.Color.WHITE)
        val paint=android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        fun fit(path:String,x:Int,y:Int,w:Int,h:Int) {
            val img=checkNotNull(LocalCutout.decode(File(path)))
            try {
                val scale=minOf((w-20f)/img.width,(h-20f)/img.height)
                val dx=(w-img.width*scale)/2
                val dy=(h-img.height*scale)/2
                canvas.drawBitmap(img,null,android.graphics.RectF(x+dx,y+dy,x+w-dx,y+h-dy),paint)
            } finally {img.recycle()}
        }
        fit(portrait,0,0,1080,1440)
        val cols=if(items.size<=2) 1 else if(items.size<=6) 2 else 3
        val width=1080/cols
        val height=1440/((items.size+cols-1)/cols)
        items.forEachIndexed {i,g->fit(g.filePath,1080+i%cols*width,i/cols*height,width,height)}
        val file=File(dir,"atelier-${UUID.randomUUID()}.jpg")
        file.replaceSafely {check(sheet.compress(Bitmap.CompressFormat.JPEG,94,it))}
        return file
    } finally {sheet.recycle()}
}

internal fun shareSheet(ctx:Context,file:File,provide:(Context,String,File)->android.net.Uri={c,a,f->
    androidx.core.content.FileProvider.getUriForFile(c,a,f)
}):android.content.Intent {
    require(file.isFile && file.canonicalFile.parentFile==File(ctx.cacheDir,"outfit-share").canonicalFile &&
        file.name.startsWith("atelier-") && file.extension=="jpg")
    val uri=provide(ctx,ctx.packageName+".outfit",file)
    return android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type="image/jpeg"
        putExtra(android.content.Intent.EXTRA_STREAM,uri)
        putExtra(android.content.Intent.EXTRA_TEXT,phonePrompt)
        clipData=android.content.ClipData("Atelier",arrayOf("image/jpeg"),android.content.ClipData.Item(uri))
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
