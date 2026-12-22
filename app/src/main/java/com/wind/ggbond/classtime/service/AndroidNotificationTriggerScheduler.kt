package com.wind.ggbond.classtime.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.wind.ggbond.classtime.domain.notification.NotificationTriggerScheduler
import com.wind.ggbond.classtime.receiver.CourseReminderReceiver
import com.wind.ggbond.classtime.util.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidNotificationTriggerScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : NotificationTriggerScheduler {

    private val alarmManager: AlarmManager
        get() = context.getSystemService(AlarmManager::class.java)

    override fun arm(triggerAtMillis: Long, generation: Long) {
        val pending = createPendingIntent(
            triggerAtMillis = triggerAtMillis,
            generation = generation,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        try {
            ReminderAlarmSchedulingPolicy.schedule(
                canScheduleExact = { ReminderAlarmSchedulingPolicy.canScheduleExact(alarmManager) },
                exact = { alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending) },
                inexactAllowWhileIdle = { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending) },
                inexact = { alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending) },
            )
        } catch (error: Exception) {
            AppLogger.e(TAG, "安排课程通知后台触发失败", error)
        }
    }

    override fun disarm(previousGeneration: Long?, previousTriggerAtMillis: Long?) {
        if (previousGeneration == null || previousTriggerAtMillis == null) return
        val existing = createPendingIntent(
            triggerAtMillis = previousTriggerAtMillis,
            generation = previousGeneration,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        try {
            alarmManager.cancel(existing)
        } catch (error: Exception) {
            AppLogger.e(TAG, "取消课程通知后台触发失败", error)
        } finally {
            existing.cancel()
        }
    }

    private fun createPendingIntent(
        triggerAtMillis: Long,
        generation: Long,
        flags: Int,
    ): PendingIntent? {
        val intent = Intent(context, CourseReminderReceiver::class.java).apply {
            action = CourseReminderReceiver.ACTION_DUE
            data = buildTriggerUri(triggerAtMillis = triggerAtMillis, generation = generation)
        }
        val requestCode = CourseReminderNotifications.stableRequestCode(
            kind = "trigger",
            sourceId = COORDINATOR_SEGMENT,
            eventId = "$generation:$triggerAtMillis",
        )
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    internal data class TriggerPayload(
        val triggerAtMillis: Long,
        val generation: Long,
    )

    companion object {
        private const val TAG = "NotificationTrigger"
        private const val SCHEME = "classtime-notification"
        private const val AUTHORITY = "trigger"
        private const val COORDINATOR_SEGMENT = "coordinator"

        internal fun buildTriggerUri(triggerAtMillis: Long, generation: Long): Uri =
            Uri.parse("$SCHEME://$AUTHORITY/$COORDINATOR_SEGMENT/$generation?due=$triggerAtMillis")

        internal fun parseTriggerUri(uri: Uri?): TriggerPayload? {
            if (uri == null || uri.scheme != SCHEME || uri.authority != AUTHORITY) return null
            val segments = uri.pathSegments
            if (segments.size < 2 || segments[0] != COORDINATOR_SEGMENT) return null
            val generation = segments[1].toLongOrNull() ?: return null
            val due = uri.getQueryParameter("due")?.toLongOrNull() ?: return null
            if (due <= 0L) return null
            return TriggerPayload(triggerAtMillis = due, generation = generation)
        }
    }
}
