package com.wind.ggbond.classtime.widget

import com.wind.ggbond.classtime.BuildConfig
import androidx.glance.appwidget.GlanceAppWidget

class WeekGridViewWidgetReceiver : BaseWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = WeekGridViewWidget()

    override val refreshAction: String = ACTION_REFRESH_WIDGET

    companion object {
        const val ACTION_REFRESH_WIDGET = BuildConfig.APPLICATION_ID + ".ACTION_REFRESH_WEEK_GRID_VIEW_WIDGET"
    }
}
