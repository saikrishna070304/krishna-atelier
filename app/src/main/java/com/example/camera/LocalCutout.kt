package com.example.camera

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.*
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.roundToInt

/** U²-Net identifies the prominent subject. No request or device account is involved. */
internal object LocalCutout {
    private const val N = 320
    private const val AREA = N * N

    fun decode(file: File): Bitmap? = decodeBounded(file,1920)

    fun decodeBounded(file:File, maxEdge:Int):Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        file.inputStream().buffered().use{ BitmapFactory.decodeStream(it,null,bounds) }
        val edge = maxOf(bounds.outWidth, bounds.outHeight)
        if (edge <= 0) return null
        var sample = 1
        while (edge / sample > maxEdge) sample *= 2
        val bitmap = file.inputStream().buffered().use{ BitmapFactory.decodeStream(it,null, BitmapFactory.Options().apply {
            inSampleSize = sample
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }) } ?: return null
        val exif = runCatching { file.inputStream().buffered().use{ ExifInterface(it) } }.getOrNull() ?: return bitmap
        val matrix = Matrix()
        if (exif.isFlipped) matrix.postScale(-1f, 1f)
        matrix.postRotate(exif.rotationDegrees.toFloat())
        if (matrix.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            .also { if (it !== bitmap) bitmap.recycle() }
    }

    // Share native weights across a batch. No process-wide worker polls between scans.
    private var loaded:OrtSession?=null
    @Synchronized
    private fun mask(context: Context, pixels: IntArray): FloatArray {
        val input = FloatArray(3 * AREA)
        for (i in pixels.indices) {
            val rgb = pixels[i]
            input[i] = (Color.red(rgb) / 255f - .485f) / .229f
            input[AREA + i] = (Color.green(rgb) / 255f - .456f) / .224f
            input[2 * AREA + i] = (Color.blue(rgb) / 255f - .406f) / .225f
        }
        val env = OrtEnvironment.getEnvironment()
        val session=loaded ?: OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(2)
            options.setInterOpNumThreads(1)
            options.addConfigEntry("session.intra_op.allow_spinning","0")
            options.addConfigEntry("session.inter_op.allow_spinning","0")
            env.createSession(context.assets.open("u2netp.onnx").use { it.readBytes() }, options)
        }.also { loaded=it }
        OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(1, 3, 320, 320)).use { tensor ->
            session.run(mapOf(session.inputNames.first() to tensor)).use { result ->
                val values = (result[0] as OnnxTensor).floatBuffer
                return FloatArray(AREA).also { values.get(it) }
            }
        }
    }

    fun predict(context: Context, source: Bitmap): FloatArray {
        val small = Bitmap.createScaledBitmap(source, N, N, true)
        val rgb = IntArray(AREA)
        small.getPixels(rgb, 0, N, 0, 0, N, N)
        if (small !== source) small.recycle()
        val coarse=refine(mask(context,rgb))
        return refineEdges(coarse,rgb)
    }

    // Preserve trim and fine prints. Only adjust uncertain pixels near the matte boundary.
    internal fun refineEdges(mask:FloatArray,rgb:IntArray):FloatArray {
        val clean=mask.copyOf()
        for(y in 2 until N-2) for(x in 2 until N-2) {
            val i=y*N+x
            if(mask[i]<.08f || mask[i]>.94f) continue
            val p=rgb[i]
            var sum=0f
            var weight=0f
            for(dy in -2..2) for(dx in -2..2) {
                val k=i+dy*N+dx
                val q=rgb[k]
                val d=kotlin.math.abs(Color.red(p)-Color.red(q))+kotlin.math.abs(Color.green(p)-Color.green(q))+kotlin.math.abs(Color.blue(p)-Color.blue(q))
                val w=1f/((1+dx*dx+dy*dy)*(1f+d*d/1200f))
                sum+=w*mask[k]
                weight+=w
            }
            clean[i]=((sum/weight-.5f)*1.24f+.5f).coerceIn(0f,1f)
        }
        return clean
    }

    // Keep the dominant connected shape and sizeable companions (e.g. two shoes).
    internal fun refine(mask: FloatArray): FloatArray {
        val group = IntArray(AREA)
        val queue = IntArray(AREA)
        val sizes = mutableListOf(0)
        for (i in mask.indices) {
            if (group[i] != 0 || mask[i] < .25f) continue
            val label = sizes.size
            var size = 1
            var head = 0
            group[i] = label
            queue[0] = i
            fun add(index: Int) {
                if (index in mask.indices && group[index] == 0 && mask[index] >= .25f) {
                    queue[size++] = index
                    group[index] = label
                }
            }
            while (head < size) {
                val point = queue[head++]
                if (point % N > 0) add(point - 1)
                if (point % N < N - 1) add(point + 1)
                add(point - N)
                add(point + N)
            }
            sizes.add(size)
        }
        val minArea = (sizes.max() * .12f).toInt()
        for (i in mask.indices) if (sizes[group[i]] < minArea) mask[i] = 0f
        // A slender central projection above both shoulders is often a hanger hook.
        val widths = IntArray(N) { y -> (0 until N).count { mask[y*N+it] > .5f } }
        val top = widths.indexOfFirst { it > 0 }
        val base = widths.indexOfFirst { it > widths.max() * .27f }
        if (top >= 0 && base - top in 9..80 && (top until base-3).all { widths[it] <= widths.max() * .15f }) {
            mask.fill(0f, 0, (base-2)*N)
        }
        return mask
    }

    fun isolate(context: Context, source: Bitmap, fallback: ClothingCategory):Pair<Bitmap,ClothingCategory>? {
        val mask=predict(context,source)
        // Only use bright, consistent near-neutral backgrounds as a white reference.
        val samples=mutableListOf<Int>()
        for(y in 3..316 step 12)for(x in 3..316 step 12){
            if(mask[y*N+x]>.08f)continue
            val px=source.getPixel(x*source.width/N,y*source.height/N)
            val r=Color.red(px);val g=Color.green(px);val b=Color.blue(px)
            if(minOf(r,g,b)>171 && maxOf(r,g,b)-minOf(r,g,b)<38)samples.add(px)
        }
        if(samples.size<175)return render(source,fallback,mask)
        val channels=listOf(16,8,0).map{shift->samples.map{(it shr shift) and 255}.sorted()[samples.size/2]}
        if(samples.count{p->listOf(16,8,0).indices.all{i->kotlin.math.abs(((p shr (16-i*8)) and 255)-channels[i])<14}}<samples.size*.82)
            return render(source,fallback,mask)
        val m=ColorMatrix()
        val gain=channels.map{(241f/it).coerceIn(.96f,1.08f)}
        m.setScale(gain[0],gain[1],gain[2],1f)
        val adjusted=Bitmap.createBitmap(source.width,source.height,Bitmap.Config.ARGB_8888)
        try{
            Canvas(adjusted).drawBitmap(source,0f,0f,Paint().apply{colorFilter=ColorMatrixColorFilter(m)})
            return render(adjusted,fallback,mask)
        }finally{adjusted.recycle()}
    }

    fun render(source: Bitmap, fallback: ClothingCategory, mask: FloatArray, adjustment: Float = 0f, manual: Boolean = false, transparent: Boolean = false): Pair<Bitmap, ClothingCategory>? {
        val box = Rect()
        var count = 0
        for (i in mask.indices) {
            if (mask[i] >= .55f) {
                val x = i % N
                val y = i / N
                box.union(x, y, x + 1, y + 1)
                count++
            }
        }
        // Keep the original for empty, ambiguous or extreme masks.
        if (count < AREA / 40 || (count > AREA * 9 / 10 && !manual) || box.width() < 12 || box.height() < 12) return null
        val sx = source.width.toFloat() / N
        val sy = source.height.toFloat() / N
        val aspect = (box.height() * sy) / (box.width() * sx)
        val splitLegs = (65..93 step 4).count { percent ->
            val row = (box.top + percent * box.height() / 100) * N + box.left
            val span = box.width()
            mask[row + span / 2] < .4f &&
                (span / 10..span * 4 / 10).any { mask[row + it] > .55f } &&
                (span * 6 / 10..span * 9 / 10).any { mask[row + it] > .55f }
        }
        fun breadth(percent:Int):Float {
            val row=(box.top+percent*box.height()/100)*N+box.left
            return (0 until box.width()).count { mask[row+it]>.5f }.toFloat()/box.width()
        }
        val shoulder=breadth(24)
        val mid=breadth(50)
        val hem=breadth(86)
        val type = when {
            fallback == ClothingCategory.ACCESSORY || fallback == ClothingCategory.OUTERWEAR -> fallback
            splitLegs >= 4 && aspect > .85f -> ClothingCategory.BOTTOM
            splitLegs >= 5 && aspect > .62f && mid>.6f -> ClothingCategory.BOTTOM
            aspect>1.25f && hem>mid*1.28f && hem>.7f && shoulder>.35f -> ClothingCategory.DRESS
            aspect > 1.65f -> ClothingCategory.DRESS
            aspect < .56f -> ClothingCategory.SHOES
            aspect < 1.32f -> ClothingCategory.TOP
            else -> fallback
        }

        // Scale the soft matte, preserving the source texture, patterns and color.
        val alpha = IntArray(AREA) { i ->
            val fraction = ((mask[i] - .12f) / .76f).coerceIn(0f, 1f)
            (fraction * 255).roundToInt() shl 24
        }
        val matte = Bitmap.createBitmap(alpha, N, N, Bitmap.Config.ARGB_8888)
        // Estimate tilt from multiple horizontal bands of the torso, in source pixels.
        val centers = (28..76 step 6).mapNotNull { pct ->
            val y = box.top + box.height()*pct/100
            val row = box.left until box.right
            val l = row.firstOrNull { mask[y*N+it] > .55f } ?: return@mapNotNull null
            val r = row.last { mask[y*N+it] > .55f }
            y * sy to (l+r) * sx / 2f
        }
        val slopes = centers.flatMapIndexed { index, a ->
            centers.drop(index+3).map { b -> (b.second-a.second)/(b.first-a.first) }
        }.sorted()
        val tilt = slopes.getOrNull(slopes.size/2)?.let { Math.toDegrees(kotlin.math.atan(it.toDouble())).toFloat() } ?: 0f
        val rotation = if (manual) adjustment else if (type != ClothingCategory.SHOES &&
            type != ClothingCategory.ACCESSORY && kotlin.math.abs(tilt) in 2f..16f) tilt else 0f
        val transform = Matrix().apply { setRotate(rotation) }
        val rect = RectF()
        val pt = FloatArray(2)
        var first = true
        for (i in mask.indices) if (mask[i] >= .45f) {
            pt[0] = (i % N) * sx
            pt[1] = (i / N) * sy
            transform.mapPoints(pt)
            if (first) {
                rect.set(pt[0], pt[1], pt[0]+sx, pt[1]+sy)
                first = false
            } else rect.union(pt[0], pt[1])
        }
        val edge = maxOf(rect.width(), rect.height()) * 1.14f
        val side = edge.roundToInt().coerceIn(128, 1536)
        val scale = side / edge
        transform.postTranslate(-rect.centerX(), -rect.centerY())
        transform.postScale(scale, scale)
        transform.postTranslate(side/2f, side/2f)
        val dst = RectF(0f, 0f, source.width.toFloat(), source.height.toFloat())
        val output = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        Canvas(output).apply {
            save()
            concat(transform)
            drawBitmap(source, null, dst, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            drawBitmap(matte, null, dst, paint)
            restore()
            if (!transparent) drawColor(Color.rgb(246, 244, 239), PorterDuff.Mode.DST_OVER)
        }
        matte.recycle()
        return output to type
    }
}

