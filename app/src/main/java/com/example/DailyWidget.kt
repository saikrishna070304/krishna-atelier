package com.example

import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.graphics.BitmapFactory
import android.view.View
import android.widget.RemoteViews
import com.example.camera.CapturedGarmentPhoto
import com.example.ai.SimulatedWeather
import com.example.stylist.WardrobeStylingEngine
import java.io.File

class DailyWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = update(context)
    companion object {
        fun capture(ctx: Context, items: List<CapturedGarmentPhoto>, weather: SimulatedWeather) {
            val temp = "${weather.temperatureCelsius}°C · ${weather.label}"
            ctx.privatePrefs.edit().putString("widgetDay", WardrobeStylingEngine.todayDateKey())
                .putString("widgetLook", items.joinToString(" + ") { it.displayTitle }.take(180))
                .putString("widgetFirst", items.firstOrNull()?.id)
                .putString("widgetWeather",if (weather.isLive) "$temp · last check" else "$temp · preset").apply()
            update(ctx)
        }
        fun update(ctx: Context) {
            val manager = AppWidgetManager.getInstance(ctx) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(ctx,DailyWidget::class.java))
            if (ids.isEmpty()) return
            val prefs = ctx.privatePrefs
            val hidden = prefs.getBoolean("lock",false)
            val stale = prefs.getString("widgetDay",null) != WardrobeStylingEngine.todayDateKey()
            val show = !hidden && !stale
            val title = when {
                hidden -> "Unlock to view"
                stale -> "Open for today’s look"
                else -> prefs.getString("widgetLook","").orEmpty().ifEmpty { "Add a clean piece" }
            }
            val widget = RemoteViews(ctx.packageName,R.layout.daily_widget)
            widget.setTextViewText(R.id.widget_outfit,title)
            widget.setTextViewText(R.id.widget_weather,if (show) prefs.getString("widgetWeather","") else "Open Atelier")
            val id = prefs.getString("widgetFirst",null)
            val photo = if (show && id!=null && id.matches(Regex("garment_[a-z]+_[0-9]+"))) {
                val file = File(ctx.filesDir,"closet_photos/$id.jpg")
                val opt = BitmapFactory.Options().apply { inJustDecodeBounds=true }
                BitmapFactory.decodeFile(file.path,opt)
                opt.inJustDecodeBounds=false
                opt.inSampleSize=1
                while (maxOf(opt.outWidth,opt.outHeight)/opt.inSampleSize>260) opt.inSampleSize*=2
                BitmapFactory.decodeFile(file.path,opt)
            } else null
            widget.setViewVisibility(R.id.widget_photo, if (photo!=null) View.VISIBLE else View.GONE)
            widget.setImageViewBitmap(R.id.widget_photo,photo)
            widget.setOnClickPendingIntent(R.id.widget_open, PendingIntent.getActivity(ctx,802,
                Intent(ctx,MainActivity::class.java).putExtra("widget",true),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            manager.updateAppWidget(ids,widget)
        }
    }
}
