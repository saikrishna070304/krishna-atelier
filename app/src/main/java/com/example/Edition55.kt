package com.example

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.example.ai.*
import com.example.camera.*
import com.example.stylist.*
import kotlin.math.abs

internal fun styleWords512(text:String):String{
    var s=text.lowercase()
    for((phrase,term) in mapOf("शादी" to "wedding","shaadi" to "wedding","shadi" to "wedding","बारिश" to "rain","बारिश में" to "rain","barish" to "rain","सर्दी" to "cold","ठंड" to "cold","गर्मी" to "hot","ऑफिस" to "office","काम" to "work","जूते" to "shoes","डिनर" to "dinner","नीली" to "blue","काली" to "black","शर्ट" to "shirt","पैंट" to "trousers","कुर्ता" to "kurta","साड़ी" to "saree","सुझाव" to "suggest","अलग" to "different","नया" to "different","पहन चुका" to "different","something else" to "different","wore that" to "different")) s=s.replace(phrase,term)
    return s
}

internal fun findFeature55(query:String,items:List<CapturedGarmentPhoto>):CapturedGarmentPhoto?{
    val words=query.lowercase().split(Regex("[^\\p{L}0-9]+")).filter{it.length>2 && it !in setOf("the","and","for","with","what","wear","this","make","outfit","match","five")}
    return items.map{p->
        val description=(p.displayTitle+" "+p.color+" "+p.category.key+" "+p.tags.joinToString(" ")).lowercase()
        p to words.sumOf{if(description.contains(it))it.length else 0}
    }.maxByOrNull{it.second}?.takeIf{it.second>0}?.first
}

@Composable internal fun Edition55(all:List<CapturedGarmentPhoto>,state:OutfitStylistUiState,vm:OutfitStylistViewModel,close:()->Unit,recent:Set<String>){
    val context=LocalContext.current
    val available=all.filterNot{it.inLaundry}
    var query by remember{mutableStateOf("")}
    var request by remember{mutableStateOf("")}
    var focus by remember{mutableStateOf<String?>(null)}
    var gallery by remember{mutableIntStateOf(-1)}
    var anchor by remember{mutableStateOf<String?>(null)}
    var excluded by remember{mutableStateOf(emptySet<String>())}
    var last by remember{mutableStateOf(emptyList<String>())}
    var hindi by remember{mutableStateOf(false)}
    var voiceNote by remember{mutableStateOf("")}
    fun submit(input:String){
        val normalized=styleWords512(input)
        if("different" in normalized || "another" in normalized){
            excluded=last.toSet()
            anchor=null
            request=if("office" in request || "wedding" in request || "dinner" in request) request.split(" ").filter{it in setOf("office","wedding","dinner","rain","cold","hot")}.joinToString(" ") else ""
        }else{excluded=emptySet();request=normalized;anchor=focus}
    }
    val clean=available.filterNot{it.id in excluded}.ifEmpty{available}
    val speech=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()){result->
        val spoken=result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if(!spoken.isNullOrBlank()){query=spoken.take(200);submit(query)}
    }
    val key=request.lowercase()
    var full by remember{mutableStateOf(false)}
    val featured=clean.find{it.id==anchor}?:findFeature55(request,clean)
    val event=when{
        "wedding" in key->state.selectedEvent.copy(occasionType="Wedding",dressCode="Formal")
        "date" in key || "dinner" in key->state.selectedEvent.copy(occasionType="Dinner",dressCode="Smart casual")
        "interview" in key || "office" in key || "work" in key->state.selectedEvent.copy(occasionType="Office",dressCode="Business")
        else->state.calendarPresets.firstOrNull{it.occasionType.lowercase() in key}?:state.selectedEvent
    }
    val tone=context.privatePrefs.getString("undertone512","Auto")
    val accents=when(tone){
        "Warm"->listOf("olive","camel","terracotta","cream","gold")
        "Cool"->listOf("navy","plum","blue","berry","pine")
        "Neutral"->listOf("teal","charcoal","rose","gray")
        else->emptyList()
    }
    val weather=when{
        "rain" in key->state.weatherPresets.maxByOrNull{it.precipitationChance}
        "cold" in key || "winter" in key->state.weatherPresets.minByOrNull{it.temperatureCelsius}
        "hot" in key || "summer" in key->state.weatherPresets.maxByOrNull{it.temperatureCelsius}
        else->null
    }?:state.selectedWeather
    Label("The daily edit   /   "+weather.temperatureCelsius+"° · "+weather.label)
    if(clean.isEmpty()){
        Text("Add a clean garment to personalize your edition.")
        return
    }
    OutlinedTextField(query,{query=it.take(200)},Modifier.fillMaxWidth(),label={Text("Ask your stylist")},placeholder={Text("Which shoes match my blue shirt?")})
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        listOf("Wedding","Office","Five looks","Missing pieces","Forgotten pieces","Something else").forEach{idea->
            AssistChip({query=idea;submit(idea)},{Text(idea)})
        }
    }
    clean.firstOrNull{p->accents.any{p.color.contains(it,true)}}?.let{p->
        TextButton({focus=p.id;anchor=p.id}){Text("$tone palette · Try "+p.displayTitle)}
    }
    Text("Choose a piece to build around",style=MaterialTheme.typography.titleMedium)
    LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)){
        items(clean,key={it.id}){p->
            Column(Modifier.width(92.dp).clickable{focus=if(focus==p.id)null else p.id}){
                PieceImage(p,Modifier.size(90.dp))
                Text((if(focus==p.id)"✓ " else "")+p.displayTitle,maxLines=2,style=MaterialTheme.typography.labelMedium)
            }
        }
    }
    Button({submit(query)},Modifier.fillMaxWidth()){Text("Style my wardrobe")}
    Row(verticalAlignment=Alignment.CenterVertically){
        TextButton({hindi=!hindi}){Text(if(hindi)"हिन्दी" else "English")}
        OutlinedButton({
            runCatching{speech.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,if(hindi)"hi-IN" else "en-IN")
                .putExtra(android.speech.RecognizerIntent.EXTRA_PREFER_OFFLINE,true)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))}
                .onFailure{voiceNote="No speech service found. Type a request instead."}
        }){Text(if(hindi)"बोलें" else "Voice request")}
    }
    Text(voiceNote.ifEmpty{"Your Android speech service may use the internet. Try “office in rain” or “शादी के लिए”."},style=MaterialTheme.typography.bodySmall)
    if(excluded.isNotEmpty())TextButton({excluded=emptySet()}){Text("Include previous pieces again")}
    Text("Uses your selected weather, wardrobe and ratings on this phone.",style=MaterialTheme.typography.bodySmall)
    if("missing" in key || "gap" in key){
        val gaps=WardrobeStylingEngine.analyzeWardrobeGaps(clean)
        if(gaps.isEmpty())Text("No missing staples identified.")
        gaps.forEach{Text(it.stapleTitle,style=MaterialTheme.typography.titleLarge);Text(it.reason)}
    }else if("forgotten" in key || "unworn" in key){
        val idle=StyleMemory.forgotten(clean)
        if(idle.isEmpty())Text("Everything has been in rotation recently.")
        idle.take(12).forEach{Text(it.displayTitle+"  ·  "+it.wearCount+" wears")}
    }else{
        val options=remember(request,anchor,clean,event,weather,state.selectedMood,state.profile,recent){
            WardrobeStylingEngine.generateDailyLooks(clean,weather,event,state.selectedMood,true,
                recentPlannedOrWornIds=recent,forceFeatureGarmentId=featured?.id,preferences=state.profile.copy(votes=StyleMemory.read(context)),limit=5)
                .filter{featured==null || featured.id in it.itemIds}
        }
        if(featured!=null)Text("Built around "+featured.displayTitle,style=MaterialTheme.typography.titleLarge)
        if("shoe" in key && featured!=null && featured.category!=ClothingCategory.SHOES){
            val shoes=clean.filter{it.category==ClothingCategory.SHOES}.maxByOrNull{WardrobeStylingEngine.evaluateColorHarmony(listOf(featured,it)).score}
            Text(shoes?.let{"Try "+it.displayTitle+" · "+WardrobeStylingEngine.evaluateColorHarmony(listOf(featured,it)).paletteLabel}?:"No clean shoes in this wardrobe.")
        }
        if(options.isEmpty())Text("No complete combinations yet. Try a different anchor or add complementary pieces.")
        else androidx.compose.runtime.key(request,anchor,options){
            val pager=rememberPagerState{options.size}
            Label(event.occasionType+"   /   "+(pager.currentPage+1)+" of "+options.size)
            if(!full)HorizontalPager(pager,Modifier.fillMaxWidth().height(300.dp),pageSpacing=12.dp){index->
                val option=options[index]
                Box(Modifier.graphicsLayer{alpha=1f-.4f*abs(pager.currentPage-index+pager.currentPageOffsetFraction).coerceAtMost(1f)}){
                    Board(clean.filter{it.id in option.itemIds},null,300){p->gallery=all.indexOf(p)}
                }
            }
            val current=options[pager.currentPage]
            val selected=clean.filter{it.id in current.itemIds}
            LaunchedEffect(current.itemIds){last=current.itemIds}
            if(hindi)Text("आपके लिए  ·  "+selected.joinToString{it.displayTitle})
            val rating=state.votes[StyleMemory.key(current.itemIds)]?:0
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                TextButton({full=true}){Text("Full screen")}
                TextButton({vm.vote(selected,if(rating==1)0 else 1)}){Text(if(rating==1)"Liked" else "Like")}
                TextButton({vm.vote(selected,-1)}){Text("Avoid this")}
            }
            if(full)Dialog({full=false},properties=DialogProperties(usePlatformDefaultWidth=false)){
                Surface(Modifier.fillMaxSize()){
                    Column(Modifier.safeDrawingPadding().padding(20.dp)){
                        TextButton({full=false}){Text("Back to edit")}
                        HorizontalPager(pager,Modifier.weight(1f),pageSpacing=12.dp){index->
                            val option=options[index]
                            Column{
                                Label("LOOK   /   "+(index+1)+"   ·   "+event.occasionType)
                                Text(option.harmony.paletteLabel,style=MaterialTheme.typography.headlineMedium)
                                Board(clean.filter{it.id in option.itemIds},null,340)
                                Text(option.stylingSummary)
                            }
                        }
                    }
                }
            }
            Text(current.harmony.paletteLabel,style=MaterialTheme.typography.headlineMedium)
            Text(current.stylingSummary)
            Text(if(selected.none{it.id in recent})"A fresh combination outside your last five logged outfits." else "Reuses "+selected.count{it.id in recent}+" recently worn pieces.")
            if(event.dressCode=="Formal" && selected.none{it.formality.contains("formal",true)})Text("Check the dress code. These pieces have no confirmed formal match.")
            current.rainGearNote?.let{Text(it)}
            Button({vm.mix(clean.filter{it.id in current.itemIds});close()},Modifier.fillMaxWidth()){Text("Use this combination")}
        }
    }
    OutlinedButton({gallery=0},Modifier.fillMaxWidth()){Text("Open full-screen gallery")}
    if(gallery in all.indices) Dialog({gallery=-1},properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxSize()){
            Column(Modifier.safeDrawingPadding().padding(16.dp)){
                val pages=rememberPagerState(gallery){all.size}
                val piece=all[pages.currentPage.coerceAtMost(all.lastIndex)]
                TextButton({gallery=-1}){Text("Close gallery")}
                HorizontalPager(pages,Modifier.weight(1f)){i->PieceImage(all[i],Modifier.fillMaxSize())}
                Text(piece.displayTitle,style=MaterialTheme.typography.headlineMedium)
                Text(piece.category.key+"   /   "+piece.wearCount+" wears   ·   "+(pages.currentPage+1)+" of "+all.size)
            }
        }
    }
}

@Composable internal fun Analytics55(all:List<CapturedGarmentPhoto>){
    val priced=all.filter{(it.priceAmount?:0.0)>0}
    val cost=priced.sumOf{it.priceAmount!!}
    val uses=priced.sumOf{it.wearCount}
    Label("Value   /   Recorded prices")
    Text("%.2f".format(cost)+" across "+priced.size+" pieces")
    if(uses>0)Text("%.2f".format(cost/uses)+" per recorded wear",style=MaterialTheme.typography.titleLarge)
    priced.filter{it.wearCount>0}.sortedBy{it.costPerWear}.take(5).forEach{
        Text(it.displayTitle+"   ·   %.2f per wear".format(it.costPerWear))
    }
    Label("Wear share by category")
    val total=all.sumOf{it.wearCount}.coerceAtLeast(1)
    all.groupBy{it.category.key}.forEach{(category,items)->
        val count=items.sumOf{it.wearCount}
        Text(category.replaceFirstChar{it.uppercase()}+"   ·   "+count+" wears   /   "+items.size+" pieces")
        LinearProgressIndicator(progress={count.toFloat()/total},modifier=Modifier.fillMaxWidth())
    }
    Label("Most common colors")
    Text(all.map{it.color.ifBlank{it.colorHex}}.groupingBy{it}.eachCount().entries.sortedByDescending{it.value}.take(5).joinToString("   ·   "){it.key+" × "+it.value}.ifBlank{"No colors recorded yet."})
}
