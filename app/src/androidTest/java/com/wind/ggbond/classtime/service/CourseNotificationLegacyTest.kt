package com.wind.ggbond.classtime.service

import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import android.os.SystemClock
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.domain.notification.CourseNotificationPolicy
import com.wind.ggbond.classtime.domain.notification.CourseNotificationSources
import com.wind.ggbond.classtime.domain.notification.NotificationContent
import com.wind.ggbond.classtime.domain.notification.NotificationDestination
import com.wind.ggbond.classtime.domain.notification.NotificationIdentity
import com.wind.ggbond.classtime.domain.notification.NotificationLifecycle
import com.wind.ggbond.classtime.domain.notification.NotificationStatus
import java.io.FileInputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

@SdkSuppress(maxSdkVersion = 35)
class CourseNotificationLegacyTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val renderer get() = AndroidNotificationRenderer(context)
    private val reminderIdentity = NotificationIdentity(
        sourceId = CourseNotificationSources.REMINDER,
        eventId = "legacy-review:1:999903:1:START",
    )
    private val liveIdentity = NotificationIdentity(
        sourceId = CourseNotificationSources.LIVE,
        eventId = "legacy-review:1:999903:1:LIVE",
    )
    private val reminderTag = CourseReminderNotifications.notificationTag(reminderIdentity)
    private val liveTag = CourseReminderNotifications.notificationTag(liveIdentity)

    @Test
    fun onlyKnownLegacyCourseTagsAreRecognizedForCleanup() {
        assertTrue(CourseReminderNotifications.isLegacyCourseNotificationTag("course:live"))
        assertTrue(CourseReminderNotifications.isLegacyCourseNotificationTag("course:42:reminder-1-START"))
        assertFalse(CourseReminderNotifications.isLegacyCourseNotificationTag(null))
        assertFalse(CourseReminderNotifications.isLegacyCourseNotificationTag("course:other:reminder"))
        assertFalse(CourseReminderNotifications.isLegacyCourseNotificationTag("other:42:reminder"))
        assertFalse(CourseReminderNotifications.isLegacyCourseNotificationTag("course:42"))
    }

    @Before
    fun 准备通知权限并清理旧通知() {
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.executeShellCommand("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS").use {
                FileInputStream(it.fileDescriptor).bufferedReader().readText()
            }
        }
        renderer.cancel(reminderIdentity)
        renderer.cancel(liveIdentity)
    }

    @After
    fun 清理测试通知() {
        renderer.cancel(reminderIdentity)
        renderer.cancel(liveIdentity)
    }

    @Test
    fun 旧系统即使开启实时策略仍回退为普通横幅和静默通知渠道() {
        val now = System.currentTimeMillis()
        val liveHeadsUpPolicy = CourseNotificationPolicy(
            enabled = true,
            leadMinutes = 10,
            headsUpEnabled = true,
        )
        val liveQuietPolicy = CourseNotificationPolicy(
            enabled = true,
            leadMinutes = 10,
            headsUpEnabled = false,
        )

        assertFalse(CourseReminderNotifications.canPromote(context))
        assertFalse(CourseReminderNotifications.liveActive(context))
        assertFalse(renderer.capabilities(liveHeadsUpPolicy).liveSupported)

        val liveContent = NotificationContent(
            sourceId = liveIdentity.sourceId,
            eventId = liveIdentity.eventId,
            title = "高等数学",
            body = "A101 · 距上课",
            status = NotificationStatus.UPCOMING,
            startMillis = now + 120_000L,
            endMillis = now + 600_000L,
            countdownTargetMillis = now + 120_000L,
            destination = NotificationDestination.CourseDetail(999_903L),
            lifecycle = NotificationLifecycle.ONGOING_LIVE,
        )
        renderer.renderLive(liveContent, now)
        assertTrue("Android 15 及以下不应发送实时通知", manager.activeNotifications.none { it.tag == liveTag })

        val startContent = NotificationContent(
            sourceId = reminderIdentity.sourceId,
            eventId = reminderIdentity.eventId,
            title = "高等数学",
            body = "A101 · 第1–2节",
            status = NotificationStatus.UPCOMING,
            startMillis = now + 120_000L,
            endMillis = now + 600_000L,
            countdownTargetMillis = now + 120_000L,
            destination = NotificationDestination.CourseDetail(999_903L),
            lifecycle = NotificationLifecycle.ONE_SHOT,
        )
        renderer.renderOneShot(startContent, liveHeadsUpPolicy)
        awaitChannel(CourseReminderNotifications.CHANNEL_ID)
        var sbn = manager.activeNotifications.single { it.tag == reminderTag }
        var notification = sbn.notification
        assertEquals(reminderIdentity, CourseReminderNotifications.parseOwnedIdentity(sbn.tag, CourseNotificationSources.REMINDER))
        assertEquals("高等数学", notification.extras.getString(Notification.EXTRA_TITLE))
        assertTrue(notification.extras.getString(Notification.EXTRA_TEXT)!!.contains("A101"))
        assertTrue("普通通知应启用 onlyAlertOnce", (notification.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)
        assertEquals("普通通知不应带 ongoing 标志", 0, notification.flags and Notification.FLAG_ONGOING_EVENT)
        assertNull("普通通知不应设置 fullScreenIntent", notification.fullScreenIntent)

        val endContent = startContent.copy(
            title = "即将下课 · 高等数学",
            status = NotificationStatus.ENDING_SOON,
            countdownTargetMillis = now + 600_000L,
        )
        renderer.renderOneShot(endContent, liveQuietPolicy)
        awaitChannel(CourseReminderNotifications.SILENT_CHANNEL_ID)
        sbn = manager.activeNotifications.single { it.tag == reminderTag }
        notification = sbn.notification
        assertEquals("即将下课 · 高等数学", notification.extras.getString(Notification.EXTRA_TITLE))
        assertTrue("静默渠道通知应启用 onlyAlertOnce", (notification.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)
        assertEquals("静默渠道通知不应带 ongoing 标志", 0, notification.flags and Notification.FLAG_ONGOING_EVENT)
        assertNull("静默渠道通知不应设置 fullScreenIntent", notification.fullScreenIntent)
    }

    private fun awaitChannel(channel: String) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (manager.activeNotifications.singleOrNull { it.tag == reminderTag }?.notification?.channelId == channel) return
            SystemClock.sleep(100)
        }
        fail("普通课程通知未出现在预期渠道：$channel")
    }
}
