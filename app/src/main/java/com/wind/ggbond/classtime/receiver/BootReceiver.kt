package com.wind.ggbond.classtime.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.widget.WidgetRefreshHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
    @Inject lateinit var reminderScheduler: IAlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (!handlesAction(intent.action)) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                reminderScheduler.rescheduleAllReminders()
                WidgetRefreshHelper.refreshAllWidgets(context)
            } catch (error: Exception) {
                AppLogger.e("BootReceiver", "恢复课程提醒失败", error)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val RESCHEDULING_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        )

        internal fun handlesAction(action: String?): Boolean = action in RESCHEDULING_ACTIONS
    }
}
