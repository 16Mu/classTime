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
import com.wind.ggbond.classtime.domain.notification.CourseNotificationPolicy
import com.wind.ggbond.classtime.domain.notification.NotificationCapabilities
import com.wind.ggbond.classtime.domain.notification.NotificationContent
import com.wind.ggbond.classtime.domain.notification.NotificationDestination
import com.wind.ggbond.classtime.domain.notification.NotificationIdentity
import com.wind.ggbond.classtime.domain.notification.NotificationLifecycle
import com.wind.ggbond.classtime.domain.notification.NotificationRenderer
import com.wind.ggbond.classtime.receiver.CourseReminderReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

internal object CourseReminderNotifications {
    const val CHANNEL_ID = "course_reminder"
    const val SILENT_CHANNEL_ID = "course_reminder_quiet"
    const val LIVE_CHANNEL_ID = "course_reminder_live"
    const val TAG_VERSION_PREFIX = "v1:"
    const val ONE_SHOT_NOTIFICATION_ID = 1
    const val LIVE_NOTIFICATION_ID = 2
    internal const val PROMOTED_EXTRA = "android.requestPromotedOngoing"

    internal data class DismissLivePayload(
        val identity: NotificationIdentity,
        val expiresAtMillis: Long,
        val dedupKey: String?,
    )

    fun notificationTag(identity: NotificationIdentity): String =
        "$TAG_VERSION_PREFIX${identity.sourceId}:${identity.eventId}"

    fun parseOwnedIdentity(tag: String?, expectedSourceId: String): NotificationIdentity? {
        if (tag.isNullOrEmpty() || expectedSourceId.isEmpty() || ':' in expectedSourceId) return null
        val expectedPrefix = "$TAG_VERSION_PREFIX$expectedSourceId:"
        if (!tag.startsWith(expectedPrefix)) return null
        val eventId = tag.substring(expectedPrefix.length)
        if (eventId.isEmpty()) return null
        return NotificationIdentity(sourceId = expectedSourceId, eventId = eventId)
    }

    fun isLegacyCourseNotificationTag(tag: String?): Boolean {
        if (tag == "course:live") return true
        val parts = tag?.split(':') ?: return false
        return parts.size == 3 && parts[0] == "course" &&
            parts[1].toLongOrNull() != null && parts[2].isNotBlank()
    }

    fun notificationIdFor(lifecycle: NotificationLifecycle): Int = when (lifecycle) {
        NotificationLifecycle.ONE_SHOT -> ONE_SHOT_NOTIFICATION_ID
        NotificationLifecycle.ONGOING_LIVE -> LIVE_NOTIFICATION_ID
    }

    fun stableRequestCode(kind: String, sourceId: String, eventId: String): Int =
        "$kind|$sourceId|$eventId".hashCode() and 0x7FFFFFFF

    fun areNotificationsEnabled(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun ensureLiveChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(LIVE_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    LIVE_CHANNEL_ID,
                    "课程实时通知",
                    NotificationManager.IMPORTANCE_HIGH,
                )
            )
        }
    }

    fun hasLiveChannelPermission(context: Context): Boolean {
        ensureLiveChannel(context)
        val channel = context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(LIVE_CHANNEL_ID)
        return channel != null && channel.importance >= NotificationManager.IMPORTANCE_HIGH
    }

    fun isLiveNotificationSupported(): Boolean = Build.VERSION.SDK_INT >= 36

    fun canPromote(context: Context): Boolean =
        isLiveNotificationSupported() &&
            runCatching {
                context.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()
            }.getOrDefault(false)

    /** 实时通知的平台授权、渠道横幅和通知总开关均可用时返回 true。 */
    fun liveActive(context: Context): Boolean =
        isLiveNotificationSupported() &&
            canPromote(context) &&
            hasLiveChannelPermission(context) &&
            areNotificationsEnabled(context)

    fun needsBannerConfirmation(): Boolean =
        Build.MANUFACTURER.lowercase() in setOf("oppo", "oneplus", "realme")

    fun promotionSettings(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    fun channelSettings(context: Context): Intent =
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, LIVE_CHANNEL_ID)

    /** 仅在渠道不存在时创建；已有渠道的用户设置保持不变。 */
    fun ensureReminderChannel(context: Context, headsUp: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val channelId = if (headsUp) CHANNEL_ID else SILENT_CHANNEL_ID
        val channel = reminderChannelSpec(
            headsUp = headsUp,
            alreadyExists = manager.getNotificationChannel(channelId) != null,
        ) ?: return
        manager.createNotificationChannel(
            NotificationChannel(channel.id, channel.name, channel.importance)
        )
    }

    fun contentPendingIntent(context: Context, content: NotificationContent): PendingIntent {
        val intent = when (val destination = content.destination) {
            is NotificationDestination.CourseDetail -> Intent(context, MainActivity::class.java).apply {
                action = "${context.packageName}.ACTION_OPEN_COURSE_NOTIFICATION"
                data = Uri.parse(
                    "classtime://course/${destination.courseId}" +
                        "?source=${Uri.encode(content.sourceId)}&event=${Uri.encode(content.eventId)}"
                )
                putExtra("courseId", destination.courseId)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            NotificationDestination.MainTimetable -> Intent(context, MainActivity::class.java).apply {
                action = "${context.packageName}.ACTION_OPEN_TIMETABLE_NOTIFICATION"
                data = Uri.parse(
                    "classtime://timetable" +
                        "?source=${Uri.encode(content.sourceId)}&event=${Uri.encode(content.eventId)}"
                )
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        }
        return PendingIntent.getActivity(
            context,
            stableRequestCode("content", content.sourceId, content.eventId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun dismissLivePendingIntent(context: Context, content: NotificationContent): PendingIntent {
        val uri = Uri.Builder()
            .scheme("classtime-notification")
            .authority("dismiss")
            .appendPath(content.sourceId)
            .appendPath(content.eventId)
            .appendQueryParameter("expiresAt", content.endMillis.toString())
            .apply {
                content.dedupKey?.let { appendQueryParameter("dedupKey", it) }
            }
            .build()
        val intent = Intent(context, CourseReminderReceiver::class.java).apply {
            action = CourseReminderReceiver.ACTION_DISMISS_LIVE
            data = uri
        }
        return PendingIntent.getBroadcast(
            context,
            stableRequestCode("dismiss", content.sourceId, content.eventId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    internal fun parseDismissLiveUri(uri: Uri?): DismissLivePayload? {
        if (uri == null || uri.scheme != "classtime-notification" || uri.authority != "dismiss") {
            return null
        }
        val segments = uri.pathSegments
        if (segments.size < 2) return null
        val sourceId = segments[0].takeIf { it.isNotBlank() } ?: return null
        val eventId = segments[1].takeIf { it.isNotBlank() } ?: return null
        val expiresAt = uri.getQueryParameter("expiresAt")?.toLongOrNull() ?: return null
        val dedupKey = uri.getQueryParameter("dedupKey")?.takeIf { it.isNotBlank() }
        return DismissLivePayload(
            identity = NotificationIdentity(sourceId = sourceId, eventId = eventId),
            expiresAtMillis = expiresAt,
            dedupKey = dedupKey,
        )
    }
}
@Singleton
class AndroidNotificationRenderer @Inject constructor(
    @ApplicationContext private val context: Context,
) : NotificationRenderer {

    private val manager: NotificationManager
        get() = context.getSystemService(NotificationManager::class.java)

    override fun capabilities(policy: CourseNotificationPolicy): NotificationCapabilities {
        val notificationsEnabled = CourseReminderNotifications.areNotificationsEnabled(context)
        val liveSupported = notificationsEnabled && policy.enabled && policy.liveEnabled && CourseReminderNotifications.liveActive(context)
        return NotificationCapabilities(
            notificationsEnabled = notificationsEnabled,
            liveSupported = liveSupported,
        )
    }

    override fun activeOwnedIdentities(sourceId: String): Set<NotificationIdentity> =
        manager.activeNotifications
            .mapNotNull { statusBarNotification ->
                CourseReminderNotifications.parseOwnedIdentity(statusBarNotification.tag, sourceId)
            }
            .toSet()

    override fun cancelLegacyCourseNotifications() {
        manager.activeNotifications
            .filter { CourseReminderNotifications.isLegacyCourseNotificationTag(it.tag) }
            .forEach { manager.cancel(it.tag, it.id) }
    }

    override fun renderOneShot(content: NotificationContent, policy: CourseNotificationPolicy) {
        if (!CourseReminderNotifications.areNotificationsEnabled(context)) return
        val channelId = if (policy.headsUpEnabled) {
            CourseReminderNotifications.CHANNEL_ID
        } else {
            CourseReminderNotifications.SILENT_CHANNEL_ID
        }
        CourseReminderNotifications.ensureReminderChannel(context, policy.headsUpEnabled)
        val notification = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(content.title)
            .setContentText(content.body)
            .setContentIntent(CourseReminderNotifications.contentPendingIntent(context, content))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        manager.notify(
            CourseReminderNotifications.notificationTag(content.identity),
            CourseReminderNotifications.notificationIdFor(NotificationLifecycle.ONE_SHOT),
            notification,
        )
    }

    override fun renderLive(content: NotificationContent, nowMillis: Long) {
        if (
            Build.VERSION.SDK_INT < 36 ||
            !CourseReminderNotifications.areNotificationsEnabled(context) ||
            !CourseReminderNotifications.canPromote(context) ||
            !CourseReminderNotifications.hasLiveChannelPermission(context)
        ) {
            return
        }
        val target = content.countdownTargetMillis ?: content.endMillis
        val timeoutMillis = (content.endMillis - nowMillis).coerceAtLeast(1_000L)
        val notification = Notification.Builder(context, CourseReminderNotifications.LIVE_CHANNEL_ID)
            // Android 要求有效的小图标；不额外添加大图标、自定义视图或全屏意图。
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(content.title)
            .setContentText(content.body)
            .setContentIntent(CourseReminderNotifications.contentPendingIntent(context, content))
            .setDeleteIntent(CourseReminderNotifications.dismissLivePendingIntent(context, content))
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setOnlyAlertOnce(true)
            .addExtras(Bundle().apply { putBoolean(CourseReminderNotifications.PROMOTED_EXTRA, true) })
            .setOngoing(true)
            .setAutoCancel(false)
            .setWhen(target)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter(timeoutMillis)
            .build()
        manager.notify(
            CourseReminderNotifications.notificationTag(content.identity),
            CourseReminderNotifications.notificationIdFor(NotificationLifecycle.ONGOING_LIVE),
            notification,
        )
    }

    override fun cancel(identity: NotificationIdentity) {
        val tag = CourseReminderNotifications.notificationTag(identity)
        manager.cancel(tag, CourseReminderNotifications.ONE_SHOT_NOTIFICATION_ID)
        manager.cancel(tag, CourseReminderNotifications.LIVE_NOTIFICATION_ID)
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
