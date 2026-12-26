package com.example

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import coil.compose.AsyncImage
import com.example.camera.*
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

@Composable internal fun Compare512(history:List<File>){
    if(history.size<2)return
    var open by remember{mutableStateOf(false)}
    OutlinedButton({open=true},Modifier.fillMaxWidth()){Text("Compare saved looks")}
    if(open)Dialog({open=false},properties=DialogProperties(usePlatformDefaultWidth=false,securePolicy=SecureFlagPolicy.SecureOn)){
        var a by remember{mutableIntStateOf(0)}
        var b by remember{mutableIntStateOf(1)}
        var right by remember{mutableStateOf(false)}
        Surface(Modifier.fillMaxSize()){
            Column(Modifier.safeDrawingPadding().padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Compare",Modifier.weight(1f),style=MaterialTheme.typography.headlineLarge)
                    TextButton({open=false}){Text("Done")}
                }
                Row(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    listOf(a,b).forEachIndexed{i,index->
                        Column(Modifier.weight(1f).clickable{right=i==1}){
                            Label((if(i==0)"A" else "B")+"  /  Look "+(index+1))
                            AsyncImage(history[index],"Look "+(index+1),Modifier.fillMaxSize().border(if(right==(i==1))2.dp else 0.dp,MaterialTheme.colorScheme.primary,RoundedCornerShape(10.dp)).padding(4.dp))
                        }
                    }
                }
                Text("Tap a side, then select its replacement below.")
                LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    itemsIndexed(history){index,f-> AsyncImage(f,"Compare look "+(index+1),Modifier.size(72.dp,102.dp).clickable{
                        if(index==a || index==b){val old=a;a=b;b=old}else if(right)b=index else a=index
                    },contentScale=ContentScale.Crop)}
                }
            }
        }
    }
}

@Composable internal fun SignatureBanner(title:String,caption:String,action:()->Unit){
    val ink=Color(0xff171411)
    val gold=Color(0xffe6c999)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(ink,Color(0xff392d23),ink)))
        .border(1.dp,Color(0xff725b41),RoundedCornerShape(18.dp)).clickable{action()}.padding(16.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Text("A T E L I E R    /    0 1",color=gold,fontSize=10.sp)
            Text(title,color=Color(0xfffff8ec),style=MaterialTheme.typography.headlineMedium)
            Text(caption,color=Color(0xffe3d4c3),style=MaterialTheme.typography.bodySmall)
        }
        Canvas(Modifier.size(66.dp)){
            val s=size.width/100
            val line=androidx.compose.ui.graphics.drawscope.Stroke(width=1.45f*s,cap=StrokeCap.Round,join=StrokeJoin.Round)
            val path=Path().apply{
                moveTo(42*s,26*s)
                cubicTo(42*s,12*s,62*s,15*s,58*s,27*s)
                cubicTo(57*s,31*s,50*s,32*s,50*s,39*s)
                lineTo(11*s,60*s)
                quadraticBezierTo(6*s,65*s,14*s,66*s)
                lineTo(86*s,66*s)
                quadraticBezierTo(94*s,65*s,89*s,60*s)
                lineTo(50*s,39*s)
            }
            drawCircle(gold.copy(alpha=.38f),46*s,style=androidx.compose.ui.graphics.drawscope.Stroke(.7f*s))
            drawPath(path,gold,style=line)
            drawLine(gold,androidx.compose.ui.geometry.Offset(28*s,51*s),androidx.compose.ui.geometry.Offset(28*s,79*s),s)
            drawLine(gold,androidx.compose.ui.geometry.Offset(72*s,51*s),androidx.compose.ui.geometry.Offset(72*s,79*s),s)
            drawArc(gold,0f,180f,false,androidx.compose.ui.geometry.Offset(28*s,39*s),androidx.compose.ui.geometry.Size(44*s,24*s),style=line)
        }
    }
}

@Composable internal fun Shelves512(all:List<CapturedGarmentPhoto>){
    var selected by remember{mutableStateOf<CapturedGarmentPhoto?>(null)}
    all.groupBy{it.category}.forEach{(cat,pieces)->
        Label(cat.key+"   /   "+pieces.size)
        LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            items(pieces,key={it.id}){p->
                Column(Modifier.width(132.dp).clickable{selected=p}){
                    PieceImage(p,Modifier.size(132.dp,162.dp))
                    Text(p.displayTitle,maxLines=2)
                    Text(if(p.inLaundry)"In laundry" else "${p.wearCount} wears",color=MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    if(all.isEmpty())Text("Scan a piece to start your shelves.")
    selected?.let{p->AlertDialog(onDismissRequest={selected=null},title={Text(p.displayTitle)},text={
        Column{PieceImage(p,Modifier.fillMaxWidth().height(260.dp));Text(listOf(p.color,p.fabric,p.pattern,p.styleNotes).filter{it.isNotBlank()}.joinToString(" · "))}
    },confirmButton={TextButton({selected=null}){Text("Done")}})}
}

@Composable internal fun Wishes512(photo:Bitmap?,title:String,price:String){
    val c=LocalContext.current
    val prefs=c.getSharedPreferences("wishlist512",0)
    val scope=rememberCoroutineScope()
    val dir=remember{File(c.noBackupFilesDir,"wishes512").apply{mkdirs()}}
    var list by remember{mutableStateOf(JSONArray(prefs.getString("list","[]")))}
    var budget by remember{mutableStateOf(prefs.getString("budget","").orEmpty())}
    var url by remember{mutableStateOf("")}
    var priority by remember{mutableStateOf(false)}
    var note by remember{mutableStateOf("")}
    var show by remember{mutableStateOf(photo!=null)}
    var saving by remember{mutableStateOf(false)}
    fun store(next:JSONArray){prefs.edit().putString("list",next.toString()).apply();list=next}
    TextButton({show=!show}){Text("Wishlist   /   "+list.length())}
    if(!show)return
    if(photo!=null){
        OutlinedTextField(url,{url=it.take(1000)},Modifier.fillMaxWidth(),label={Text("Product link (optional)")})
        FilterChip(priority,{priority=!priority},{Text("High priority")})
        Button({
            val amount=price.toDoubleOrNull()
            if(amount==null || !amount.isFinite() || amount<0){note="Enter a valid price above.";return@Button}
            if(url.isNotBlank() && (!url.startsWith("https://") || android.net.Uri.parse(url).host.isNullOrBlank())){note="Use an HTTPS product link.";return@Button}
            val id=java.util.UUID.randomUUID().toString()
            val entry=JSONObject().put("id",id).put("title",title).put("price",amount).put("date",System.currentTimeMillis()).put("url",url).put("priority",priority)
            saving=true
            scope.launch{
                try{
                    withContext(Dispatchers.IO){File(dir,id).replaceSafely{check(photo.compress(Bitmap.CompressFormat.JPEG,92,it))}}
                    store(JSONArray(list.toString()).put(entry));note="Saved privately on this phone."
                }catch(e:Exception){note="Save failed. Check available storage."}finally{saving=false}
            }
        },enabled=!saving){Text("Save to wishlist")}
    }
    if(note.isNotBlank())Text(note)
    OutlinedTextField(budget,{budget=it.take(12);prefs.edit().putString("budget",budget).apply()},Modifier.fillMaxWidth(),label={Text("Shopping budget")})
    val rows=(0 until list.length()).map{list.getJSONObject(it)}
    val latest=rows.groupBy{it.optString("url").ifBlank{it.getString("id")}}.values.map{it.last()}
    val total=latest.sumOf{it.getDouble("price")}
    Text("Total %.2f".format(total)+(budget.toDoubleOrNull()?.let{"   ·   %.2f remaining".format(it-total)}?:""))
    latest.sortedByDescending{it.optBoolean("priority")}.forEach{row->
        val image=File(dir,row.getString("id"))
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            AsyncImage(image,"Saved product",Modifier.size(76.dp))
            Column(Modifier.weight(1f)){
                Text((if(row.optBoolean("priority"))"★ " else "")+row.getString("title"))
                Text("%.2f".format(row.getDouble("price"))+" · "+DateFormat.getDateInstance().format(Date(row.getLong("date"))))
                val link=row.optString("url")
                if(link.isNotEmpty()){
                    val previous=rows.filter{it.optString("url")==link}.dropLast(1)
                    if(previous.isNotEmpty())Text("Earlier prices · "+previous.joinToString{ "%.2f".format(it.getDouble("price"))},style=MaterialTheme.typography.bodySmall)
                }
                if(link.isNotEmpty())TextButton({runCatching{c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(link)))}.onFailure{note="No browser available."}}){Text("Open product")}
            }
            TextButton({val removed=rows.filter{it===row || (row.optString("url").isNotBlank() && it.optString("url")==row.optString("url"))}
                store(JSONArray(rows-removed.toSet()));removed.forEach{File(dir,it.getString("id")).delete()}}){Text("Remove")}
        }
    }
}
