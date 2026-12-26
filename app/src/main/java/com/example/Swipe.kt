package com.example

import android.hardware.*
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ai.*
import com.example.camera.*
import com.example.lookbook.*
import com.example.stylist.StyleMemory
import kotlin.math.abs
import kotlinx.coroutines.*

@Composable
internal fun Shake(next:()->Unit) {
    val owner=LocalLifecycleOwner.current
    val manager=LocalContext.current.getSystemService(SensorManager::class.java) ?: return
    val haptics=LocalHapticFeedback.current
    val action by rememberUpdatedState(next)
    DisposableEffect(manager,owner) {
        val listener=object: SensorEventListener {
            var last=0L
            var peak=0L
            override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int) {}
            override fun onSensorChanged(e:SensorEvent) {
                val t=e.timestamp/1_000_000
                if(t-last<1600 || e.values.sumOf { (it*it).toDouble() } < 440) return
                if(t-peak in 100L..580L) {
                    last=t
                    action()
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                } else if(t-peak>580) peak=t
            }
        }
        val observer=LifecycleEventObserver { _,e ->
            if(e==Lifecycle.Event.ON_RESUME) manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                manager.registerListener(listener,it,SensorManager.SENSOR_DELAY_GAME)
            }
            if(e==Lifecycle.Event.ON_PAUSE) manager.unregisterListener(listener)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { manager.unregisterListener(listener);owner.lifecycle.removeObserver(observer) }
    }
}

internal data class Decision(val ids:List<String>, val before:Int,val rating:Int,val saved:SavedOutfitLook?,val created:Boolean)

@Composable
internal fun SwipeBoard(items:List<CapturedGarmentPhoto>,state:OutfitStylistUiState,vm:OutfitStylistViewModel,
    looks:LookbookViewModel, book:LookbookUiState,daily:DailyFrame?,local:String?,replace:(ClothingCategory)->Unit,tryOn:()->Unit) {
    val tactile=LocalHapticFeedback.current
    var dx by remember { mutableFloatStateOf(0f) }
    var dy by remember { mutableFloatStateOf(0f) }
    var drag by remember { mutableStateOf(false) }
    val x by animateFloatAsState(dx,if(drag) snap() else spring(),label="slide")
    val y by animateFloatAsState(dy,if(drag) snap() else spring(),label="lift")
    val ids=items.map { it.id }
    val key=StyleMemory.key(ids)
    val existing=book.savedLooks.filter { StyleMemory.key(it.garmentIds)==key }.maxByOrNull { if(it.isFavorite) 1 else 0 }
    val choose by rememberUpdatedState<(Int)->Unit> { n ->
        tactile.performHapticFeedback(HapticFeedbackType.LongPress)
        if(n==0) {
            if(daily!=null) vm.portraits.fresh() else tryOn()
        } else {
            val before=state.votes[key] ?: 0
            val created=n==1 && existing==null
            if(created) looks.saveLook(items.joinToString(" + ") {it.displayTitle},ids,
                state.selectedEvent.occasionType,state.selectedWeather.label,"Saved from Today",null)
            else if(n==1 && existing!=null && !existing.isFavorite) looks.toggleFavorite(existing.id)
            val changed=when {
                created -> looks.uiState.value.savedLooks.firstOrNull()
                n==1 && existing?.isFavorite==false -> looks.uiState.value.savedLooks.find {it.id==existing.id}
                else -> null
            }
            vm.undoStack.add(0,Decision(ids,before,n,changed,created))
            if(vm.undoStack.size>24) vm.undoStack.removeAt(24)
            vm.vote(items,n)
            if(daily!=null) vm.portraits.fresh()
            if(n<0 || daily!=null) vm.nextLook()
        }
    }
    Box(Modifier.fillMaxWidth().testTag("swipe_board").graphicsLayer {
        translationX=x*.40f; translationY=y*.36f;rotationZ=(x/60f).coerceIn(-9f,9f)
    }.pointerInput(ids) {
        fun reset() { drag=false;dx=0f;dy=0f }
        detectDragGestures(onDragStart={drag=true},onDragCancel=::reset,onDragEnd={
            val limit=62.dp.toPx()
            val direction=when {
                dy < -limit && -dy > abs(dx) -> 0
                abs(dx)>limit && abs(dx)>abs(dy) -> if(dx>0) 1 else -1
                else -> null
            }
            reset()
            if(direction!=null) choose(direction)
        }) {change,d -> change.consume();dx+=d.x;dy+=d.y}
    }) {
        if(daily!=null) Column { PortraitCard(daily,vm) } else if(local!=null) Board(items,local,400) else Crossfade(items,label="Day looks") { pieces -> Board(pieces,null,222) {replace(it.category)} }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        TextButton({choose(-1)}, Modifier.testTag("pass")) {Text("← Pass")}
        TextButton({choose(0)}, Modifier.testTag("lift")) {Text(if(daily?.shot?.local==true) "↑ Refresh" else if(daily!=null) "↑ New pose" else "↑ Set up")}
        TextButton({choose(1)}, Modifier.testTag("like_save")) {Text(if(existing?.isFavorite==true && state.votes[key]==1) "Saved ✓" else "Save →")}
    }
    if(daily!=null || local!=null) {
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            items.forEach { piece-> PieceImage(piece,Modifier.size(58.dp).clickable {replace(piece.category)}) }
            TextButton(tryOn) {Text("Portraits")}
        }
    }
    Text("Swipe the look or tap a piece to replace it.",style=MaterialTheme.typography.bodySmall)
    vm.undoStack.firstOrNull()?.let {
        TextButton({vm.undoDecision(looks)},Modifier.testTag("undo_look")) {
            Text(if(it.rating>0) "Undo last save" else "Undo last pass")
        }
    }
}

@Composable
internal fun PortraitCard(daily:DailyFrame,vm:OutfitStylistViewModel) {
    if(daily.shot.local) Text("On device  ·  Fabric preview  /  Original fit", style=MaterialTheme.typography.labelMedium)
    val photo=daily.photo
    val frame=Modifier.fillMaxWidth().aspectRatio(.75f).clip(RoundedCornerShape(22.dp))
    if(photo!=null) {
        Image(photo.asImageBitmap(),"Your daily studio portrait",frame.testTag("daily_photo"))
        val c=LocalContext.current
        val scope=rememberCoroutineScope()
        var status by remember(photo){mutableStateOf("Save to gallery")}
        TextButton({
            status="Saving…"
            scope.launch {
                try {withContext(Dispatchers.IO){savePrint(c,photo)};status="Saved to gallery"}
                catch(e:Exception){status="Check storage or gallery limit"}
            }
        },enabled=status!="Saved to gallery" && status!="Saving…"){Text(status)}
    }
    else Box(frame.background(MaterialTheme.colorScheme.surfaceVariant),contentAlignment=Alignment.Center) {
        Column(Modifier.padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(16.dp)) {
            if(daily.problem==null) {
                CircularProgressIndicator()
                Text(if(daily.shot.local)"Mapping fabrics on this phone…" else "Creating your studio portrait…",style=MaterialTheme.typography.titleMedium)
            } else {
                Text(daily.problem)
                if (daily.problem.contains("quota")) {
                    val handler = LocalUriHandler.current
                    val context = LocalContext.current
                    TextButton(onClick = {
                        runCatching { handler.openUri("https://aistudio.google.com/rate-limits") }
                            .onFailure { android.widget.Toast.makeText(context,"Open aistudio.google.com/rate-limits", android.widget.Toast.LENGTH_LONG).show() }
                    }) { Text("Check Gemini limits") }
                }
                Button(vm.portraits::retry,Modifier.testTag("daily_retry")) {Text(if(daily.shot.local)"Retry on phone" else "Retry with Gemini")}
            }
        }
    }
}
