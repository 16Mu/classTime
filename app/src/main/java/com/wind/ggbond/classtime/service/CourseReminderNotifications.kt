package com.wind.ggbond.classtime.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.R
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Reminder
import com.wind.ggbond.classtime.domain.usecase.CourseReminderTimeline.Kind
import com.wind.ggbond.classtime.domain.usecase.CourseLiveTimeline
import com.wind.ggbond.classtime.receiver.CourseReminderReceiver

internal object CourseReminderNotifications {
    private const val CHANNEL_ID = "course_reminder"
    private const val SILENT_CHANNEL_ID = "course_reminder_quiet"
    internal const val LIVE_CHANNEL_ID = "course_reminder_live"
    private const val LIVE_TAG = "course:live"
    private const val LIVE_ID = 2
    private const val PROMOTED_EXTRA = "android.requestPromotedOngoing"
    const val LIVE_SETTING = "live_course_reminders"

    fun prefersLive(context: Context): Boolean = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        .getBoolean(LIVE_SETTING, false)

    fun changeLive(context: Context, enabled: Boolean) {
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit().putBoolean(LIVE_SETTING, enabled).apply()
        if (enabled) context.getSharedPreferences("reminder_timeline", Context.MODE_PRIVATE).edit().remove("dismissed_live").apply()
    }

    fun usesLive(context: Context): Boolean = Build.VERSION.SDK_INT >= 36 && prefersLive(context)

    fun ensureLiveChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(LIVE_CHANNEL_ID, "课程实时通知", NotificationManager.IMPORTANCE_HIGH))
    }

    fun hasLiveChannelPermission(context: Context): Boolean {
        ensureLiveChannel(context)
        return context.getSystemService(NotificationManager::class.java).getNotificationChannel(LIVE_CHANNEL_ID)
            .importance >= NotificationManager.IMPORTANCE_HIGH
    }

    fun canPromote(context: Context): Boolean = Build.VERSION.SDK_INT >= 36 &&
        context.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()

    /** 系统版本、用户开关、推广授权、渠道横幅和通知总开关全部就绪时才走直播通知。 */
    fun liveActive(context: Context): Boolean = usesLive(context) && canPromote(context) &&
        hasLiveChannelPermission(context) &&
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun needsBannerConfirmation(): Boolean = Build.MANUFACTURER.lowercase() in setOf("oppo", "oneplus", "realme")

    fun promotionSettings(context: Context): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    fun channelSettings(context: Context): Intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, LIVE_CHANNEL_ID)

    fun cancelLive(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(LIVE_TAG, LIVE_ID)
    }

    /** 仅在渠道不存在时创建；已有渠道的用户设置保持不变。 */
    fun ensureReminderChannel(context: Context, headsUp: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = reminderChannelSpec(headsUp, manager.getNotificationChannel(
            if (headsUp) CHANNEL_ID else SILENT_CHANNEL_ID) != null) ?: return
        manager.createNotificationChannel(NotificationChannel(channel.id, channel.name, channel.importance))
    }

    fun dismissLive(context: Context, key: String) {
        context.getSharedPreferences("reminder_timeline", Context.MODE_PRIVATE).edit().putString("dismissed_live", key).apply()
    }

    fun refreshLive(context: Context, entry: CourseLiveTimeline.Entry?, now: Long) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val active = liveActive(context)
        if (active) {
            manager.activeNotifications.filter { it.tag?.startsWith("course:") == true && it.tag != LIVE_TAG }
                .forEach { manager.cancel(it.tag, it.id) }
        }
        val dismissed = context.getSharedPreferences("reminder_timeline", Context.MODE_PRIVATE).getString("dismissed_live", null)
        if (!active || entry == null || entry.key == dismissed) {
            cancelLive(context)
            return
        }
        val target = entry.countdownTarget(now)
        val content = listOfNotNull(entry.course.classroom.takeIf(String::isNotBlank),
            if (now < entry.start) "距上课" else "上课中 · 距下课").joinToString(" · ")
        val dismiss = PendingIntent.getBroadcast(context, 8417,
            Intent(context, CourseReminderReceiver::class.java).setAction(CourseReminderReceiver.ACTION_DISMISS_LIVE)
                .putExtra("live_key", entry.key), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(context, LIVE_CHANNEL_ID)
            // Android 要求有效的小图标；不额外添加大图标、跟踪图标或装饰图标。
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(entry.course.courseName).setContentText(content)
            .setContentIntent(courseIntent(context, entry.course)).setDeleteIntent(dismiss)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setCategory(Notification.CATEGORY_REMINDER)
            .setOnlyAlertOnce(true)
        promote(builder, target, entry.end - now)
        manager.notify(LIVE_TAG, LIVE_ID, builder.build())
    }

    private fun courseIntent(context: Context, course: Course): PendingIntent = PendingIntent.getActivity(context, 0,
        Intent(context, MainActivity::class.java).setData(Uri.parse("classtime://course/${course.id}"))
            .putExtra("courseId", course.id).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun post(context: Context, course: Course, row: Reminder, kind: Kind, headsUp: Boolean) {
        // 只有直播通知真正生效时才互斥；授权或渠道缺失时回落到普通提醒。
        if (liveActive(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        val channelId = if (headsUp) CHANNEL_ID else SILENT_CHANNEL_ID
        ensureReminderChannel(context, headsUp)
        val title = when (kind) {
            Kind.START -> course.courseName
            Kind.NEXT -> "下节课 · ${course.courseName}"
            Kind.END -> "即将下课 · ${course.courseName}"
        }
        val tail = course.startSection + course.sectionCount - 1
        val sections = if (tail == course.startSection) "第${course.startSection}节" else "第${course.startSection}–${tail}节"
        val location = course.classroom.takeIf { it.isNotBlank() }
        val content = listOfNotNull(location, sections).joinToString(" · ")
        val builder = Notification.Builder(context, channelId).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title).setContentText(content).setContentIntent(courseIntent(context, course)).setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setCategory(Notification.CATEGORY_REMINDER)
        manager.notify("course:${course.id}:${row.workRequestId}", 1, builder.build())
    }

    private fun promote(builder: Notification.Builder, target: Long, lifetime: Long) {
        builder.addExtras(Bundle().apply { putBoolean(PROMOTED_EXTRA, true) })
            .setOngoing(true).setAutoCancel(false).setWhen(target).setShowWhen(true)
            .setUsesChronometer(true).setChronometerCountDown(true).setTimeoutAfter(lifetime)
    }
}

internal data class ReminderChannelSpec(val id: String, val name: String, val importance: Int)

internal fun reminderChannelSpec(headsUp: Boolean, alreadyExists: Boolean): ReminderChannelSpec? {
    if (alreadyExists) return null
    return if (headsUp) {
        ReminderChannelSpec("course_reminder", "课程提醒", NotificationManager.IMPORTANCE_HIGH)
    } else {
        ReminderChannelSpec("course_reminder_quiet", "课程提醒（普通通知）", NotificationManager.IMPORTANCE_DEFAULT)
    }
}
