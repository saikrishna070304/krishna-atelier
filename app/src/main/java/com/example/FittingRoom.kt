package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import coil.compose.AsyncImage
import com.example.ai.*
import com.example.camera.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

internal fun album(c:Context,poses:Boolean=false)=File(c.noBackupFilesDir,if(poses)"poses5" else "prints5").apply{mkdirs()}
internal fun entries(dir:File)=dir.listFiles().orEmpty().filter{it.isFile && it.extension=="jpg"}.sortedByDescending{it.lastModified()}
internal fun savePrint(c:Context,b:Bitmap,pose:Boolean=false):File {
    val dir=album(c,pose)
    check(entries(dir).size < if(pose) 6 else 60) {"Album full. Remove a photo before adding another."}
    val out=File(dir,"${UUID.randomUUID()}.jpg")
    out.replaceSafely{check(b.compress(Bitmap.CompressFormat.JPEG,96,it))}
    return out
}

internal fun fittingPrompt(items:List<CapturedGarmentPhoto>,extra:Boolean,fit:String,portrait:Boolean=false):String {
    val description=studioInstructions(items,portrait)
    return buildString {
        appendLine(description)
        appendLine("Build clothing as volumes around this body. Wrap seams and motifs with perspective shortening. Let fabric bridge gaps and hang under gravity. Show compression inside bent elbows and knees, tension across the outside, and soft shadows beneath collars, cuffs, plackets and hems. Preserve sleeve style. Where a hand enters a pocket, hide inserted fingers and pull the pocket edge toward the wrist. Do not transfer product models, hangers or flat-lay creases.")
        if(!portrait) appendLine("Reconstruct original garment boundaries and remove remnants of old sleeves, waistbands and collars. Keep the original background, shadows, camera angle, skin tone, watch, jewelry, hair and face. Follow elbows and knees, preserve fingers crossing the torso and fabric tension around joints. Respect each reference including sari pleats and pallu, kurta side slits, lehenga flare and dupatta when present. Do not invent accessories.")
        appendLine("Use a $fit presentation within the garment's original construction. Preserve exact printed lettering, stitching, button count and fabric weight from the product references. Keep hands anatomically correct in front of the clothing, with clear individual fingers. Recompute cast shadows and drape around the body. Do not paste flat swatches.")
        if(extra) appendLine("Exception: image ${items.size+2}, the last image, is a SECOND VIEW OF THE PERSON, not a garment. Use it only to confirm identity and proportions. Ignore its clothing and pose. Image 1 alone determines pose and composition.")
    }
}

internal suspend fun fitOnce(client:GeminiClient,pose:String,second:String?,items:List<CapturedGarmentPhoto>,fit:String,pro:Boolean,portrait:Boolean,fourK:Boolean):Bitmap=withContext(Dispatchers.IO){
    require(items.size in 1..6 && items.none{it.inLaundry})
    val refs=mutableListOf<Bitmap>()
    try {
        val paths=listOf(pose)+items.map{it.filePath}+listOfNotNull(second)
        paths.forEachIndexed { i,path ->
            ensureActive()
            val src=checkNotNull(LocalCutout.decode(File(path))){"A reference is missing. Re-select the pose or garment."}
            val limit=if(i==0) 1600 else if(pro) 1280 else 1024
            val scale=minOf(1f,limit.toFloat()/maxOf(src.width,src.height))
            val image=Bitmap.createScaledBitmap(src,maxOf(1,(src.width*scale).toInt()),maxOf(1,(src.height*scale).toInt()),true)
            if(src!==image) src.recycle()
            if(i in 1..items.size && image.hasAlpha()){
                val flat=Bitmap.createBitmap(image.width,image.height,Bitmap.Config.ARGB_8888)
                android.graphics.Canvas(flat).apply {drawColor(android.graphics.Color.WHITE);drawBitmap(image,0f,0f,null)}
                image.recycle()
                refs.add(flat)
            } else refs.add(image)
        }
        client.generateTryOnImage(fittingPrompt(items,second!=null,fit,portrait),refs,true,pro,fourK)
    } finally {refs.forEach{it.recycle()}}
}

@Composable
internal fun FittingRoom(primary:String?,items:List<CapturedGarmentPhoto>,ready:Boolean,save:(String)->Boolean,automatic:Boolean,key:String,updateKey:(String)->Unit) {
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    var refresh by remember {mutableIntStateOf(0)}
    val poses=remember(primary,refresh){listOfNotNull(primary?.let{File(it)})+entries(album(c,true))}
    val history=remember(refresh){entries(album(c))}
    var selected by remember(primary){mutableStateOf<File?>(null)}
    val active=selected?.takeIf{it in poses}?:poses.firstOrNull()
    var useSecond by remember(active){mutableStateOf(false)}
    val other=if(useSecond) poses.firstOrNull{it!=active} else null
    var portrait by remember {mutableStateOf(true)}
    var quality by remember {mutableStateOf("Flash 1K")}
    val pro=quality!="Flash 1K"
    val fourK=quality=="Pro 4K"
    var fit by remember {mutableStateOf("Natural")}
    var busy by remember {mutableStateOf(false)}
    var note by remember {mutableStateOf("")}
    var localFit by remember{mutableStateOf<Cut51?>(null)}
    var result by remember {mutableStateOf<Bitmap?>(null)}
    var viewer by remember {mutableStateOf<File?>(null)}
    var confirming by remember {mutableStateOf(false)}
    var deleting by remember {mutableStateOf<File?>(null)}
    var saved by remember {mutableStateOf(false)}
    var saving by remember {mutableStateOf(false)}
    val add=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()){ uri->
        if(uri!=null)scope.launch{
            busy=true
            try {
                val tmp=ClothingPhotoStorage(c.applicationContext).importFromUri(uri)
                try {
                    selected=withContext(Dispatchers.IO) {
                        val photo=checkNotNull(LocalCutout.decode(tmp))
                        try {savePrint(c,photo,true)} finally {photo.recycle()}
                    }
                    refresh++
                    note=""
                } finally {tmp.delete()}
            }catch(e:Exception){note="Cannot add this pose. Check the photo and the six-pose limit."}
            finally {busy=false}
        }
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Label("Signature   /   Fitting room")
            Text("Your fitting",style=MaterialTheme.typography.headlineLarge)
            Text("Choose a pose. Your daily photo stays unchanged. Fit is a visual estimate.",style=MaterialTheme.typography.bodySmall)
            if(poses.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                poses.forEach {file->
                    val shape=RoundedCornerShape(12.dp)
                    AsyncImage(file,if(file.path==primary)"Daily pose" else "Alternate pose",
                        Modifier.size(82.dp,110.dp).clip(shape).border(if(file==active)3.dp else 1.dp,if(file==active)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,shape)
                            .clickable(enabled=!busy){selected=file}.padding(4.dp),contentScale=ContentScale.Fit)
                }
            }
            Row {
                TextButton({add.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!busy && poses.count{it.path!=primary}<6){Text("Add pose")}
                if(active!=null && active.path!=primary) TextButton({deleting=active},enabled=!busy){Text("Remove pose")}
            }
            if(!LOCAL_AI_ONLY && poses.size>1) Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(useSecond,{useSecond=it},enabled=!busy)
                Text("Include a second pose for identity",style=MaterialTheme.typography.bodySmall)
                if(other!=null) AsyncImage(other,"Second reference",Modifier.size(40.dp))
            }
            StudioControl(active,items,busy,{busy=it}){image->localFit=null;result=image;saved=false;note=""}
            if(items.isEmpty()) Text("Choose clothes on Home or Studio first.") else {
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    items.forEach{PieceImage(it,Modifier.size(62.dp))}
                }
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    listOf("Natural","Relaxed","Tailored","Oversized").forEach {f-> FilterChip(fit==f,{fit=f},{Text(f)},enabled=!busy) }
                }
                OfflineControl(active,items,fit,busy,{busy=it},{note=it}){image,cut->localFit=cut;result=image;saved=false}
            if(!LOCAL_AI_ONLY){
                HorizontalDivider()
                Label("02   /   Photorealistic · Online")
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    FilterChip(portrait,{portrait=true},{Text("Studio Portrait")},enabled=!busy)
                    FilterChip(!portrait,{portrait=false},{Text("Original setting")},enabled=!busy)
                }
                Text(if(portrait) "Soft light on warm grey. Choose a head-to-toe pose with both shoes visible." else "Keep the lighting and background of your pose.",style=MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    listOf("Flash 1K","Pro 2K","Pro 4K").forEach {q->
                        FilterChip(quality==q,{quality=q},{Text(q)},enabled=!busy)
                    }
                }
                if(fourK) Text("4K can cost more and needs extra memory. Try 2K on smaller phones.",style=MaterialTheme.typography.bodySmall)
                if(!ready) OutlinedTextField(key,{updateKey(it.trim())},Modifier.fillMaxWidth(),singleLine=true,
                    label={Text("Personal Gemini API key")},visualTransformation=PasswordVisualTransformation())
                Text("Uses Google Gemini. Your key is stored on this phone. Each generation can cost money.",style=MaterialTheme.typography.bodySmall)
                if(automatic) Text("Automatic portraits are also on. Pause them below for single requests only.")
                Button({confirming=true},Modifier.fillMaxWidth().testTag("fit_once"),
                    enabled=!busy && active!=null && items.size<=6 && items.none{it.inLaundry} && (ready||key.isNotBlank())){Text("Review one-time request")}
                if(items.size>6) Text("Select at most six garments.")
            }
            }
            if(busy){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Preparing your fitting…")}
            if(note.isNotBlank()) Text(note,style=MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            Text("Portrait gallery · ${history.size}/60",style=MaterialTheme.typography.titleMedium)
            if(history.isEmpty()) Text("Save a fitting here to keep it on this phone.",style=MaterialTheme.typography.bodySmall)
            else Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                history.forEach{file-> AsyncImage(file,"View portrait",Modifier.size(86.dp,116.dp).clip(RoundedCornerShape(12.dp)).clickable{viewer=file},contentScale=ContentScale.Crop)}
            }
            Compare512(history)
            PortraitTransfer { refresh++ }
        }
    }
    if(!LOCAL_AI_ONLY && confirming && active!=null) AlertDialog(onDismissRequest={confirming=false},title={Text("Send this look to Google?")},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row { listOfNotNull(active,other).forEach { AsyncImage(it,"Photo to send",Modifier.size(84.dp,112.dp)) } }
            Text("Gemini will receive the pictured pose(s), ${items.size} garment photos and descriptions, and your ${fit.lowercase()} styling choice. This sends one $quality request with ${if(portrait)"studio lighting and a new background" else "your original setting"}. Usage charges may apply.")
        }
    },confirmButton={TextButton({
        confirming=false
        if(!ready && !save(key)){note="Cannot save the key on this device.";return@TextButton}
        updateKey("")
        busy=true
        note="Creating one fitting…"
        scope.launch {
            try {
                localFit=null
                result=fitOnce(GeminiClient(GeminiSettingsStore(c.applicationContext)),active.path,other?.path,items,fit,pro,portrait,fourK)
                saved=false
                note=""
            } catch(e:ImageQuota){note="No image quota available. Check Google AI Studio or use local previews."}
            catch(e:TimeoutCancellationException){note="Request timed out. Check usage before retrying."}
            catch(e:CancellationException){throw e}
            catch(e:IllegalStateException){note=e.message?:"No image was returned."}
            catch(e:OutOfMemoryError){note="Low memory. Try Flash with fewer pieces."}
            catch(e:Exception){note="No image received. Check your connection and model access."}
            finally {busy=false}
        }
    }){Text("Generate once")}},dismissButton={TextButton({confirming=false}){Text("Cancel")}})
    val shot=result
    val file=viewer
    if(shot!=null || file!=null) {
        val close={result=null;viewer=null;localFit=null;Unit}
        val controls=localFit
        if(shot!=null && controls!=null && active!=null){
            Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false,securePolicy=SecureFlagPolicy.SecureOn)){
                Surface(Modifier.fillMaxSize()){FitEditor(shot,active,items,controls,close){refresh++}}
            }
            return
        }
        var amount by remember(shot){mutableFloatStateOf(0f)}
        var problem by remember{mutableStateOf("")}
        Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false,securePolicy=SecureFlagPolicy.SecureOn)){
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.safeDrawingPadding().padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    Text(if(shot!=null)"Your fitting" else "Saved portrait",style=MaterialTheme.typography.headlineSmall)
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        if(shot==null) AsyncImage(file,"Portrait",Modifier.fillMaxSize())
                        else {
                            Image(shot.asImageBitmap(),"Generated outfit",Modifier.fillMaxSize())
                            val bg=MaterialTheme.colorScheme.surface
                            AsyncImage(active,"Original pose",Modifier.fillMaxSize().drawWithContent {
                                val x=size.width*amount
                                clipRect(left=0f,top=0f,right=x,bottom=size.height) { drawRect(bg);this@drawWithContent.drawContent() }
                                if(amount>0 && amount<1)drawLine(Color.White,androidx.compose.ui.geometry.Offset(x,0f),androidx.compose.ui.geometry.Offset(x,size.height),3f)
                            })
                        }
                    }
                    if(shot!=null){
                        Text("Slide to reveal the original pose",style=MaterialTheme.typography.bodySmall)
                        Slider(amount,{amount=it})
                        Button({ saving=true;scope.launch {
                            try {withContext(Dispatchers.IO){savePrint(c,shot)};saved=true;refresh++}
                            catch(e:Exception){problem="Could not save. Check storage and the 60-photo limit."}
                            finally{saving=false}
                        } },Modifier.fillMaxWidth(),enabled=!saved && !saving){Text(if(saved)"Saved to gallery" else "Save to gallery")}
                    } else TextButton({deleting=file}){Text("Delete portrait")}
                    if(problem.isNotEmpty()) Text(problem)
                    OutlinedButton(close,Modifier.fillMaxWidth()){Text(if(shot!=null && !saved)"Discard and close" else "Close")}
                }
            }
        }
    }
    deleting?.let{target-> AlertDialog(onDismissRequest={deleting=null},title={Text("Remove this photo?")},text={Text("This removes its copy in Atelier. Existing backup files will keep their copies.")},
        confirmButton={TextButton({if(target.delete()){refresh++;viewer=null;if(selected==target)selected=null}else note="Photo could not be removed.";deleting=null}){Text("Remove")}},
        dismissButton={TextButton({deleting=null}){Text("Cancel")}})}
}


