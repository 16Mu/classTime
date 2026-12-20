package com.wind.ggbond.classtime.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wind.ggbond.classtime.BuildConfig
import com.wind.ggbond.classtime.util.AppLogger

class WidgetDataChangeReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_COURSE_DATA_CHANGED = BuildConfig.APPLICATION_ID + ".ACTION_COURSE_DATA_CHANGED"
        const val PERMISSION_SEND_DATA_CHANGE = BuildConfig.APPLICATION_ID + ".PERMISSION_SEND_DATA_CHANGE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_COURSE_DATA_CHANGED) {
            AppLogger.d("WidgetDataChangeReceiver", "收到课表数据变更广播，刷新小组件")
            WidgetRefreshHelper.refreshAllWidgets(context)
        }
    }
}
