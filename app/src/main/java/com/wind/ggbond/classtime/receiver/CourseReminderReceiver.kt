package com.wind.ggbond.classtime.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wind.ggbond.classtime.BuildConfig
import com.wind.ggbond.classtime.service.AndroidNotificationTriggerScheduler
import com.wind.ggbond.classtime.service.CourseReminderNotifications
import com.wind.ggbond.classtime.service.ReminderTestBridge
import com.wind.ggbond.classtime.service.UnifiedReminderScheduler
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
        val action = intent.action ?: return
        val isTestAction = ReminderTestBridge.isTestAction(action)
        if (action != ACTION_DUE && action != ACTION_DISMISS_LIVE && !isTestAction) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when {
                    action == ACTION_DUE -> {
                        val payload = AndroidNotificationTriggerScheduler.parseTriggerUri(intent.data)
                            ?: return@launch
                        scheduler.deliver(payload.triggerAtMillis, payload.generation)
                    }
                    action == ACTION_DISMISS_LIVE -> {
                        val payload = CourseReminderNotifications.parseDismissLiveUri(intent.data)
                            ?: return@launch
                        scheduler.dismissLive(
                            identity = payload.identity,
                            expiresAtMillis = payload.expiresAtMillis,
                            dedupKey = payload.dedupKey,
                        )
                    }
                    isTestAction -> {
                        ReminderTestBridge.handleTestBroadcast(context, intent)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.e("CourseReminder", "处理课程通知回调失败", error)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        internal const val ACTION_DUE = BuildConfig.APPLICATION_ID + ".REMINDER_DUE"
        internal const val ACTION_DISMISS_LIVE = BuildConfig.APPLICATION_ID + ".REMINDER_DISMISS_LIVE"
    }
}
