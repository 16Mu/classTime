package com.wind.ggbond.classtime.widget

import com.wind.ggbond.classtime.BuildConfig
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.wind.ggbond.classtime.util.AppLogger
import kotlinx.coroutines.*

/** 系统持有倒计时与进度，只在数据或尺寸变化时生成一次布局。 */
class NextClassWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = refresh(context)
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH_WIDGET) refresh(context) else super.onReceive(context, intent)
    }
    override fun onEnabled(context: Context) { WidgetRefreshHelper.startPeriodicRefresh(context) }
    override fun onDisabled(context: Context) {
        WidgetRefreshHelper.stopNextClock(context)
        if (!WidgetRefreshHelper.hasActiveWidgets(context)) WidgetRefreshHelper.stopPeriodicRefresh(context)
        else WidgetRefreshHelper.refreshAllWidgets(context)
    }
    private fun refresh(context: Context) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try { WidgetRefreshHelper.refreshNow(context.applicationContext) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                AppLogger.e("下节课", "刷新失败", e)
                WidgetRefreshHelper.refreshAllWidgets(context)
            } finally { pending.finish() }
        }
    }
    companion object {
        const val ACTION_REFRESH_WIDGET = BuildConfig.APPLICATION_ID + ".ACTION_REFRESH_NEXT_CLASS_WIDGET"
    }
}
