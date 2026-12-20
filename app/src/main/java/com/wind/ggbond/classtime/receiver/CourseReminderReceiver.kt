package com.wind.ggbond.classtime.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wind.ggbond.classtime.BuildConfig
import com.wind.ggbond.classtime.service.UnifiedReminderScheduler
import com.wind.ggbond.classtime.service.CourseReminderNotifications
import com.wind.ggbond.classtime.util.AppLogger
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class CourseReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: UnifiedReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == ACTION_DISMISS_LIVE) {
            intent.getStringExtra("live_key")?.let { CourseReminderNotifications.dismissLive(context, it) }
            return
        }
        if (action != ACTION_DUE && action != ACTION_TEST) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (action == ACTION_DUE) scheduler.deliver(intent.getLongExtra("due", 0)) else scheduler.test(intent)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.e("CourseReminder", "发送课程提醒失败", error)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        internal const val ACTION_DUE = BuildConfig.APPLICATION_ID + ".REMINDER_DUE"
        internal const val ACTION_TEST = BuildConfig.APPLICATION_ID + ".REMINDER_TEST"
        internal const val ACTION_DISMISS_LIVE = BuildConfig.APPLICATION_ID + ".REMINDER_DISMISS_LIVE"
    }
}
