package com.example.camera

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

internal data class Mark(val restore: Boolean, val width: Float, val points: List<Offset>)

internal fun paintMask(mask: FloatArray, marks: List<Mark>, aspect: Float): FloatArray {
    val bitmap = Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888)
    bitmap.setPixels(IntArray(mask.size) { (mask[it].coerceIn(0f,1f)*255).roundToInt() shl 24 },0,320,0,0,320,320)
    val c = android.graphics.Canvas(bitmap)
    c.scale(320f, 320f*aspect)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    for (m in marks) {
        paint.strokeWidth = m.width
        paint.xfermode = android.graphics.PorterDuffXfermode(
            if (m.restore) android.graphics.PorterDuff.Mode.SRC else android.graphics.PorterDuff.Mode.CLEAR)
        var last = m.points.first()
        c.drawCircle(last.x,last.y/aspect,m.width/2,paint)
        for (next in m.points.drop(1)) {
            c.drawLine(last.x,last.y/aspect,next.x,next.y/aspect,paint)
            last = next
        }
    }
    val data = IntArray(mask.size)
    bitmap.getPixels(data,0,320,0,0,320,320)
    bitmap.recycle()
    return FloatArray(data.size) { (data[it] ushr 24)/255f }
}

@Composable
internal fun Brush(photo: CapturedGarmentPhoto, vm: ClothingCameraViewModel, dismiss: () -> Unit) {
    val context = LocalContext.current
    var photoSource by remember { mutableStateOf<Bitmap?>(null) }
    var base by remember { mutableStateOf<FloatArray?>(null) }
    var problem by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf(false) }
    var width by remember { mutableFloatStateOf(.055f) }
    var degrees by remember { mutableFloatStateOf(vm.lastRotation) }
    val marks = remember { mutableStateListOf<Mark>() }
    val current = remember { mutableStateListOf<Offset>() }
    LaunchedEffect(photo.id) {
        val source = withContext(Dispatchers.IO) { LocalCutout.decode(File(photo.originalFilePath ?: photo.filePath)) }
        if (source == null) { problem = true; return@LaunchedEffect }
        photoSource = source
        base = vm.lastMask ?: withContext(Dispatchers.Default) {
            runCatching { LocalCutout.predict(context, source) }
                .getOrNull()?.takeIf { it.count { a -> a > .55f } >= 2560 } ?: FloatArray(320*320) { 1f }
        }
    }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Refine edges", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    TextButton(dismiss) { Text("Cancel") }
                }
                val src = photoSource
                val mask = base
                if (problem) Text("Original unavailable. Close and retake the photo.")
                else if (src == null || mask == null) CircularProgressIndicator()
                else {
                    val ratio = src.width.toFloat() / src.height
                    val result = remember(mask,marks.size) { paintMask(mask, marks, ratio) }
                    val shade = remember(result) {
                        Bitmap.createBitmap(IntArray(result.size) { (((1f-result[it])*195).toInt() shl 24) or 0x1B1821 },
                            320,320, Bitmap.Config.ARGB_8888).asImageBitmap()
                    }
                    Text("Dark areas will be removed. Brush along the edges, then check the result in Review.",
                        style = MaterialTheme.typography.bodySmall)
                    Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment = Alignment.Center) {
                        Canvas(Modifier.aspectRatio(ratio).testTag("mask_canvas").pointerInput(restore,width) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                fun point(p: Offset) = Offset(p.x/size.width,p.y/size.height)
                                current.clear()
                                current.add(point(down.position))
                                down.consume()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    current.add(point(change.position))
                                    if (!change.pressed) break
                                }
                                marks.add(Mark(restore,width,current.toList()))
                                current.clear()
                            }
                        }) {
                            val dims = androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt())
                            drawImage(src.asImageBitmap(),dstSize = dims)
                            drawImage(shade,dstSize = dims)
                            for (p in current) drawCircle(if (restore) Color(0x664BF8A4) else Color(0x66FD885B),
                                size.width*width/2, Offset(p.x*size.width,p.y*size.height))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(!restore,{restore=false},{Text("Erase")})
                        FilterChip(restore,{restore=true},{Text("Restore")})
                        TextButton({ marks.removeAt(marks.lastIndex) }, enabled = marks.isNotEmpty()) { Text("Undo") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Size",Modifier.width(82.dp))
                        Slider(width, { width=it }, valueRange=.008f..0.22f)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tilt ${degrees.roundToInt()}°",Modifier.width(82.dp))
                        Slider(degrees,{degrees=it.roundToInt().toFloat()},valueRange=-45f..45f)
                    }
                    Button({
                        vm.applyMask(result,degrees)
                        dismiss()
                    },Modifier.fillMaxWidth().testTag("apply_mask"),enabled=result.count { it>.55f }>=2560) { Text("Apply and review") }
                }
            }
        }
    }
}
