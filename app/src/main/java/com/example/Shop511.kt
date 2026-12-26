package com.example

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.camera.*
import com.example.ai.*
import com.example.stylist.*
import kotlinx.coroutines.*
import java.io.File

internal fun regions511(mask:FloatArray):List<Rect>{
    require(mask.size==320*320)
    val seen=BooleanArray(mask.size)
    val q=IntArray(mask.size)
    val regions=mutableListOf<Rect>()
    for(i in mask.indices){
        if(seen[i]||mask[i]<.55f)continue
        var n=0
        var head=0
        val box=Rect()
        fun visit(k:Int){
            if(k in mask.indices && !seen[k] && mask[k]>=.55f){seen[k]=true;q[n++]=k}
        }
        visit(i)
        while(head<n){
            val k=q[head++]
            val x=k%320
            val y=k/320
            box.union(x,y,x+1,y+1)
            if(x>0)visit(k-1)
            if(x<319)visit(k+1)
            visit(k-320);visit(k+320)
        }
        if(n>=900 && box.height()>22 && box.width()>22)regions.add(box)
    }
    return regions.sortedByDescending{it.width()*it.height()}.take(8).sortedBy{it.top*320+it.left}
}

internal suspend fun split511(c:android.content.Context,uri:android.net.Uri):List<File> =withContext(Dispatchers.IO){
    val file=ClothingPhotoStorage(c).importFromUri(uri)
    val folder=File(c.cacheDir,"split511").apply{mkdirs()}
    val output=mutableListOf<File>()
    try{
        folder.listFiles()?.filter{System.currentTimeMillis()-it.lastModified()>86400000}?.forEach{it.delete()}
        val image=checkNotNull(LocalCutout.decode(file))
        try{
            val boxes=regions511(LocalCutout.predict(c,image))
            require(boxes.size>=2)
            for(b in boxes){
                ensureActive()
                b.inset(-5,-5)
                b.intersect(0,0,320,320)
                val x=b.left*image.width/320
                val y=b.top*image.height/320
                val crop=Bitmap.createBitmap(image,x,y,b.right*image.width/320-x,b.bottom*image.height/320-y)
                val dest=File.createTempFile("piece",".jpg",folder)
                output.add(dest)
                try{dest.outputStream().use{check(crop.compress(Bitmap.CompressFormat.JPEG,96,it))}}finally{if(crop!==image)crop.recycle()}
            }
        }finally{image.recycle()}
        output
    }catch(e:Throwable){output.forEach{it.delete()};throw e}
    finally{file.delete()}
}

@Composable internal fun Split511(vm:ClothingCameraViewModel,enabled:Boolean){
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember{mutableStateOf(false)}
    var note by remember{mutableStateOf("")}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null)scope.launch{
            busy=true
            try{
                val pieces=split511(c,uri)
                vm.importBatch(pieces.map{android.net.Uri.fromFile(it)},"Could not open crop.")
                note="Review each of the "+pieces.size+" detected pieces before saving."
            }catch(e:CancellationException){throw e}
            catch(e:Exception){note="Try separating the pieces on a plain background or scan individually."}
            catch(e:OutOfMemoryError){note="Try a smaller photo."}
            finally{busy=false}
        }
    }
    OutlinedButton({picker.launch("image/*")},Modifier.fillMaxWidth(),enabled=enabled && !busy){
        Text(if(busy)"Finding separate pieces…" else "Split a group photo")
    }
    Text(note.ifEmpty{"Lay 2–8 garments flat with space between them."},style=MaterialTheme.typography.bodySmall)
}

internal fun expectedCost511(price:String,uses:String):Double?{
    val amount=price.toDoubleOrNull()?.takeIf{it.isFinite() && it>0}?:return null
    return amount/(uses.toIntOrNull()?.takeIf{it>0}?:return null)
}

@Composable internal fun Shop511(all:List<CapturedGarmentPhoto>,state:OutfitStylistUiState){
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    var photo by remember{mutableStateOf<Bitmap?>(null)}
    var scan by remember{mutableStateOf<LocalGarmentScanResult?>(null)}
    var category by remember{mutableStateOf(ClothingCategory.TOP)}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    var price by remember{mutableStateOf("")}
    var wears by remember{mutableStateOf("20")}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null)scope.launch{
            busy=true;message="";photo=null;scan=null
            try{
                val pair=withContext(Dispatchers.IO){
                    val src=ClothingPhotoStorage(c).importFromUri(uri)
                    try{
                        val raw=checkNotNull(LocalCutout.decode(src))
                        try{
                            val result=LocalCutout.isolate(c,raw,category)
                            val pic=result?.first?:raw
                            try{
                                val s=GarmentImageScanner.analyze(pic,result?.second?:category,result!=null)
                                val scale=512f/maxOf(pic.width,pic.height)
                                val thumb=Bitmap.createScaledBitmap(pic,(pic.width*scale).toInt().coerceAtLeast(1),(pic.height*scale).toInt().coerceAtLeast(1),true)
                                s to (if(thumb===pic)pic.copy(Bitmap.Config.ARGB_8888,false) else thumb)
                            }finally{if(pic!==raw)pic.recycle()}
                        }finally{raw.recycle()}
                    }finally{src.delete()}
                }
                scan=pair.first;photo=pair.second;category=pair.first.suggestedCategory
            }catch(e:CancellationException){throw e}
            catch(e:Exception){message="Choose a clear photo of one garment."}
            catch(e:OutOfMemoryError){message="Try a smaller image."}
            finally{busy=false}
        }
    }
    Label("Before you buy   /   Local preview")
    Text("Compare a product photo with your wardrobe before saving it to a private wishlist.")
    Button({picker.launch("image/*")},Modifier.fillMaxWidth(),enabled=!busy){Text(if(busy)"Checking garment…" else "Choose product photo")}
    if(message.isNotBlank())Text(message)
    val s=scan?:run{Wishes512(null,"","");return}
    photo?.let{Image(it.asImageBitmap(),"Product",Modifier.fillMaxWidth().height(195.dp))}
    Text(s.dominantColorName+" · "+s.pattern+" · "+s.material+" (estimated)")
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        ClothingCategory.entries.forEach{cat->FilterChip(category==cat,{category=cat},{Text(cat.key)})}
    }
    val sample=CapturedGarmentPhoto("candidate511","",category,0,color=s.dominantColorName,colorHex=s.dominantColorHex,signature=s.signature,pattern=s.pattern,fabric=s.material)
    val similar=remember(all,s,category){all.filter{it.category==category && Texture.similar(it,sample)}}
    val pairs=remember(all,s,category,state.selectedWeather,state.selectedEvent,state.selectedMood){
        WardrobeStylingEngine.generateDailyLooks(all+sample,state.selectedWeather,state.selectedEvent,state.selectedMood,false,
            forceFeatureGarmentId=sample.id,preferences=state.profile,limit=5).map{look->all.filter{it.id in look.itemIds}}.filter{it.isNotEmpty()}
    }
    val gap=all.none{it.category==category}
    Text(when{
        similar.isNotEmpty()->"Compare first · similar to "+similar.first().displayTitle
        pairs.isEmpty()->"Few matches · try another category"
        gap->"Adds a new category to your wardrobe"
        pairs.size>=3->"Versatile option for your current wardrobe"
        else->"Limited combinations with clean pieces"
    },style=MaterialTheme.typography.headlineSmall)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedTextField(price,{price=it.take(12)},Modifier.weight(1f),label={Text("Price")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
        OutlinedTextField(wears,{wears=it.filter{ch->ch.isDigit()}.take(5)},Modifier.weight(1f),label={Text("Expected wears")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
    }
    Text(expectedCost511(price,wears)?.let{"%.2f per expected wear".format(it)}?:"Enter price and expected wears to compare value.")
    Wishes512(photo,s.dominantColorName+" "+category.key,price)
    Label("Suggested pairings   /   "+pairs.size)
    pairs.forEach{pieces->
        LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){items(pieces){PieceImage(it,Modifier.size(84.dp))}}
        Text(pieces.joinToString{it.displayTitle})
    }
}
