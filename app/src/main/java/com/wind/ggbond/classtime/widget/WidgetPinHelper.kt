package com.wind.ggbond.classtime.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

object WidgetPinHelper {
    enum class WidgetType(val displayName: String, val provider: Class<*>) {
        TODAY_COURSE("日课表", TodayCourseWidgetReceiver::class.java),
        NEXT_CLASS("下节课", NextClassWidgetReceiver::class.java),
        WEEK_GRID("周课表", WeekGridViewWidgetReceiver::class.java);

        val serialName: String get() = name.lowercase(java.util.Locale.ROOT)
    }

    @OptIn(androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi::class)
    suspend fun requestPinWidget(context: Context, widget: WidgetType): Boolean {
        val manager = context.getSystemService(AppWidgetManager::class.java) ?: return false
        if (!manager.isRequestPinAppWidgetSupported) return false
        val callback = PendingIntent.getBroadcast(
            context, widget.ordinal,
            Intent(context, WidgetPinCallbackReceiver::class.java).setAction(WidgetPinCallbackReceiver.ACTION_PINNED),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return try {
            val preview = androidx.glance.appwidget.GlanceRemoteViews().compose(context, WidgetPreview.size(widget)) {
                WidgetPreview.Content(widget)
            }.remoteViews
            val extras = android.os.Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) }
            manager.requestPinAppWidget(ComponentName(context, widget.provider), extras, callback)
        } catch (_: IllegalStateException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
