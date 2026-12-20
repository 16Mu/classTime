package com.wind.ggbond.classtime.widget

import com.wind.ggbond.classtime.BuildConfig
import androidx.glance.appwidget.GlanceAppWidget

class CompactListViewWidgetReceiver : BaseWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = TodayCourseWidget()

    override val refreshAction: String = ACTION_REFRESH_WIDGET

    companion object {
        const val ACTION_REFRESH_WIDGET = BuildConfig.APPLICATION_ID + ".ACTION_REFRESH_COMPACT_LIST_WIDGET"
    }
}
