package com.example

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.example.ai.*
import com.example.camera.*
import com.example.lookbook.*
import com.example.stylist.*
import com.example.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

private val rounded = RoundedCornerShape(22.dp)

@Composable
internal fun Label(text: String) {
    Text(text.uppercase(),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelSmall,letterSpacing=1.6.sp)
}

@Composable
private fun ScanArt() {
    Canvas(Modifier.size(152.dp)) {
        val u = size.minDimension/100f
        drawCircle(ChampagneGold.copy(.075f),48*u)
        val shirt = Path().apply {
            moveTo(39*u,25*u)
            cubicTo(42*u,36*u,58*u,36*u,61*u,25*u)
            lineTo(72*u,29*u); lineTo(84*u,43*u)
            lineTo(73*u,52*u); lineTo(68*u,46*u)
            lineTo(68*u,76*u); lineTo(32*u,76*u)
            lineTo(32*u,46*u); lineTo(27*u,52*u)
            lineTo(16*u,43*u); lineTo(28*u,29*u); close()
        }
        drawPath(shirt, Brush.verticalGradient(listOf(ChampagneGold,ChampagneMuted)))
        drawPath(shirt,WarmAlabaster.copy(.7f),style=Stroke(u))
        for (x in listOf(8,92)) for (y in listOf(8,92)) {
            val p = Offset(x*u,y*u)
            drawLine(ChampagneGold,p,Offset((if (x==8) 20 else 80)*u,y*u),u)
            drawLine(ChampagneGold,p,Offset(x*u,(if (y==8) 20 else 80)*u),u)
        }
        drawLine(WarmAlabaster,Offset(6*u,58*u),Offset(94*u,58*u),1.1f*u)
    }
}

@Composable
internal fun Today(scan: Boolean, closet: ClothingCameraUiState, state: OutfitStylistUiState,
    book: LookbookUiState, clothes: ClothingCameraViewModel, vm: OutfitStylistViewModel,
    looks: LookbookViewModel, privacy: () -> Unit, daily:DailyFrame?, form:()->Unit, go: (AtelierDestination) -> Unit, nav: @Composable () -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) {
        clothes.importBatch(it,"Could not open this photo.")
    }
    val weather = state.selectedWeather
    val clean = closet.cleanPhotos
    val today = WardrobeStylingEngine.todayDateKey()
    val plan = book.plannedOutfits.firstOrNull { it.dateKey == today }
    val items = state.resolveSelectedGarments(clean)
    var change by remember { mutableStateOf(false) }
    var tool by rememberSaveable(scan) { mutableStateOf("") }
    var picking by remember { mutableStateOf<ClothingCategory?>(null) }

    val context=LocalContext.current
    if(tool.isNotBlank()) {
        Tools(tool,closet,book,clothes,vm,looks,state) {tool=""}
        return
    }
    if(!scan && items.isNotEmpty() && context.privatePrefs.getBoolean("shake",false)) Shake(vm::nextLook)
    picking?.let { SwapDialog(items,clean,it,vm){picking=null} }
    if (change) ContextPicker(state,vm,clean) { change = false }
    Scaffold(bottomBar=nav) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).testTag("home_feed"),
            contentPadding = PaddingValues(horizontal=20.dp, vertical=18.dp),
            verticalArrangement=Arrangement.spacedBy(18.dp)) {
            item {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label(if (scan) "Atelier   /   Closet" else "KRISHNA   /   SIGNATURE")
                        Text(if (scan) "Scan a piece" else "Atelier",style=MaterialTheme.typography.displayLarge)
                    }
                    OutlinedButton(privacy,Modifier.testTag("privacy")) {
                        Icon(Icons.Outlined.Lock,null,Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Privacy")
                    }
                }
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    for(t in if(scan) listOf("Care label","Profile") else listOf("Profile","Colors","Insights","Portraits","Activity","Appearance","Care label","My edit","Shopping","Shelves").sortedByDescending{it==context.privatePrefs.getString("first55","")})
                        OutlinedButton({if(t=="Portraits") form() else tool=t},Modifier.testTag("tools_$t"),contentPadding=PaddingValues(horizontal=15.dp)) {Text(t)}
                }
            }
            if (scan || closet.savedPhotos.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().clip(rounded).background(Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.surfaceVariant,MaterialTheme.colorScheme.surface))).padding(20.dp),
                        horizontalAlignment=Alignment.CenterHorizontally,
                        verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        ScanArt()
                        Text(if (scan) "One piece per photo" else "Start your closet",style=MaterialTheme.typography.headlineMedium)
                        Text(if (scan) "Lay it flat in soft light. Use a plain, contrasting surface and leave space around the edges."
                            else "Photograph a piece or choose up to 30 photos. Check each cutout before saving.",
                            style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Button({ go(AtelierDestination.CAMERA) },Modifier.fillMaxWidth().height(52.dp),enabled=!closet.isCapturing) {
                            Icon(Icons.Outlined.PhotoCamera,null)
                            Spacer(Modifier.width(8.dp))
                            Text("Open camera")
                        }
                        OutlinedButton({ picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            Modifier.fillMaxWidth().height(52.dp).testTag("home_import"),enabled=!closet.isCapturing) {
                            Icon(Icons.Outlined.PhotoLibrary,null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (closet.isCapturing) "Opening…" else "Choose photos")
                        }
                        if(scan)Split511(clothes,!closet.isCapturing && closet.pendingReviewPhoto==null)
                        Text("Scans run on this device",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
                    }
                }
                closet.errorMessage?.let { item { Text(it,color=ErrorCoral) } }
                if (scan) item {
                    Text("Check the details",style=MaterialTheme.typography.headlineSmall)
                    Text("Switch between the cutout and original. Use Refine edges to remove a hanger or restore missing fabric. Skip a photo to continue the batch.",
                        color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!scan) {
                if(clean.isNotEmpty())item{
                    SignatureBanner("The fitting room",clean.size.toString()+" pieces   ·   "+state.selectedMood.shortLabel+"   ·   Try on"){form()}
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        TextButton({tool="My edit"}){Text("My daily edit")}
                        TextButton({tool="Shopping"}){Text("Before you buy")}
                        TextButton({tool="Shelves"}){Text("Shelves  ↗")}
                    }
                }
                item {
                    Surface(onClick={change=true},color=MaterialTheme.colorScheme.surfaceVariant,shape=rounded,modifier=Modifier.testTag("home_context")) {
                        Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Label(if (weather.isLive) weather.locationName else "Weather preset")
                                Text("${weather.temperatureCelsius}°  ·  ${weather.label}",style=MaterialTheme.typography.titleLarge)
                                Text("${state.selectedEvent.occasionType}  /  ${state.selectedMood.shortLabel}",color=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Outlined.Tune,"Weather, plans and mood",tint=MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (state.isSyncingWeather) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else state.weatherSyncNote?.let { Text(it,style=MaterialTheme.typography.bodySmall) }
                }
                if (closet.savedPhotos.isEmpty()) item {
                    TextButton(privacy,Modifier.fillMaxWidth()) { Text("Restore a closet backup") }
                }
                if (plan != null) item {
                    val planned = plan.garmentIds.mapNotNull { id -> clean.find { it.id==id } }
                    OutlinedCard(onClick={go(AtelierDestination.CALENDAR)}, modifier=Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Label("On your calendar")
                            Text(plan.outfitTitle,style=MaterialTheme.typography.titleLarge)
                            Text(if (planned.size == plan.garmentIds.size) planned.joinToString(" · ") { it.displayTitle }
                                else "A planned piece is unavailable. Check your calendar.")
                        }
                    }
                }
                if (items.isNotEmpty()) item {
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text("Today's look",Modifier.weight(1f),style=MaterialTheme.typography.headlineLarge)
                        Label(SimpleDateFormat("dd MMM",Locale.getDefault()).format(Date()))
                    }
                    Spacer(Modifier.height(10.dp))
                    if(daily==null) (state.tryOnState as? VirtualTryOnState.Success)?.let { preview ->
                        Image(preview.previewBitmap.asImageBitmap(),"Outfit preview",Modifier.fillMaxWidth().height(390.dp).clickable {form()})
                    }
                    if(daily==null) PhoneLook(items,closet.userPortraitPath,{form()}) { local ->
                        SwipeBoard(items,state,vm,looks,book,null,local,{picking=it}) { form() }
                    } else SwipeBoard(items,state,vm,looks,book,daily,null,{picking=it}) { form() }
                    OutlinedButton(form,Modifier.fillMaxWidth().testTag("open_fitting")) { Text("Fitting room & gallery") }
                    val harmony=WardrobeStylingEngine.evaluateColorHarmony(items)
                    Label("Color harmony   /   "+harmony.score+"   ·   "+harmony.paletteLabel)
                    Text(items.joinToString("  ·  ") { it.displayTitle },Modifier.padding(vertical=10.dp),
                        style=MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Button({go(AtelierDestination.STYLIST)},Modifier.weight(1f).testTag("open_studio")) { Text("Edit in Studio") }
                        if (state.dailyLooks.size > 1) OutlinedButton(vm::nextLook) { Text("Next look") }
                    }
                    Reason(items,state)
                    Feedback(items,state,vm)
                }
                if (closet.savedPhotos.isNotEmpty()) item {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text("${clean.size} ready  ·  ${closet.laundryCount} in laundry", Modifier.weight(1f), color=MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton({go(AtelierDestination.CLOSET)}) { Text("My closet") }
                    }
                }
                val forgotten = StyleMemory.forgotten(clean)
                if (forgotten.isNotEmpty() && context.privatePrefs.getBoolean("idle55",true)) item {
                    Text("Back in rotation",style=MaterialTheme.typography.headlineMedium)
                    Text("Unworn or last worn over a month ago",color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                    LazyRow(Modifier.padding(top=12.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        items(forgotten.take(12),key={ it.id }) { piece ->
                            Column(Modifier.width(132.dp).clickable {
                                vm.styleSpecificGarmentToday(piece,clean)
                                go(AtelierDestination.STYLIST)
                            }) {
                                PieceImage(piece,Modifier.size(132.dp))
                                Text(piece.displayTitle,maxLines=1,overflow=TextOverflow.Ellipsis)
                                Text("Style this",color=MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                if (clean.isNotEmpty()) item {
                    Column(Modifier.fillMaxWidth().clip(rounded).background(MaterialTheme.colorScheme.surface).padding(18.dp),
                        verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Label("Your style profile")
                        val shades = state.profile.top(state.profile.colors)
                        val styles = state.profile.top(state.profile.styles)
                        if (shades.isNotBlank()) Text(shades,style=MaterialTheme.typography.titleLarge)
                        if (styles.isNotBlank()) Text(styles)
                        Text("${state.votes.size} rated  ·  ${book.savedLooks.count { it.isFavorite }} favorites  ·  ${book.wearHistory.size} wears",
                            style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Based on your feedback, favorites and wear history. Stored on this phone.",
                            style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton({looks.selectPlannerSubTab(PlannerSubTab.LOOKBOOKS);go(AtelierDestination.PLANNER)}) { Text("Open saved looks") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextPicker(s: OutfitStylistUiState, vm: OutfitStylistViewModel, clean: List<CapturedGarmentPhoto>, close: () -> Unit) {
    var city by remember { mutableStateOf("") }
    var venue by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=close,title={Text("Plans for today")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Label("Weather")
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                s.weatherPresets.forEach { w ->
                    FilterChip(w==s.selectedWeather,{vm.selectWeather(w,clean)},{Text("${w.label} ${w.temperatureCelsius}°")})
                }
            }
            OutlinedTextField(city,{city=it},label={Text("City for live weather")},singleLine=true)
            TextButton({vm.syncWeatherByCity(city.trim(),clean);close()},enabled=city.isNotBlank()) { Text("Check city weather") }
            Label("Occasion")
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                s.calendarPresets.forEach { e ->
                    FilterChip(e==s.selectedEvent,{vm.selectCalendarEvent(e,clean)},{Text(e.occasionType)})
                }
            }
            OutlinedTextField(venue,{venue=it.take(100)},label={Text("Destination, e.g. beach")},singleLine=true)
            Label("Mood")
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                StyleMood.entries.forEach { m ->
                    FilterChip(m==s.selectedMood,{vm.selectMood(m,clean)},{Text(m.shortLabel)})
                }
            }
        }
    },confirmButton={TextButton({
        if (venue.isNotBlank()) vm.addCustomCalendarEvent(venue,"Today",s.selectedEvent.occasionType,s.selectedEvent.dressCode,venue,clean)
        close()
    }) { Text("Done") }})
}

@Composable
internal fun PieceImage(piece: CapturedGarmentPhoto, modifier: Modifier) {
    AsyncImage(File(piece.filePath), piece.displayTitle, modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xfff6f4ef)),
        contentScale=ContentScale.Fit)
}

@Composable
internal fun Board(items: List<CapturedGarmentPhoto>, preview: String?, height: Int,onPiece:((CapturedGarmentPhoto)->Unit)?=null) {
    val frame = Modifier.fillMaxWidth().height(height.dp).clip(rounded).background(Color(0xfff6f4ef))
    if (preview != null && File(preview).isFile) AsyncImage(File(preview),"Try-on preview",frame,contentScale=ContentScale.Fit)
    else Row(frame.padding(6.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        val columns = if (items.size > 1) 2 else 1
        for (i in 0 until columns) Column(Modifier.weight(1f), verticalArrangement=Arrangement.spacedBy(4.dp)) {
            items.filterIndexed { j,_ -> j%columns == i }.forEach { piece ->
                PieceImage(piece,Modifier.fillMaxWidth().weight(1f).then(if(onPiece==null) Modifier else Modifier.clickable { onPiece(piece) }))
            }
        }
    }
}

@Composable
private fun Feedback(items: List<CapturedGarmentPhoto>, state: OutfitStylistUiState, vm: OutfitStylistViewModel) {
    val vote = state.votes[StyleMemory.key(items.map { it.id })] ?: 0
    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        for (value in listOf(1,-1)) FilterChip(vote==value,
            { vm.vote(items,if (vote==value) 0 else value) },
            { Text(if (value==1) "Like" else "Less like this") },Modifier.testTag("vote_$value"),
            leadingIcon={Icon(if (value==1) Icons.Outlined.ThumbUp else Icons.Outlined.ThumbDown,null,Modifier.size(16.dp))})
    }
}

@Composable
private fun Reason(items: List<CapturedGarmentPhoto>, s: OutfitStylistUiState) {
    val palette = WardrobeStylingEngine.evaluateColorHarmony(items)
    val line = buildList {
        if (items.size > 1) {
            val colors = items.map { it.color }.filter { it.isNotBlank() }.distinct().joinToString(", ")
            add(palette.paletteLabel + if (colors.isBlank()) "." else " · $colors.")
        }
        val style = items.firstOrNull { p ->
            val labels = (p.tags + p.aesthetic.lowercase() + p.formality.lowercase() + p.fabric.lowercase())
            labels.any { it in s.selectedMood.preferredTags }
        }
        if (style != null) add("${style.displayTitle} suits your ${s.selectedMood.shortLabel.lowercase()} mood.")
        val outer = items.firstOrNull { it.category==ClothingCategory.OUTERWEAR }
        if (WardrobeStylingEngine.isRainyWeather(s.selectedWeather)) add(
            items.find { it.effectiveRainGear }?.let { "${it.displayTitle} adds rain protection." } ?: "Rain is likely. Take an umbrella.")
        if (outer!=null && s.selectedWeather.feelsLikeCelsius < 19) add("${outer.displayTitle} adds a layer for ${s.selectedWeather.temperatureCelsius}°C.")
        items.maxByOrNull { s.profile.bonus(it) }?.takeIf { s.profile.bonus(it)>0 }?.let { add("${it.displayTitle} matches your style profile.") }
        StyleMemory.forgotten(items).firstOrNull()?.let { add("Give ${it.displayTitle} a turn in the rotation.") }
        if (items.none { it.category==ClothingCategory.DRESS } &&
            !items.map { it.category }.containsAll(listOf(ClothingCategory.TOP,ClothingCategory.BOTTOM)))
            add("This is a starting piece. Add a matching top or bottom for a full look.")
    }
    Column(Modifier.padding(top=12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text("Why this outfit works",style=MaterialTheme.typography.titleLarge)
        Text(line.joinToString(" ").ifBlank { "Selected for ${s.selectedEvent.occasionType} in ${s.selectedWeather.label}." },
            color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun OutfitEditor(portrait: String?, clean: List<CapturedGarmentPhoto>, s: OutfitStylistUiState, vm: OutfitStylistViewModel,
    looks: LookbookViewModel, book: LookbookUiState,daily:DailyFrame?,onDress:()->Unit,onCanvas:()->Unit) {
    val pieces = s.resolveSelectedGarments(clean)
    var picking by remember { mutableStateOf<ClothingCategory?>(null) }
    val ids = pieces.map { it.id }
    val pin = s.pinned
    val current = (s.recommendationState as? StylistRecommendationState.Success)?.recommendation
    val preview = (s.tryOnState as? VirtualTryOnState.Success)?.savedImagePath
    val existing = book.savedLooks.firstOrNull { it.garmentIds.toSet()==ids.toSet() && (preview == null || it.tryOnImagePath==preview) }
    val generating = s.tryOnState is VirtualTryOnState.Generating

    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        if (pieces.isNotEmpty()) {
            if(daily!=null && pin==null) PortraitCard(daily,vm)
            else if (pin == null) PhoneLook(pieces,portrait,onDress) { local ->
                Board(pieces,local ?: preview,if(local==null) 236 else 400) { if(!generating) picking=it.category }
            }
            else {
                val left = pin.ids.mapNotNull { id -> clean.find { it.id==id } }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Label("A  /  Pinned")
                        Board(left,pin.preview,220)
                        Text(left.joinToString(" · ") { it.displayTitle },style=MaterialTheme.typography.bodySmall)
                    }
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Label("B  /  Current")
                        if(daily!=null) PortraitCard(daily,vm) else Board(pieces,preview,220) { if(!generating) picking=it.category }
                        Text(pieces.joinToString(" · ") { it.displayTitle },style=MaterialTheme.typography.bodySmall)
                    }
                }
                if (pin.ids.toSet()==ids.toSet()) Text("Change a piece below to compare the two looks.",color=MaterialTheme.colorScheme.primary)
                else TextButton({vm.mix(left)},enabled=!generating) { Text("Use pieces from A") }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                OutlinedButton({vm.pin(if (pin==null) PinnedOutfit(ids,current?.outfitTitle.orEmpty(),preview) else null)},
                    Modifier.weight(1f).testTag("pin"),enabled=!generating) { Text(if (pin==null) "Compare" else "Unpin A") }
                Button({
                    if (existing != null) looks.toggleFavorite(existing.id)
                    else looks.saveLook(current?.outfitTitle.orEmpty(),ids,s.selectedEvent.occasionType,s.selectedWeather.label,
                        current?.stylingSummary.orEmpty(),preview)
                },Modifier.weight(1f).testTag("favorite")) {
                    Icon(if (existing?.isFavorite==true) Icons.Outlined.Check else Icons.Outlined.FavoriteBorder,null,Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (existing?.isFavorite==true) "Saved" else "Favorite")
                }
            }
            Button(onDress,Modifier.fillMaxWidth(),enabled=!generating) {Text("Fitting room & portraits")}
            OutlinedButton(onCanvas,Modifier.fillMaxWidth().testTag("canvas_open"),enabled=!generating) { Text("Flat lay canvas") }
        }
        Label("Add or swap a piece")
        LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            items(ClothingCategory.entries.filter { t -> clean.any { it.category==t } }) { type ->
                val chosen = pieces.firstOrNull { it.category==type }
                OutlinedCard({picking=type},Modifier.width(112.dp).testTag("swap_${type.key}"),enabled=!generating) {
                    Column(Modifier.padding(8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        if (chosen != null) PieceImage(chosen, Modifier.fillMaxWidth().height(86.dp))
                        else Box(Modifier.fillMaxWidth().height(86.dp),contentAlignment=Alignment.Center) {
                            Icon(Icons.Outlined.Add,null,tint=MaterialTheme.colorScheme.primary)
                        }
                        Text(type.key.replaceFirstChar(Char::uppercase),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                        Text(chosen?.displayTitle ?: "Add",maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (pieces.isNotEmpty()) {
            Reason(pieces,s)
            Feedback(pieces,s,vm)
            if (s.dailyLooks.size > 1) TextButton(vm::nextLook, enabled=!generating) { Text("Try another combination") }
        }
    }
    picking?.let { SwapDialog(pieces,clean,it,vm) {picking=null} }
}

@Composable
private fun SwapDialog(pieces:List<CapturedGarmentPhoto>,clean:List<CapturedGarmentPhoto>,category:ClothingCategory,vm:OutfitStylistViewModel,close:()->Unit) {
        val ids=pieces.map { it.id }
        val remaining = pieces.filter { it.category!=category }
        val options = clean.filter { it.category==category }
        AlertDialog(onDismissRequest={close()},title={Text("Choose ${category.key}")},
            text={LazyColumn(Modifier.heightIn(max=380.dp)) {
                items(options,key={it.id}) { choice ->
                    Row(Modifier.fillMaxWidth().clickable {
                        val compatible = remaining.filterNot {
                            (category==ClothingCategory.DRESS && it.category in listOf(ClothingCategory.TOP,ClothingCategory.BOTTOM)) ||
                                (it.category==ClothingCategory.DRESS && category in listOf(ClothingCategory.TOP,ClothingCategory.BOTTOM))
                        }
                        vm.mix(compatible + choice)
                        close()
                    }.padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                        PieceImage(choice,Modifier.size(66.dp))
                        Text(choice.displayTitle,Modifier.weight(1f).padding(8.dp))
                        if (choice.id in ids) Icon(Icons.Outlined.Check,"Selected",tint=MaterialTheme.colorScheme.primary)
                    }
                }
            }},confirmButton={TextButton({close()}){ Text("Close") }},
            dismissButton={if (remaining.isNotEmpty() && remaining.size != pieces.size)
                TextButton({vm.mix(remaining);close()}) { Text("Remove piece") }})
    }
