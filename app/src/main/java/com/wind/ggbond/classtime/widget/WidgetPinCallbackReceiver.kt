package com.wind.ggbond.classtime.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.wind.ggbond.classtime.BuildConfig

class WidgetPinCallbackReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_PINNED) return
        Toast.makeText(context, "小组件已添加", Toast.LENGTH_SHORT).show()
        WidgetRefreshHelper.refreshAllWidgets(context)
    }

    companion object {
        val ACTION_PINNED = "${BuildConfig.APPLICATION_ID}.WIDGET_PINNED"
    }
}
