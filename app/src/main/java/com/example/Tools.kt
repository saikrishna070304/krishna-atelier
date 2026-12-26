package com.example

import android.graphics.Color as RGB
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ai.*
import com.example.camera.*
import com.example.lookbook.*
import com.example.stylist.StyleMemory
import java.text.DateFormat
import java.util.Date

@Composable
internal fun Tools(name:String,closet:ClothingCameraUiState,book:LookbookUiState,clothes:ClothingCameraViewModel,
    vm:OutfitStylistViewModel,looks:LookbookViewModel,state:OutfitStylistUiState,close:()->Unit) {
    val ctx=LocalContext.current
    BackHandler(onBack=close)
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal=20.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.padding(vertical=14.dp)) {
                Text(name,Modifier.weight(1f),style=MaterialTheme.typography.headlineLarge)
                TextButton(close,Modifier.testTag("tool_done")) {Text("Done")}
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=32.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                when(name) {
                    "Shelves" -> Shelves512(closet.savedPhotos)
                    "Shopping" -> Shop511(closet.savedPhotos,state)
                    "My edit" -> Edition55(closet.savedPhotos,state,vm,close,book.wearHistory.take(5).flatMap{it.garmentIds}.toSet())
                    "Profile" -> Profile {vm.updatePersonalization();close()}
                    "Colors" -> Palette(closet.cleanPhotos,vm)
                    "Insights" -> Insights(closet.savedPhotos,book)
                    "Activity" -> {
                        Label("Recent swipes  /  This session")
                        if(vm.undoStack.isEmpty()) Text("Pass or save a look from Home to see it here.")
                        else Button({vm.undoDecision(looks)}) {Text("Undo latest swipe")}
                        for(a in vm.undoStack) {
                            val pieces=a.ids.mapNotNull { id -> closet.savedPhotos.find {it.id==id} }
                            Text((if(a.rating>0) "Saved" else "Passed")+"   ·   "+pieces.joinToString {it.displayTitle}.ifBlank {"Unavailable"})
                        }
                        Label("Recently deleted  /  30 days")
                        if(closet.deletedPhotos.isEmpty()) Text("No deleted garments.")
                        else LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            items(closet.deletedPhotos) { p ->
                                Column {PieceImage(p,Modifier.size(108.dp));TextButton({clothes.recover(p)}) {Text("Restore")}}
                            }
                        }
                        Label("Recent wear")
                        if(book.wearHistory.isEmpty()) Text("Mark an outfit as worn to start a history.")
                        book.wearHistory.take(30).forEach {
                            Text(DateFormat.getDateInstance().format(Date(it.wornAtMillis))+"   ·   "+it.outfitTitle)
                        }
                    }
                    "Appearance" -> {
                        Label("Atelier themes")
                        var mode by remember { mutableStateOf(ctx.privatePrefs.getString("paletteMode","Gold")) }
                        val activity=generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<MainActivity>().firstOrNull()
                        for((t,c) in listOf("Gold" to 0xffd9b382,"Black" to 0xff111111,"Ivory" to 0xfff7f3eb,"Merlot" to 0xff62253d,"Midnight" to 0xff192b54,"System" to 0xff979592)) {
                            OutlinedCard({mode=t;activity?.chooseTheme(t)},Modifier.fillMaxWidth().testTag("theme_$t")) {
                                Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(30.dp).background(Color(c.toInt()),CircleShape).border(1.dp,MaterialTheme.colorScheme.outline,CircleShape))
                                    Text(if(t=="System") "Follow device theme" else t,Modifier.weight(1f))
                                    if(mode==t) Text("Selected",color=MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        var compact by remember{mutableStateOf(ctx.privatePrefs.getBoolean("compact511",false))}
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text("Hide inactive navigation labels",Modifier.weight(1f))
                            Switch(compact,{compact=it;ctx.privatePrefs.edit().putBoolean("compact511",it).apply()})
                        }
                        var swap by remember{mutableStateOf(ctx.privatePrefs.getBoolean("swap512",false))}
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text("Place Studio next to Home",Modifier.weight(1f))
                            Switch(swap,{swap=it;ctx.privatePrefs.edit().putBoolean("swap512",it).apply()})
                        }
                        Label("Home   /   First shortcut")
                        var first by remember{mutableStateOf(ctx.privatePrefs.getString("first55","Profile"))}
                        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            listOf("Profile","My edit","Shopping","Shelves","Insights","Portraits","Colors").forEach{choice->
                                FilterChip(first==choice,{first=choice;ctx.privatePrefs.edit().putString("first55",choice).apply()},{Text(choice)})
                            }
                        }
                        var remind by remember{mutableStateOf(ctx.privatePrefs.getBoolean("idle55",true))}
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text("Remind me about idle pieces",Modifier.weight(1f))
                            Switch(remind,{remind=it;ctx.privatePrefs.edit().putBoolean("idle55",it).apply()})
                        }
                        Label("Gestures")
                        var shake by remember {mutableStateOf(ctx.privatePrefs.getBoolean("shake",false))}
                        val supported=ctx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_SENSOR_ACCELEROMETER)
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(if(supported) "Shake for the next look on Home" else "No motion sensor on this device",Modifier.weight(1f))
                            Switch(shake,{shake=it;ctx.privatePrefs.edit().putBoolean("shake",it).apply()},enabled=supported)
                        }
                    }
                    "Care label" -> CareLabel()
                }
            }
        }
    }
}

@Composable
private fun Profile(done:()->Unit) {
    val ctx=LocalContext.current
    var f by remember { mutableStateOf(Fit.read(ctx)) }
    val fields=listOf("Height" to 100..240,"Chest" to 40..230,"Waist" to 35..230,"Hips" to 40..240)
    val numbers=remember {mutableStateListOf(f.height.toString(),f.chest.toString(),f.waist.toString(),f.hip.toString())}
    val valid=fields.indices.all { (numbers[it].toIntOrNull() ?: 0) in fields[it].second }
    val form=if(valid) f.copy(height=numbers[0].toInt(),chest=numbers[1].toInt(),waist=numbers[2].toInt(),hip=numbers[3].toInt()) else f
    Label("My measurements  /  Centimetres")
    Text("Measurements stay local unless you export a studio backup. Gemini fittings use your reference photo.")
    for(i in 0..2) Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        for(j in 0..1) {
            val k=i*2+j
            if(k<4) {
                val (title,range)=fields[k]
                val bad=(numbers[k].toIntOrNull() ?: 0) !in range
                OutlinedTextField(numbers[k],{v->numbers[k]=v.filter(Char::isDigit).take(3)},Modifier.weight(1f).testTag("measure_$k"),
                    singleLine=true,label={Text(title)},isError=bad,placeholder={Text("${range.first}–${range.last}")},
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            } else OutlinedTextField(if(k==4) f.size else f.shoe,{f=if(k==4) f.copy(size=it.take(14)) else f.copy(shoe=it.take(14))},
                Modifier.weight(1f),label={Text(if(k==4) "Clothing size" else "Shoe size")},singleLine=true)
        }
    }
    if(!valid) Text(fields.joinToString { "${it.first} ${it.second.first}–${it.second.last}" },color=MaterialTheme.colorScheme.error)
    Label("Palette   /   Optional undertone")
    var tone by remember{mutableStateOf(ctx.privatePrefs.getString("undertone512","Auto")?:"Auto")}
    Options(listOf("Auto","Warm","Cool","Neutral"),tone){tone=it;ctx.privatePrefs.edit().putString("undertone512",it).apply()}
    Text(when(tone){
        "Warm"->"Try olive, camel and terracotta with cream."
        "Cool"->"Try navy, berry and pine with soft white."
        "Neutral"->"Try muted teal, charcoal and rose."
        else->"Select your preference for color suggestions in My edit."
    },style=MaterialTheme.typography.bodySmall)
    Label("Preferred fit")
    Options(listOf("Regular","Fitted","Relaxed"),f.fit) {f=f.copy(fit=it)}
    Text("Tag your clothes with a fit or size, such as relaxed or size-M, to give matching items a boost.",style=MaterialTheme.typography.bodySmall)
    Button({ctx.privatePrefs.edit().putString("fit",form.encode()).apply();done()},Modifier.fillMaxWidth().testTag("save_profile"),enabled=valid) {Text("Save profile")}
    TextButton({ctx.privatePrefs.edit().remove("fit").apply();done()}) {Text("Clear personal measurements and sizes")}
}

@Composable
private fun Options(list:List<String>,value:String,change:(String)->Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        for(s in list) FilterChip(value==s,{change(s)},{Text(s)})
    }
}

internal fun colorTargets(hex:String):List<Pair<String,Int>> {
    val base=runCatching { RGB.parseColor(hex) }.getOrDefault(RGB.GRAY)
    val hsv=FloatArray(3)
    RGB.colorToHSV(base,hsv)
    fun target(hue:Float,saturation:Float,light:Float)=RGB.HSVToColor(floatArrayOf((hsv[0]+hue+360)%360,saturation,light))
    return if(hsv[1]<.1f || hsv[2]<.10f) listOf("Contrast" to if(hsv[2]>.55f) RGB.BLACK else RGB.WHITE,
        "Warm accent" to 0xffad653e.toInt(),"Cool accent" to 0xff3e6586.toInt())
    else listOf("Complement" to target(180f,hsv[1],hsv[2]),"Adjacent" to target(30f,hsv[1],hsv[2]),
        "Tonal" to target(0f,hsv[1]*.65f,if(hsv[2]>.65f) hsv[2]*.6f else .85f))
}

private fun distance(a:Int,b:Int):Int {
    fun sq(x:Int)=x*x
    return sq(RGB.red(a)-RGB.red(b))+sq(RGB.green(a)-RGB.green(b))+sq(RGB.blue(a)-RGB.blue(b))
}

@Composable
private fun Palette(clean:List<CapturedGarmentPhoto>,vm:OutfitStylistViewModel) {
    val ctx=LocalContext.current
    val colors=clean.map { it.colorHex.uppercase() }.distinct().ifEmpty {listOf("#354A77","#B8644B","#6E8277","#EED2AA","#FAFAFA")}
    var base by remember(colors) {mutableStateOf(colors.first())}
    var picks by remember {mutableStateOf(ctx.privatePrefs.getStringSet("palette",emptySet()).orEmpty().toSet())}
    Label(if(clean.isEmpty()) "Sample palette" else "Colors in your closet")
    fun shade(h:String)=runCatching {RGB.parseColor(h)}.getOrDefault(RGB.GRAY)
    LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        items(colors) { h ->
            Box(Modifier.size(56.dp).border(if(h==base) 3.dp else 0.dp,MaterialTheme.colorScheme.primary,CircleShape)
                .semantics {contentDescription=h;selected=base==h}.clickable {base=h}.padding(6.dp).background(Color(shade(h)),CircleShape))
        }
    }
    Text(base,style=MaterialTheme.typography.titleLarge)
    fun store(set:Set<String>) {
        picks=set
        ctx.privatePrefs.edit().putStringSet("palette",set).apply()
        vm.updatePersonalization()
    }
    Button({store(if(base in picks) picks-base else picks+base)}) {Text(if(base in picks) "Remove from my palette" else "Favor this shade in outfits")}
    if(picks.isNotEmpty()) TextButton({store(emptySet())}) {Text("Clear my palette (${picks.size})")}
    Label("Pairing ideas")
    val others=clean.filterNot {it.colorHex.equals(base,true)}
    for((label,c) in colorTargets(base)) {
        val match=others.minByOrNull {distance(shade(it.colorHex),c)}
        OutlinedCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(14.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(50.dp).background(Color(c),RoundedCornerShape(12.dp)))
                Column(Modifier.weight(1f)) {
                    Text(label,style=MaterialTheme.typography.titleMedium)
                    Text("#%06X".format(c and 0xffffff))
                    if(match!=null) Text("Closest · "+match.displayTitle,style=MaterialTheme.typography.bodySmall)
                }
                if(match!=null) PieceImage(match,Modifier.size(62.dp))
            }
        }
    }
}

@Composable
private fun Insights(all:List<CapturedGarmentPhoto>,book:LookbookUiState) {
    val worn=all.count { it.wearCount>0 }
    Label("Wardrobe health   /   All time")
    val distinct=book.wearHistory.map{StyleMemory.key(it.garmentIds)}.toSet()
    val rotation=distinct.flatMap{it.split("|")}.groupingBy{it}.eachCount()
    val versatile=all.count{(rotation[it.id]?:0)>=2}
    Text("$versatile pieces worn in multiple combinations")
    Text("Unworn value · %.2f".format(all.filter{it.wearCount==0}.sumOf{it.priceAmount?:0.0}))
    Label("Wardrobe utilization  /  All time")
    Text("${100*worn/all.size.coerceAtLeast(1)}%",style=MaterialTheme.typography.displayLarge)
    LinearProgressIndicator(progress={worn.toFloat()/all.size.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth())
    Text("$worn of ${all.size} pieces worn   ·   ${book.wearHistory.size} outfit logs")
    for((title,items) in listOf("Most worn" to all.filter {it.wearCount>0}.sortedByDescending {it.wearCount},
        "Unworn or idle for 30 days" to StyleMemory.forgotten(all))) {
        Label(title)
        if(items.isEmpty()) Text("No pieces in this group.")
        else LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            items(items) { p ->
                Column(Modifier.width(104.dp)) {
                    PieceImage(p,Modifier.size(104.dp))
                    Text(p.displayTitle, maxLines=2)
                    Text("${p.wearCount} wears",style=MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    val month=java.util.Calendar.getInstance().apply{set(java.util.Calendar.DAY_OF_MONTH,1);set(java.util.Calendar.HOUR_OF_DAY,0);set(java.util.Calendar.MINUTE,0);set(java.util.Calendar.SECOND,0);set(java.util.Calendar.MILLISECOND,0)}.timeInMillis
    val logs=book.wearHistory.filter{it.wornAtMillis>=month}
    val unique=logs.flatMap{it.garmentIds}.toSet()
    Label("This month   /   Wear diary")
    Text("${logs.size} outfits logged · ${unique.size} different pieces")
    Text("Value of pieces added · %.2f".format(all.filter{it.capturedAtMillis>=month}.sumOf{it.priceAmount?:0.0}))
    val pairs=logs.flatMap{log->val ids=log.garmentIds.distinct().sorted();ids.flatMapIndexed{i,id->ids.drop(i+1).map{id to it}}}.groupingBy{it}.eachCount()
    val names=all.associate{it.id to it.displayTitle}
    pairs.filterKeys{it.first in names && it.second in names}.maxByOrNull{it.value}?.let{
        Text("Favorite pair · "+names[it.key.first]+" + "+names[it.key.second]+" · "+it.value+" wears")
    }
    Text("Distinct combinations · "+logs.map{StyleMemory.key(it.garmentIds)}.distinct().size)
    Text("In laundry · "+all.count{it.inLaundry})
    all.groupingBy{it.warmthLevel.ifBlank{"Unknown warmth"}}.eachCount().forEach{(label,n)->Text("$label · $n")}
    Analytics55(all)
    Label("Favorite combinations")
    val groups=book.wearHistory.groupBy { StyleMemory.key(it.garmentIds) }
    val starred=book.savedLooks.filter {it.isFavorite}.associateBy {StyleMemory.key(it.garmentIds)}
    val keys=(starred.keys+groups.keys).sortedByDescending {groups[it].orEmpty().size}
    if(keys.isEmpty()) Text("Save or wear an outfit to see your combinations.")
    keys.take(12).forEach { k ->
        Text((if(k in starred) "★  " else "")+(starred[k]?.title ?: groups[k]?.first()?.outfitTitle.orEmpty())+"   ·   "+groups[k].orEmpty().size+" wears")
    }
}
