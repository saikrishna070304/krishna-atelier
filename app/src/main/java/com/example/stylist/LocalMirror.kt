package com.example.stylist

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.example.camera.*
import kotlinx.coroutines.*
import java.io.File

/** A user-adjustable collage. Coordinates are fractions of portrait dimensions. */
internal data class Layer(val piece: CapturedGarmentPhoto, val image: Bitmap,
    val y: Float, val height: Float, val x: Float=.5f, val widthFactor: Float=1f, val tilt: Float=0f) {
    fun draw(canvas: android.graphics.Canvas,w: Float,h: Float) {
        val halfH = h*height/2
        val halfW = halfH*widthFactor*image.width/image.height
        canvas.save()
        canvas.translate(x*w,y*h)
        canvas.rotate(tilt)
        canvas.drawBitmap(image,null,RectF(-halfW,-halfH,halfW,halfH),Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
    }
}
internal fun drawMirror(canvas: android.graphics.Canvas,person: Bitmap,layers: List<Layer>, w: Float,h: Float) {
    canvas.drawBitmap(person,null,RectF(0f,0f,w,h),Paint(Paint.FILTER_BITMAP_FLAG))
    layers.forEach { it.draw(canvas,w,h) }
}

@Composable
internal fun LocalMirror(path: String, items: List<CapturedGarmentPhoto>, close: () -> Unit, save: (Bitmap) -> Unit) {
    val context = LocalContext.current
    val layers = remember { mutableStateListOf<Layer>() }
    var active by remember { mutableIntStateOf(0) }
    var person by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(path,items) {
        try {
            val order = listOf(ClothingCategory.BOTTOM,ClothingCategory.SHOES, ClothingCategory.TOP,
                ClothingCategory.DRESS, ClothingCategory.OUTERWEAR,ClothingCategory.ACCESSORY)
            val (body,parts) = withContext(Dispatchers.Default) {
                val body = requireNotNull(LocalCutout.decode(File(path)))
                val parts = items.sortedBy { order.indexOf(it.category) }.map { item ->
                    ensureActive()
                    val src = requireNotNull(LocalCutout.decode(File(item.filePath)))
                    val mask = LocalCutout.predict(context,src)
                    val flat = LocalCutout.render(src,item.category,mask,manual=true,transparent=true)?.first
                        ?: error("Could not isolate ${item.displayTitle}")
                    src.recycle()
                    val limit = minOf(640,flat.width)
                    val image = Bitmap.createScaledBitmap(flat,limit,limit,true)
                    if (image !== flat) flat.recycle()
                    val (y,h) = when (item.category) {
                        ClothingCategory.TOP -> .323f to .34f
                        ClothingCategory.BOTTOM -> .66f to .51f
                        ClothingCategory.SHOES -> .905f to .17f
                        ClothingCategory.OUTERWEAR -> .35f to .415f
                        ClothingCategory.ACCESSORY -> .44f to .14f
                        ClothingCategory.DRESS -> .50f to .72f
                    }
                    Layer(item,image,y,h,if (item.category == ClothingCategory.ACCESSORY) .75f else .5f)
                }
                body to parts
            }
            layers.addAll(parts)
            person = body
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "Could not isolate every piece. Try fewer items or use a clearer photo." }
        catch (_: LinkageError) { error = "On-device cutouts are unavailable on this phone." }
    }
    Dialog(onDismissRequest=close, properties=DialogProperties(usePlatformDefaultWidth=false,securePolicy=SecureFlagPolicy.SecureOn)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Photo collage",Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall)
                    TextButton(close) { Text("Cancel") }
                }
                Text("Choose a piece. Drag to position, pinch to resize and twist to rotate. Use this flat preview to check color and placement.",
                    style=MaterialTheme.typography.bodySmall)
                val body = person
                if (error!=null) Text(error.orEmpty())
                else if (body == null || layers.isEmpty()) LinearProgressIndicator()
                else {
                    Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                        Canvas(Modifier.aspectRatio(body.width.toFloat()/body.height).pointerInput(active) {
                            detectTransformGestures { _, change, zoom, angle ->
                                val l = layers[active]
                                layers[active] = l.copy(x=(l.x+change.x/size.width).coerceIn(0f,1f),
                                    y=(l.y+change.y/size.height).coerceIn(0f,1f),
                                    height=(l.height*zoom).coerceIn(.04f,1.35f),tilt=l.tilt+angle)
                            }
                        }) {
                            drawContext.canvas.nativeCanvas.apply {
                                save()
                                clipRect(0f,0f,size.width,size.height)
                                drawMirror(this,body,layers,size.width,size.height)
                                restore()
                            }
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        layers.forEachIndexed { i,l -> FilterChip(active==i,{active=i},{Text(l.piece.displayTitle)}) }
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Width",Modifier.width(70.dp))
                        Slider(layers[active].widthFactor, { layers[active]=layers[active].copy(widthFactor=it) },valueRange=.45f..1.9f)
                    }
                    Button({
                        val result = Bitmap.createBitmap(body.width,body.height,Bitmap.Config.ARGB_8888)
                        drawMirror(android.graphics.Canvas(result),body,layers,body.width.toFloat(),body.height.toFloat())
                        save(result)
                        close()
                    },Modifier.fillMaxWidth()) { Text("Use preview") }
                }
            }
        }
    }
}
